package dev.localmobileagent.harness

import dev.localmobileagent.actions.normalizeDialNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionHarnessTest {
    private val handled = mutableListOf<String>()
    private val note = ActionDefinition(CREATE_NOTE, "交给系统便签", "content", "备忘正文")
    private val handedOff = ActionResult.HandedOff("已发起便签交接，保存结果待确认")
    private val action = RegisteredAction(note, { true }) { content ->
        handled += content
        handedOff
    }

    @Test
    fun advertisesTheRegisteredActionAndOnlyPassesValidatedContentAfterConfirmation() {
        val fakeParser = FakeIntentParser()
        val parser = IntentParser { input, actions ->
            assertEquals(listOf(note), actions)
            fakeParser.propose(input, actions)
        }
        val harness = ActionHarness(parser, listOf(action))

        val prepared = harness.prepare("记一下周五带样机")
        assertEquals(RunEvent(Stage.EXECUTION, "等待你确认"), prepared.events.last())
        assertEquals(emptyList<String>(), handled)

        val result = harness.confirm(prepared)
        assertEquals(listOf("周五带样机"), handled)
        assertEquals(handedOff.message, result.events.last().message)
        assertNull(result.pendingAction)
    }

    @Test
    fun asksForMissingContentWithoutExecuting() {
        val harness = ActionHarness(FakeIntentParser(), listOf(action))
        val result = harness.prepare("记一下")

        assertEquals("想记下什么？", result.events.first().message)
        assertNotExecutable(harness, result)
    }

    @Test
    fun rejectsUnsupportedRequestsWithoutExecuting() {
        val harness = ActionHarness(FakeIntentParser(), listOf(action))
        val result = harness.prepare("帮我给小李发消息")

        assertEquals("这条指令暂不支持", result.events.first().message)
        assertNotExecutable(harness, result)
    }

    @Test
    fun onlyExecutesRegisteredActions() {
        val parser = IntentParser { _, _ -> ActionProposal.Call("send_message", mapOf("content" to "测试")) }
        val harness = ActionHarness(parser, listOf(action))
        val result = harness.prepare("测试")

        assertEquals("未知动作，已拦截", result.events[1].message)
        assertNotExecutable(harness, result)
    }

    @Test
    fun rejectsInvalidArgumentsBeforeConfirmation() {
        val invalidArguments = listOf(
            emptyMap(),
            mapOf("content" to 1),
            mapOf("content" to " "),
            mapOf("content" to "周五带样机", "extra" to true),
        )
        for (arguments in invalidArguments) {
            val parser = IntentParser { _, _ -> ActionProposal.Call(CREATE_NOTE, arguments) }
            val harness = ActionHarness(parser, listOf(action))
            val result = harness.prepare("测试")

            assertEquals("备忘正文必须是非空文本", result.events[1].message)
            assertNotExecutable(harness, result)
        }
    }

    @Test
    fun cancellationDiscardsThePreparedAction() {
        val harness = ActionHarness(FakeIntentParser(), listOf(action))
        val result = harness.cancel(harness.prepare("记一下周五带样机"))

        assertEquals(RunEvent(Stage.EXECUTION, "已取消"), result.events.last())
        assertNotExecutable(harness, result)
    }

    @Test
    fun unavailableTargetIsReportedWithoutClaimingAHandOff() {
        val unavailable = RegisteredAction(note, { false }) { ActionResult.Unavailable }
        val harness = ActionHarness(FakeIntentParser(), listOf(unavailable))

        val result = harness.confirm(harness.prepare("记一下周五带样机"))

        assertEquals(ActionResult.Unavailable.message, result.events.last().message)
        assertNull(result.pendingAction)
    }

    @Test
    fun routesRegisteredPhoneActionsAndWaitsForConfirmation() {
        val dial = ActionDefinition(DIAL_NUMBER, "打开系统拨号盘", "number", "电话号码")
        val openApp = ActionDefinition(OPEN_APP, "打开应用", "appName", "应用名称")
        val launched = mutableListOf<Pair<String, String>>()
        val actions = listOf(dial, openApp).map { definition ->
            RegisteredAction(definition, { true }) { argument ->
                launched += definition.id to argument
                handedOff
            }
        }
        val harness = ActionHarness(FakeIntentParser(), listOf(action) + actions)

        val dialing = harness.prepare("拨打 +1 (202) 555-0100")
        val opening = harness.prepare("帮我打开 设置")
        assertEquals(dial, dialing.pendingAction?.definition)
        assertEquals(openApp, opening.pendingAction?.definition)
        assertEquals(emptyList<Pair<String, String>>(), launched)

        harness.confirm(dialing)
        harness.confirm(harness.cancel(opening))
        harness.confirm(opening)
        assertEquals(listOf(DIAL_NUMBER to "+1 (202) 555-0100", OPEN_APP to "设置"), launched)
    }

    @Test
    fun asksForMissingPhoneActionArguments() {
        val dial = RegisteredAction(ActionDefinition(DIAL_NUMBER, "拨号", "number", "电话号码"), { true }) {
            error("A missing phone number must not be dialed")
        }
        val openApp = RegisteredAction(ActionDefinition(OPEN_APP, "打开应用", "appName", "应用名称"), { true }) {
            error("A missing app name must not be launched")
        }
        val harness = ActionHarness(FakeIntentParser(), listOf(dial, openApp))

        assertEquals("要拨哪个号码？", harness.prepare("拨打").events.first().message)
        assertEquals("要打开哪个应用？", harness.prepare("打开").events.first().message)
    }

    @Test
    fun rejectsNonPhoneNumbersEvenWhenProposedByTheParser() {
        val dial = RegisteredAction(
            ActionDefinition(DIAL_NUMBER, "打开系统拨号盘", "number", "电话号码"),
            isAvailable = { true },
            validateArgument = { if (normalizeDialNumber(it) == null) "请输入电话号码" else null },
        ) { error("An invalid number must not be dialed") }

        for (invalid in listOf("小李", "*#06#", "tel:2025550100", "2025550100;123", "1234567890123456")) {
            val parser = IntentParser { _, _ -> ActionProposal.Call(DIAL_NUMBER, mapOf("number" to invalid)) }
            val harness = ActionHarness(parser, listOf(dial))
            val result = harness.prepare("拨打号码")
            assertEquals("请输入电话号码", result.events[1].message)
            assertNotExecutable(harness, result)
        }
        assertEquals("+12025550100", normalizeDialNumber("+1 (202) 555-0100"))
        assertEquals("01055550100", normalizeDialNumber("(010) 5555-0100"))
    }

    private fun assertNotExecutable(harness: ActionHarness, result: RunResult) {
        assertNull(result.pendingAction)
        assertEquals(result, harness.confirm(result))
        assertEquals(emptyList<String>(), handled)
    }
}
