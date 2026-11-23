package com.wallora.app.util

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap

enum class WallpaperTarget { HOME, LOCK, BOTH }

/** Applies a bitmap as the device wallpaper. */
object WallpaperSetter {

    private const val PREFS = "wallora_wallpaper_ids"

    private fun remember(context: Context, manager: WallpaperManager) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("system", manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM))
                .putInt("lock", manager.getWallpaperId(WallpaperManager.FLAG_LOCK))
                .apply()
        }
    }

    /**
     * True when the wallpaper in [target]'s place is no longer the one Wallora last set: the user picked another one in
     * the phone's settings or another app, or the prefs came back from a backup on a new phone. Unknown means false.
     */
    fun changedElsewhere(context: Context, target: WallpaperTarget): Boolean = runCatching {
        val flag = if (target == WallpaperTarget.LOCK) WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_SYSTEM
        val key = if (target == WallpaperTarget.LOCK) "lock" else "system"
        val stored = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(key, -1)
        val current = WallpaperManager.getInstance(context).getWallpaperId(flag)
        stored >= 0 && current >= 0 && stored != current
    }.getOrDefault(false)

    fun apply(context: Context, bitmap: Bitmap, target: WallpaperTarget): Boolean {
        val manager = WallpaperManager.getInstance(context)
        return try {
            val flags = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            manager.setBitmap(bitmap, null, true, flags)
            remember(context, manager)
            true
        } catch (t: Throwable) {
            Analytics.recordError(t)
            false
        }
    }
}
