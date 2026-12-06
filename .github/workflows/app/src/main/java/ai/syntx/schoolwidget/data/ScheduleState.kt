package ai.syntx.schoolwidget.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil

/**
 * Состояние «прямо сейчас», вычисленное только из локальных данных.
 * Никаких обращений к дневнику — чистая арифметика по времени.
 */
sealed interface Now {

    /** Идёт урок. */
    data class InLesson(
        val bell: Bell,
        val lesson: Lesson?,
        val progress: Float,
        val minutesLeft: Int
    ) : Now

    /** Перемена между двумя уроками. */
    data class OnBreak(
        val breakStart: LocalTime,
        val nextBell: Bell,
        val nextLesson: Lesson?,
        val progress: Float,
        val minutesLeft: Int
    ) : Now

    /** Ещё не началось (утро). */
    data class Before(val bell: Bell, val lesson: Lesson?) : Now

    /** Всё закончилось. */
    data class After(val bell: Bell) : Now

    /** Сегодня уроков нет / выходной. */
    data object Empty : Now
}

object ScheduleState {

    fun forToday(schedule: Schedule): Now {
        val day: DayOfWeek = LocalDate.now().dayOfWeek
        return compute(LocalTime.now(), schedule.lessonsFor(day), schedule.bells)
    }

    fun compute(now: LocalTime, lessons: List<Lesson>, bells: List<Bell>): Now {
        if (bells.isEmpty() || lessons.isEmpty()) return Now.Empty

        val sorted = bells.sortedBy { it.number }

        sorted.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }?.let { active ->
            val lesson = lessons.firstOrNull { it.number == active.number }
            val totalMin = minutes(active.start, active.end).coerceAtLeast(1f)
            val passedMin = minutes(active.start, now)
            return Now.InLesson(
                bell = active,
                lesson = lesson,
                progress = (passedMin / totalMin).coerceIn(0f, 1f),
                minutesLeft = ceil(minutes(now, active.end).toDouble()).toInt().coerceAtLeast(0)
            )
        }

        val next = sorted.firstOrNull { it.start.isAfter(now) }
        val prev = sorted.lastOrNull { !it.end.isAfter(now) }

        return when {
            prev == null && next != null ->
                Now.Before(next, lessons.firstOrNull { it.number == next.number })

            next == null && prev != null -> Now.After(prev)

            prev != null && next != null -> {
                val totalMin = minutes(prev.end, next.start).coerceAtLeast(1f)
                val passedMin = minutes(prev.end, now)
                Now.OnBreak(
                    breakStart = prev.end,
                    nextBell = next,
                    nextLesson = lessons.firstOrNull { it.number == next.number },
                    progress = (passedMin / totalMin).coerceIn(0f, 1f),
                    minutesLeft = ceil((totalMin - passedMin).toDouble()).toInt().coerceAtLeast(0)
                )
            }

            else -> Now.Empty
        }
    }

    /** Уроки, которые ещё впереди сегодня (для строки «далее»). */
    fun upcoming(now: LocalTime, lessons: List<Lesson>, bells: List<Bell>, limit: Int = 2): List<Pair<Bell, Lesson>> =
        bells.sortedBy { it.number }
            .filter { it.start.isAfter(now) }
            .mapNotNull { b -> lessons.firstOrNull { it.number == b.number }?.let { b to it } }
            .take(limit)

    private fun minutes(from: LocalTime, to: LocalTime): Float =
        Duration.between(from, to).toSeconds() / 60f
}
