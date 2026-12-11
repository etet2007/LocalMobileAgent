package dev.localmobileagent.harness

import java.util.concurrent.CancellationException

data class RunEvent(val stage: Stage, val message: String)

enum class Stage(val label: String) {
    PROPOSAL("意图提案"),
    VALIDATION("动作校验"),
    EXECUTION("动作执行"),
}

class PendingAction internal constructor(
    val definition: ActionDefinition,
    val argument: String,
)

data class RunResult(val events: List<RunEvent>, val pendingAction: PendingAction? = null)

class ActionHarness(private val parser: IntentParser, actions: List<RegisteredAction>) {
    private val actionsById = actions.associateBy { it.definition.id }
    private val definitions = actions.map { it.definition }

    init {
        require(actionsById.size == actions.size) { "Duplicate action ID" }
    }

    fun prepare(input: String): RunResult {
        val proposal = try {
            parser.propose(input.trim(), definitions)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return stopped("意图解析失败", "未校验")
        }

        return when (proposal) {
            is ActionProposal.Clarify -> stopped(proposal.question, "缺少必要信息")
            ActionProposal.Unsupported -> stopped("这条指令暂不支持", "未收到可执行动作")
            is ActionProposal.Call -> validate(proposal)
        }
    }

    fun confirm(run: RunResult): RunResult {
        val pending = run.pendingAction ?: return run
        val action = actionsById.getValue(pending.definition.id)
        return finish(run, action.execute(pending.argument).message)
    }

    fun cancel(run: RunResult): RunResult =
        if (run.pendingAction == null) run else finish(run, "已取消")

    private fun finish(run: RunResult, message: String) =
        RunResult(run.events.dropLast(1) + RunEvent(Stage.EXECUTION, message))

    private fun validate(proposal: ActionProposal.Call): RunResult {
        val action = actionsById[proposal.action]
            ?: return stopped("收到动作提案", "未知动作，已拦截")
        val definition = action.definition
        val argument = (proposal.arguments[definition.argument] as? String)?.trim()
        if (proposal.arguments.keys != setOf(definition.argument) || argument.isNullOrEmpty()) {
            return stopped(definition.label, "${definition.argumentLabel}必须是非空文本")
        }
        action.validateArgument(argument)?.let { return stopped(definition.label, it) }

        return RunResult(
            listOf(
                RunEvent(Stage.PROPOSAL, definition.label),
                RunEvent(Stage.VALIDATION, "通过"),
                RunEvent(Stage.EXECUTION, "等待你确认"),
            ),
            PendingAction(definition, argument),
        )
    }

    private fun stopped(proposal: String, validation: String) = RunResult(
        listOf(
            RunEvent(Stage.PROPOSAL, proposal),
            RunEvent(Stage.VALIDATION, validation),
            RunEvent(Stage.EXECUTION, "未执行"),
        ),
    )
}
