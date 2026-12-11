package dev.localmobileagent.actions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dev.localmobileagent.harness.ActionDefinition
import dev.localmobileagent.harness.ActionResult
import dev.localmobileagent.harness.CREATE_NOTE
import dev.localmobileagent.harness.RegisteredAction

private const val COLOR_OS_NOTES = "com.coloros.note"
private const val CREATE_NOTE_WITH_TEXT = "com.google.android.gms.actions.CREATE_NOTE"
private const val NOTE_TEXT = "com.google.android.gms.actions.extra.TEXT"

fun androidNoteAction(context: Context): RegisteredAction {
    val appContext = context.applicationContext

    fun targets(content: String) = listOf(
        Intent(Intent.ACTION_SEND)
            .setPackage(COLOR_OS_NOTES)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, content),
        Intent(CREATE_NOTE_WITH_TEXT)
            .setType("text/plain")
            .putExtra(NOTE_TEXT, content),
    )

    fun matchingTargets(content: String) = targets(content).filter { intent ->
        appContext.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
    }

    fun handOff(content: String): ActionResult {
        for (intent in matchingTargets(content)) {
            try {
                appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return ActionResult.HandedOff("已发起便签交接，保存结果待确认")
            } catch (_: ActivityNotFoundException) {
                // The receiving app can disappear between resolution and launch.
            } catch (_: SecurityException) {
                return ActionResult.Failed
            }
        }
        return ActionResult.Unavailable
    }

    return RegisteredAction(
        definition = ActionDefinition(CREATE_NOTE, "交给系统便签", "content", "备忘正文"),
        isAvailable = { matchingTargets("").isNotEmpty() },
        execute = ::handOff,
    )
}
