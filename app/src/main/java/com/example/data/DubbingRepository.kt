package com.example.data

import com.example.model.DubbingSegment
import com.example.model.DubbingStyle
import com.example.model.InputMode
import com.example.model.LanguageOption
import com.example.model.TranslationDubResult
import com.example.model.VoicePersona
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class DubbingRepository(private val dao: DubbingDao) {

    val allProjects: Flow<List<DubbingProjectEntity>> = dao.observeAllProjects()

    suspend fun saveProject(
        inputMode: InputMode,
        sourceLanguage: LanguageOption,
        targetLanguage: LanguageOption,
        voicePersona: VoicePersona,
        dubbingStyle: DubbingStyle,
        result: TranslationDubResult,
        sourceAudioPath: String?,
        dubbedAudioPath: String?
    ): Long {
        val snippet = result.sourceTranscript.trim()
            .ifBlank { result.translatedText.trim() }
            .lineSequence()
            .firstOrNull()
            .orEmpty()
            .take(48)
            .ifBlank { "${result.detectedSourceLanguage} → ${targetLanguage.englishName}" }

        val entity = DubbingProjectEntity(
            title = snippet,
            inputMode = inputMode.name,
            sourceLanguageCode = sourceLanguage.code,
            sourceLanguageName = result.detectedSourceLanguage.ifBlank { sourceLanguage.englishName },
            targetLanguageCode = targetLanguage.code,
            targetLanguageName = targetLanguage.englishName,
            voicePersona = voicePersona.name,
            dubbingStyle = dubbingStyle.name,
            sourceTranscript = result.sourceTranscript,
            translatedText = result.translatedText,
            phoneticGuide = result.phoneticGuide,
            culturalNote = result.culturalNote,
            dubbingDirection = result.dubbingDirection,
            segmentsJson = serializeSegments(result.segments),
            sourceAudioPath = sourceAudioPath,
            dubbedAudioPath = dubbedAudioPath
        )
        return dao.insertProject(entity)
    }

    suspend fun attachDubbedAudio(projectId: Long, audioPath: String) {
        dao.updateDubbedAudioPath(projectId, audioPath)
    }

    suspend fun toggleFavorite(projectId: Long, currentFavorite: Boolean) {
        dao.updateFavorite(projectId, !currentFavorite)
    }

    suspend fun deleteProject(projectId: Long) {
        dao.deleteProjectById(projectId)
    }

    companion object {
        fun serializeSegments(segments: List<DubbingSegment>): String {
            val array = JSONArray()
            segments.forEach { seg ->
                array.put(
                    JSONObject().apply {
                        put("timeRange", seg.timeRange)
                        put("sourceLine", seg.sourceLine)
                        put("dubbedLine", seg.dubbedLine)
                        put("emotionCue", seg.emotionCue)
                    }
                )
            }
            return array.toString()
        }

        fun deserializeSegments(jsonString: String): List<DubbingSegment> {
            if (jsonString.isBlank()) return emptyList()
            return try {
                val array = JSONArray(jsonString)
                (0 until array.length()).mapNotNull { idx ->
                    val obj = array.optJSONObject(idx) ?: return@mapNotNull null
                    DubbingSegment(
                        timeRange = obj.optString("timeRange", "00:00"),
                        sourceLine = obj.optString("sourceLine", ""),
                        dubbedLine = obj.optString("dubbedLine", ""),
                        emotionCue = obj.optString("emotionCue", "Natural")
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
