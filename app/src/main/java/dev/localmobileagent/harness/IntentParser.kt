package dev.localmobileagent.harness

fun interface IntentParser {
    fun propose(input: String, availableActions: List<ActionDefinition>): ActionProposal
}

sealed interface ActionProposal {
    data class Call(val action: String, val arguments: Map<String, Any?>) : ActionProposal
    data class Clarify(val question: String) : ActionProposal
    data object Unsupported : ActionProposal
}

internal const val CREATE_NOTE = "create_note"
internal const val DIAL_NUMBER = "dial_number"
internal const val OPEN_APP = "open_app"

class FakeIntentParser : IntentParser {
    override fun propose(input: String, availableActions: List<ActionDefinition>): ActionProposal {
        val command = commands.firstOrNull { command -> command.prefixes.any(input::startsWith) }
            ?: return ActionProposal.Unsupported
        val action = availableActions.firstOrNull { it.id == command.actionId }
            ?: return ActionProposal.Unsupported
        val prefix = command.prefixes.first(input::startsWith)
        val argument = input.removePrefix(prefix).trimStart { it.isWhitespace() || it in "，,：:" }
        if (argument.isBlank()) return ActionProposal.Clarify(command.question)
        return ActionProposal.Call(action.id, mapOf(action.argument to argument))
    }

    private class Command(val actionId: String, val question: String, vararg val prefixes: String)

    private val commands = listOf(
        Command(CREATE_NOTE, "想记下什么？", "帮我记一下", "记一下", "添加备忘", "新建备忘"),
        Command(DIAL_NUMBER, "要拨哪个号码？", "帮我拨打", "拨打", "拨号", "打电话给"),
        Command(OPEN_APP, "要打开哪个应用？", "帮我打开", "打开"),
    )
}
