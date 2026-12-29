package com.rekapnet.app.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.rekapnet.app.MainActivity
import com.rekapnet.app.R
import com.rekapnet.app.RekapApp
import java.util.Calendar

const val REMINDER_CHANNEL_ID = "rekapnet_due_reminders"
private const val REQUEST_CODE = 2026

object ReminderScheduler {
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                REMINDER_CHANNEL_ID,
                "Pengingat Jatuh Tempo",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifikasi harian tagihan WiFi yang mendekati atau melewati jatuh tempo."
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun scheduleDaily(context: Context, timeHHmm: String, enabled: Boolean) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!enabled) {
            am.cancel(pi)
            return
        }

        val parts = timeHHmm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        // Inexact daily alarm is reliable across Android versions without triggering strict permission crashes.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    fun showNotification(context: Context, message: String) {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_rekapnet)
            .setContentTitle("Pengingat Tagihan WiFi")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(REQUEST_CODE, notif)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                val app = context.applicationContext as RekapApp
                val settings = app.bridge.getSettings()
                val anyEnabled = settings.reminderH3 || settings.reminderH0 || settings.reminderH1
                if (anyEnabled) {
                    val summary = app.bridge.getDueRemindersSummary()
                    if (summary.isNotBlank()) {
                        ReminderScheduler.showNotification(context, summary)
                    }
                }
                ReminderScheduler.scheduleDaily(context, settings.reminderTime, anyEnabled)
            } finally {
                pending.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pending = goAsync()
            Thread {
                try {
                    val app = context.applicationContext as RekapApp
                    val s = app.bridge.getSettings()
                    ReminderScheduler.scheduleDaily(context, s.reminderTime, s.reminderH3 || s.reminderH0 || s.reminderH1)
                } finally {
                    pending.finish()
                }
            }.start()
        }
    }
}
