package com.sleepshift.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.util.Calendar

object AlarmScheduler {
    private const val PREFS = "sleep_prefs"
    private const val KEY_ENABLED = "alarm_enabled"
    private const val KEY_HOUR = "alarm_hour"
    private const val KEY_MIN = "alarm_min"
    private const val KEY_WINDOW = "alarm_window"
    private const val KEY_SMART = "alarm_smart"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, false)

    fun getTime(ctx: Context): Pair<Int, Int> =
        prefs(ctx).getInt(KEY_HOUR, 6) to prefs(ctx).getInt(KEY_MIN, 30)

    fun getWindow(ctx: Context): Int = prefs(ctx).getInt(KEY_WINDOW, 30)

    fun isSmartEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SMART, true)

    fun setWindow(ctx: Context, minutes: Int) {
        prefs(ctx).edit().putInt(KEY_WINDOW, minutes).apply()
    }

    fun setSmartEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_SMART, enabled).apply()
    }

    fun setEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) schedule(ctx) else cancel(ctx)
    }

    fun setTime(ctx: Context, hour: Int, minute: Int) {
        prefs(ctx).edit().putInt(KEY_HOUR, hour).putInt(KEY_MIN, minute).apply()
        if (isEnabled(ctx)) schedule(ctx)
    }

    fun syncAlarmToDay(ctx: Context, day: CycleDay) {
        val (eh, em) = parseHourMin(day.alarmEnd)
        val win = windowMinutesBetween(day.alarmStart, day.alarmEnd)
        prefs(ctx).edit()
            .putInt(KEY_HOUR, eh)
            .putInt(KEY_MIN, em)
            .putInt(KEY_WINDOW, win)
            .apply()
        if (isEnabled(ctx)) schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val (h, m) = getTime(ctx)
        val window = getWindow(ctx)
        val smart = isSmartEnabled(ctx)

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val deadline = cal.timeInMillis

        val pi = pendingIntent(ctx)
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) return
        am.setAlarmClock(AlarmManager.AlarmClockInfo(deadline, pi), pi)

        if (smart && window > 0) {
            val startAt = (deadline - window * 60_000L)
                .coerceAtLeast(System.currentTimeMillis() + 2000L)
            val smartIntent = Intent(ctx, SmartAlarmStartReceiver::class.java).apply {
                putExtra("deadline", deadline)
            }
            val smartPi = PendingIntent.getBroadcast(
                ctx, 55, smartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(startAt, smartPi), smartPi)
        }
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(ctx))
        val smartIntent = Intent(ctx, SmartAlarmStartReceiver::class.java)
        val smartPi = PendingIntent.getBroadcast(
            ctx, 55, smartIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(smartPi)
    }

    fun scheduleReminders(ctx: Context, day: CycleDay, settings: AppSettings) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelReminders(ctx)
        if (!settings.remindersEnabled) return

        val bedCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, day.sleepStartHour)
            set(Calendar.MINUTE, day.sleepStartMin)
            set(Calendar.SECOND, 0)
            add(Calendar.MINUTE, -35)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        scheduleReminder(
            ctx, am, 101, "bedtime",
            "Скоро отбой",
            "Через 35 минут — окно сна. Уберите яркий экран и кофеин.",
            bedCal.timeInMillis
        )

        val cafCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, day.caffeineHour)
            set(Calendar.MINUTE, day.caffeineMin)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        scheduleReminder(
            ctx, am, 102, "caffeine",
            "Лимит кофеина",
            "Последний допустимый кофеин на сегодня — ${day.caffeineCutoff}.",
            cafCal.timeInMillis
        )

        if (day.napDurationMin > 0) {
            val napCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, day.napHour)
                set(Calendar.MINUTE, day.napMin)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            scheduleReminder(
                ctx, am, 103, "nap",
                "Окно дневного сна",
                day.nap,
                napCal.timeInMillis
            )
        }
    }

    private fun scheduleReminder(
        ctx: Context,
        am: AlarmManager,
        code: Int,
        type: String,
        title: String,
        text: String,
        at: Long
    ) {
        val intent = Intent(ctx, ReminderReceiver::class.java).apply {
            putExtra("type", type)
            putExtra("title", title)
            putExtra("text", text)
        }
        val pi = PendingIntent.getBroadcast(
            ctx, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancelReminders(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(101, 102, 103).forEach { code ->
            val pi = PendingIntent.getBroadcast(
                ctx, code, Intent(ctx, ReminderReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
    }

    private fun pendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            ctx, 42, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun rescheduleIfEnabled(ctx: Context) {
        if (isEnabled(ctx)) schedule(ctx)
        val store = SleepStore(ctx)
        val settings = store.loadSettings()
        val day = CYCLE[currentCycleIndex(settings)]
        scheduleReminders(ctx, day, settings)
    }

    fun openExactAlarmSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 31) {
            val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            i.data = Uri.parse("package:${ctx.packageName}")
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }
    }
}
