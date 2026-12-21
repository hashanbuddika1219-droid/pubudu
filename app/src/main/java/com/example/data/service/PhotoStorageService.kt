package com.example.data.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Storage contract kept clean so Firebase Storage can replace local files later.
 */
interface PhotoStorageService {
    fun createTempCameraUri(): Pair<Uri, File>
    suspend fun persistPhotoFromUri(uri: Uri): String?
    suspend fun persistPhotoFromFile(tempFile: File): String?
    fun deletePhotoIfExists(path: String?)
}

class LocalFilePhotoStorageService(
    private val context: Context,
) : PhotoStorageService {
    private val photosDir: File
        get() = File(context.filesDir, "vehicle_photos").apply { if (!exists()) mkdirs() }

    private val cameraTempDir: File
        get() = File(context.cacheDir, "camera_temp").apply { if (!exists()) mkdirs() }

    override fun createTempCameraUri(): Pair<Uri, File> {
        val file = File(cameraTempDir, "capture_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return uri to file
    }

    override suspend fun persistPhotoFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1600)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val rotated = rotateBitmapIfRequired(rawBitmap, orientation)
            if (rotated !== rawBitmap) rawBitmap.recycle()

            val targetFile = File(photosDir, "${UUID.randomUUID()}.jpg")
            FileOutputStream(targetFile).use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            rotated.recycle()
            targetFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun persistPhotoFromFile(tempFile: File): String? = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() == 0L) return@withContext null
        try {
            val orientation = runCatching {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1600)
            val rawBitmap = BitmapFactory.decodeFile(
                tempFile.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@withContext null

            val rotated = rotateBitmapIfRequired(rawBitmap, orientation)
            if (rotated !== rawBitmap) rawBitmap.recycle()

            val targetFile = File(photosDir, "${UUID.randomUUID()}.jpg")
            FileOutputStream(targetFile).use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            rotated.recycle()
            tempFile.delete()
            targetFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    override fun deletePhotoIfExists(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.absolutePath == photosDir.absolutePath) {
                file.delete()
            }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largest = maxOf(width, height)
        if (largest > maxDim) {
            while ((largest / inSampleSize) > maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun rotateBitmapIfRequired(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
