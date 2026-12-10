package io.github.impostor343.cseroadmap

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.impostor343.cseroadmap.data.BytewiseLocalStore
import io.github.impostor343.cseroadmap.util.ReminderScheduler

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val settings = BytewiseLocalStore.getInstance(context).loadReminders()
            if (settings.enabled) {
                ReminderScheduler.scheduleOrCancel(context, settings)
            }
            return
        }

        val app = context.applicationContext as? BytewiseApp
        val state = app?.repository?.state?.value
        val nextDay = state?.nextIncompleteDay(1) ?: 1
        val title = state?.curriculum?.session(nextDay)?.title
        val msg = if (!title.isNullOrBlank()) {
            "Day $nextDay: $title"
        } else {
            "Keep your Bytewise streak alive — open today's session."
        }
        ReminderScheduler.showReminderNotification(context, "Time for Bytewise", msg)
    }
}
