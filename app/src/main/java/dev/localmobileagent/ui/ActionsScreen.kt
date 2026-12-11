package dev.localmobileagent.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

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
internal fun ActionsScreen(state: ActionsUiState, viewModel: ActionsViewModel) {
    var input by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val canEdit = !state.running && state.voicePhase == VoicePhase.IDLE
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.showVoiceMessage(if (granted) "已允许麦克风，请按住说话" else "麦克风未授权，可以继续输入文字")
    }
    val beginRecording = {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            focusManager.clearFocus()
            viewModel.startRecording()
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            false
        }
    }
    LaunchedEffect(state.transcript) {
        state.transcript?.let {
            input = it
            viewModel.consumeTranscript()
        }
    }

    MaterialTheme(colorScheme = ActionColors) {
        state.latestRun?.pendingAction?.let { pending ->
            AlertDialog(
                onDismissRequest = viewModel::cancelConfirmation,
                title = { Text(pending.definition.label) },
                text = {
                    Text(
                        pending.argument,
                        modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                    )
                },
                confirmButton = { TextButton(onClick = viewModel::confirm) { Text("继续") } },
                dismissButton = { TextButton(onClick = viewModel::cancelConfirmation) { Text("取消") } },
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
                            enabled = canEdit,
                        )
                        VoiceInput(state, beginRecording, viewModel::stopRecording, viewModel::cancelVoice)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("记一下周五带样机", "拨打 202-555-0100", "打开设置").forEach { example ->
                                AssistChip(
                                    onClick = { input = example },
                                    label = { Text(example) },
                                    enabled = canEdit,
                                )
                            }
                        }
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.submit(input)
                            },
                            enabled = input.isNotBlank() && canEdit,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.running) "正在运行" else "运行指令")
                        }
                    }
                }
                item { LatestRun(state) }
                item {
                    Column(Modifier.contentWidth()) {
                        SectionTitle("意图解析")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IntentBackend.entries.forEach { backend ->
                                FilterChip(
                                    selected = backend == state.backend,
                                    onClick = { viewModel.selectBackend(backend) },
                                    label = { Text(backend.label) },
                                    enabled = canEdit && (backend == IntentBackend.RULES || state.intentModelInstalled),
                                )
                            }
                        }
                        if (!state.intentModelInstalled) Text("端侧意图模型尚未安装")
                    }
                }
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
private fun VoiceInput(state: ActionsUiState, start: () -> Boolean, stop: () -> Unit, cancel: () -> Unit) {
    val enabled = state.speechModelInstalled && !state.running && state.voicePhase != VoicePhase.TRANSCRIBING
    val currentStart by rememberUpdatedState(start)
    val currentStop by rememberUpdatedState(stop)
    val currentCancel by rememberUpdatedState(cancel)
    val canStart by rememberUpdatedState(enabled && state.voicePhase == VoicePhase.IDLE)
    val label = when (state.voicePhase) {
        VoicePhase.IDLE -> "按住说话"
        VoicePhase.RECORDING -> "正在录音 · 松开转写"
        VoicePhase.TRANSCRIBING -> "正在转写"
    }
    Surface(
        modifier = Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (enabled) {
                    onClick(if (state.voicePhase == VoicePhase.RECORDING) "停止录音" else "开始录音") {
                        if (state.voicePhase == VoicePhase.RECORDING) {
                            stop()
                            true
                        } else start()
                    }
                } else disabled()
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (canStart && currentStart()) {
                        if (tryAwaitRelease()) currentStop() else currentCancel()
                    }
                })
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val message = if (state.speechModelInstalled) state.voiceMessage else "离线语音模型尚未安装"
    if (message != null) {
        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LatestRun(state: ActionsUiState) {
    val result = state.latestRun
    Card(
        modifier = Modifier.contentWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("本次运行")
            val source = state.lastRunBackend ?: state.backend
            val duration = state.intentMillis?.let { " · $it 毫秒" }.orEmpty()
            Text("${source.label}$duration", style = MaterialTheme.typography.labelMedium)
            if (result == null) {
                Text(if (state.running) "正在解析" else "等待文字指令")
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
