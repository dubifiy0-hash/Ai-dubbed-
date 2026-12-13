package com.example.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class LoadedMediaClip(
    val bytes: ByteArray,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long
)

object WavAudioHelper {
    const val MAX_INLINE_MEDIA_BYTES = 18 * 1024 * 1024L // Safely under Gemini 20MB inline limit

    fun readMediaUri(context: Context, uri: Uri): Result<LoadedMediaClip> = runCatching {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "audio/mpeg"

        var displayName = "media_clip"
        var declaredSize = -1L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) displayName = cursor.getString(nameIndex) ?: displayName
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    declaredSize = cursor.getLong(sizeIndex)
                }
            }
        }

        if (declaredSize > MAX_INLINE_MEDIA_BYTES) {
            error("Selected file is ${declaredSize / (1024 * 1024)} MB. Please choose an audio or video clip under 18 MB.")
        }

        val buffer = ByteArrayOutputStream()
        resolver.openInputStream(uri)?.use { input ->
            val chunk = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > MAX_INLINE_MEDIA_BYTES) {
                    error("Selected clip exceeds the 18 MB limit for inline AI dubbing.")
                }
                buffer.write(chunk, 0, read)
            }
        } ?: error("Unable to open selected media file.")

        val bytes = buffer.toByteArray()
        require(bytes.isNotEmpty()) { "Selected media file is empty." }

        LoadedMediaClip(
            bytes = bytes,
            mimeType = mimeType,
            displayName = displayName,
            sizeBytes = bytes.size.toLong()
        )
    }

    fun writeAudioToFile(
        context: Context,
        audioBytes: ByteArray,
        mimeType: String,
        fileBaseName: String
    ): File {
        val dubsDir = File(context.filesDir, "dubs").apply { mkdirs() }
        val normalizedMime = mimeType.lowercase()

        val (finalBytes, extension) = when {
            normalizedMime.contains("l16") || normalizedMime.contains("pcm") -> {
                val sampleRate = parseSampleRate(normalizedMime) ?: 24_000
                pcmToWav(audioBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16) to "wav"
            }
            normalizedMime.contains("wav") -> audioBytes to "wav"
            normalizedMime.contains("mpeg") || normalizedMime.contains("mp3") -> audioBytes to "mp3"
            normalizedMime.contains("ogg") -> audioBytes to "ogg"
            normalizedMime.contains("aac") -> audioBytes to "aac"
            normalizedMime.contains("mp4") || normalizedMime.contains("m4a") -> audioBytes to "m4a"
            else -> audioBytes to "wav"
        }

        val outFile = File(dubsDir, "$fileBaseName.$extension")
        FileOutputStream(outFile).use { fos ->
            fos.write(finalBytes)
            fos.flush()
        }
        return outFile
    }

    private fun parseSampleRate(mimeType: String): Int? {
        val match = Regex("rate=(\\d+)").find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun pcmToWav(
        pcmData: ByteArray,
        sampleRate: Int = 24_000,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1) // AudioFormat = 1 (PCM)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        return header + pcmData
    }
}
