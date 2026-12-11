package dev.localmobileagent.models

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig

internal fun interface SpeechTranscriber {
    fun transcribe(samples: FloatArray, sampleRate: Int): String
}

internal class SenseVoiceTranscriber(private val models: LocalModelFiles) : SpeechTranscriber {
    override fun transcribe(samples: FloatArray, sampleRate: Int): String {
        check(models.hasSpeechModel())
        val recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    senseVoice = OfflineSenseVoiceModelConfig(
                        model = models.speechModel.absolutePath,
                        language = "zh",
                        useInverseTextNormalization = true,
                    ),
                    tokens = models.speechTokens.absolutePath,
                    numThreads = 2,
                ),
            ),
        )
        try {
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(samples, sampleRate)
                recognizer.decode(stream)
                return recognizer.getResult(stream).text.trim()
            } finally {
                stream.release()
            }
        } finally {
            recognizer.release()
        }
    }
}
