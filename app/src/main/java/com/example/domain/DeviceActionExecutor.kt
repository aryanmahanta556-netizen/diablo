package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import com.example.platform.DiabloNotificationListener

data class ActionExecutionResult(
    val success: Boolean,
    val message: String
)

object DeviceActionExecutor {

    fun execute(context: Context, action: DeviceActionRequest): ActionExecutionResult {
        return try {
            when (action) {
                is DeviceActionRequest.OpenApp -> launchAppByName(context, action.appName)
                is DeviceActionRequest.OpenDialer -> {
                    val cleanNum = action.phoneNumber.trim()
                    val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", cleanNum, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    val who = if (action.contactName.isNotBlank()) "${action.contactName} ($cleanNum)" else cleanNum
                    ActionExecutionResult(true, "Opened dialler with $who.")
                }
                is DeviceActionRequest.CallContact -> ActionExecutionResult(
                    false,
                    "Contact lookup must be executed through AssistantViewModel with Contacts permission."
                )
                is DeviceActionRequest.DraftSms -> {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", action.phoneNumber.trim(), null))
                        .putExtra("sms_body", action.message)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult(true, "Prepared SMS draft. Review and tap send in your messaging app.")
                }
                is DeviceActionRequest.DraftEmail -> {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", action.recipient.trim(), null))
                        .putExtra(Intent.EXTRA_SUBJECT, action.subject)
                        .putExtra(Intent.EXTRA_TEXT, action.body)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult(true, "Prepared email draft in your email app.")
                }
                is DeviceActionRequest.SetAlarm -> {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                        .putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, action.label.ifBlank { "DIABLO Alarm" })
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult(true, "Sent alarm (%02d:%02d) to Clock app.".format(action.hour, action.minute))
                }
                is DeviceActionRequest.SetTimer -> {
                    val intent = Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, action.label.ifBlank { "DIABLO Timer" })
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult(true, "Sent ${action.seconds}s timer to Clock app.")
                }
                is DeviceActionRequest.Navigate -> {
                    val encoded = Uri.encode(action.destination)
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult(true, "Opened maps navigation to ${action.destination}.")
                }
                is DeviceActionRequest.WebSearch -> {
                    val url = "https://www.google.com/search?q=${Uri.encode(action.query)}"
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult(true, "Opened web search for \"${action.query}\".")
                }
                is DeviceActionRequest.ReadNotifications -> {
                    if (!DiabloNotificationListener.isPermissionGranted(context)) {
                        ActionExecutionResult(
                            false,
                            "Notification Access is not enabled. Enable it in Settings → Notification Reader to read notifications."
                        )
                    } else {
                        val items = DiabloNotificationListener.recentNotifications.value
                        if (items.isEmpty()) {
                            ActionExecutionResult(true, "No recent notifications captured yet.")
                        } else {
                            val summary = items.take(5).joinToString("\n") { "• ${it.appName}: ${it.title} — ${it.text}" }
                            ActionExecutionResult(true, "Recent notifications:\n$summary")
                        }
                    }
                }
                is DeviceActionRequest.SearchMemories,
                is DeviceActionRequest.SaveMemory,
                is DeviceActionRequest.DeleteMemory -> ActionExecutionResult(
                    false,
                    "Memory vault actions must be executed through DiabloRepository."
                )
                is DeviceActionRequest.GenerateDocument -> ActionExecutionResult(
                    false,
                    "Document generation must be executed through DiabloRepository."
                )
                is DeviceActionRequest.DeclareTaskPlan -> ActionExecutionResult(
                    false,
                    "Task plans must be executed through AssistantViewModel."
                )
            }
        } catch (e: Exception) {
            ActionExecutionResult(false, "Unable to complete action: ${e.localizedMessage ?: "No matching app found."}")
        }
    }

    private fun launchAppByName(context: Context, appName: String): ActionExecutionResult {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val target = appName.trim().lowercase()
        val match = apps.firstOrNull { info ->
            info.loadLabel(pm).toString().lowercase() == target
        } ?: apps.firstOrNull { info ->
            info.loadLabel(pm).toString().lowercase().contains(target)
        }
        return if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                ActionExecutionResult(true, "Launched ${match.loadLabel(pm)}.")
            } else {
                ActionExecutionResult(false, "Cannot launch ${match.loadLabel(pm)}.")
            }
        } else {
            ActionExecutionResult(false, "No installed app matching \"$appName\" was found.")
        }
    }
}
