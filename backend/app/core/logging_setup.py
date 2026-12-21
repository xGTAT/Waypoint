"""app/core/logging_setup.py — make this service's own log lines reach Render.

Why this exists: uvicorn configures its own loggers and leaves the root logger alone, so a
module logger such as `waypoint.usage` or `waypoint.routing` writes to a logger with no
handler and the line is dropped. That is how a refused live-traffic call reached the phone as
"Live traffic is unavailable right now." while Render's log held nothing but the 503 access
line: the cause was logged, invisibly.

What it does: attaches one stderr handler to the `waypoint` namespace when nothing else is
handling logs, so every `waypoint.*` warning and error lands in the Render log next to the
access lines. It never touches uvicorn's own loggers, and it is idempotent, so importing the
app twice does not double every line.
"""

import logging
import sys

_CONFIGURED = False


def configure() -> None:
    global _CONFIGURED
    if _CONFIGURED:
        return
    _CONFIGURED = True
    log = logging.getLogger("waypoint")
    log.setLevel(logging.INFO)
    if log.handlers or logging.getLogger().handlers:
        return
    handler = logging.StreamHandler(sys.stderr)
    handler.setFormatter(logging.Formatter("%(levelname)s:     %(name)s: %(message)s"))
    log.addHandler(handler)
