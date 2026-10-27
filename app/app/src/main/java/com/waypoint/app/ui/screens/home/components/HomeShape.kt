package com.waypoint.app.ui.screens.home.components


/** What the last real Home load looked like: banner height in dp (0 = none) and event count. */
data class HomeShape(val bannerDp: Float, val events: Int)

/** Remembered per account, screen width, font scale and density, so a different viewport never reuses it. */
object HomeShapeCache {
    private const val FILE = "wp_ui_hints"
    fun key(ctx: android.content.Context, account: String?): String? {
        account ?: return null
        val c = ctx.resources.configuration
        return "home_shape_${account}_${c.screenWidthDp}_${c.fontScale}_${ctx.resources.displayMetrics.density}"
    }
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
