package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.VoxDubAiService
import com.example.data.DubbingProjectEntity
import com.example.data.DubbingRepository
import com.example.data.VoxDubDatabase
import com.example.media.AudioPlayerManager
import com.example.media.AudioRecorderManager
import com.example.media.LoadedMediaClip
import com.example.media.PlaybackState
import com.example.media.WavAudioHelper
import com.example.model.ConversationTurn
import com.example.model.DubbingStyle
import com.example.model.InputMode
import com.example.model.LanguageOption
import com.example.model.SupportedLanguages
import com.example.model.TranslationDubResult
import com.example.model.VoicePersona
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "VoxDubViewModel"

sealed interface TranslationUiState {
    data object Idle : TranslationUiState
    data object Loading : TranslationUiState
    data class Streaming(val partialChars: Int) : TranslationUiState
    data class Success(
        val projectId: Long,
        val result: TranslationDubResult,
        val targetLanguage: LanguageOption,
        val voicePersona: VoicePersona,
        val sourceAudioPath: String?
    ) : TranslationUiState
    data class Error(val message: String) : TranslationUiState
}

sealed interface DubAudioUiState {
    data object Idle : DubAudioUiState
    data object Synthesizing : DubAudioUiState
    data class Ready(val audioFilePath: String) : DubAudioUiState
    data class Error(val message: String) : DubAudioUiState
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    AUDIO_VIDEO("Audio & Video"),
    SCRIPTS("Scripts")
}

data class StudioFormState(
    val sourceLanguage: LanguageOption = SupportedLanguages.AutoDetect,
    val targetLanguage: LanguageOption = SupportedLanguages.findByCode("es"),
    val inputMode: InputMode = InputMode.VOICE,
    val voicePersona: VoicePersona = VoicePersona.KORE,
    val dubbingStyle: DubbingStyle = DubbingStyle.NATURAL,
    val autoSynthesizeDub: Boolean = true,
    val textInput: String = "",
    val recordedAudioPath: String? = null,
    val selectedMediaClip: LoadedMediaClip? = null,
    val mediaLoadError: String? = null
)

data class InterpreterUiState(
    val speakerALang: LanguageOption = SupportedLanguages.findByCode("en"),
    val speakerBLang: LanguageOption = SupportedLanguages.findByCode("ja"),
    val voicePersona: VoicePersona = VoicePersona.ZEPHYR,
    val recordingSpeakerA: Boolean = false,
    val recordingSpeakerB: Boolean = false,
    val isTranslatingTurn: Boolean = false,
    val turns: List<ConversationTurn> = emptyList(),
    val errorMessage: String? = null
)

