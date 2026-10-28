package com.waypoint.app.ui.screens.home.components


/** What the last real Home load looked like: banner height in dp (0 = none) and event count. */
data class HomeShape(val bannerDp: Float, val events: Int)

/** Remembered per account, screen width, font scale and density, so a different viewport never reuses it. */
object HomeShapeCache {
    private const val FILE = "wp_ui_hints"
    /** Bump when the banner's layout changes, so a height remembered from the old layout is never drawn as the skeleton. */
    const val LAYOUT = "v2"

    fun key(ctx: android.content.Context, account: String?): String? {
        account ?: return null
        val c = ctx.resources.configuration
        return keyOf(account, c.screenWidthDp, c.fontScale, ctx.resources.displayMetrics.density)
    }

    /** Keeps the "home_shape_" prefix, so anything that clears by that prefix still finds every entry. */
    fun keyOf(account: String, widthDp: Int, fontScale: Float, density: Float): String =
        "home_shape_${LAYOUT}_${account}_${widthDp}_${fontScale}_$density"
    fun read(ctx: android.content.Context, key: String): HomeShape? {
        val p = ctx.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).getString(key, null)?.split("|") ?: return null
        val b = p.getOrNull(0)?.toFloatOrNull() ?: return null
        val n = p.getOrNull(1)?.toIntOrNull() ?: return null
        return HomeShape(b, n)
    }
    fun write(ctx: android.content.Context, key: String, shape: HomeShape) {
        ctx.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).edit().putString(key, "${shape.bannerDp}|${shape.events}").apply()
    }
}
