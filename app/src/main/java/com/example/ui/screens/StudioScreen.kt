package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.media.PlaybackState
import com.example.model.DubbingStyle
import com.example.model.InputMode
import com.example.model.VoicePersona
import com.example.ui.components.DubbingPlayerCard
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.LiveWaveformBar
import com.example.ui.components.SegmentTimelineCard
import com.example.ui.viewmodel.DubAudioUiState
import com.example.ui.viewmodel.StudioFormState
import com.example.ui.viewmodel.TranslationUiState
import com.example.ui.viewmodel.VoxDubViewModel

private data class SamplePrompt(
    val title: String,
    val langCode: String,
    val text: String
)

private val SAMPLE_SCRIPTS = listOf(
    SamplePrompt(
        title = "Cinema Trailer",
        langCode = "en",
        text = "In a world where every voice crosses borders, one signal changes everything. Welcome to the next chapter."
    ),
    SamplePrompt(
        title = "Travel Check-in",
        langCode = "en",
        text = "Excuse me, could you tell me which platform the express train to Kyoto departs from, and whether my ticket needs seat reservation?"
    ),
    SamplePrompt(
        title = "Tech Keynote",
        langCode = "en",
        text = "Today we are introducing real-time neural dubbing that preserves emotion, pacing, and speaker personality across twenty languages."
    )
)

