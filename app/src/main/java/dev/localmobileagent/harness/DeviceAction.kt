package dev.localmobileagent.harness

data class ActionDefinition(
    val id: String,
    val label: String,
    val argument: String,
    val argumentLabel: String,
)

data class RegisteredAction(
    val definition: ActionDefinition,
    val isAvailable: () -> Boolean,
    val execute: (String) -> ActionResult,
)

sealed class ActionResult(val message: String) {
    class HandedOff(message: String) : ActionResult(message)
    data object Unavailable : ActionResult("当前设备没有兼容的应用")
    data object Failed : ActionResult("打开应用失败")
}
