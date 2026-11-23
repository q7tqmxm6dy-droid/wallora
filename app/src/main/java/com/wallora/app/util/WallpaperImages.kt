package com.wallora.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.wallora.app.data.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Loads the full-resolution bitmap for a wallpaper, bundled or remote. */
object WallpaperImages {

    /**
     * @param dark when true, prefer the wallpaper's dark-mode variant (falling back to
     *             the default image when it has none).
     */
    suspend fun loadBitmap(context: Context, wallpaper: Wallpaper, dark: Boolean): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resId = if (dark) (wallpaper.darkResId ?: wallpaper.resId) else wallpaper.resId
                if (resId != null) {
                    BitmapFactory.decodeResource(context.resources, resId)
                } else {
                    val url = (if (dark) wallpaper.darkImageUrl ?: wallpaper.imageUrl else wallpaper.imageUrl)
                        ?: return@runCatching null
                    if (url.startsWith("file:")) {
                        // a pair the user made in Pair maker, stored on the phone
                        return@runCatching BitmapFactory.decodeFile(java.io.File(java.net.URI(url)).path)
                    }
                    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 20_000
                    }
                    try {
                        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                            null
                        } else {
                            connection.inputStream.use { decodeBytes(it.readBytes()) }
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
            }.getOrNull()
        }

    /**
     * Cloud uploads are whatever the admin picked, possibly a raw camera photo: honour its EXIF rotation and cap the
     * long side at 4K so a 50-megapixel picture cannot run the app out of memory.
     */
    private fun decodeBytes(bytes: ByteArray): Bitmap? = runCatching {
        val source = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val longSide = maxOf(info.size.width, info.size.height)
            if (longSide > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longSide
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            }
        }
    }.getOrElse { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }

    private const val MAX_SIDE = 3840
}
