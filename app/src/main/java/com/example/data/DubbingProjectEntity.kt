package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dubbing_projects")
data class DubbingProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val inputMode: String,
    val sourceLanguageCode: String,
    val sourceLanguageName: String,
    val targetLanguageCode: String,
    val targetLanguageName: String,
    val voicePersona: String,
    val dubbingStyle: String,
    val sourceTranscript: String,
    val translatedText: String,
    val phoneticGuide: String,
    val culturalNote: String,
    val dubbingDirection: String,
    val segmentsJson: String,
    val sourceAudioPath: String? = null,
    val dubbedAudioPath: String? = null,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)
