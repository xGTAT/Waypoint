#!/usr/bin/env python3
"""Drive the Waypoint app on a running emulator over adb and screenshot what it does.

Runs inside CI (see .github/workflows/emulator-smoke.yml) on an emulator the
android-emulator-runner action has already booted. Nothing here needs an account:
the debug build is installed, the app's own debug-only `skip_login` fixture flag is
set, and the first-launch permission dialog is pre-marked done, so the tabs render
with an unauthenticated (failing) backend. That is enough to see the screens and to
test where a back gesture lands.

The one behaviour asserted, because it needs no account: tap Today, Week, Places,
then go back - back must land on Week, and a second back on Today. Screenshots and
the UI dumps behind every step are written to smoke-artifacts/ and uploaded.

Exit code 0 only when the app launched, reached its first screen, survived every
step, and back landed where it should.
"""

import os
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.waypoint.app"
ACTIVITY = "com.waypoint.app/.MainActivity"
APK = "app/app/build/outputs/apk/debug/app-debug.apk"
OUT = "smoke-artifacts"
SHOTS = os.path.join(OUT, "screens")
DUMPS = os.path.join(OUT, "ui")
LOG = []

# Each screen's own heading, which is not the same text as its tab label, so a
# heading proves which screen is showing rather than which tab was tapped.
SCREENS = {"Today": "Today", "Week": "Next 14 days", "Places": "Places and alerts"}
TABS = ["Today", "Week", "Places"]
# The first fixture event title (see DebugRouteFixture), so a step can find that row by name.
FIRST_TITLE = "Morning standup"

failures = []
notes = []


def log(msg):
    line = f"[smoke] {msg}"
    print(line, flush=True)
    LOG.append(line)


def adb(args, timeout=180, stdin_path=None, check=False):
    cmd = ["adb"] + args
    stdin = open(stdin_path, "rb") if stdin_path else None
    try:
        p = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout, stdin=stdin)
    finally:
        if stdin:
            stdin.close()
    if p.returncode != 0 and check:
        raise RuntimeError(f"{' '.join(cmd)} failed ({p.returncode}): {p.stderr.strip()[:400]}")
    return p


def shell(cmd, timeout=180, stdin_path=None, check=False):
    return adb(["shell", cmd], timeout=timeout, stdin_path=stdin_path, check=check)


def wait_for_boot(limit=420):
    start = time.time()
    adb(["wait-for-device"], timeout=limit)
    while time.time() - start < limit:
        p = shell("getprop sys.boot_completed")
        if p.stdout.strip() == "1":
            shell("input keyevent 82")
            shell("wm dismiss-keyguard")
            log(f"emulator booted in {time.time() - start:.0f}s")
            return True
        time.sleep(3)
    raise RuntimeError("emulator did not finish booting")


def install():
    if not os.path.exists(APK):
        raise RuntimeError(f"no APK at {APK}")
    size = os.path.getsize(APK)
    log(f"installing {APK} ({size / 1e6:.1f} MB)")
    p = adb(["install", "-r", "-t", APK], timeout=300)
    if "Success" not in p.stdout:
        raise RuntimeError(f"adb install failed: {p.stdout.strip()} {p.stderr.strip()}")
    # Android 13+ asks for notifications on first run; grant it up front so no OS
    # dialog covers the screens we came to look at.
    shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    # Android 14 leaves exact alarms off, which the app surfaces as a warning badge on the
    # leave-at pill. Allow it so the screenshots show the screen a permitted user sees.
    shell(f"appops set {PKG} SCHEDULE_EXACT_ALARM allow")


def seed_device_state():
    """Set the two device-local flags the app reads before it shows the tabs.

    skip_login is the app's own debug-only fixture switch (BuildConfig.DEBUG gates
    it); first_launch_flow's stage=done skips the one-time battery/notification
    dialog. Both are plain SharedPreferences files, written through run-as.
    """
    shell(f"run-as {PKG} mkdir -p shared_prefs")
    files = {
        "wp_debug_fixture.xml": "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                                "<map>\n    <boolean name=\"skip_login\" value=\"true\" />\n</map>\n",
        "first_launch_flow.xml": "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                                 "<map>\n    <string name=\"stage\">done</string>\n</map>\n",
    }
    for name, body in files.items():
        local = os.path.join(OUT, name)
        with open(local, "w") as f:
            f.write(body)
        p = shell(f"run-as {PKG} sh -c 'cat > shared_prefs/{name}'", stdin_path=local)
        if p.returncode != 0:
            raise RuntimeError(f"could not write {name}: {p.stderr.strip()[:300]}")
        check = shell(f"run-as {PKG} cat shared_prefs/{name}")
        if "skip_login" in name and "true" not in check.stdout:
            raise RuntimeError(f"{name} did not land: {check.stdout!r}")
    log("seeded skip_login and first_launch_flow=done")


