package dev.localmobileagent.models

import dev.localmobileagent.harness.ActionProposal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LiteRtIntentParserTest {
    @Test
    fun decodesEachProposalShape() {
        assertEquals(
            ActionProposal.Call("create_note", mapOf("content" to "周五带样机")),
            parseIntentResponse("""{"action":"create_note","arguments":{"content":"周五带样机"}}"""),
        )
        assertEquals(ActionProposal.Clarify("想记下什么？"), parseIntentResponse("""{"question":"想记下什么？"}"""))
        assertEquals(ActionProposal.Unsupported, parseIntentResponse("""{"unsupported":true}"""))
    }

    @Test
    fun rejectsAmbiguousShapeAndNonTextArguments() {
        val invalid = listOf(
            """{"action":"dial_number","arguments":{"number":2025550100}}""",
            """{"action":"create_note","arguments":{"content":"周五带样机"},"unsupported":true}""",
            """{"unsupported":"true"}""",
            """{"question":""}""",
            """{"unsupported":true}{"unsupported":false}""",
        )
        invalid.forEach { response ->
            assertThrows(RuntimeException::class.java) { parseIntentResponse(response) }
        }
    }
}