class VoxDubViewModel(
    private val appContext: Context,
    private val aiService: VoxDubAiService,
    private val repository: DubbingRepository,
    private val recorder: AudioRecorderManager,
    private val player: AudioPlayerManager
) : ViewModel() {

    private val _studioForm = MutableStateFlow(StudioFormState())
    val studioForm: StateFlow<StudioFormState> = _studioForm.asStateFlow()

    private val _translationState = MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val translationState: StateFlow<TranslationUiState> = _translationState.asStateFlow()

    private val _dubAudioState = MutableStateFlow<DubAudioUiState>(DubAudioUiState.Idle)
    val dubAudioState: StateFlow<DubAudioUiState> = _dubAudioState.asStateFlow()

    private val _interpreterState = MutableStateFlow(InterpreterUiState())
    val interpreterState: StateFlow<InterpreterUiState> = _interpreterState.asStateFlow()

    private val _librarySearchQuery = MutableStateFlow("")
    val librarySearchQuery: StateFlow<String> = _librarySearchQuery.asStateFlow()

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val isRecording: StateFlow<Boolean> = recorder.isRecording
    val recordingElapsedMs: StateFlow<Long> = recorder.elapsedMillis
    val recordingAmplitudes: StateFlow<List<Float>> = recorder.amplitudes
    val playbackState: StateFlow<PlaybackState> = player.playbackState

    val libraryProjects: StateFlow<List<DubbingProjectEntity>> = combine(
        repository.allProjects,
        _librarySearchQuery,
        _libraryFilter
    ) { projects, query, filter ->
        val q = query.trim().lowercase()
        projects.filter { project ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.FAVORITES -> project.isFavorite
                LibraryFilter.AUDIO_VIDEO ->
                    project.inputMode == InputMode.VOICE.name || project.inputMode == InputMode.MEDIA.name
                LibraryFilter.SCRIPTS -> project.inputMode == InputMode.TEXT.name
            }
            val matchesQuery = q.isEmpty() ||
                project.sourceTranscript.lowercase().contains(q) ||
                project.translatedText.lowercase().contains(q) ||
                project.sourceLanguageName.lowercase().contains(q) ||
                project.targetLanguageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun selectSourceLanguage(language: LanguageOption) {
        _studioForm.update { it.copy(sourceLanguage = language) }
    }

    fun selectTargetLanguage(language: LanguageOption) {
        if (language.code == "auto") return
        _studioForm.update { it.copy(targetLanguage = language) }
    }

    fun swapStudioLanguages() {
        _studioForm.update { state ->
            if (state.sourceLanguage.code == "auto") {
                state.copy(
                    sourceLanguage = state.targetLanguage,
                    targetLanguage = SupportedLanguages.findByCode("en")
                )
            } else {
                state.copy(
                    sourceLanguage = state.targetLanguage,
                    targetLanguage = state.sourceLanguage
                )
            }
        }
    }

    fun selectInputMode(mode: InputMode) {
        if (recorder.isRecording.value) {
            recorder.stopRecording()
        }
        _studioForm.update { it.copy(inputMode = mode, mediaLoadError = null) }
    }

    fun selectVoicePersona(voice: VoicePersona) {
        _studioForm.update { it.copy(voicePersona = voice) }
    }

    fun selectDubbingStyle(style: DubbingStyle) {
        _studioForm.update { it.copy(dubbingStyle = style) }
    }

    fun setAutoSynthesizeDub(enabled: Boolean) {
        _studioForm.update { it.copy(autoSynthesizeDub = enabled) }
    }

    fun updateTextInput(text: String) {
        _studioForm.update { it.copy(textInput = text) }
    }

    fun applySampleScript(sampleText: String, sourceLangCode: String) {
        _studioForm.update {
            it.copy(
                inputMode = InputMode.TEXT,
                textInput = sampleText,
                sourceLanguage = SupportedLanguages.findByCode(sourceLangCode)
            )
        }
    }

    fun toggleStudioRecording() {
        if (recorder.isRecording.value) {
            val file = recorder.stopRecording()
            if (file != null) {
                _studioForm.update { it.copy(recordedAudioPath = file.absolutePath, mediaLoadError = null) }
            } else {
                _studioForm.update { it.copy(mediaLoadError = "Recording was too short. Please try again.") }
            }
        } else {
            player.stop()
            _interpreterState.update { it.copy(recordingSpeakerA = false, recordingSpeakerB = false) }
            recorder.startRecording(viewModelScope, prefix = "studio")
                .onFailure { e ->
                    _studioForm.update {
                        it.copy(mediaLoadError = e.localizedMessage ?: "Unable to access microphone.")
                    }
                }
        }
    }

    fun clearRecordedAudio() {
        player.stop()
        _studioForm.update { it.copy(recordedAudioPath = null) }
    }

    fun loadPickedMedia(uri: Uri) {
        viewModelScope.launch {
            _studioForm.update { it.copy(mediaLoadError = null) }
            val result = withContext(Dispatchers.IO) {
                WavAudioHelper.readMediaUri(appContext, uri)
            }
            result.onSuccess { clip ->
                _studioForm.update {
                    it.copy(
                        inputMode = InputMode.MEDIA,
                        selectedMediaClip = clip,
                        mediaLoadError = null
                    )
                }
            }.onFailure { e ->
                _studioForm.update {
                    it.copy(mediaLoadError = e.localizedMessage ?: "Could not load selected media.")
                }
            }
        }
    }

    fun clearSelectedMedia() {
        player.stop()
        _studioForm.update { it.copy(selectedMediaClip = null, mediaLoadError = null) }
    }

    fun translateAndDub() {
        if (recorder.isRecording.value) {
            val stopped = recorder.stopRecording()
            if (stopped != null) {
                _studioForm.update { it.copy(recordedAudioPath = stopped.absolutePath) }
            }
        }

        val form = _studioForm.value
        when (form.inputMode) {
            InputMode.TEXT -> {
                if (form.textInput.isBlank()) {
                    _translationState.value = TranslationUiState.Error("Enter text or choose a sample script to translate.")
                    return
                }
            }
            InputMode.VOICE -> {
                val path = form.recordedAudioPath
                if (path.isNullOrBlank() || !File(path).exists()) {
                    _translationState.value = TranslationUiState.Error("Record a voice clip first before translating.")
                    return
                }
            }
            InputMode.MEDIA -> {
                if (form.selectedMediaClip == null) {
                    _translationState.value = TranslationUiState.Error("Select an audio or video clip first.")
                    return
                }
            }
        }

        viewModelScope.launch {
            _translationState.value = TranslationUiState.Loading
            _dubAudioState.value = DubAudioUiState.Idle
            player.stop()

            try {
                var recordedFileForSave: String? = null
                val result: TranslationDubResult = when (form.inputMode) {
                    InputMode.TEXT -> {
                        aiService.translateTextForDubbing(
                            text = form.textInput.trim(),
                            sourceLanguage = form.sourceLanguage,
                            targetLanguage = form.targetLanguage,
                            dubbingStyle = form.dubbingStyle,
                            voicePersona = form.voicePersona
                        ) { partial ->
                            _translationState.value = TranslationUiState.Streaming(partial.length)
                        }
                    }
                    InputMode.VOICE -> {
                        val file = File(form.recordedAudioPath!!)
                        recordedFileForSave = file.absolutePath
                        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                        if (bytes.size.toLong() > WavAudioHelper.MAX_INLINE_MEDIA_BYTES) {
                            error("Recorded audio exceeds 18 MB limit.")
                        }
                        aiService.translateMediaForDubbing(
                            mediaBytes = bytes,
                            mimeType = "audio/mp4",
                            sourceLanguage = form.sourceLanguage,
                            targetLanguage = form.targetLanguage,
                            dubbingStyle = form.dubbingStyle,
                            voicePersona = form.voicePersona
                        ) { partial ->
                            _translationState.value = TranslationUiState.Streaming(partial.length)
                        }
                    }
                    InputMode.MEDIA -> {
                        val clip = form.selectedMediaClip!!
                        aiService.translateMediaForDubbing(
                            mediaBytes = clip.bytes,
                            mimeType = clip.mimeType,
                            sourceLanguage = form.sourceLanguage,
                            targetLanguage = form.targetLanguage,
                            dubbingStyle = form.dubbingStyle,
                            voicePersona = form.voicePersona
                        ) { partial ->
                            _translationState.value = TranslationUiState.Streaming(partial.length)
                        }
                    }
                }

                val savedId = repository.saveProject(
                    inputMode = form.inputMode,
                    sourceLanguage = form.sourceLanguage,
                    targetLanguage = form.targetLanguage,
                    voicePersona = form.voicePersona,
                    dubbingStyle = form.dubbingStyle,
                    result = result,
                    sourceAudioPath = recordedFileForSave,
                    dubbedAudioPath = null
                )

                _translationState.value = TranslationUiState.Success(
                    projectId = savedId,
                    result = result,
                    targetLanguage = form.targetLanguage,
                    voicePersona = form.voicePersona,
                    sourceAudioPath = recordedFileForSave
                )

                if (form.autoSynthesizeDub) {
                    synthesizeDubForCurrentResult(
                        projectId = savedId,
                        scriptText = result.translatedText,
                        targetLanguage = form.targetLanguage,
                        voicePersona = form.voicePersona,
                        autoPlay = false
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Translation timed out", e)
                _translationState.value = TranslationUiState.Error("Translation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Translation failed", e)
                _translationState.value = TranslationUiState.Error(
                    e.localizedMessage ?: "Translation failed."
                )
            }
        }
    }

    fun synthesizeCurrentDub() {
        val current = _translationState.value as? TranslationUiState.Success ?: return
        val formVoice = _studioForm.value.voicePersona
        viewModelScope.launch {
            synthesizeDubForCurrentResult(
                projectId = current.projectId,
                scriptText = current.result.translatedText,
                targetLanguage = current.targetLanguage,
                voicePersona = formVoice,
                autoPlay = true
            )
        }
    }

    private suspend fun synthesizeDubForCurrentResult(
        projectId: Long,
        scriptText: String,
        targetLanguage: LanguageOption,
        voicePersona: VoicePersona,
        autoPlay: Boolean
    ) {
        _dubAudioState.value = DubAudioUiState.Synthesizing
        try {
            val audioFile = aiService.synthesizeDubAudio(
                translatedText = scriptText,
                targetLanguage = targetLanguage,
                voicePersona = voicePersona,
                fileBaseName = "dub_${projectId}_${System.currentTimeMillis()}"
            )
            repository.attachDubbedAudio(projectId, audioFile.absolutePath)
            _dubAudioState.value = DubAudioUiState.Ready(audioFile.absolutePath)
            if (autoPlay) {
                player.playFile(audioFile, tag = "studio_dub", scope = viewModelScope)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini TTS timed out", e)
            _dubAudioState.value = DubAudioUiState.Error("Voice synthesis timed out. Please retry or use Device Voice.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS synthesis failed", e)
            _dubAudioState.value = DubAudioUiState.Error(
                e.localizedMessage ?: "AI voice synthesis failed."
            )
        }
    }

    fun togglePlayFile(path: String, tag: String) {
        player.playFile(File(path), tag = tag, scope = viewModelScope)
    }

    fun setPlaybackSpeed(speed: Float) {
        player.setSpeed(speed)
    }

    fun seekPlayback(fraction: Float) {
        player.seekToFraction(fraction)
    }

    fun speakWithDeviceTts(text: String, bcp47Tag: String) {
        player.stop()
        val ok = player.speakWithDeviceTts(text, bcp47Tag)
        if (!ok) {
            _statusMessage.value = "Device text-to-speech engine is still initializing."
        }
    }

    // --- Live Interpreter ---

    fun setSpeakerALanguage(lang: LanguageOption) {
        if (lang.code == "auto") return
        _interpreterState.update { it.copy(speakerALang = lang) }
    }

    fun setSpeakerBLanguage(lang: LanguageOption) {
        if (lang.code == "auto") return
        _interpreterState.update { it.copy(speakerBLang = lang) }
    }

    fun swapInterpreterLanguages() {
        _interpreterState.update { state ->
            state.copy(speakerALang = state.speakerBLang, speakerBLang = state.speakerALang)
        }
    }

    fun setInterpreterVoice(voice: VoicePersona) {
        _interpreterState.update { it.copy(voicePersona = voice) }
    }

    fun toggleInterpreterRecording(forSpeakerA: Boolean) {
        val state = _interpreterState.value
        if (state.isTranslatingTurn) return

        val currentlyRecordingThis = (forSpeakerA && state.recordingSpeakerA) || (!forSpeakerA && state.recordingSpeakerB)
        if (currentlyRecordingThis) {
            val recordedFile = recorder.stopRecording()
            _interpreterState.update { it.copy(recordingSpeakerA = false, recordingSpeakerB = false) }
            if (recordedFile != null) {
                processInterpreterAudio(recordedFile, forSpeakerA)
            } else {
                _interpreterState.update { it.copy(errorMessage = "Recording was empty. Hold or speak clearly.") }
            }
        } else {
            if (recorder.isRecording.value) {
                recorder.stopRecording()
            }
            player.stop()
            recorder.startRecording(viewModelScope, prefix = if (forSpeakerA) "spkA" else "spkB")
                .onSuccess {
                    _interpreterState.update {
                        it.copy(
                            recordingSpeakerA = forSpeakerA,
                            recordingSpeakerB = !forSpeakerA,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { e ->
                    _interpreterState.update {
                        it.copy(errorMessage = e.localizedMessage ?: "Failed to start microphone.")
                    }
                }
        }
    }

    private fun processInterpreterAudio(audioFile: File, fromSpeakerA: Boolean) {
        val state = _interpreterState.value
        val sourceLang = if (fromSpeakerA) state.speakerALang else state.speakerBLang
        val targetLang = if (fromSpeakerA) state.speakerBLang else state.speakerALang

        viewModelScope.launch {
            _interpreterState.update { it.copy(isTranslatingTurn = true, errorMessage = null) }
            try {
                val bytes = withContext(Dispatchers.IO) { audioFile.readBytes() }
                val result = aiService.translateMediaForDubbing(
                    mediaBytes = bytes,
                    mimeType = "audio/mp4",
                    sourceLanguage = sourceLang,
                    targetLanguage = targetLang,
                    dubbingStyle = DubbingStyle.NATURAL,
                    voicePersona = state.voicePersona
                )

                val turnId = UUID.randomUUID().toString()
                var dubPath: String? = null
                try {
                    val dubFile = aiService.synthesizeDubAudio(
                        translatedText = result.translatedText,
                        targetLanguage = targetLang,
                        voicePersona = state.voicePersona,
                        fileBaseName = "turn_$turnId"
                    )
                    dubPath = dubFile.absolutePath
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Interpreter TTS synthesis skipped/failed: ${e.message}")
                }

                val turn = ConversationTurn(
                    id = turnId,
                    isSpeakerA = fromSpeakerA,
                    sourceLanguageName = sourceLang.englishName,
                    targetLanguageName = targetLang.englishName,
                    targetBcp47 = targetLang.bcp47,
                    sourceText = result.sourceTranscript.ifBlank { "(Voice clip)" },
                    translatedText = result.translatedText,
                    dubbedAudioPath = dubPath
                )

                _interpreterState.update {
                    it.copy(
                        isTranslatingTurn = false,
                        turns = listOf(turn) + it.turns
                    )
                }

                if (dubPath != null) {
                    player.playFile(File(dubPath), tag = "turn_$turnId", scope = viewModelScope)
                }
            } catch (e: TimeoutCancellationException) {
                _interpreterState.update {
                    it.copy(isTranslatingTurn = false, errorMessage = "Interpreter timed out. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Interpreter turn failed", e)
                _interpreterState.update {
                    it.copy(
                        isTranslatingTurn = false,
                        errorMessage = e.localizedMessage ?: "Interpreter translation failed."
                    )
                }
            }
        }
    }

    fun clearInterpreterTurns() {
        player.stop()
        _interpreterState.update { it.copy(turns = emptyList(), errorMessage = null) }
    }

    // --- Library ---

    fun updateLibrarySearch(query: String) {
        _librarySearchQuery.value = query
    }

    fun selectLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun toggleFavorite(project: DubbingProjectEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(project.id, project.isFavorite)
        }
    }

    fun deleteProject(project: DubbingProjectEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeTag?.contains(project.id.toString()) == true) {
                player.stop()
            }
            repository.deleteProject(project.id)
            _statusMessage.value = "Removed project from library"
        }
    }

    fun loadProjectIntoStudio(project: DubbingProjectEntity) {
        player.stop()
        val sourceLang = SupportedLanguages.findByCode(project.sourceLanguageCode)
        val targetLang = SupportedLanguages.findByCode(project.targetLanguageCode)
        val mode = InputMode.fromName(project.inputMode)
        val voice = VoicePersona.fromName(project.voicePersona)
        val style = DubbingStyle.fromName(project.dubbingStyle)
        val segments = DubbingRepository.deserializeSegments(project.segmentsJson)

        _studioForm.update {
            it.copy(
                sourceLanguage = sourceLang,
                targetLanguage = targetLang,
                inputMode = if (mode == InputMode.MEDIA) InputMode.TEXT else mode,
                voicePersona = voice,
                dubbingStyle = style,
                textInput = project.sourceTranscript,
                recordedAudioPath = project.sourceAudioPath?.takeIf { path -> File(path).exists() }
            )
        }

        _translationState.value = TranslationUiState.Success(
            projectId = project.id,
            result = TranslationDubResult(
                detectedSourceLanguage = project.sourceLanguageName,
                sourceTranscript = project.sourceTranscript,
                translatedText = project.translatedText,
                phoneticGuide = project.phoneticGuide,
                culturalNote = project.culturalNote,
                dubbingDirection = project.dubbingDirection,
                segments = segments
            ),
            targetLanguage = targetLang,
            voicePersona = voice,
            sourceAudioPath = project.sourceAudioPath?.takeIf { path -> File(path).exists() }
        )

        val dubPath = project.dubbedAudioPath
        _dubAudioState.value = if (!dubPath.isNullOrBlank() && File(dubPath).exists()) {
            DubAudioUiState.Ready(dubPath)
        } else {
            DubAudioUiState.Idle
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorder.release()
        player.release()
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val db = VoxDubDatabase.getInstance(appContext)
                VoxDubViewModel(
                    appContext = appContext,
                    aiService = VoxDubAiService(appContext),
                    repository = DubbingRepository(db.dubbingDao()),
                    recorder = AudioRecorderManager(appContext),
                    player = AudioPlayerManager(appContext)
                )
            }
        }
    }
}
