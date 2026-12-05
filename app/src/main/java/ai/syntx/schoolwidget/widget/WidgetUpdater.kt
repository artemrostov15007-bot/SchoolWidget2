package ai.syntx.schoolwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.RemoteViews
import ai.syntx.schoolwidget.MainActivity
import ai.syntx.schoolwidget.R
import ai.syntx.schoolwidget.data.Bell
import ai.syntx.schoolwidget.data.Lesson
import ai.syntx.schoolwidget.data.Now
import ai.syntx.schoolwidget.data.Schedule
import ai.syntx.schoolwidget.data.ScheduleState
import ai.syntx.schoolwidget.data.ScheduleStore
import java.io.File
import java.time.LocalTime

object WidgetUpdater {

    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
        ids.forEach { id -> runCatching { update(context, mgr, id) } }
        AlarmScheduler.reschedule(context)
    }

    fun update(context: Context, mgr: AppWidgetManager, widgetId: Int) {
        val schedule = ScheduleStore(context).load()
        val now = ScheduleState.forToday(schedule)

        val views = RemoteViews(context.packageName, R.layout.widget_schedule)

        // Фон-стекло под текущий размер виджета.
        val (wDp, hDp) = widgetSizeDp(mgr, widgetId)
        val density = context.resources.displayMetrics.density
        val wPx = (wDp * density).toInt().coerceIn(120, 2400)
        val hPx = (hDp * density).toInt().coerceIn(120, 2400)
        views.setImageViewBitmap(R.id.bg, glassBitmap(context, widgetId, wPx, hPx, density))

        bind(views, now, schedule, LocalTime.now())

        // Тап по виджету открывает приложение.
        val launch = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            context,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.root, pi)

        mgr.updateAppWidget(widgetId, views)
    }

    private fun bind(views: RemoteViews, now: Now, schedule: Schedule, current: LocalTime) {
        val status: String
        val remaining: String
        val pill: String
        val subject: String
        val cabinet: String
        val progress: Int

        when (now) {
            is Now.InLesson -> {
                status = "СЕЙЧАС ИДЁТ УРОК"
                remaining = "До конца ${now.bell.endLabel}"
                pill = "${now.bell.number}-й урок · ${now.bell.range}"
                subject = now.lesson?.subject ?: "Урок ${now.bell.number}"
                cabinet = cabinetLabel(now.lesson)
                progress = (now.progress * 100).toInt().coerceIn(0, 100)
            }

            is Now.OnBreak -> {
                status = "ПЕРЕМЕНА"
                remaining = "До урока ${now.nextBell.startLabel}"
                pill = "${now.nextBell.number}-й урок · ${now.nextBell.range}"
                subject = now.nextLesson?.subject ?: "Урок ${now.nextBell.number}"
                cabinet = cabinetLabel(now.nextLesson)
                progress = (now.progress * 100).toInt().coerceIn(0, 100)
            }

            is Now.Before -> {
                status = "СКОРО НАЧНЁТСЯ"
                remaining = "До урока ${now.bell.startLabel}"
                pill = "${now.bell.number}-й урок · ${now.bell.range}"
                subject = now.lesson?.subject ?: "Урок ${now.bell.number}"
                cabinet = cabinetLabel(now.lesson)
                progress = 0
            }

            is Now.After -> {
                status = "УРОКИ ЗАКОНЧИЛИСЬ"
                remaining = "Свобода"
                pill = "${now.bell.number}-й урок · ${now.bell.range}"
                subject = "До завтра"
                cabinet = "Последний звонок ${now.bell.endLabel}"
                progress = 100
            }

            Now.Empty -> {
                status = "СЕГОДНЯ УРОКОВ НЕТ"
                remaining = "Отдых"
                pill = "Нет расписания"
                subject = "Выходной"
                cabinet = "Открой приложение, чтобы заполнить"
                progress = 0
            }
        }

        views.setTextViewText(R.id.status, status)
        views.setTextViewText(R.id.remaining, remaining)
        views.setTextViewText(R.id.lessonPill, pill)
        views.setTextViewText(R.id.subject, subject)
        views.setTextViewText(R.id.cabinet, cabinet)
        views.setProgressBar(R.id.progress, 100, progress, false)

        val upcoming = ScheduleState.upcoming(current, todayLessons(schedule), schedule.bells, 2)
        views.setTextViewText(R.id.nextList, renderUpcoming(upcoming))
    }

    private fun todayLessons(schedule: Schedule): List<Lesson> =
        schedule.lessonsFor(java.time.LocalDate.now().dayOfWeek)

    private fun renderUpcoming(items: List<Pair<Bell, Lesson>>): String =
        items.joinToString("\n") { (bell, lesson) ->
            val room = if (lesson.room.isBlank()) "" else " · ${lesson.room}"
            "${bell.startLabel} ${lesson.subject}$room"
        }

    private fun cabinetLabel(lesson: Lesson?): String = when {
        lesson == null -> "Кабинет не указан"
        lesson.room.isBlank() -> "Кабинет не указан"
        else -> "Кабинет ${lesson.room}"
    }

    private fun widgetSizeDp(mgr: AppWidgetManager, widgetId: Int): Pair<Int, Int> {
        val options: Bundle = mgr.getAppWidgetOptions(widgetId)
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val width = if (w > 0) w else 300
        val height = if (h > 0) h else 140
        return width to height
    }

    private fun glassBitmap(context: Context, widgetId: Int, wPx: Int, hPx: Int, density: Float): Bitmap {
        val file = File(context.cacheDir, "glass_${widgetId}_${wPx}x$hPx.png")
        if (file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)?.let { return it }
        }
        val bmp = GlassRenderer.render(wPx, hPx, radiusPx = 24f * density)
        runCatching {
            file.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
        }
        return bmp
    }
}
