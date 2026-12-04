// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/util/ImageUtils.kt
package com.example.landmarks.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.landmarks.data.remote.ApiConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Utility for safely decoding, EXIF-orienting, downscaling, and compressing user-picked images
 * into app-private storage under the server's 2 MB upload limit (`ApiConstants.MAX_IMAGE_UPLOAD_BYTES`).
 */
object ImageUtils {

    private const val PENDING_UPLOADS_DIR = "pending_uploads"
    private const val TARGET_MAX_DIMENSION_PX = 1600
    // Leave a slight safety margin below 2 MB for multipart headers.
    private const val TARGET_MAX_FILE_BYTES = ApiConstants.MAX_IMAGE_UPLOAD_BYTES - 32 * 1024L

    suspend fun compressUriToInternalFile(context: Context, sourceUri: Uri): File? =
        withContext(Dispatchers.IO) {
            val resolver = context.applicationContext.contentResolver

            // 1. Read bounds only so large camera images never cause OutOfMemoryError.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext null
            }

            // 2. Decode downsampled bitmap.
            val sampleSize = calculateInSampleSize(
                bounds.outWidth,
                bounds.outHeight,
                TARGET_MAX_DIMENSION_PX
            )
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            var bitmap = resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return@withContext null

            // 3. Apply EXIF orientation if present (ExifInterface(InputStream) requires API 24+).
            val rotationDegrees = resolver.openInputStream(sourceUri)?.use { input ->
                readExifRotationDegrees(input)
            } ?: 0
            if (rotationDegrees != 0) {
                val rotated = rotateBitmap(bitmap, rotationDegrees)
                if (rotated !== bitmap) {
                    bitmap.recycle()
                    bitmap = rotated
                }
            }

            // 4. Downscale precisely to <= 1600px on longest side if still larger.
            bitmap = downscaleIfNeeded(bitmap, TARGET_MAX_DIMENSION_PX)

            // 5. Compress iteratively until JPEG bytes fit cleanly under 2 MB.
            val outDir = File(context.applicationContext.filesDir, PENDING_UPLOADS_DIR).apply {
                mkdirs()
            }
            val outFile = File(outDir, "landmark_${System.currentTimeMillis()}.jpg")

            var currentBitmap = bitmap
            val baos = ByteArrayOutputStream()
            var written = false

            for (scalePass in 0 until 3) {
                for (quality in listOf(85, 75, 65, 50, 35)) {
                    baos.reset()
                    currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    if (baos.size() <= TARGET_MAX_FILE_BYTES) {
                        FileOutputStream(outFile).use { fos ->
                            fos.write(baos.toByteArray())
                        }
                        written = true
                        break
                    }
                }
                if (written) break

                // Further downscale by 70% if quality reduction alone wasn't enough.
                val nextW = (currentBitmap.width * 0.7f).toInt().coerceAtLeast(320)
                val nextH = (currentBitmap.height * 0.7f).toInt().coerceAtLeast(320)
                val shrunk = Bitmap.createScaledBitmap(currentBitmap, nextW, nextH, true)
                if (shrunk !== currentBitmap) {
                    currentBitmap.recycle()
                    currentBitmap = shrunk
                }
            }

            if (!written) {
                baos.reset()
                currentBitmap.compress(Bitmap.CompressFormat.JPEG, 30, baos)
                FileOutputStream(outFile).use { fos ->
                    fos.write(baos.toByteArray())
                }
            }

            currentBitmap.recycle()
            outFile
        }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= maxDim) {
            longest /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun readExifRotationDegrees(input: java.io.InputStream): Int {
        return runCatching {
            val exif = ExifInterface(input)
            when (exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
    }

    private fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun downscaleIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return source

        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        if (scaled !== source) {
            source.recycle()
        }
        return scaled
    }
}
