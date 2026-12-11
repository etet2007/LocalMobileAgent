package dev.localmobileagent.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val SPEECH_SAMPLE_RATE = 16_000
private const val MAX_SAMPLES = 20 * SPEECH_SAMPLE_RATE
private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

@SuppressLint("MissingPermission") // The UI requests RECORD_AUDIO before starting capture.
internal suspend fun captureSpeech(keepRecording: () -> Boolean): FloatArray {
    val minBytes = AudioRecord.getMinBufferSize(SPEECH_SAMPLE_RATE, CHANNEL, ENCODING)
    check(minBytes > 0)
    val recorder = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        SPEECH_SAMPLE_RATE,
        CHANNEL,
        ENCODING,
        minBytes * 2,
    )
    val chunk = ShortArray(SPEECH_SAMPLE_RATE / 20)
    val samples = FloatArray(MAX_SAMPLES)
    var written = 0
    try {
        check(recorder.state == AudioRecord.STATE_INITIALIZED)
        if (!keepRecording()) return floatArrayOf()
        recorder.startRecording()
        check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
        while (keepRecording() && written < samples.size) {
            currentCoroutineContext().ensureActive()
            val count = recorder.read(chunk, 0, minOf(chunk.size, samples.size - written))
            check(count >= 0)
            for (index in 0 until count) {
                samples[written + index] = chunk[index] / 32768f
            }
            written += count
        }
    } finally {
        try {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
        } finally {
            recorder.release()
        }
    }
    return samples.copyOf(written)
}