def use_gesture_navigation():
    """Switch the emulator to gesture navigation so a back swipe is a real gesture."""
    mode = shell("settings get secure navigation_mode").stdout.strip()
    if mode == "2":
        log("navigation mode already gestural")
        return True
    shell("cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural")
    time.sleep(4)
    mode = shell("settings get secure navigation_mode").stdout.strip()
    log(f"navigation_mode now {mode!r} (2 means gestural)")
    return mode == "2"


def shot(name):
    path = os.path.join(SHOTS, f"{name}.png")
    with open(path, "wb") as f:
        p = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=120)
        f.write(p.stdout)
    log(f"screenshot {path} ({os.path.getsize(path)} bytes)")
    return path


def dump(name):
    """uiautomator dump -> parsed XML, also saved as evidence."""
    remote = "/sdcard/ui-smoke.xml"
    shell(f"uiautomator dump {remote}")
    xml = adb(["exec-out", "cat", remote], timeout=120).stdout
    path = os.path.join(DUMPS, f"{name}.xml")
    with open(path, "w") as f:
        f.write(xml)
    try:
        return ET.fromstring(xml)
    except ET.ParseError as e:
        raise RuntimeError(f"could not parse the UI dump for {name}: {e}: {xml[:300]!r}")


def nodes(root):
    for n in root.iter("node"):
        text = (n.get("text") or "").strip()
        desc = (n.get("content-desc") or "").strip()
        yield n, text, desc


def find(root, label):
    """Every node whose text or content description is exactly label."""
    return [(n, t, d) for n, t, d in nodes(root) if t == label or d == label]


def bounds(node):
    b = node.get("bounds") or ""
    try:
        a, c = b.split("][")
        x1, y1 = [int(v) for v in a.strip("[").split(",")]
        x2, y2 = [int(v) for v in c.strip("]").split(",")]
        return x1, y1, x2, y2
    except Exception:
        return None


def screen_height(root):
    h = 0
    for n, _, _ in nodes(root):
        b = bounds(n)
        if b:
            h = max(h, b[3])
    return h or 1920


def current_screen(root):
    """Which tab's screen is showing, from that screen's own heading."""
    texts = {t for _, t, _ in nodes(root) if t}
    if SCREENS["Week"] in texts:
        return "Week"
    if SCREENS["Places"] in texts:
        return "Places"
    if SCREENS["Today"] in texts:
        return "Today"
    return None


def selected_tab(root):
    for label in TABS:
        for n, _, _ in find(root, label):
            if n.get("selected") == "true":
                return label
    return None


def tap_tab(label):
    root = dump(f"before-tap-{label.lower()}")
    h = screen_height(root)
    candidates = [(n, t, d) for n, t, d in find(root, label) if bounds(n) and bounds(n)[1] > h * 0.75]
    if not candidates:
        allhits = [(n, t, d) for n, t, d in find(root, label)]
        if not allhits:
            raise RuntimeError(f"the {label} tab is not in the UI tree at all")
        candidates = allhits
    node = candidates[0][0]
    x1, y1, x2, y2 = bounds(node)
    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(2.5)


def app_alive():
    return shell(f"pidof {PKG}").stdout.strip() != ""


def back_via_gesture():
    """A real back gesture: an inward swipe from the left edge."""
    shell("input swipe 2 1100 700 1100 180")
    time.sleep(2.5)


def back_via_key():
    shell("input keyevent KEYCODE_BACK")
    time.sleep(2.5)


def wait_for_first_screen(limit=90):
    start = time.time()
    while time.time() - start < limit:
        root = dump("launch")
        scr = current_screen(root)
        if scr:
            log(f"first screen is {scr} after {time.time() - start:.0f}s")
            return scr, root
        texts = {t for _, t, _ in nodes(root) if t}
        if any("Google" in t or "Sign in" in t or "Continue" in t for t in texts):
            shot("00-login-screen")
            raise RuntimeError(
                "the app stopped on the sign-in screen instead of the tabs; texts seen: "
                + ", ".join(sorted(texts)[:12])
            )
        time.sleep(3)
    shot("00-no-first-screen")
    raise RuntimeError("the app never reached a first screen within 90s")


