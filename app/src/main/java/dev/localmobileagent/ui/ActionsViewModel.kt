package dev.localmobileagent.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.localmobileagent.harness.ActionHarness
import dev.localmobileagent.harness.FakeIntentParser
import dev.localmobileagent.harness.IntentParser
import dev.localmobileagent.harness.RegisteredAction
import dev.localmobileagent.harness.RunResult
import dev.localmobileagent.models.LocalModelFiles
import dev.localmobileagent.models.SpeechTranscriber
import dev.localmobileagent.voice.SPEECH_SAMPLE_RATE
import dev.localmobileagent.voice.captureSpeech
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.measureTimedValue

data class ActionAvailability(val label: String, val available: Boolean)

enum class IntentBackend(val label: String) {
    RULES("规则解析"),
    LOCAL_MODEL("Gemma 4 端侧模型"),
}

enum class VoicePhase { IDLE, RECORDING, TRANSCRIBING }

data class ActionsUiState(
    val actions: List<ActionAvailability> = emptyList(),
    val latestRun: RunResult? = null,
    val running: Boolean = false,
    val intentModelInstalled: Boolean = false,
    val backend: IntentBackend = IntentBackend.RULES,
    val lastRunBackend: IntentBackend? = null,
    val intentMillis: Long? = null,
    val speechModelInstalled: Boolean = false,
    val voicePhase: VoicePhase = VoicePhase.IDLE,
    val voiceMessage: String? = null,
    val transcript: String? = null,
)

internal class ActionsViewModel(
    private val models: LocalModelFiles,
    intentParser: IntentParser,
    private val transcriber: SpeechTranscriber,
    private val actions: List<RegisteredAction>,
) : ViewModel() {
    private val rulesHarness = ActionHarness(FakeIntentParser(), actions)
    private val modelHarness = ActionHarness(intentParser, actions)
    private val mutableState = MutableStateFlow(ActionsUiState())
    private var voiceJob: Job? = null
    private var recording: AtomicBoolean? = null
    val state = mutableState.asStateFlow()

    fun refreshAvailability() {
        val availability = actions.map { ActionAvailability(it.definition.label, it.isAvailable()) }
        val modelInstalled = models.hasIntentModel()
        mutableState.update {
            it.copy(
                actions = availability,
                intentModelInstalled = modelInstalled,
                backend = when {
                    !modelInstalled -> IntentBackend.RULES
                    !it.intentModelInstalled -> IntentBackend.LOCAL_MODEL
                    else -> it.backend
                },
                speechModelInstalled = models.hasSpeechModel(),
            )
        }
    }

    fun selectBackend(backend: IntentBackend) {
        mutableState.update {
            if (it.running || (backend == IntentBackend.LOCAL_MODEL && !it.intentModelInstalled)) it
            else it.copy(backend = backend)
        }
    }

    fun submit(input: String) {
        val current = mutableState.value
        if (input.isBlank() || current.running || current.voicePhase != VoicePhase.IDLE ||
            current.latestRun?.pendingAction != null
        ) return
        val harness = harnessFor(current.backend)
        mutableState.update {
            it.copy(running = true, latestRun = null, lastRunBackend = current.backend, intentMillis = null)
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { measureTimedValue { harness.prepare(input) } }
            mutableState.update {
                it.copy(running = false, latestRun = result.value, intentMillis = result.duration.inWholeMilliseconds)
            }
        }
    }

    fun confirm() {
        val current = mutableState.value
        val run = current.latestRun ?: return
        val result = harnessFor(checkNotNull(current.lastRunBackend)).confirm(run)
        mutableState.update { it.copy(latestRun = result) }
        refreshAvailability()
    }

    fun cancelConfirmation() {
        mutableState.update {
            val run = it.latestRun ?: return@update it
            if (run.pendingAction == null) return@update it
            it.copy(latestRun = harnessFor(checkNotNull(it.lastRunBackend)).cancel(run))
        }
    }

    fun startRecording(): Boolean {
        val current = mutableState.value
        if (!current.speechModelInstalled || current.running || current.voicePhase != VoicePhase.IDLE ||
            current.latestRun?.pendingAction != null || voiceJob?.isCompleted == false
        ) return false
        val active = AtomicBoolean(true)
        recording = active
        mutableState.update { it.copy(voicePhase = VoicePhase.RECORDING, voiceMessage = null, transcript = null) }
        voiceJob = viewModelScope.launch {
            try {
                val samples = withContext(Dispatchers.IO) { captureSpeech(active::get) }
                if (samples.size < SPEECH_SAMPLE_RATE / 4 || samples.none { kotlin.math.abs(it) > 0.001f }) {
                    showVoiceMessage("没录到清晰语音，请按住说话再松开")
                    return@launch
                }
                mutableState.update { it.copy(voicePhase = VoicePhase.TRANSCRIBING) }
                val result = withContext(Dispatchers.Default) {
                    measureTimedValue { transcriber.transcribe(samples, SPEECH_SAMPLE_RATE) }
                }
                mutableState.update {
                    if (result.value.isBlank()) it.copy(voiceMessage = "没有识别到文字，请再试一次")
                    else it.copy(
                        transcript = result.value,
                        voiceMessage = "转写完成 · ${result.duration.inWholeMilliseconds} 毫秒，可编辑后提交",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                showVoiceMessage("语音输入失败，请重试或使用文字")
            } catch (_: LinkageError) {
                showVoiceMessage("当前设备无法加载语音运行时，可以继续输入文字")
            } finally {
                recording = null
                mutableState.update { it.copy(voicePhase = VoicePhase.IDLE) }
            }
        }
        return true
    }

    fun stopRecording() {
        recording?.set(false)
    }

    fun cancelVoice() {
        stopRecording()
        voiceJob?.cancel()
    }

    fun showVoiceMessage(message: String) {
        mutableState.update { it.copy(voiceMessage = message) }
    }

    fun consumeTranscript() {
        mutableState.update { it.copy(transcript = null) }
    }

    private fun harnessFor(backend: IntentBackend) =
        if (backend == IntentBackend.LOCAL_MODEL) modelHarness else rulesHarness
}
