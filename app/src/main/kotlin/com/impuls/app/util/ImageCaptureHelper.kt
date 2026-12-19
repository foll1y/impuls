package com.impuls.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object ImageCaptureHelper {

    private const val MAX_DIMENSION = 1600

    fun createTempCameraFile(context: Context): File {
        val dir = File(context.filesDir, "captures").apply { mkdirs() }
        return File(dir, "camera_${System.currentTimeMillis()}.jpg")
    }

    fun copyAndCompressUri(context: Context, uri: Uri): File? = runCatching {
        val dir = File(context.filesDir, "captures").apply { mkdirs() }
        val target = File(dir, "img_${System.currentTimeMillis()}.jpg")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide > 0 && maxSide / sampleSize > MAX_DIMENSION) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        try {
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        } finally {
            bitmap.recycle()
        }

        if (target.exists() && target.length() > 0L) target else null
    }.getOrNull()

    fun compressExistingFile(file: File): File? = runCatching {
        if (!file.exists() || file.length() == 0L) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide <= MAX_DIMENSION && file.length() < 600_000L) return@runCatching file

        var sampleSize = 1
        while (maxSide > 0 && maxSide / sampleSize > MAX_DIMENSION) {
            sampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return@runCatching file

        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        } finally {
            bitmap.recycle()
        }
        file
    }.getOrNull()
}