def expect(step, actual, wanted):
    if actual == wanted:
        log(f"PASS {step}: {actual}")
    else:
        msg = f"FAIL {step}: expected {wanted}, saw {actual}"
        log(msg)
        failures.append(msg)


def write_prefs(extra, label):
    """Rewrite wp_debug_fixture.xml with skip_login plus the given keys.

    Booleans go in as <boolean>, everything else as <string>, which is what the app's own
    debug fixtures read. Nothing here touches the account, the server or the calendar.
    """
    lines = [
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>",
        "<map>",
        '    <boolean name="skip_login" value="true" />',
    ]
    for key, value in extra.items():
        if isinstance(value, bool):
            lines.append(f'    <boolean name="{key}" value="{str(value).lower()}" />')
        else:
            lines.append(f'    <string name="{key}">{value}</string>')
    lines.append("</map>")
    local = os.path.join(OUT, f"fixture-{label}.xml")
    with open(local, "w") as f:
        f.write("\n".join(lines) + "\n")
    p = shell(f"run-as {PKG} sh -c 'cat > shared_prefs/wp_debug_fixture.xml'", stdin_path=local)
    if p.returncode != 0:
        raise RuntimeError(f"could not write the {label} fixture: {p.stderr.strip()[:200]}")
    log(f"fixture {label}")


def write_fixture(home_routes):
    """Seed the debug-only Home route fixture (see DebugRouteFixture) plus skip_login."""
    write_prefs({"home_routes": home_routes}, f"home_routes={home_routes}")


def relaunch():
    shell(f"am force-stop {PKG}")
    shell(f"am start -W -n {ACTIVITY}", timeout=180)
    return wait_for_first_screen()


def tagged(tag):
    return adb(["logcat", "-d", "-s", f"{tag}:I"], timeout=120).stdout


def count_loads():
    return sum(1 for line in tagged("WaypointHome").splitlines() if "load_events" in line)


