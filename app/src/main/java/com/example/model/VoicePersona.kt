package com.example.model

enum class VoicePersona(
    val apiVoiceName: String,
    val displayName: String,
    val toneDescription: String
) {
    KORE("Kore", "Kore", "Warm & Natural"),
    PUCK("Puck", "Puck", "Upbeat & Bright"),
    CHARON("Charon", "Charon", "Deep & Cinematic"),
    AOEDE("Aoede", "Aoede", "Clear Studio"),
    FENRIR("Fenrir", "Fenrir", "Bold Trailer"),
    ZEPHYR("Zephyr", "Zephyr", "Smooth Conversational");

    companion object {
        fun fromName(name: String): VoicePersona =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: KORE
    }
}

enum class DubbingStyle(
    val label: String,
    val instruction: String
) {
    LIP_SYNC(
        label = "Lip-Sync",
        instruction = "Match natural spoken cadence and syllable length for smooth video dubbing."
    ),
    NATURAL(
        label = "Natural",
        instruction = "Translate idiomatically so it sounds like a native speaker."
    ),
    CINEMATIC(
        label = "Cinematic",
        instruction = "Use dramatic, expressive phrasing suited for film and trailers."
    ),
    CONCISE(
        label = "Concise",
        instruction = "Keep phrasing crisp and compact for subtitles and voiceovers."
    );

    companion object {
        fun fromName(name: String): DubbingStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NATURAL
    }
}
