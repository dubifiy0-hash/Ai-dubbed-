package com.example.model

enum class InputMode(val label: String) {
    VOICE("Voice Mic"),
    MEDIA("Audio / Video"),
    TEXT("Text Script");

    companion object {
        fun fromName(name: String): InputMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: TEXT
    }
}

data class DubbingSegment(
    val timeRange: String,
    val sourceLine: String,
    val dubbedLine: String,
    val emotionCue: String
)

data class TranslationDubResult(
    val detectedSourceLanguage: String,
    val sourceTranscript: String,
    val translatedText: String,
    val phoneticGuide: String,
    val culturalNote: String,
    val dubbingDirection: String,
    val segments: List<DubbingSegment>
)

data class ConversationTurn(
    val id: String,
    val isSpeakerA: Boolean,
    val sourceLanguageName: String,
    val targetLanguageName: String,
    val targetBcp47: String,
    val sourceText: String,
    val translatedText: String,
    val dubbedAudioPath: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)
