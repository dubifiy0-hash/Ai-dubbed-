package com.example.ai

import android.content.Context
import android.util.Log
import com.example.media.WavAudioHelper
import com.example.model.DubbingSegment
import com.example.model.DubbingStyle
import com.example.model.LanguageOption
import com.example.model.TranslationDubResult
import com.example.model.VoicePersona
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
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
import java.io.File

private const val TAG = "VoxDubAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TTS_TIMEOUT_MS = 35_000L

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

class VoxDubAiService(private val appContext: Context) {

    private val dubbingSchema = Schema.obj(
        properties = mapOf(
            "detectedSourceLanguage" to Schema.string(
                description = "Detected or confirmed source language name in English, e.g. Spanish"
            ),
            "sourceTranscript" to Schema.string(
                description = "Accurate transcript of the source text or spoken audio/video"
            ),
            "translatedText" to Schema.string(
                description = "Full natural translation ready to be spoken by a voice actor"
            ),
            "phoneticGuide" to Schema.string(
                description = "Readable phonetic pronunciation guide for the translated text"
            ),
            "culturalNote" to Schema.string(
                description = "Concise note explaining idiom, tone, or localization choices"
            ),
            "dubbingDirection" to Schema.string(
                description = "Pacing, breath, and emotional delivery note for the voice actor"
            ),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timeRange" to Schema.string(description = "Timestamp range e.g. 00:00 - 00:04"),
                        "sourceLine" to Schema.string(description = "Original spoken or written line"),
                        "dubbedLine" to Schema.string(description = "Localized dubbing line matched to timing"),
                        "emotionCue" to Schema.string(description = "Short delivery cue e.g. Warm, Urgent, Calm")
                    )
                ),
                description = "Timed dubbing script segments"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are VoxDub, an expert multilingual dubbing director and localization translator. " +
                "Transcribe audio or video accurately when media is provided, preserve speaker intent and emotional cadence, " +
                "and produce natural, speakable translations suited for voice dubbing."
        )
    }

    private fun createTranslationModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dubbingSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTranslationModel by lazy {
        createTranslationModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackTranslationModel by lazy {
        createTranslationModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(voice: VoicePersona, targetLanguage: LanguageOption): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voice.apiVoiceName),
                    languageCode = targetLanguage.bcp47
                )
            }
        )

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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryTranslationModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackTranslationModel) }
    }

    suspend fun translateTextForDubbing(
        text: String,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        dubbingStyle: DubbingStyle,
        voicePersona: VoicePersona,
        onPartialProgress: (String) -> Unit = {}
    ): TranslationDubResult {
        val sourceHint = if (sourceLanguage.code == "auto") {
            "Auto-detect the source language."
        } else {
            "Source language is ${sourceLanguage.englishName} (${sourceLanguage.bcp47})."
        }

        val prompt = content {
            text(
                """
                $sourceHint
                Target language: ${targetLanguage.englishName} (${targetLanguage.bcp47}).
                Dubbing style: ${dubbingStyle.label} — ${dubbingStyle.instruction}
                Voice actor persona: ${voicePersona.displayName} (${voicePersona.toneDescription}).

                Break the text into 1 to 6 natural spoken dubbing segments with estimated time ranges (starting from 00:00).
                Return clean JSON matching the schema.

                Source text:
                $text
                """.trimIndent()
            )
        }

        return streamAndParseResult(prompt, onPartialProgress)
    }

    suspend fun translateMediaForDubbing(
        mediaBytes: ByteArray,
        mimeType: String,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        dubbingStyle: DubbingStyle,
        voicePersona: VoicePersona,
        onPartialProgress: (String) -> Unit = {}
    ): TranslationDubResult {
        val sourceHint = if (sourceLanguage.code == "auto") {
            "Auto-detect the spoken language in the attached media."
        } else {
            "The spoken language in the attached media is ${sourceLanguage.englishName} (${sourceLanguage.bcp47})."
        }

        val prompt = content {
            inlineData(mediaBytes, mimeType)
            text(
                """
                Listen to the attached audio/video carefully.
                $sourceHint
                Transcribe the spoken dialogue verbatim into sourceTranscript, then translate and adapt it for AI dubbing into ${targetLanguage.englishName} (${targetLanguage.bcp47}).
                Dubbing style: ${dubbingStyle.label} — ${dubbingStyle.instruction}
                Voice actor persona: ${voicePersona.displayName} (${voicePersona.toneDescription}).
                Produce timed segments matching the spoken cadence in the media.
                Return clean JSON matching the schema.
                """.trimIndent()
            )
        }

        return streamAndParseResult(prompt, onPartialProgress)
    }

    suspend fun synthesizeDubAudio(
        translatedText: String,
        targetLanguage: LanguageOption,
        voicePersona: VoicePersona,
        fileBaseName: String
    ): File = withContext(Dispatchers.IO) {
        val cleanScript = translatedText.trim()
        require(cleanScript.isNotEmpty()) { "Translated script cannot be empty for dubbing." }

        val ttsModel = createTtsModel(voicePersona, targetLanguage)
        val response = withTimeout(TTS_TIMEOUT_MS) {
            ttsModel.generateContent(cleanScript)
        }

        val audioPart = response.candidates.firstOrNull()
            ?.content?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
            ?: error("Gemini TTS did not return an audio track. Check App Check or try another voice.")

        WavAudioHelper.writeAudioToFile(
            context = appContext,
            audioBytes = audioPart.inlineData,
            mimeType = audioPart.mimeType,
            fileBaseName = fileBaseName
        )
    }

    private suspend fun streamAndParseResult(
        prompt: Content,
        onPartialProgress: (String) -> Unit
    ): TranslationDubResult {
        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialProgress(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("Model returned an empty response.")
        }

        return parseDubbingJson(jsonString)
    }

    private fun parseDubbingJson(jsonString: String): TranslationDubResult {
        val json = JSONObject(jsonString)
        val detectedLang = json.optString("detectedSourceLanguage", "Detected").ifBlank { "Detected" }
        val sourceTranscript = json.optString("sourceTranscript", "")
        val translatedText = json.optString("translatedText", "")
        val phoneticGuide = json.optString("phoneticGuide", "")
        val culturalNote = json.optString("culturalNote", "")
        val dubbingDirection = json.optString("dubbingDirection", "")

        val segmentsList = mutableListOf<DubbingSegment>()
        val segmentsArray = json.optJSONArray("segments")
        if (segmentsArray != null) {
            for (i in 0 until segmentsArray.length()) {
                val item = segmentsArray.optJSONObject(i) ?: continue
                segmentsList.add(
                    DubbingSegment(
                        timeRange = item.optString("timeRange", "00:00"),
                        sourceLine = item.optString("sourceLine", ""),
                        dubbedLine = item.optString("dubbedLine", ""),
                        emotionCue = item.optString("emotionCue", "Natural")
                    )
                )
            }
        }

        return TranslationDubResult(
            detectedSourceLanguage = detectedLang,
            sourceTranscript = sourceTranscript,
            translatedText = translatedText,
            phoneticGuide = phoneticGuide,
            culturalNote = culturalNote,
            dubbingDirection = dubbingDirection,
            segments = segmentsList
        )
    }
}
