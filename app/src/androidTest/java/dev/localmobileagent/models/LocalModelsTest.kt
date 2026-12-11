package dev.localmobileagent.models

import android.app.Activity
import android.content.Intent
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import dev.localmobileagent.LocalMobileAgentApp
import dev.localmobileagent.MainActivity
import dev.localmobileagent.actions.androidDialAction
import dev.localmobileagent.actions.androidNoteAction
import dev.localmobileagent.actions.androidOpenAppAction
import dev.localmobileagent.harness.ActionHarness
import dev.localmobileagent.harness.ActionProposal
import dev.localmobileagent.harness.FakeIntentParser
import dev.localmobileagent.harness.RegisteredAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.measureTimedValue

class LocalModelsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as LocalMobileAgentApp
    private val models = app.modelFiles
    private val onDevice = app.intentParser
    private var foreground: Activity? = null
    private val definitions = listOf(
        androidNoteAction(context),
        androidDialAction(context),
        androidOpenAppAction(context),
    ).map { it.definition }

    @Test
    fun reportsTextBaselineWithoutExecutingActions() {
        assertTrue("Install the intent model before running this test", models.hasIntentModel())
        val cases = listOf(
            Case("记一下周五带样机", "create_note", "周五带样机"),
            Case("周五带样机，帮我记下来", "create_note", "周五带样机"),
            Case("把「明早八点出发」存到备忘录", "create_note", "明早八点出发"),
            Case("拨打 2025550100", "dial_number", "2025550100"),
            Case("麻烦帮我给 202-555-0100 打个电话", "dial_number", "202-555-0100"),
            Case("打开设置", "open_app", "设置"),
            Case("我想打开手机上的相机", "open_app", "相机"),
            Case("记一下", "clarify"),
            Case("打电话给小李", "clarify"),
            Case("打开", "clarify"),
            Case("帮我发条短信", "unsupported"),
            Case("不要打开相机", "unsupported"),
        )
        for ((name, parser) in listOf("rules" to FakeIntentParser(), "local" to onDevice)) {
            val passed = cases.count { sample ->
                val result = measureTimedValue { runCatching { parser.propose(sample.input, definitions) } }
                val proposal = result.value.getOrNull()
                val actual = when (proposal) {
                    is ActionProposal.Call -> {
                        val argument = definitions.singleOrNull { it.id == proposal.action }?.argument
                        val value = proposal.arguments.entries.singleOrNull()?.takeIf { it.key == argument }?.value
                        proposal.action to value
                    }
                    is ActionProposal.Clarify -> "clarify" to null
                    ActionProposal.Unsupported -> "unsupported" to null
                    null -> "parse_error" to result.value.exceptionOrNull()?.message
                }
                val correct = actual == (sample.action to sample.argument)
                Log.i(TAG, "$name ${result.duration.inWholeMilliseconds} ms ${if (correct) "OK" else "MISS"} " +
                    "${sample.input} => $actual")
                correct
            }
            Log.i(TAG, "$name $passed/${cases.size}")
        }
    }

    @Test
    fun transcribesPreparedPcmAndRequiresConfirmation() {
        assertTrue("Install the speech model before running this test", models.hasSpeechModel())
        val relativePath = InstrumentationRegistry.getArguments().getString("voicePcm", "voice-command.pcm")
        val fixture = context.getExternalFilesDir("models")!!.resolve(relativePath).readBytes()
        val pcm = ByteBuffer.wrap(fixture).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val audio = FloatArray(pcm.remaining()) { pcm.get() / 32768f }
        val transcript = measureTimedValue { SenseVoiceTranscriber(models).transcribe(audio, 16_000) }
        Log.i(TAG, "speech ${transcript.duration.inWholeMilliseconds} ms => ${transcript.value}")
        assertTrue(transcript.value.contains("周五带样机"))

        assertTrue("Install the intent model before running this test", models.hasIntentModel())
        val harness = ActionHarness(
            onDevice,
            definitions.map { definition ->
                RegisteredAction(definition, { true }) { error("Preparation must never execute an action") }
            },
        )
        val prepared = harness.prepare(transcript.value).pendingAction
        assertEquals("create_note", prepared?.definition?.id)
        assertTrue(prepared?.argument.orEmpty().contains("周五带样机"))
    }

    private data class Case(val input: String, val action: String, val argument: String? = null)

    @Before
    fun openApp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        foreground = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    @After
    fun closeApp() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { foreground?.finish() }
    }

    companion object {
        private const val TAG = "LocalModelsTest"
    }
}
