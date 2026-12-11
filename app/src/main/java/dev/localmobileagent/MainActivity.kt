package dev.localmobileagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.localmobileagent.actions.androidNoteAction
import dev.localmobileagent.harness.FakeIntentParser
import dev.localmobileagent.ui.ActionsScreen
import dev.localmobileagent.ui.ActionsViewModel

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<ActionsViewModel> {
        viewModelFactory {
            initializer { ActionsViewModel(FakeIntentParser(), listOf(androidNoteAction(applicationContext))) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            ActionsScreen(state, viewModel::submit, viewModel::confirm, viewModel::cancelConfirmation)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshActions()
    }
}
