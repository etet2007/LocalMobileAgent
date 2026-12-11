package dev.localmobileagent.models

import android.content.Context

internal class LocalModelFiles(context: Context) {
    private val root = context.getExternalFilesDir("models") ?: context.filesDir.resolve("models")
    val intentModel = root.resolve("gemma-4-E2B-it.litertlm")
    val speechModel = root.resolve("sensevoice-model.int8.onnx")
    val speechTokens = root.resolve("sensevoice-tokens.txt")

    fun hasIntentModel() = intentModel.length() == 2_588_147_712L
    fun hasSpeechModel() = speechModel.length() == 239_233_841L && speechTokens.length() == 315_894L
}
