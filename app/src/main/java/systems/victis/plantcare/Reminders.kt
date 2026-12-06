package systems.victis.plantcare

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * One gentle reminder a day, at the time the person picks, listing everything that needs care.
 * Uses an ordinary alarm (no exact-alarm permission, no wake lock, no service running in the background).
 */
object Reminders {
    const val CHANNEL = "care"
    private const val NOTE_ID = 1

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Plant care", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "One reminder a day when plants need water or care"
            })
        }
    }

    /** The next time the daily reminder should come, after [now]. */
    fun nextTime(now: ZonedDateTime, hour: Int, minute: Int): ZonedDateTime {
        var t = now.with(LocalTime.of(hour, minute)).withSecond(0).withNano(0)
        if (!t.isAfter(now)) t = t.plusDays(1)
        return t
    }

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, 0, Intent(ctx, ReminderReceiver::class.java).setAction("systems.victis.plantcare.REMIND"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(ctx: Context) {
        val s = Store.settings(ctx)
        val at = nextTime(ZonedDateTime.now(ZoneId.systemDefault()), s.remindHour, s.remindMinute)
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), pending(ctx))
    }

    fun allowed(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    fun awayToday(s: Settings, today: Long): Boolean =
        s.quietOnTrip && s.tripFrom != null && s.tripTo != null && today in s.tripFrom..s.tripTo

    /** The words of today's reminder, or null when nothing needs doing. */
    fun summary(jobs: List<Job>): Pair<String, String>? {
        if (jobs.isEmpty()) return null
        val plants = jobs.map { it.plant.id }.distinct().size
        val title = if (plants == 1) "1 plant needs care today" else "$plants plants need care today"
        val body = jobs.groupBy { it.care }.entries.sortedBy { it.key.ordinal }
            .joinToString(". ") { (care, js) -> care.label + ": " + js.joinToString(", ") { it.plant.name } }
        return title to body
    }

    /** Posts today's reminder. [test] posts even when nothing is due or it already came today. Returns what it said. */
    fun notifyNow(ctx: Context, test: Boolean = false): String? {
        val today = Store.today()
        val s = Store.settings(ctx)
        if (!test) {
            if (awayToday(s, today)) return null
            if (Store.long(ctx, "notifiedDay") == today) return null
        }
        val sum = summary(Schedule.dueNow(Store.plants(ctx), today, s))
            ?: if (test) ("Test reminder" to "Nothing needs care today. This is how reminders will look.") else return null
        if (!allowed(ctx)) return null
        channel(ctx)
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_leaf)
            .setContentTitle(sum.first)
            .setContentText(sum.second)
            .setStyle(Notification.BigTextStyle().bigText(sum.second))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(NOTE_ID, n)
        if (!test) Store.setLong(ctx, "notifiedDay", today)
        return sum.first
    }

    fun clear(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID)
    }
}

/** The daily alarm: post the reminder, then set tomorrow's. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        try { Reminders.notifyNow(ctx) } finally { Reminders.schedule(ctx) }
    }
}

/** Alarms are forgotten when the phone restarts, the app updates, or the clock or time zone changes: set it again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Reminders.schedule(ctx)
        }
    }
}
