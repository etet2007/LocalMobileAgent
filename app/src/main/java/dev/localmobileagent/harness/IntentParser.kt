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

class FakeIntentParser : IntentParser {
    override fun propose(input: String, availableActions: List<ActionDefinition>): ActionProposal {
        val action = availableActions.firstOrNull { it.id == CREATE_NOTE } ?: return ActionProposal.Unsupported
        val prefix = prefixes.firstOrNull(input::startsWith) ?: return ActionProposal.Unsupported
        val content = input.removePrefix(prefix).trimStart { it.isWhitespace() || it in "，,：:" }
        if (content.isBlank()) return ActionProposal.Clarify("想记下什么？")
        return ActionProposal.Call(action.id, mapOf(action.argument to content))
    }

    private val prefixes = listOf("帮我记一下", "记一下", "添加备忘", "新建备忘")
}
