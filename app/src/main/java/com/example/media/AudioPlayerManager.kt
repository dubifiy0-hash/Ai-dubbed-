package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private const val TAG = "AudioPlayerManager"

data class PlaybackState(
    val activeTag: String? = null,
    val isPlaying: Boolean = false,
    val currentMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f
) {
    val progress: Float
        get() = if (durationMs > 0) (currentMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

class AudioPlayerManager(private val appContext: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    init {
        textToSpeech = TextToSpeech(appContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
    }

    fun playFile(
        file: File,
        tag: String,
        scope: CoroutineScope,
        speed: Float = _playbackState.value.speed
    ) {
        if (!file.exists() || file.length() == 0L) {
            Log.w(TAG, "Audio file missing: ${file.absolutePath}")
            return
        }
        if (_playbackState.value.activeTag == tag && _playbackState.value.isPlaying) {
            pause()
            return
        }
        if (_playbackState.value.activeTag == tag && mediaPlayer != null) {
            resume(scope)
            return
        }
        startNewPlayer(tag, scope, speed) { player ->
            player.setDataSource(file.absolutePath)
        }
    }

    fun playUri(
        uri: Uri,
        tag: String,
        scope: CoroutineScope,
        speed: Float = _playbackState.value.speed
    ) {
        if (_playbackState.value.activeTag == tag && _playbackState.value.isPlaying) {
            pause()
            return
        }
        if (_playbackState.value.activeTag == tag && mediaPlayer != null) {
            resume(scope)
            return
        }
        startNewPlayer(tag, scope, speed) { player ->
            player.setDataSource(appContext, uri)
        }
    }

    private fun startNewPlayer(
        tag: String,
        scope: CoroutineScope,
        speed: Float,
        configureSource: (MediaPlayer) -> Unit
    ) {
        stop()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                configureSource(this)
                prepare()
                if (speed != 1.0f) {
                    playbackParams = PlaybackParams().setSpeed(speed)
                }
                setOnCompletionListener {
                    progressJob?.cancel()
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = false,
                        currentMs = 0
                    )
                }
                start()
            }
            mediaPlayer = player
            _playbackState.value = PlaybackState(
                activeTag = tag,
                isPlaying = true,
                currentMs = 0,
                durationMs = player.duration.coerceAtLeast(1),
                speed = speed
            )
            startProgressTicker(scope)
        } catch (e: Exception) {
            Log.e(TAG, "Playback failed for tag=$tag", e)
            stop()
        }
    }

    private fun resume(scope: CoroutineScope) {
        try {
            mediaPlayer?.start()
            _playbackState.value = _playbackState.value.copy(isPlaying = true)
            startProgressTicker(scope)
        } catch (e: Exception) {
            Log.e(TAG, "Resume failed", e)
        }
    }

    fun pause() {
        progressJob?.cancel()
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {
        }
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
    }

    fun setSpeed(speed: Float) {
        _playbackState.value = _playbackState.value.copy(speed = speed)
        try {
            val player = mediaPlayer ?: return
            val wasPlaying = player.isPlaying
            player.playbackParams = PlaybackParams().setSpeed(speed)
            if (!wasPlaying && player.isPlaying) {
                player.pause()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Speed change failed: ${e.message}")
        }
    }

    fun seekToFraction(fraction: Float) {
        val player = mediaPlayer ?: return
        val duration = player.duration
        if (duration <= 0) return
        val targetMs = (duration * fraction.coerceIn(0f, 1f)).toInt()
        try {
            player.seekTo(targetMs)
            _playbackState.value = _playbackState.value.copy(currentMs = targetMs)
        } catch (_: Exception) {
        }
    }

    fun speakWithDeviceTts(text: String, bcp47Tag: String): Boolean {
        val tts = textToSpeech ?: return false
        if (!ttsReady) return false
        val locale = Locale.forLanguageTag(bcp47Tag)
        tts.language = locale
        tts.setSpeechRate(_playbackState.value.speed)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voxdub_tts_${System.currentTimeMillis()}")
        return true
    }

    private fun startProgressTicker(scope: CoroutineScope) {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive && mediaPlayer != null) {
                val player = mediaPlayer ?: break
                val playing = try {
                    player.isPlaying
                } catch (_: Exception) {
                    false
                }
                if (!playing) break
                val pos = try {
                    player.currentPosition
                } catch (_: Exception) {
                    0
                }
                val dur = try {
                    player.duration.coerceAtLeast(1)
                } catch (_: Exception) {
                    1
                }
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = true,
                    currentMs = pos,
                    durationMs = dur
                )
                delay(60L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _playbackState.value = PlaybackState(speed = _playbackState.value.speed)
    }

    fun release() {
        stop()
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        }
        textToSpeech = null
    }
}
