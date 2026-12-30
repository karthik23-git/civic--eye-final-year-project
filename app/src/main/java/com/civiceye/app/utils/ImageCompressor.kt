package com.civiceye.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.civiceye.app.data.models.LocalPhotoItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/** Result of validating and compressing a user-selected or captured image. */
sealed class CompressionResult {
    data class Success(val photo: LocalPhotoItem) : CompressionResult()
    data class Error(val message: String) : CompressionResult()
}

/**
 * Validates format (jpg/jpeg/png/webp), fixes EXIF orientation, resizes images to
 * max 1600px on the longest side, compresses to JPEG quality 80, and checks the 5 MB cap.
 */
@Singleton
class ImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val uploadDir: File by lazy {
        File(context.cacheDir, "complaint_uploads").apply { mkdirs() }
    }

    suspend fun compressFromUri(uri: Uri): CompressionResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
            val displayName = resolveDisplayName(uri)

            if (!ComplaintValidators.isAllowedImageFormat(mimeType, displayName)) {
                return@withContext CompressionResult.Error(
                    "Only JPG, JPEG, PNG, and WEBP images are supported.",
                )
            }

            // First pass: decode image dimensions without loading full pixels into memory.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext CompressionResult.Error("Could not open the selected image.")

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext CompressionResult.Error("The selected file is not a valid image.")
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext CompressionResult.Error("Could not decode the selected image.")

            val rotatedBitmap = applyExifRotation(uri, rawBitmap)
            val scaledBitmap = scaleDownIfNeeded(rotatedBitmap, MAX_DIMENSION_PX)

            // Compress to JPEG starting at quality 80; step down slightly only if still above 5 MB.
            val outputBytes = ByteArrayOutputStream()
            var quality = INITIAL_JPEG_QUALITY
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputBytes)
            while (outputBytes.size() > ComplaintValidators.MAX_PHOTO_BYTES && quality > MIN_JPEG_QUALITY) {
                outputBytes.reset()
                quality -= 10
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputBytes)
            }

            val compressedData = outputBytes.toByteArray()
            if (scaledBitmap != rotatedBitmap) scaledBitmap.recycle()
            if (rotatedBitmap != rawBitmap) rotatedBitmap.recycle()
            rawBitmap.recycle()

            val sizeError = ComplaintValidators.validateCompressedSize(compressedData.size.toLong())
            if (sizeError != null) {
                return@withContext CompressionResult.Error(sizeError)
            }

            val fileId = UUID.randomUUID().toString().take(12)
            val outFile = File(uploadDir, "complaint_$fileId.jpg")
            FileOutputStream(outFile).use { fos ->
                fos.write(compressedData)
            }

            CompressionResult.Success(
                LocalPhotoItem(
                    id = fileId,
                    uriString = Uri.fromFile(outFile).toString(),
                    filePath = outFile.absolutePath,
                    sizeBytes = outFile.length(),
                    mimeType = "image/jpeg",
                ),
            )
        } catch (_: OutOfMemoryError) {
            CompressionResult.Error("Image is too large to process. Please pick a smaller photo.")
        } catch (_: Exception) {
            CompressionResult.Error("Could not process the selected photo. Please try again.")
        }
    }

    /** Creates a temporary output file for CameraX image capture inside app cache. */
    fun createTempCameraFile(): File {
        return File(uploadDir, "cam_${UUID.randomUUID().toString().take(10)}.jpg")
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun applyExifRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxLongSide: Int): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= maxLongSide) return bitmap
        val ratio = maxLongSide.toFloat() / longSide.toFloat()
        val newWidth = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newHeight = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqMaxSide: Int): Int {
        var inSampleSize = 1
        val longSide = max(width, height)
        while ((longSide / inSampleSize) > reqMaxSide * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private companion object {
        const val MAX_DIMENSION_PX = 1600
        const val INITIAL_JPEG_QUALITY = 80
        const val MIN_JPEG_QUALITY = 50
    }
}
