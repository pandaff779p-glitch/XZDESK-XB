package com.example.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.model.ClipAnalysisResult
import com.example.data.model.ClipKeyMoment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GameplayVideoAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_VIDEO_BYTES = 20 * 1024 * 1024 // 20 MB inline limit

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GameplayVideoAnalyzer(private val context: Context) {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "gameDetected" to Schema.string(
                description = "Detected Xbox game title or genre from the gameplay video"
            ),
            "overallRating" to Schema.string(
                description = "Short performance grade such as S-Rank, A+, Clutch Play, or Tactical"
            ),
            "summary" to Schema.string(
                description = "Concise 2-3 sentence summary of key gameplay events and player performance"
            ),
            "tacticalStrengths" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 observed player strengths or well-executed mechanics"
            ),
            "improvementTips" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 actionable coaching tips to improve aim, positioning, or timing"
            ),
            "keyMoments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timestamp" to Schema.string(description = "Timestamp like 00:08"),
                        "title" to Schema.string(description = "Short moment headline"),
                        "description" to Schema.string(description = "What happened and why it mattered"),
                        "category" to Schema.enumeration(
                            values = listOf("Highlight", "Tactical", "Mistake", "Objective"),
                            description = "Moment category"
                        )
                    )
                ),
                description = "Chronological key moments extracted from the video"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are an expert Xbox gameplay analyst and esports coach. " +
                "Analyze the submitted gameplay video accurately, extract exact timestamps for key moments, " +
                "identify the game or genre, highlight strengths, and provide concrete tactical improvements."
        )
    }

    // Primary model explicitly uses gemini-4-neon for video understanding
    private val primaryNeonModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-neon",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackFlashModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    suspend fun analyzeGameplayVideo(
        videoUri: Uri,
        userQuestion: String
    ): ClipAnalysisResult {
        val (videoBytes, mimeType, fileName) = withContext(Dispatchers.IO) {
            readVideoPayload(videoUri)
        }

        val promptText = buildString {
            append("Analyze this Xbox gameplay video ($fileName) for key information, ")
            append("highlights, tactical decisions, and actionable coaching feedback.")
            if (userQuestion.isNotBlank()) {
                append(" Focus specifically on: ")
                append(userQuestion.trim())
            }
        }

        val prompt = content {
            inlineData(videoBytes, mimeType)
            text(promptText)
        }

        val jsonString = runWithFallback(primaryNeonModel, fallbackFlashModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini 4 Neon returned an empty analysis response.")
        }

        return parseAnalysisJson(jsonString)
    }

    private fun readVideoPayload(uri: Uri): Triple<ByteArray, String, String> {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"

        var fileName = "gameplay_clip.mp4"
        var declaredSize = -1L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) declaredSize = cursor.getLong(sizeIdx)
            }
        }

        if (declaredSize > MAX_INLINE_VIDEO_BYTES) {
            val mb = String.format("%.1f", declaredSize / (1024.0 * 1024.0))
            throw IllegalArgumentException(
                "Selected video is $mb MB. Please pick a gameplay clip under 20 MB."
            )
        }

        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > MAX_INLINE_VIDEO_BYTES) {
                    throw IllegalArgumentException(
                        "Selected video exceeds the 20 MB limit for inline video analysis."
                    )
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: throw IllegalStateException("Unable to read selected video file.")

        if (bytes.isEmpty()) {
            throw IllegalStateException("Selected video file is empty.")
        }

        return Triple(bytes, mimeType, fileName)
    }

    private fun parseAnalysisJson(rawJson: String): ClipAnalysisResult {
        val json = JSONObject(rawJson)
        val strengthsArr = json.optJSONArray("tacticalStrengths")
        val strengths = buildList {
            if (strengthsArr != null) {
                for (i in 0 until strengthsArr.length()) {
                    add(strengthsArr.optString(i))
                }
            }
        }.filter { it.isNotBlank() }

        val tipsArr = json.optJSONArray("improvementTips")
        val tips = buildList {
            if (tipsArr != null) {
                for (i in 0 until tipsArr.length()) {
                    add(tipsArr.optString(i))
                }
            }
        }.filter { it.isNotBlank() }

        val momentsArr = json.optJSONArray("keyMoments")
        val moments = buildList {
            if (momentsArr != null) {
                for (i in 0 until momentsArr.length()) {
                    val m = momentsArr.getJSONObject(i)
                    add(
                        ClipKeyMoment(
                            timestamp = m.optString("timestamp", "00:00"),
                            title = m.optString("title", "Key Moment"),
                            description = m.optString("description", ""),
                            category = m.optString("category", "Highlight")
                        )
                    )
                }
            }
        }

        return ClipAnalysisResult(
            gameDetected = json.optString("gameDetected", "Xbox Gameplay"),
            overallRating = json.optString("overallRating", "Analyzed"),
            summary = json.optString("summary", ""),
            tacticalStrengths = strengths,
            improvementTips = tips,
            keyMoments = moments
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
