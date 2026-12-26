// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Records 16 kHz mono 16-bit PCM from the microphone and returns a WAV container on stop,
 * which the ChatGPT `/backend-api/transcribe` endpoint accepts directly.
 */
class VoiceRecorder(
    private val sampleRate: Int = SAMPLE_RATE,
) {
    private var record: AudioRecord? = null
    private var reader: Thread? = null
    private val pcm = ByteArrayOutputStream()

    @Volatile
    private var active = false

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start() {
        if (active) return
        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) throw IOException("AudioRecord is not available on this device")
        val bufferSize = maxOf(minBuffer, sampleRate / 5)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            throw IOException("Microphone could not be initialized")
        }
        synchronized(pcm) { pcm.reset() }
        record = recorder
        active = true
        try {
            recorder.startRecording()
        } catch (t: Throwable) {
            active = false
            runCatching { recorder.release() }
            record = null
            throw IOException(t.message ?: "startRecording failed")
        }
        reader = Thread({ readLoop(recorder) }, "kkkzheli-voice-recorder").apply {
            isDaemon = true
            start()
        }
    }

    private fun readLoop(recorder: AudioRecord) {
        val chunk = ShortArray(sampleRate / 20)
        val bytes = ByteArray(chunk.size * 2)
        while (active) {
            if (synchronized(pcm) { pcm.size() } >= MAX_PCM_BYTES) break
            val count = try {
                recorder.read(chunk, 0, chunk.size)
            } catch (_: Throwable) {
                break
            }
            if (count <= 0) continue
            var j = 0
            for (i in 0 until count) {
                val s = chunk[i].toInt()
                bytes[j++] = (s and 0xFF).toByte()
                bytes[j++] = ((s shr 8) and 0xFF).toByte()
            }
            synchronized(pcm) { pcm.write(bytes, 0, j) }
        }
    }

    @Synchronized
    fun stop(): ByteArray {
        if (!active && record == null) return ByteArray(0)
        active = false
        val recorder = record
        runCatching { recorder?.stop() }
        reader?.let { runCatching { it.join(1500) } }
        runCatching { recorder?.release() }
        record = null
        reader = null
        val data = synchronized(pcm) { pcm.toByteArray() }
        return if (data.isEmpty()) ByteArray(0) else wav(data)
    }

    @Synchronized
    fun cancel() {
        if (!active && record == null) return
        active = false
        runCatching { record?.stop() }
        reader?.let { runCatching { it.join(500) } }
        runCatching { record?.release() }
        record = null
        reader = null
        synchronized(pcm) { pcm.reset() }
    }

    private fun wav(pcmData: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(44 + pcmData.size)
        fun le32(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun le16(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }
        fun ascii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        ascii("RIFF")
        le32(36 + pcmData.size)
        ascii("WAVE")
        ascii("fmt ")
        le32(16)
        le16(1)
        le16(1)
        le32(sampleRate)
        le32(sampleRate * 2)
        le16(2)
        le16(16)
        ascii("data")
        le32(pcmData.size)
        out.write(pcmData)
        return out.toByteArray()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val MAX_PCM_BYTES = SAMPLE_RATE * 2 * 120
    }
}
