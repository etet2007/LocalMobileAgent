package dev.localmobileagent.actions

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import dev.localmobileagent.harness.ActionDefinition
import dev.localmobileagent.harness.ActionResult
import dev.localmobileagent.harness.DIAL_NUMBER
import dev.localmobileagent.harness.OPEN_APP
import dev.localmobileagent.harness.RegisteredAction

private val phoneNumberFormat = Regex("""\+?[0-9(][0-9() -]*""")
private val phoneNumberSeparators = Regex("""[() -]""")
private val dialableNumber = Regex("""\+?[0-9]{1,15}""")

internal fun normalizeDialNumber(input: String): String? {
    if (!phoneNumberFormat.matches(input)) return null
    return input.replace(phoneNumberSeparators, "").takeIf(dialableNumber::matches)
}

fun androidDialAction(context: Context): RegisteredAction {
    val appContext = context.applicationContext
    fun dialIntent(number: String) = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
    fun canDial(intent: Intent) =
        appContext.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null

    val invalidNumber = "请输入电话号码，可包含国际区号、空格、括号和连字符"
    return RegisteredAction(
        definition = ActionDefinition(DIAL_NUMBER, "打开系统拨号盘", "number", "电话号码"),
        isAvailable = { canDial(dialIntent("0")) },
        validateArgument = { input -> if (normalizeDialNumber(input) == null) invalidNumber else null },
        execute = { input ->
            val number = normalizeDialNumber(input)
            if (number == null) {
                ActionResult.UnresolvedTarget(invalidNumber)
            } else {
                val intent = dialIntent(number)
                if (canDial(intent)) {
                    appContext.launch(intent, "已交给系统拨号盘，请在拨号盘确认拨出")
                } else {
                    ActionResult.Unavailable
                }
            }
        },
    )
}

fun androidOpenAppAction(context: Context): RegisteredAction {
    val appContext = context.applicationContext
    val packageManager = appContext.packageManager
    fun launchableActivities() = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        0,
    ).filter { it.activityInfo.exported && it.activityInfo.packageName != appContext.packageName }

    return RegisteredAction(
        definition = ActionDefinition(OPEN_APP, "打开应用", "appName", "应用名称"),
        isAvailable = { launchableActivities().isNotEmpty() },
        execute = { name ->
            val matches = launchableActivities()
                .filter { it.loadLabel(packageManager).toString().equals(name, ignoreCase = true) }
                .distinctBy { it.activityInfo.packageName }
            when (matches.size) {
                0 -> ActionResult.UnresolvedTarget("找不到「$name」，请使用桌面上显示的应用名称")
                1 -> {
                    val activity = matches.single().activityInfo
                    val intent = Intent.makeMainActivity(ComponentName(activity.packageName, activity.name))
                    appContext.launch(intent, "已向系统发出打开「$name」的请求")
                }
                else -> ActionResult.UnresolvedTarget("有多个名为「$name」的应用，请从桌面选择")
            }
        },
    )
}

private fun Context.launch(intent: Intent, message: String): ActionResult =
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ActionResult.HandedOff(message)
    } catch (_: ActivityNotFoundException) {
        ActionResult.Unavailable
    } catch (_: SecurityException) {
        ActionResult.Failed
    }
