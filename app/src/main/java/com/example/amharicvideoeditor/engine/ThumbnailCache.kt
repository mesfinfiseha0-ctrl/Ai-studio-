package com.example.amharicvideoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memory-safe bounded LRU cache for low-resolution timeline thumbnails.
 * Downscales decoded video frames to 96x96 RGB_565 so mid-range devices avoid OOM errors
 * and safely recycles evicted bitmaps.
 */
class ThumbnailCache(
    maxMemoryBytes: Int = 4 * 1024 * 1024, // 4 MB cap (~200+ thumbnails)
) {
    private val cache = object : LruCache<String, Bitmap>(maxMemoryBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount

        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: Bitmap,
            newValue: Bitmap?,
        ) {
            if (evicted && oldValue != newValue && !oldValue.isRecycled) {
                oldValue.recycle()
            }
        }
    }

    fun get(key: String): Bitmap? {
        val bmp = cache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    suspend fun loadThumbnail(
        context: Context,
        uri: Uri,
        frameTimeUs: Long = 0L,
        targetSizePx: Int = 96,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${uri}_${frameTimeUs / 500_000L}"
        get(key)?.let { return@withContext it }

        val retriever = MediaMetadataRetriever()
        var decoded: Bitmap? = null
        try {
            retriever.setDataSource(context.applicationContext, uri)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    frameTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetSizePx,
                    targetSizePx,
                )
            } else {
                retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return@withContext null

            val scaled = if (raw.width > targetSizePx || raw.height > targetSizePx) {
                val ratio = minOf(
                    targetSizePx.toFloat() / raw.width.toFloat(),
                    targetSizePx.toFloat() / raw.height.toFloat(),
                )
                val w = (raw.width * ratio).toInt().coerceAtLeast(1)
                val h = (raw.height * ratio).toInt().coerceAtLeast(1)
                val resized = Bitmap.createScaledBitmap(raw, w, h, true)
                if (resized !== raw && !raw.isRecycled) raw.recycle()
                resized
            } else {
                raw
            }

            // Convert to compact RGB_565 (2 bytes/px instead of 4 bytes/px)
            decoded = if (scaled.config != Bitmap.Config.RGB_565) {
                val compact = scaled.copy(Bitmap.Config.RGB_565, false)
                if (compact != null && compact !== scaled && !scaled.isRecycled) {
                    scaled.recycle()
                }
                compact ?: scaled
            } else {
                scaled
            }

            cache.put(key, decoded)
            decoded
        } catch (_: Exception) {
            decoded?.let { if (!it.isRecycled) it.recycle() }
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
