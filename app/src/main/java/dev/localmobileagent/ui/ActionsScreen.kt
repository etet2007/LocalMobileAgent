package dev.localmobileagent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.localmobileagent.harness.RunResult

private val ActionColors = lightColorScheme(
    primary = Color(0xFF254EA8),
    background = Color(0xFFF7F8FC),
    surface = Color.White,
    onSurface = Color(0xFF191F30),
    onSurfaceVariant = Color(0xFF495269),
    surfaceVariant = Color(0xFFEBEFF8),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionsScreen(
    state: ActionsUiState,
    submit: (String) -> Unit,
    confirm: () -> Unit,
    cancelConfirmation: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    MaterialTheme(colorScheme = ActionColors) {
        state.latestRun?.pendingAction?.let { pending ->
            AlertDialog(
                onDismissRequest = cancelConfirmation,
                title = { Text(pending.definition.label) },
                text = {
                    Text(
                        pending.argument,
                        modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                    )
                },
                confirmButton = { TextButton(onClick = confirm) { Text("继续") } },
                dismissButton = { TextButton(onClick = cancelConfirmation) { Text("取消") } },
            )
        }
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(insets)
                    .imePadding(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    Text(
                        "手机指令",
                        modifier = Modifier.contentWidth().semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge,
                    )
                }
                item {
                    Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("文字指令") },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !state.running,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("记一下周五带样机", "记一下", "帮我给小李发消息").forEach { example ->
                                AssistChip(
                                    onClick = { input = example },
                                    label = { Text(example) },
                                    enabled = !state.running,
                                )
                            }
                        }
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                submit(input)
                            },
                            enabled = input.isNotBlank() && !state.running,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.running) "正在运行" else "运行指令")
                        }
                    }
                }
                item { LatestRun(state.latestRun, state.running) }
                item {
                    Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("支持的动作")
                        state.actions.forEach { action ->
                            val status = if (action.available) "可用" else "当前设备不可用"
                            Text("${action.label} · $status")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LatestRun(result: RunResult?, running: Boolean) {
    Card(
        modifier = Modifier.contentWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("本次运行")
            Text("文字解析 · 假模型", style = MaterialTheme.typography.labelMedium)
            if (result == null) {
                Text(if (running) "正在运行" else "等待文字指令")
            } else {
                result.events.forEachIndexed { index, event ->
                    if (index > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            event.stage.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(event.message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

private fun Modifier.contentWidth() = widthIn(max = 560.dp).fillMaxWidth()
