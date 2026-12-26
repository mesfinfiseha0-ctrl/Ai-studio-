package com.example.amharicvideoeditor.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Publishes finished MP4 files directly to Gallery under Movies/AmharicVideoEditor
 * so TikTok, Telegram, WhatsApp, and Photos discover them immediately.
 */
object MediaStorePublisher {

    const val ALBUM_FOLDER = "AmharicVideoEditor"

    fun publishVideo(context: Context, sourceFile: File): Uri? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishScopedApi29Plus(context, sourceFile)
        } else {
            publishLegacyApi24To28(context, sourceFile)
        }
    }

    private fun publishScopedApi29Plus(context: Context, sourceFile: File): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, sourceFile.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$ALBUM_FOLDER")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val uri = try {
            resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        } catch (_: Exception) {
            null
        } ?: return null

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            val complete = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, complete, null, null)
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun publishLegacyApi24To28(context: Context, sourceFile: File): Uri? {
        return try {
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                ALBUM_FOLDER,
            ).apply { mkdirs() }
            val destFile = File(moviesDir, sourceFile.name)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("video/mp4"),
                null,
            )
            Uri.fromFile(destFile)
        } catch (_: Exception) {
            null
        }
    }
}
