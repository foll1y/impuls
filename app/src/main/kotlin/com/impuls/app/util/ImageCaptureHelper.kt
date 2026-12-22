package com.impuls.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object ImageCaptureHelper {

    private const val MAX_DIMENSION = 1600
    private const val JPEG_QUALITY = 82
    private const val SKIP_COMPRESS_BYTES = 600_000L

    fun createTempCameraFile(context: Context): File {
        val dir = File(context.filesDir, "captures").apply { mkdirs() }
        return File(dir, "camera_${System.currentTimeMillis()}.jpg")
    }

    fun copyAndCompressUri(context: Context, uri: Uri): File? = runCatching {
        val dir = File(context.filesDir, "captures").apply { mkdirs() }
        val target = File(dir, "img_${System.currentTimeMillis()}.jpg")

        val rotationDegrees = readExifRotation(context, uri)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        val sampleSize = computeSampleSize(maxOf(bounds.outWidth, bounds.outHeight))
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        val oriented = rotateIfNeeded(decoded, rotationDegrees)
        try {
            FileOutputStream(target).use { out ->
                oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
        } finally {
            if (oriented !== decoded) {
                oriented.recycle()
            }
            decoded.recycle()
        }

        if (target.exists() && target.length() > 0L) target else {
            target.delete()
            null
        }
    }.getOrNull()

    fun compressExistingFile(file: File): File? = runCatching {
        if (!file.exists() || file.length() == 0L) return@runCatching null

        val rotationDegrees = readExifRotation(file)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)

        if (rotationDegrees == 0 && maxSide <= MAX_DIMENSION && file.length() < SKIP_COMPRESS_BYTES) {
            return@runCatching file
        }

        val sampleSize = computeSampleSize(maxSide)
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return@runCatching file

        val oriented = rotateIfNeeded(decoded, rotationDegrees)
        val tmpFile = File(file.parentFile, "${file.name}.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            if (tmpFile.exists() && tmpFile.length() > 0L) {
                if (!tmpFile.renameTo(file)) {
                    tmpFile.copyTo(file, overwrite = true)
                    tmpFile.delete()
                }
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        } finally {
            if (oriented !== decoded) {
                oriented.recycle()
            }
            decoded.recycle()
        }
        file
    }.getOrNull()

    private fun computeSampleSize(maxSide: Int): Int {
        var sampleSize = 1
        while (maxSide > 0 && maxSide / sampleSize > MAX_DIMENSION) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun readExifRotation(context: Context, uri: Uri): Int = runCatching {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
        exifOrientationToDegrees(orientation)
    }.getOrDefault(0)

    private fun readExifRotation(file: File): Int = runCatching {
        val orientation = ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
        exifOrientationToDegrees(orientation)
    }.getOrDefault(0)

    private fun exifOrientationToDegrees(orientation: Int): Int = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    private fun rotateIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
