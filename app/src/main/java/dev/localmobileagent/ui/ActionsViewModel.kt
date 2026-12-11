package dev.localmobileagent.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.localmobileagent.harness.ActionHarness
import dev.localmobileagent.harness.IntentParser
import dev.localmobileagent.harness.RegisteredAction
import dev.localmobileagent.harness.RunResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ActionAvailability(val label: String, val available: Boolean)

data class ActionsUiState(
    val actions: List<ActionAvailability> = emptyList(),
    val latestRun: RunResult? = null,
    val running: Boolean = false,
)

class ActionsViewModel(parser: IntentParser, private val actions: List<RegisteredAction>) : ViewModel() {
    private val harness = ActionHarness(parser, actions)
    private val mutableState = MutableStateFlow(ActionsUiState())
    val state = mutableState.asStateFlow()

    fun refreshActions() {
        val availability = actions.map { ActionAvailability(it.definition.label, it.isAvailable()) }
        mutableState.update { it.copy(actions = availability) }
    }

    fun submit(input: String) {
        if (input.isBlank() || mutableState.value.running) return
        mutableState.update { it.copy(running = true, latestRun = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { harness.prepare(input) }
            mutableState.update { it.copy(running = false, latestRun = result) }
        }
    }

    fun confirm() {
        val run = mutableState.value.latestRun ?: return
        val result = harness.confirm(run)
        mutableState.update { it.copy(latestRun = result) }
        refreshActions()
    }

    fun cancelConfirmation() {
        mutableState.update {
            val run = it.latestRun ?: return@update it
            if (run.pendingAction == null) return@update it
            it.copy(latestRun = harness.cancel(run))
        }
    }
}
