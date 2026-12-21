package com.example.data.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.content.Context
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrPlateResult(
    val bestCandidate: String?,
    val candidates: List<String>,
    val rawText: String,
    val statusMessage: String,
    val success: Boolean,
)

interface PlateOcrService {
    suspend fun recognizeFromFilePath(filePath: String): OcrPlateResult
    suspend fun recognizeFromBitmap(bitmap: Bitmap): OcrPlateResult
}

/**
 * Real on-device OCR using Google ML Kit Text Recognition (Latin script).
 * Runs offline with zero API key or cloud latency, tailored for Sri Lankan
 * vehicle number plates (e.g., WP NB-1234, CP CAB-5678, ABC-1234, 253-4567).
 */
class MlKitPlateOcrService : PlateOcrService {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeFromFilePath(filePath: String): OcrPlateResult {
        return withContext(Dispatchers.IO) {
            val file = File(filePath)
            if (!file.exists()) {
                return@withContext OcrPlateResult(
                    bestCandidate = null,
                    candidates = emptyList(),
                    rawText = "",
                    statusMessage = "Photo file not found. Enter registration number manually.",
                    success = false,
                )
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                ?: return@withContext OcrPlateResult(
                    bestCandidate = null,
                    candidates = emptyList(),
                    rawText = "",
                    statusMessage = "Could not decode image. Enter registration number manually.",
                    success = false,
                )
            try {
                recognizeFromBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        }
    }

    override suspend fun recognizeFromBitmap(bitmap: Bitmap): OcrPlateResult {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val visionText = suspendCancellableCoroutine { cont ->
                recognizer.process(inputImage)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result)
                    }
                    .addOnFailureListener { error ->
                        if (cont.isActive) cont.resumeWithException(error)
                    }
            }

            val rawText = visionText.text.trim()
            if (rawText.isBlank()) {
                return OcrPlateResult(
                    bestCandidate = null,
                    candidates = emptyList(),
                    rawText = "",
                    statusMessage = "No text detected on plate. Please enter number manually.",
                    success = false,
                )
            }

            val extracted = extractSriLankanPlateCandidates(
                rawLines = visionText.textBlocks.flatMap { block ->
                    listOf(block.text.replace("\n", " ")) + block.lines.map { it.text }
                } + rawText.lines()
            )

            if (extracted.isNotEmpty()) {
                OcrPlateResult(
                    bestCandidate = extracted.first(),
                    candidates = extracted,
                    rawText = rawText,
                    statusMessage = if (extracted.size == 1) {
                        "Plate detected. Verify before saving."
                    } else {
                        "Detected ${extracted.size} candidates. Tap one or edit manually."
                    },
                    success = true,
                )
            } else {
                OcrPlateResult(
                    bestCandidate = null,
                    candidates = emptyList(),
                    rawText = rawText,
                    statusMessage = "Text read, but no clear plate format matched. Enter manually.",
                    success = false,
                )
            }
        } catch (e: Exception) {
            OcrPlateResult(
                bestCandidate = null,
                candidates = emptyList(),
                rawText = "",
                statusMessage = "OCR unavailable (${e.localizedMessage ?: "error"}). Enter number manually.",
                success = false,
            )
        }
    }

    private fun extractSriLankanPlateCandidates(rawLines: List<String>): List<String> {
        val scored = linkedMapOf<String, Int>()

        val provinces = "(?:WP|CP|SG|NW|NC|SP|EP|UP|NP)"
        val patterns = listOf(
            // WP CAB-1234 or WP NB-1234
            Regex("\\b($provinces)\\s*([A-Z]{2,3})\\s*[-\\s]?\\s*(\\d{4})\\b") to 100,
            // CAB-1234 or NB-1234 or ABC-1234
            Regex("\\b([A-Z]{2,3})\\s*[-\\s]?\\s*(\\d{4})\\b") to 85,
            // Old Sri Lankan numeric format: 253-4567 or 62-1234
            Regex("\\b(\\d{2,3})\\s*-\\s*(\\d{4})\\b") to 75,
            // Joined modern plate e.g. WPCAX1234
            Regex("\\b($provinces)([A-Z]{2,3})(\\d{4})\\b") to 80,
            // Short alphanumeric fallback
            Regex("\\b([A-Z]{1,3}\\s*-?\\s*\\d{3,4})\\b") to 55,
        )

        for (line in rawLines) {
            val cleaned = line
                .uppercase(Locale.US)
                .replace(Regex("[^A-Z0-9\\-\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length < 4) continue

            // Also normalize common OCR confusion inside digit suffix where applicable
            for ((regex, score) in patterns) {
                regex.findAll(cleaned).forEach { match ->
                    val candidate = formatMatchedPlate(match.groupValues)
                    if (candidate.length in 5..12) {
                        val existing = scored[candidate] ?: 0
                        if (score > existing) scored[candidate] = score
                    }
                }
            }
        }

        // If no regex matched directly, inspect cleaned tokens that contain both letters & digits
        if (scored.isEmpty()) {
            for (line in rawLines) {
                val token = line.uppercase(Locale.US)
                    .replace(Regex("[^A-Z0-9\\- ]"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (token.length in 5..12 && token.any { it.isDigit() } && token.count { it.isDigit() } >= 3) {
                    scored[token] = 30
                }
            }
        }

        return scored.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(5)
    }

    private fun formatMatchedPlate(groups: List<String>): String {
        return when (groups.size) {
            4 -> "${groups[1]} ${groups[2]}-${groups[3]}"
            3 -> "${groups[1]}-${groups[2]}"
            else -> groups[0].trim()
        }
    }
}
