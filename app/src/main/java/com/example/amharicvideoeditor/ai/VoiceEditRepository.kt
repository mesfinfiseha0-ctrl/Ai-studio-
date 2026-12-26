package com.example.amharicvideoeditor.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "VoiceEditRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // Stay well under 20MB limit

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

/**
 * Converts Amharic or English voice commands (and typed commands) directly into
 * structured [EditPlan] actions via Firebase AI Logic (zero API keys needed).
 * Uses gemini-4-hydrogen (LOW thinking) with automatic failover to gemini-3.5-flash-lite (MINIMAL).
 */
class VoiceEditRepository {

    private val editActionSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = listOf("trim", "set_speed", "add_text", "set_volume", "apply_filter", "export_video"),
                description = "The video editing action type",
            ),
            "startMs" to Schema.integer(description = "Start time in milliseconds for trim", nullable = true),
            "endMs" to Schema.integer(description = "End time in milliseconds for trim", nullable = true),
            "multiplier" to Schema.double(description = "Playback speed multiplier (0.5 to 2.0) for set_speed", nullable = true),
            "text" to Schema.string(description = "Verbatim Amharic/Ge'ez or English caption text for add_text", nullable = true),
            "fontSize" to Schema.integer(description = "Caption font size in pixels (36 to 96)", nullable = true),
            "position" to Schema.enumeration(
                values = listOf("top", "center", "bottom"),
                description = "Caption vertical position",
            ),
            "level" to Schema.double(description = "Volume level from 0.0 to 1.0 for set_volume", nullable = true),
            "filterName" to Schema.enumeration(
                values = listOf("original", "warm_gold", "high_contrast", "noir_bw", "vintage"),
                description = "Filter name for apply_filter",
            ),
            "resolution" to Schema.enumeration(
                values = listOf("720p", "1080p"),
                description = "Export resolution for export_video",
            ),
        ),
        optionalProperties = listOf(
            "startMs", "endMs", "multiplier", "text", "fontSize",
            "position", "level", "filterName", "resolution",
        ),
    )

    private val editPlanSchema = Schema.obj(
        properties = mapOf(
            "actions" to Schema.array(
                items = editActionSchema,
                description = "Ordered list of editing actions extracted from the command",
            ),
            "summary" to Schema.string(
                description = "Concise human-readable summary of the planned edits in the same language as the user",
            ),
        ),
    )

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = editPlanSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    suspend fun parseVoiceAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        clipDurationMs: Long,
    ): EditPlan {
        if (audioBytes.isEmpty()) {
            throw IllegalArgumentException("Empty audio recording. Please try speaking again.")
        }
        if (audioBytes.size > MAX_INLINE_AUDIO_BYTES) {
            throw IllegalArgumentException("Audio recording is too large. Please keep commands under 30 seconds.")
        }

        val prompt = buildInstructionPrompt(
            clipDurationMs = clipDurationMs,
            prefix = "Listen to this voice editing command (Amharic or English).",
        )

        val payload = content {
            inlineData(audioBytes, mimeType)
            text(prompt)
        }
        return executePlanRequest(payload)
    }

    suspend fun parseTextCommand(
        commandText: String,
        clipDurationMs: Long,
    ): EditPlan {
        if (commandText.isBlank()) {
            throw IllegalArgumentException("Please enter or speak an editing command.")
        }

        val prompt = buildInstructionPrompt(
            clipDurationMs = clipDurationMs,
            prefix = "Parse this video editing command (Amharic or English): \"$commandText\"",
        )

        val payload = content { text(prompt) }
        return executePlanRequest(payload)
    }

    private fun buildInstructionPrompt(clipDurationMs: Long, prefix: String): String =
        "$prefix Convert it into structured video edit actions matching the schema. " +
            "Current clip duration is ${clipDurationMs}ms. " +
            "Use milliseconds for startMs and endMs. " +
            "Preserve Ethiopic/Amharic Ge'ez text verbatim with zero transliteration. " +
            "Use valid filterName values (original, warm_gold, high_contrast, noir_bw, vintage), " +
            "position values (top, center, bottom), and resolution values (720p, 1080p)."

    private suspend fun executePlanRequest(payload: Content): EditPlan {
        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(payload).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty edit plan. Please try again.")
        }
        return parseEditPlanJson(jsonText)
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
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

    private fun parseEditPlanJson(rawJson: String): EditPlan {
        val root = JSONObject(rawJson)
        val summary = root.optString("summary", "Planned edits ready to apply")
        val actionsArray = root.optJSONArray("actions") ?: return EditPlan(emptyList(), summary)

        val actions = buildList {
            for (i in 0 until actionsArray.length()) {
                val obj = actionsArray.optJSONObject(i) ?: continue
                val actionName = obj.optString("action").takeIf { it.isNotBlank() } ?: continue
                add(
                    EditAction(
                        action = actionName,
                        startMs = if (obj.has("startMs") && !obj.isNull("startMs")) obj.optLong("startMs") else null,
                        endMs = if (obj.has("endMs") && !obj.isNull("endMs")) obj.optLong("endMs") else null,
                        multiplier = if (obj.has("multiplier") && !obj.isNull("multiplier")) obj.optDouble("multiplier").toFloat() else null,
                        text = if (obj.has("text") && !obj.isNull("text")) obj.optString("text").takeIf { it.isNotBlank() } else null,
                        fontSize = if (obj.has("fontSize") && !obj.isNull("fontSize")) obj.optInt("fontSize") else null,
                        position = if (obj.has("position") && !obj.isNull("position")) obj.optString("position").takeIf { it.isNotBlank() } else null,
                        level = if (obj.has("level") && !obj.isNull("level")) obj.optDouble("level").toFloat() else null,
                        filterName = if (obj.has("filterName") && !obj.isNull("filterName")) obj.optString("filterName").takeIf { it.isNotBlank() } else null,
                        resolution = if (obj.has("resolution") && !obj.isNull("resolution")) obj.optString("resolution").takeIf { it.isNotBlank() } else null,
                    )
                )
            }
        }
        return EditPlan(actions = actions, summary = summary)
    }
}
