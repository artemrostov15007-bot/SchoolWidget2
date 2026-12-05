package ai.syntx.schoolwidget.data

import android.content.Context

/**
 * Единственное хранилище расписания — SharedPreferences на самом телефоне.
 * Сеть не используется нигде в приложении.
 */
class ScheduleStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): Schedule {
        val raw = prefs.getString(KEY, null) ?: return Schedule.empty()
        return runCatching { Schedule.fromJson(raw) }.getOrElse { Schedule.empty() }
    }

    fun save(schedule: Schedule) {
        prefs.edit().putString(KEY, schedule.toJson()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val PREFS = "school_widget_schedule"
        const val KEY = "schedule_json"
    }
}
