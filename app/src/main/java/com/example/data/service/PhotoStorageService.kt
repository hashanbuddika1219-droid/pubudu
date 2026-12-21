package com.example.data.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

sealed class PhotoSaveResult {
    data class Success(val path: String) : PhotoSaveResult()
    data class Duplicate(val message: String) : PhotoSaveResult()
    data class Error(val message: String) : PhotoSaveResult()
}

/**
 * Storage contract with built-in duplicate photo detection using SHA-256 + perceptual dHash.
 */
interface PhotoStorageService {
    fun createTempCameraUri(): Pair<Uri, File>
    suspend fun saveUniquePhotoFromUri(uri: Uri): PhotoSaveResult
    suspend fun saveUniquePhotoFromFile(tempFile: File): PhotoSaveResult
    suspend fun persistPhotoFromUri(uri: Uri): String?
    suspend fun persistPhotoFromFile(tempFile: File): String?
    fun deletePhotoIfExists(path: String?)
    fun unregisterPhotoHash(path: String?)
}

class LocalFilePhotoStorageService(
    private val context: Context,
) : PhotoStorageService {
    private data class StoredHash(
        val fileName: String,
        val rawSha256: String,
        val dHash: Long,
    )

    private val photosDir: File
        get() = File(context.filesDir, "vehicle_photos").apply { if (!exists()) mkdirs() }

    private val cameraTempDir: File
        get() = File(context.cacheDir, "camera_temp").apply { if (!exists()) mkdirs() }

    private val hashRegistryFile: File
        get() = File(photosDir, "photo_hashes.tsv")

    private val registryLock = Any()

    override fun createTempCameraUri(): Pair<Uri, File> {
        val file = File(cameraTempDir, "capture_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return uri to file
    }

    override suspend fun persistPhotoFromUri(uri: Uri): String? =
        (saveUniquePhotoFromUri(uri) as? PhotoSaveResult.Success)?.path

    override suspend fun persistPhotoFromFile(tempFile: File): String? =
        (saveUniquePhotoFromFile(tempFile) as? PhotoSaveResult.Success)?.path

    override suspend fun saveUniquePhotoFromUri(uri: Uri): PhotoSaveResult = withContext(Dispatchers.IO) {
        try {
            val rawSha256 = context.contentResolver.openInputStream(uri)?.use { sha256(it) }
                ?: return@withContext PhotoSaveResult.Error("Unable to read selected photo.")

            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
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
            } ?: return@withContext PhotoSaveResult.Error("Unable to decode selected photo.")

            val rotated = rotateBitmapIfRequired(rawBitmap, orientation)
            if (rotated !== rawBitmap) rawBitmap.recycle()

            return@withContext saveUniqueBitmap(rotated, rawSha256)
        } catch (_: Exception) {
            PhotoSaveResult.Error("Failed to load selected photo.")
        }
    }

    override suspend fun saveUniquePhotoFromFile(tempFile: File): PhotoSaveResult = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() == 0L) {
            return@withContext PhotoSaveResult.Error("Captured photo file is empty.")
        }
        try {
            val rawSha256 = tempFile.inputStream().use { sha256(it) }
            val orientation = runCatching {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1600)
            val rawBitmap = BitmapFactory.decodeFile(
                tempFile.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            ) ?: return@withContext PhotoSaveResult.Error("Unable to decode captured photo.")

            val rotated = rotateBitmapIfRequired(rawBitmap, orientation)
            if (rotated !== rawBitmap) rawBitmap.recycle()

            val result = saveUniqueBitmap(rotated, rawSha256)
            tempFile.delete()
            return@withContext result
        } catch (_: Exception) {
            PhotoSaveResult.Error("Failed to save captured photo.")
        }
    }

    private fun saveUniqueBitmap(bitmap: Bitmap, rawSha256: String): PhotoSaveResult {
        return try {
            val dHash = computeDHash(bitmap)
            synchronized(registryLock) {
                val entries = loadAndSyncRegistry()
                val duplicate = entries.firstOrNull { entry ->
                    entry.rawSha256.equals(rawSha256, ignoreCase = true) ||
                        java.lang.Long.bitCount(entry.dHash xor dHash) <= 2
                }
                if (duplicate != null) {
                    return PhotoSaveResult.Duplicate(
                        "This photo has already been uploaded before. Please take or select a different photo."
                    )
                }

                val targetFile = File(photosDir, "${UUID.randomUUID()}.jpg")
                FileOutputStream(targetFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out)
                }
                entries.add(StoredHash(targetFile.name, rawSha256, dHash))
                writeRegistry(entries)
                PhotoSaveResult.Success(targetFile.absolutePath)
            }
        } finally {
            bitmap.recycle()
        }
    }

    override fun deletePhotoIfExists(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.absolutePath == photosDir.absolutePath) {
                file.delete()
                unregisterPhotoHash(path)
            }
        }
    }

    override fun unregisterPhotoHash(path: String?) {
        if (path.isNullOrBlank()) return
        synchronized(registryLock) {
            val fileName = File(path).name
            val entries = loadRegistryRaw()
            val updated = entries.filterNot { it.fileName == fileName }
            if (updated.size != entries.size) {
                writeRegistry(updated)
            }
        }
    }

    private fun loadAndSyncRegistry(): MutableList<StoredHash> {
        val current = loadRegistryRaw().toMutableList()
        val existingFiles = photosDir.listFiles { f ->
            f.isFile && (f.extension.equals("jpg", true) || f.extension.equals("jpeg", true) || f.extension.equals("png", true))
        }.orEmpty()
        val existingNames = existingFiles.map { it.name }.toSet()

        // Drop entries whose image file was deleted
        current.removeAll { it.fileName !in existingNames }

        // Lazily backfill hashes for any pre-existing photos saved before duplicate tracking
        val trackedNames = current.map { it.fileName }.toSet()
        var dirty = false
        for (file in existingFiles) {
            if (file.name !in trackedNames) {
                runCatching {
                    val fileSha = file.inputStream().use { sha256(it) }
                    val bmp = BitmapFactory.decodeFile(
                        file.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = 4 },
                    )
                    if (bmp != null) {
                        val hash = computeDHash(bmp)
                        bmp.recycle()
                        current.add(StoredHash(file.name, fileSha, hash))
                        dirty = true
                    }
                }
            }
        }
        if (dirty) writeRegistry(current)
        return current
    }

    private fun loadRegistryRaw(): List<StoredHash> {
        if (!hashRegistryFile.exists()) return emptyList()
        return runCatching {
            hashRegistryFile.readLines(Charsets.UTF_8)
                .mapNotNull { line ->
                    val parts = line.split('\t')
                    if (parts.size < 3) return@mapNotNull null
                    val dHash = parts[2].toULongOrNull(16)?.toLong() ?: return@mapNotNull null
                    StoredHash(parts[0], parts[1], dHash)
                }
        }.getOrDefault(emptyList())
    }

    private fun writeRegistry(entries: List<StoredHash>) {
        runCatching {
            val content = entries.joinToString("\n") { entry ->
                "${entry.fileName}\t${entry.rawSha256}\t${entry.dHash.toULong().toString(16)}"
            }
            hashRegistryFile.writeText(content, Charsets.UTF_8)
        }
    }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var read = input.read(buffer)
        while (read > 0) {
            digest.update(buffer, 0, read)
            read = input.read(buffer)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Computes a 64-bit difference hash (dHash) over a 9x8 downscaled grayscale image.
     * Catches duplicate re-uploads even if re-compressed by Gallery or messaging apps.
     */
    private fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminance(scaled.getPixel(x, y))
                val right = luminance(scaled.getPixel(x + 1, y))
                if (left > right) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        return hash
    }

    private fun luminance(color: Int): Int {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return (r * 299 + g * 587 + b * 114) / 1000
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