@Composable
fun StudioScreen(
    formState: StudioFormState,
    translationState: TranslationUiState,
    dubAudioState: DubAudioUiState,
    isRecording: Boolean,
    recordingElapsedMs: Long,
    recordingAmplitudes: List<Float>,
    playbackState: PlaybackState,
    isExpandedWidth: Boolean,
    viewModel: VoxDubViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var pickingSourceLang by remember { mutableStateOf(false) }
    var pickingTargetLang by remember { mutableStateOf(false) }
    var micPermissionDenied by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            viewModel.toggleStudioRecording()
        } else {
            micPermissionDenied = true
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.loadPickedMedia(it) }
    }

    val onMicTap: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionDenied = false
            viewModel.toggleStudioRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (pickingSourceLang) {
        LanguagePickerSheet(
            title = "Source Language",
            selectedLanguage = formState.sourceLanguage,
            includeAutoDetect = true,
            onSelect = viewModel::selectSourceLanguage,
            onDismiss = { pickingSourceLang = false }
        )
    }

    if (pickingTargetLang) {
        LanguagePickerSheet(
            title = "Target Dubbing Language",
            selectedLanguage = formState.targetLanguage,
            includeAutoDetect = false,
            onSelect = viewModel::selectTargetLanguage,
            onDismiss = { pickingTargetLang = false }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Studio Hero Banner
            StudioHeroHeader()

            if (isExpandedWidth) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        StudioInputPane(
                            formState = formState,
                            isRecording = isRecording,
                            recordingElapsedMs = recordingElapsedMs,
                            recordingAmplitudes = recordingAmplitudes,
                            playbackState = playbackState,
                            micPermissionDenied = micPermissionDenied,
                            isBusy = translationState is TranslationUiState.Loading ||
                                translationState is TranslationUiState.Streaming,
                            onPickSource = { pickingSourceLang = true },
                            onPickTarget = { pickingTargetLang = true },
                            onSwapLanguages = viewModel::swapStudioLanguages,
                            onSelectInputMode = viewModel::selectInputMode,
                            onMicTap = onMicTap,
                            onPlayRecorded = { path -> viewModel.togglePlayFile(path, "studio_preview") },
                            onClearRecording = viewModel::clearRecordedAudio,
                            onPickMedia = {
                                mediaPickerLauncher.launch(arrayOf("audio/*", "video/*"))
                            },
                            onClearMedia = viewModel::clearSelectedMedia,
                            onTextChanged = viewModel::updateTextInput,
                            onApplySample = { sample ->
                                viewModel.applySampleScript(sample.text, sample.langCode)
                            },
                            onSelectVoice = viewModel::selectVoicePersona,
                            onSelectStyle = viewModel::selectDubbingStyle,
                            onToggleAutoDub = viewModel::setAutoSynthesizeDub,
                            onTranslateAndDub = viewModel::translateAndDub
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        StudioOutputPane(
                            translationState = translationState,
                            dubAudioState = dubAudioState,
                            playbackState = playbackState,
                            viewModel = viewModel,
                            onCopy = { text ->
                                clipboard.setText(AnnotatedString(text))
                                onShowMessage("Translation copied to clipboard")
                            },
                            onShare = { text ->
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Dubbing Script"))
                            }
                        )
                    }
                }
            } else {
                StudioInputPane(
                    formState = formState,
                    isRecording = isRecording,
                    recordingElapsedMs = recordingElapsedMs,
                    recordingAmplitudes = recordingAmplitudes,
                    playbackState = playbackState,
                    micPermissionDenied = micPermissionDenied,
                    isBusy = translationState is TranslationUiState.Loading ||
                        translationState is TranslationUiState.Streaming,
                    onPickSource = { pickingSourceLang = true },
                    onPickTarget = { pickingTargetLang = true },
                    onSwapLanguages = viewModel::swapStudioLanguages,
                    onSelectInputMode = viewModel::selectInputMode,
                    onMicTap = onMicTap,
                    onPlayRecorded = { path -> viewModel.togglePlayFile(path, "studio_preview") },
                    onClearRecording = viewModel::clearRecordedAudio,
                    onPickMedia = {
                        mediaPickerLauncher.launch(arrayOf("audio/*", "video/*"))
                    },
                    onClearMedia = viewModel::clearSelectedMedia,
                    onTextChanged = viewModel::updateTextInput,
                    onApplySample = { sample ->
                        viewModel.applySampleScript(sample.text, sample.langCode)
                    },
                    onSelectVoice = viewModel::selectVoicePersona,
                    onSelectStyle = viewModel::selectDubbingStyle,
                    onToggleAutoDub = viewModel::setAutoSynthesizeDub,
                    onTranslateAndDub = viewModel::translateAndDub
                )

                StudioOutputPane(
                    translationState = translationState,
                    dubAudioState = dubAudioState,
                    playbackState = playbackState,
                    viewModel = viewModel,
                    onCopy = { text ->
                        clipboard.setText(AnnotatedString(text))
                        onShowMessage("Translation copied to clipboard")
                    },
                    onShare = { text ->
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Dubbing Script"))
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StudioHeroHeader() {
    Card(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_hero),
                contentDescription = stringResource(R.string.hero_banner_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xD9070D19),
                                Color(0x88070D19),
                                Color(0x55070D19)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "AI DUBBING CONSOLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.studio_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.studio_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioInputPane(
    formState: StudioFormState,
    isRecording: Boolean,
    recordingElapsedMs: Long,
    recordingAmplitudes: List<Float>,
    playbackState: PlaybackState,
    micPermissionDenied: Boolean,
    isBusy: Boolean,
    onPickSource: () -> Unit,
    onPickTarget: () -> Unit,
    onSwapLanguages: () -> Unit,
    onSelectInputMode: (InputMode) -> Unit,
    onMicTap: () -> Unit,
    onPlayRecorded: (String) -> Unit,
    onClearRecording: () -> Unit,
    onPickMedia: () -> Unit,
    onClearMedia: () -> Unit,
    onTextChanged: (String) -> Unit,
    onApplySample: (SamplePrompt) -> Unit,
    onSelectVoice: (VoicePersona) -> Unit,
    onSelectStyle: (DubbingStyle) -> Unit,
    onToggleAutoDub: (Boolean) -> Unit,
    onTranslateAndDub: () -> Unit
) {
    // Language Pair Card
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LanguageChipButton(
                label = "FROM",
                languageName = formState.sourceLanguage.englishName,
                badge = formState.sourceLanguage.badge,
                onClick = onPickSource,
                modifier = Modifier
                    .weight(1f)
                    .testTag("source_language_button")
            )

            IconButton(
                onClick = onSwapLanguages,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                    .minimumInteractiveComponentSize()
                    .testTag("swap_languages_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = stringResource(R.string.swap_languages_cd),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            LanguageChipButton(
                label = "DUB TO",
                languageName = formState.targetLanguage.englishName,
                badge = formState.targetLanguage.badge,
                onClick = onPickTarget,
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_language_button")
            )
        }
    }

    // Input Mode Segmented Selector
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth()
    ) {
        InputMode.entries.forEachIndexed { idx, mode ->
            SegmentedButton(
                selected = formState.inputMode == mode,
                onClick = { onSelectInputMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = InputMode.entries.size),
                icon = {
                    val icon = when (mode) {
                        InputMode.VOICE -> Icons.Rounded.Mic
                        InputMode.MEDIA -> Icons.Rounded.AudioFile
                        InputMode.TEXT -> Icons.Rounded.EditNote
                    }
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.testTag("input_mode_${mode.name.lowercase()}")
            ) {
                Text(
                    text = mode.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }

    // Active Input Area
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (formState.inputMode) {
                InputMode.VOICE -> {
                    if (micPermissionDenied) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.mic_permission_needed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                OutlinedButton(
                                    onClick = onMicTap,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(stringResource(R.string.grant_mic_permission))
                                }
                            }
                        }
                    }

                    LiveWaveformBar(
                        amplitudes = recordingAmplitudes,
                        isRecording = isRecording
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (isRecording) stringResource(R.string.tap_to_stop)
                                else if (formState.recordedAudioPath != null) "Voice clip captured"
                                else stringResource(R.string.tap_to_record),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatDuration(recordingElapsedMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRecording) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = onMicTap,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRecording) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.primary
                            ),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("studio_mic_record_button")
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isRecording) "Stop recording" else "Start recording",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = !isRecording && formState.recordedAudioPath != null) {
                        val path = formState.recordedAudioPath.orEmpty()
                        val isPlayingPreview = playbackState.activeTag == "studio_preview" && playbackState.isPlaying
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = { onPlayRecorded(path) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("play_recorded_preview_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlayingPreview) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Preview recorded clip"
                                        )
                                    }
                                    Text(
                                        text = "Recorded voice ready",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                IconButton(
                                    onClick = onClearRecording,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear recording"
                                    )
                                }
                            }
                        }
                    }
                }

                InputMode.MEDIA -> {
                    val clip = formState.selectedMediaClip
                    if (clip == null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onPickMedia)
                                .minimumInteractiveComponentSize()
                                .testTag("pick_media_clip_button")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = stringResource(R.string.pick_media_clip),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.pick_media_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = clip.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${clip.mimeType} • ${formatBytes(clip.sizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onClearMedia,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove selected media"
                                    )
                                }
                            }
                        }
                    }
                }

                InputMode.TEXT -> {
                    OutlinedTextField(
                        value = formState.textInput,
                        onValueChange = onTextChanged,
                        placeholder = { Text(stringResource(R.string.text_script_hint)) },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_text_input")
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SAMPLE_SCRIPTS) { sample ->
                            FilterChip(
                                selected = formState.textInput == sample.text,
                                onClick = { onApplySample(sample) },
                                label = { Text(sample.title) },
                                modifier = Modifier.testTag("sample_script_${sample.title.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            if (!formState.mediaLoadError.isNullOrBlank()) {
                Text(
                    text = formState.mediaLoadError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    // Voice Actor & Dubbing Style Configuration
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "AI VOICE ACTOR",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(VoicePersona.entries) { persona ->
                    val selected = formState.voicePersona == persona
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectVoice(persona) }
                            .minimumInteractiveComponentSize()
                            .testTag("voice_persona_${persona.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = persona.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = persona.toneDescription,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = "DUBBING ADAPTATION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DubbingStyle.entries.forEach { style ->
                    FilterChip(
                        selected = formState.dubbingStyle == style,
                        onClick = { onSelectStyle(style) },
                        label = { Text(style.label) },
                        modifier = Modifier.testTag("dubbing_style_${style.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.auto_synthesize_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = formState.autoSynthesizeDub,
                    onCheckedChange = onToggleAutoDub,
                    modifier = Modifier.testTag("auto_synthesize_switch")
                )
            }
        }
    }

    // Primary Translate & Dub Button
    Button(
        onClick = onTranslateAndDub,
        enabled = !isBusy,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("translate_dub_button")
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("Translating & Directing Dub…")
        } else {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.translate_and_dub),
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun StudioOutputPane(
    translationState: TranslationUiState,
    dubAudioState: DubAudioUiState,
    playbackState: PlaybackState,
    viewModel: VoxDubViewModel,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit
) {
    when (translationState) {
        is TranslationUiState.Idle -> {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Your Dubbed Output Appears Here",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Record speech, import an audio/video clip, or enter dialogue to generate a timed translation, phonetic cues, and neural AI voice track.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is TranslationUiState.Loading, is TranslationUiState.Streaming -> {
            val chars = (translationState as? TranslationUiState.Streaming)?.partialChars ?: 0
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Column {
                        Text(
                            text = "Analyzing & Translating with Gemini…",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (chars > 0) "Streaming dubbing script ($chars chars)…"
                            else "Preparing voice direction and timed cues…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is TranslationUiState.Error -> {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Translation Error",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = translationState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        is TranslationUiState.Success -> {
            DubbingPlayerCard(
                translation = translationState,
                dubAudioState = dubAudioState,
                playbackState = playbackState,
                onSynthesizeDub = viewModel::synthesizeCurrentDub,
                onPlayDubFile = { path -> viewModel.togglePlayFile(path, "studio_dub") },
                onPlayOriginalFile = { path -> viewModel.togglePlayFile(path, "studio_orig") },
                onSeek = viewModel::seekPlayback,
                onSpeedChange = viewModel::setPlaybackSpeed,
                onSpeakDeviceTts = {
                    viewModel.speakWithDeviceTts(
                        translationState.result.translatedText,
                        translationState.targetLanguage.bcp47
                    )
                },
                onCopyTranslation = { onCopy(translationState.result.translatedText) },
                onShareResult = {
                    val sharePayload = buildString {
                        appendLine("[${translationState.result.detectedSourceLanguage} → ${translationState.targetLanguage.englishName}]")
                        if (translationState.result.sourceTranscript.isNotBlank()) {
                            appendLine("Original: ${translationState.result.sourceTranscript}")
                        }
                        appendLine("Dubbed: ${translationState.result.translatedText}")
                        if (translationState.result.phoneticGuide.isNotBlank()) {
                            appendLine("Pronunciation: ${translationState.result.phoneticGuide}")
                        }
                    }
                    onShare(sharePayload)
                }
            )

            SegmentTimelineCard(segments = translationState.result.segments)
        }
    }
}

@Composable
private fun LanguageChipButton(
    label: String,
    languageName: String,
    badge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$badge • $languageName",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}

private fun formatBytes(bytes: Long): String {
    return if (bytes >= 1024 * 1024) {
        String.format("%.1f MB", bytes / (1024f * 1024f))
    } else {
        "${(bytes / 1024).coerceAtLeast(1)} KB"
    }
}
