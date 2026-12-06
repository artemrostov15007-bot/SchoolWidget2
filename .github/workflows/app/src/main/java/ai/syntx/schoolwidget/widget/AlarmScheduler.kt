package ai.syntx.schoolwidget.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import ai.syntx.schoolwidget.data.ScheduleStore
import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Точное переключение виджета на границах звонков.
 * updatePeriodMillis у виджета минимум 30 минут — для урока по 45 минут это не годится,
 * поэтому ставим будильники ровно на начало и конец каждого урока.
 */
object AlarmScheduler {

    private const val REQUEST_BASE = 1000
    private const val COUNT = 3

    fun reschedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val schedule = ScheduleStore(context).load()
        val now = ZonedDateTime.now()

        val points = boundaries(schedule, now).take(COUNT)
        for (i in 0 until COUNT) {
            val pi = pendingIntent(context, i)
            val point = points.getOrNull(i)
            if (point == null) {
                am.cancel(pi)
                continue
            }
            val triggerAt = point.toInstant().toEpochMilli()
            val exactAllowed = am.canScheduleExactAlarms()
            runCatching {
                if (exactAllowed) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            }.onFailure {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    private fun pendingIntent(context: Context, index: Int): PendingIntent {
        val intent = Intent(context, TickReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_BASE + index,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun boundaries(
        schedule: ai.syntx.schoolwidget.data.Schedule,
        from: ZonedDateTime
    ): List<ZonedDateTime> {
        val result = mutableListOf<ZonedDateTime>()
        for (offset in 0..2) {
            val date = from.toLocalDate().plusDays(offset.toLong())
            val dow = date.dayOfWeek
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) continue
            schedule.bells.forEach { bell ->
                result += date.atTime(bell.start).atZone(from.zone)
                result += date.atTime(bell.end).atZone(from.zone)
            }
        }
        return result.filter { it.isAfter(from) }.sorted()
    }
}