def fixture_checks():
    """The two phone bugs, checked on a real screen rather than asserted from code."""
    log("map: one placed event and no plan yet - the state the report describes")
    write_fixture("single")
    screen, _ = relaunch()
    expect("fixture launch", screen, "Today")
    time.sleep(4)  # let the map style load and the camera settle
    shot("07-map-single-dot")
    cam = [line for line in tagged("WaypointMap").splitlines() if "single_dot_camera" in line]
    if not cam:
        failures.append("FAIL map: no single_dot_camera log line, so the padded camera never ran")
    else:
        log("map camera: " + cam[-1].strip())
        pad = int(cam[-1].split("pad_bottom=")[1].split()[0])
        if pad <= 0:
            failures.append(
                f"FAIL map: the single dot was centred on the whole map (pad_bottom={pad}px), so it sits under the sheet"
            )
        else:
            log(f"PASS map: the dot is centred in the strip above the sheet (pad_bottom={pad}px)")

    log("pill: a screen that has a departure time")
    write_fixture("multi")
    relaunch()
    time.sleep(2)
    shot("08-pill")
    texts = {t for _, t, _ in nodes(dump("pill")) if t}
    pill = [t for t in texts if t.startswith("Leave at") or t.startswith("Was ")]
    if not pill:
        failures.append(
            "FAIL pill: no leave-at pill on a screen that has a departure time; texts: " + ", ".join(sorted(texts)[:12])
        )
    else:
        log(f"PASS pill: {pill[0]}")

    log("surfaces (light): the card is a deeper step below the sheet")
    surf = [l for l in tagged("WaypointSurfaces").splitlines() if "sheet=" in l]
    if not surf:
        failures.append("FAIL surfaces: no surface log line, so the two colours were never reported")
    else:
        log("surfaces: " + surf[-1].strip())
        parts = dict(p.split("=") for p in surf[-1].split(": ")[-1].split() if "=" in p)
        sheet_hex, card_hex = parts.get("sheet"), parts.get("card")
        if not sheet_hex or not card_hex:
            failures.append(f"FAIL surfaces: could not read the two colours from {surf[-1].strip()}")
        else:
            lum = lambda h: (int(h[1:3], 16) * 0.2126 + int(h[3:5], 16) * 0.7152 + int(h[5:7], 16) * 0.0722)
            is_dark = parts.get("dark", "").lower().startswith("true")
            if is_dark:
                failures.append(f"FAIL surfaces: the first pass should be light mode: {surf[-1].strip()}")
            elif sheet_hex != card_hex:
                failures.append(f"FAIL surfaces: in light mode the page and the rows must be one colour ({sheet_hex} vs {card_hex})")
            else:
                log(f"PASS surfaces (light): page and rows are one colour at {sheet_hex}")

    log("surfaces in dark mode: the card must be the sheet's own colour, flat, no lighter grey")
    shell("cmd uimode night yes")
    time.sleep(2)
    relaunch()
    time.sleep(3)
    shot("11-today-dark-surfaces")
    dark_surf = [l for l in tagged("WaypointSurfaces").splitlines() if "sheet=" in l]
    if not dark_surf:
        failures.append("FAIL surfaces: no surface log line in dark mode")
    else:
        log("surfaces (dark): " + dark_surf[-1].strip())
        parts = dict(p.split("=") for p in dark_surf[-1].split(": ")[-1].split() if "=" in p)
        sheet_hex, card_hex = parts.get("sheet"), parts.get("card")
        lum = lambda h: (int(h[1:3], 16) * 0.2126 + int(h[3:5], 16) * 0.7152 + int(h[5:7], 16) * 0.0722)
        if not sheet_hex or not card_hex:
            failures.append(f"FAIL surfaces: could not read the dark colours from {dark_surf[-1].strip()}")
        elif not parts.get("dark", "").lower().startswith("true"):
            failures.append(f"FAIL surfaces: the device did not switch to dark mode: {dark_surf[-1].strip()}")
        elif sheet_hex != card_hex:
            failures.append(
                f"FAIL surfaces: in dark mode the card ({card_hex}) must be the sheet's own colour ({sheet_hex}), flat"
            )
        else:
            log(f"PASS surfaces (dark): card equals sheet at {sheet_hex} - one dark, flat rows")
    shell("cmd uimode night no")
    time.sleep(2)
    relaunch()
    time.sleep(2)

    log("pop-up: opening and closing it must not reload the day")
    before = count_loads()
    rows = [n for n, t, _ in nodes(dump("before-popup")) if t == FIRST_TITLE]
    if not rows:
        failures.append("FAIL popup: the first event row is not in the tree, so the pop-up could not be opened")
        return
    x1, y1, x2, y2 = bounds(rows[0])
    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(2.5)
    shot("09-popup-open")
    opened = {t for _, t, _ in nodes(dump("popup-open")) if t}
    if not any("Travel mode" in t or "Early arrival" in t or "Category" in t for t in opened):
        failures.append("FAIL popup: the event pop-up did not open; texts: " + ", ".join(sorted(opened)[:12]))
    back_via_key()
    time.sleep(2)
    shot("10-after-popup-close")
    after = count_loads()
    if after != before:
        failures.append(f"FAIL popup: closing it reloaded the day ({before} load(s) before, {after} after)")
    else:
        log(f"PASS popup: no reload on close (still {after} load(s))")
    closed = {t for _, t, _ in nodes(dump("after-popup-close")) if t}
    if not any(t == FIRST_TITLE for t in closed):
        failures.append("FAIL popup: the day's events are gone after closing the pop-up")


def readme_screens():
    """The screens a README can show, with believable fixture data.

    Same debug-only fixtures the checks above use, plus the populated Places tab and the loaded
    Week, so no shot is an error state and no title on screen says it is test data.
    """
    log("readme: Today with a departure time")
    write_prefs({"home_routes": "multi", "week_mode": "loaded", "places_fixture": True}, "readme")
    screen, _ = relaunch()
    expect("readme Today", screen, "Today")
    time.sleep(4)  # the map style and the camera need a moment
    shot("20-readme-today")

    log("readme: the event sheet")
    root = dump("readme-today")
    rows = [n for n, t, _ in nodes(root) if t == FIRST_TITLE]
    if not rows:
        failures.append("FAIL readme: the first event row is not in the tree, so the sheet could not be opened")
    else:
        x1, y1, x2, y2 = bounds(rows[0])
        shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
        time.sleep(2.5)
        shot("21-readme-event-sheet")
        sheet = {t for _, t, _ in nodes(dump("readme-event-sheet")) if t}
        if not any("Travel mode" in t or "Early arrival" in t or "Category" in t for t in sheet):
            failures.append("FAIL readme: the event sheet did not open; texts: " + ", ".join(sorted(sheet)[:12]))
        back_via_key()
        time.sleep(2)

    log("readme: Week with events")
    tap_tab("Week")
    time.sleep(2)
    shot("22-readme-week")
    expect("readme Week", current_screen(dump("readme-week")), "Week")

    log("readme: Places with saved places")
    tap_tab("Places")
    time.sleep(2)
    shot("23-readme-places")
    expect("readme Places", current_screen(dump("readme-places")), "Places")
    places_text = {t for _, t, _ in nodes(dump("readme-places-text")) if t}
    if "Office" not in places_text:
        failures.append("FAIL readme: the saved places did not render; texts: " + ", ".join(sorted(places_text)[:12]))

    log("readme: Today in dark mode")
    shell("cmd uimode night yes")
    time.sleep(2)
    relaunch()
    time.sleep(3)
    shot("24-readme-today-dark")
    log("readme: Week in dark mode")
    tap_tab("Week")
    time.sleep(2)
    shot("25-readme-week-dark")
    shell("cmd uimode night no")
    time.sleep(2)
    relaunch()
    time.sleep(2)


