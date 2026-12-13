package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.media.PlaybackState
import com.example.model.ConversationTurn
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.LiveWaveformBar
import com.example.ui.viewmodel.InterpreterUiState
import com.example.ui.viewmodel.VoxDubViewModel

@Composable
fun InterpreterScreen(
    state: InterpreterUiState,
    recordingAmplitudes: List<Float>,
    playbackState: PlaybackState,
    viewModel: VoxDubViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pickingSpeakerA by remember { mutableStateOf(false) }
    var pickingSpeakerB by remember { mutableStateOf(false) }
    var pendingSpeakerA by remember { mutableStateOf<Boolean?>(null) }
    var micDenied by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micDenied = false
            pendingSpeakerA?.let { viewModel.toggleInterpreterRecording(it) }
        } else {
            micDenied = true
        }
        pendingSpeakerA = null
    }

    val startOrStopMic: (Boolean) -> Unit = { forSpeakerA ->
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micDenied = false
            viewModel.toggleInterpreterRecording(forSpeakerA)
        } else {
            pendingSpeakerA = forSpeakerA
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (pickingSpeakerA) {
        LanguagePickerSheet(
            title = "Speaker A Language",
            selectedLanguage = state.speakerALang,
            includeAutoDetect = false,
            onSelect = viewModel::setSpeakerALanguage,
            onDismiss = { pickingSpeakerA = false }
        )
    }

    if (pickingSpeakerB) {
        LanguagePickerSheet(
            title = "Speaker B Language",
            selectedLanguage = state.speakerBLang,
            includeAutoDetect = false,
            onSelect = viewModel::setSpeakerBLanguage,
            onDismiss = { pickingSpeakerB = false }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.interpreter_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.interpreter_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.turns.isNotEmpty()) {
                    TextButton(
                        onClick = viewModel::clearInterpreterTurns,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_interpreter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.clear_conversation))
                    }
                }
            }

            // Dual Speaker Language Selector
            Card(
                shape = RoundedCornerShape(18.dp),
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
                    SpeakerLangSelector(
                        speakerLabel = "SPEAKER A",
                        langName = state.speakerALang.englishName,
                        badge = state.speakerALang.badge,
                        onClick = { pickingSpeakerA = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("speaker_a_language_button")
                    )

                    IconButton(
                        onClick = viewModel::swapInterpreterLanguages,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .minimumInteractiveComponentSize()
                            .testTag("swap_interpreter_languages")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = stringResource(R.string.swap_languages_cd),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    SpeakerLangSelector(
                        speakerLabel = "SPEAKER B",
                        langName = state.speakerBLang.englishName,
                        badge = state.speakerBLang.badge,
                        onClick = { pickingSpeakerB = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("speaker_b_language_button")
                    )
                }
            }

            if (micDenied) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.mic_permission_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Live waveform when recording or translating
            val anyRecording = state.recordingSpeakerA || state.recordingSpeakerB
            if (anyRecording || state.isTranslatingTurn) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (anyRecording) {
                            Text(
                                text = if (state.recordingSpeakerA) {
                                    "Listening to Speaker A (${state.speakerALang.englishName})… Tap button again to translate & dub"
                                } else {
                                    "Listening to Speaker B (${state.speakerBLang.englishName})… Tap button again to translate & dub"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            LiveWaveformBar(
                                amplitudes = recordingAmplitudes,
                                isRecording = true
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = "Translating & generating AI voice dub…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // Conversation Turns Feed
            if (state.turns.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = stringResource(R.string.interpreter_empty_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.interpreter_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.turns, key = { it.id }) { turn ->
                        InterpreterTurnCard(
                            turn = turn,
                            playbackState = playbackState,
                            onPlayDub = { path -> viewModel.togglePlayFile(path, "turn_${turn.id}") },
                            onDeviceTts = {
                                viewModel.speakWithDeviceTts(turn.translatedText, turn.targetBcp47)
                            }
                        )
                    }
                }
            }

            // Dual Speaker Mic Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { startOrStopMic(true) },
                    enabled = !state.isTranslatingTurn && !state.recordingSpeakerB,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.recordingSpeakerA) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .testTag("speaker_a_mic_button")
                ) {
                    Icon(
                        imageVector = if (state.recordingSpeakerA) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.recordingSpeakerA) "Stop A" else "Speak ${state.speakerALang.badge}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { startOrStopMic(false) },
                    enabled = !state.isTranslatingTurn && !state.recordingSpeakerA,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.recordingSpeakerB) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.tertiary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .testTag("speaker_b_mic_button")
                ) {
                    Icon(
                        imageVector = if (state.recordingSpeakerB) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.recordingSpeakerB) "Stop B" else "Speak ${state.speakerBLang.badge}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeakerLangSelector(
    speakerLabel: String,
    langName: String,
    badge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = speakerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$badge • $langName",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun InterpreterTurnCard(
    turn: ConversationTurn,
    playbackState: PlaybackState,
    onPlayDub: (String) -> Unit,
    onDeviceTts: () -> Unit
) {
    val isPlaying = playbackState.activeTag == "turn_${turn.id}" && playbackState.isPlaying
    val accent = if (turn.isSpeakerA) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (turn.isSpeakerA) "SPEAKER A" else "SPEAKER B"} • ${turn.sourceLanguageName} → ${turn.targetLanguageName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!turn.dubbedAudioPath.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onPlayDub(turn.dubbedAudioPath) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play AI dub",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isPlaying) "Pause" else "AI Dub", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        IconButton(
                            onClick = onDeviceTts,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Speak translation"
                            )
                        }
                    }
                }
            }

            Text(
                text = turn.sourceText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = turn.translatedText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
