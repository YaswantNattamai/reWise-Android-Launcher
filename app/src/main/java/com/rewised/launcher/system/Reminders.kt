package com.rewised.launcher.system

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rewised.launcher.MainActivity
import com.rewised.launcher.R
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Dates
import com.rewised.launcher.data.Store
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Birthday and anniversary reminders. Once a day, at the hour chosen in Settings, an inexact
 * alarm wakes [ReminderReceiver], which posts a notification for each date that's today
 * (and, if wanted, tomorrow). No exact-alarm permission: a few minutes late is fine.
 */
object Reminders {
    const val CHANNEL = "dates"
    const val ACTION_FIRE = "com.rewised.launcher.REMIND"
    const val ACTION_OPEN_DATES = "com.rewised.launcher.OPEN_DATES"
    private const val PREFS = "reminders"
    private const val LAST_RUN = "lastRun"

    fun dataFile(ctx: Context) = File(ctx.filesDir, "rewised.json")

    fun canNotify(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun alarmIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 0,
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Sets (or clears) the next daily check, based on the saved data. */
    fun schedule(ctx: Context, data: AppData? = Store.read(dataFile(ctx))) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(ctx)
        am.cancel(pi)
        if (data == null) return
        val s = data.settings
        if (!s.dateReminders || data.dates.isEmpty()) return

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()
        val todayAt = now.toLocalDate().atTime(s.reminderHour, 0)
        val ranToday = prefs(ctx).getString(LAST_RUN, null) == now.toLocalDate().toString()
        val next = when {
            now.isBefore(todayAt) -> todayAt
            !ranToday -> now.plusSeconds(10) // missed today's (phone was off, or just set up)
            else -> todayAt.plusDays(1)
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(zone).toInstant().toEpochMilli(), pi)
    }

    /** Posts today's reminders once, then books tomorrow's check. */
    fun fire(ctx: Context) {
        val data = Store.read(dataFile(ctx))
        val today = LocalDate.now()
        val p = prefs(ctx)
        if (data != null && data.settings.dateReminders && p.getString(LAST_RUN, null) != today.toString()) {
            p.edit().putString(LAST_RUN, today.toString()).apply()
            if (canNotify(ctx)) post(ctx, data, today)
        }
        schedule(ctx, data)
    }

    private fun post(ctx: Context, data: AppData, today: LocalDate) {
        ensureChannel(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java).setAction(ACTION_OPEN_DATES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        data.dates.forEach { d ->
            val days = Dates.daysUntil(d, today)
            val tomorrow = days == 1L && data.settings.remindDayBefore
            if (days != 0L && !tomorrow) return@forEach
            val detail = listOfNotNull(Dates.kindLabel(d.kind), Dates.milestone(d, today)).joinToString(" · ")
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_date)
                .setContentTitle(if (days == 0L) "Today: ${d.name}" else "Tomorrow: ${d.name}")
                .setContentText(detail)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .build()
            try {
                nm.notify((d.id % Int.MAX_VALUE).toInt(), n)
            } catch (_: SecurityException) {
                // Notifications were turned off in the meantime.
            }
        }
    }

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Birthdays and anniversaries", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A reminder on the morning of your important dates"
                },
            )
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** The daily alarm, plus re-booking after a restart, an update or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Reminders.ACTION_FIRE -> Reminders.fire(ctx)
            else -> Reminders.schedule(ctx)
        }
    }
}