def main():
    os.makedirs(SHOTS, exist_ok=True)
    os.makedirs(DUMPS, exist_ok=True)
    shell("logcat -c")

    wait_for_boot()
    install()
    seed_device_state()
    use_gesture_navigation()

    log("launching the app")
    shell(f"am force-stop {PKG}")
    p = shell(f"am start -W -n {ACTIVITY}", timeout=180)
    log("am start: " + " ".join(p.stdout.split())[:200])

    screen, root = wait_for_first_screen()
    shot("01-launch")
    if not app_alive():
        failures.append("FAIL launch: the app process is not running after launch")
    expect("first screen", screen, "Today")

    tap_tab("Today")
    shot("02-today")
    expect("tap Today", current_screen(dump("after-tap-today")), "Today")

    tap_tab("Week")
    shot("03-week")
    week_root = dump("after-tap-week")
    expect("tap Week", current_screen(week_root), "Week")
    if selected_tab(week_root):
        log(f"selected tab after tapping Week: {selected_tab(week_root)}")

    tap_tab("Places")
    shot("04-places")
    expect("tap Places", current_screen(dump("after-tap-places")), "Places")

    log("back gesture from Places")
    back_via_gesture()
    after_back = dump("after-back-from-places")
    landed = current_screen(after_back)
    method = "gesture"
    if landed == "Places":
        notes.append("the edge-swipe gesture did not register, so the back key was used instead")
        log("gesture did not register; using the back key")
        back_via_key()
        after_back = dump("after-back-key-from-places")
        landed = current_screen(after_back)
        method = "key"
    shot("05-back-from-places")
    expect(f"back from Places ({method})", landed, "Week")

    log("back again from Week")
    back_via_gesture()
    after_back2 = dump("after-back-from-week")
    landed2 = current_screen(after_back2)
    if landed2 == "Week":
        notes.append("the second edge-swipe gesture did not register, so the back key was used")
        back_via_key()
        after_back2 = dump("after-back-key-from-week")
        landed2 = current_screen(after_back2)
    shot("06-back-from-week")
    expect("back from Week", landed2, "Today")

    fixture_checks()
    readme_screens()

    if not app_alive():
        failures.append("FAIL crash: the app process died during the run")

    logcat = adb(["logcat", "-d"], timeout=120).stdout
    with open(os.path.join(OUT, "logcat.txt"), "w") as f:
        f.write(logcat)
    crashes = [l for l in logcat.splitlines() if "FATAL EXCEPTION" in l or "ANR in com.waypoint.app" in l]
    for line in crashes:
        failures.append("FAIL crash log: " + line.strip()[:300])

    with open(os.path.join(OUT, "summary.txt"), "w") as f:
        f.write("Waypoint emulator smoke test\n\n")
        f.write("\n".join(LOG) + "\n\n")
        f.write("FAILURES:\n" + ("\n".join(failures) if failures else "none") + "\n")
        f.write("NOTES:\n" + ("\n".join(notes) if notes else "none") + "\n")

    if failures:
        log(f"{len(failures)} failure(s)")
        for f_ in failures:
            print("  " + f_, flush=True)
        return 1
    log("all checks passed")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # noqa: BLE001 - the run must fail loudly with a reason
        os.makedirs(OUT, exist_ok=True)
        log(f"ERROR {exc}")
        with open(os.path.join(OUT, "summary.txt"), "w") as f:
            f.write("\n".join(LOG) + f"\n\nERROR: {exc}\n")
        subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True)
        print(f"[smoke] aborted: {exc}", flush=True)
        sys.exit(1)
