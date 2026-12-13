package com.example.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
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

private const val TAG = "AudioRecorderManager"
private const val WAVEFORM_SAMPLES = 36

class AudioRecorderManager(private val appContext: Context) {

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var meterJob: Job? = null
    private var startTimeMs: Long = 0L

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedMillis = MutableStateFlow(0L)
    val elapsedMillis: StateFlow<Long> = _elapsedMillis.asStateFlow()

    private val _amplitudes = MutableStateFlow(List(WAVEFORM_SAMPLES) { 0.1f })
    val amplitudes: StateFlow<List<Float>> = _amplitudes.asStateFlow()

    fun startRecording(scope: CoroutineScope, prefix: String = "rec"): Result<File> = runCatching {
        stopRecordingInternal()
        val recordingsDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val outputFile = File(recordingsDir, "${prefix}_${System.currentTimeMillis()}.m4a")

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(128_000)
            setOutputFile(outputFile.absolutePath)
            prepare()
            start()
        }

        recorder = mediaRecorder
        currentFile = outputFile
        startTimeMs = System.currentTimeMillis()
        _isRecording.value = true
        _elapsedMillis.value = 0L
        _amplitudes.value = List(WAVEFORM_SAMPLES) { 0.1f }

        meterJob = scope.launch(Dispatchers.Main) {
            while (isActive && _isRecording.value) {
                val rawAmp = try {
                    recorder?.maxAmplitude ?: 0
                } catch (_: Exception) {
                    0
                }
                val normalized = (rawAmp / 22_000f).coerceIn(0.08f, 1.0f)
                _amplitudes.value = (_amplitudes.value.drop(1) + normalized)
                _elapsedMillis.value = System.currentTimeMillis() - startTimeMs
                delay(65L)
            }
        }
        outputFile
    }.onFailure { e ->
        Log.e(TAG, "Failed to start recording", e)
        stopRecordingInternal()
    }

    fun stopRecording(): File? {
        val file = currentFile
        stopRecordingInternal()
        return if (file != null && file.exists() && file.length() > 0L) file else null
    }

    private fun stopRecordingInternal() {
        meterJob?.cancel()
        meterJob = null
        try {
            recorder?.apply {
                stop()
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaRecorder stop ignored: ${e.message}")
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        _isRecording.value = false
    }

    fun release() {
        stopRecordingInternal()
    }
}
