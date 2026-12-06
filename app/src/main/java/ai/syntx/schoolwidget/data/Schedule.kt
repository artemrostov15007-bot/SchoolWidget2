package ai.syntx.schoolwidget.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime

/** Один звонок: номер урока и его границы. */
data class Bell(val number: Int, val start: LocalTime, val end: LocalTime) {
    val startLabel: String get() = start.toString()
    val endLabel: String get() = end.toString()
    val range: String get() = "$startLabel–$endLabel"
}

/** Один урок в конкретный день. */
data class Lesson(val number: Int, val subject: String, val room: String = "")

data class Schedule(
    val bells: List<Bell>,
    val days: Map<DayOfWeek, List<Lesson>>
) {
    fun lessonsFor(day: DayOfWeek): List<Lesson> =
        days[day].orEmpty().filter { it.subject.isNotBlank() }.sortedBy { it.number }

    fun bellFor(number: Int): Bell? = bells.firstOrNull { it.number == number }

    fun toJson(): String {
        val daysObj = JSONObject()
        days.forEach { (day, list) ->
            val arr = JSONArray()
            list.forEach { l ->
                arr.put(
                    JSONObject()
                        .put("n", l.number)
                        .put("subject", l.subject)
                        .put("room", l.room)
                )
            }
            daysObj.put(day.value.toString(), arr)
        }

        val bellsArr = JSONArray()
        bells.forEach { b ->
            bellsArr.put(
                JSONObject()
                    .put("n", b.number)
                    .put("s", b.start.toString())
                    .put("e", b.end.toString())
            )
        }

        return JSONObject()
            .put("version", 1)
            .put("bells", bellsArr)
            .put("days", daysObj)
            .toString(2)
    }

    companion object {
        /**
         * Звонки пользователя.
         * 0-й и 1-й идут встык — перемены между ними нет.
         */
        val DEFAULT_BELLS = listOf(
            Bell(0, LocalTime.of(8, 0), LocalTime.of(8, 30)),
            Bell(1, LocalTime.of(8, 30), LocalTime.of(9, 15)),
            Bell(2, LocalTime.of(9, 25), LocalTime.of(10, 10)),
            Bell(3, LocalTime.of(10, 30), LocalTime.of(11, 15)),
            Bell(4, LocalTime.of(11, 35), LocalTime.of(12, 20)),
            Bell(5, LocalTime.of(12, 30), LocalTime.of(13, 15)),
            Bell(6, LocalTime.of(13, 25), LocalTime.of(14, 10)),
            Bell(7, LocalTime.of(14, 15), LocalTime.of(15, 0))
        )

        fun empty(): Schedule = Schedule(DEFAULT_BELLS, emptyMap())

        fun fromJson(raw: String): Schedule {
            val root = JSONObject(raw)
            val bells = root.optJSONArray("bells")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    Bell(
                        number = o.optInt("n"),
                        start = LocalTime.parse(o.optString("s")),
                        end = LocalTime.parse(o.optString("e"))
                    )
                }
            }.orEmpty().ifEmpty { DEFAULT_BELLS }.sortedBy { it.number }

            val daysObj = root.optJSONObject("days")
            val days = mutableMapOf<DayOfWeek, List<Lesson>>()
            if (daysObj != null) {
                daysObj.keys().forEach { key ->
                    val dayNum = key.toIntOrNull() ?: return@forEach
                    val day = runCatching { DayOfWeek.of(dayNum) }.getOrNull() ?: return@forEach
                    val arr = daysObj.optJSONArray(key) ?: return@forEach
                    val lessons = (0 until arr.length()).mapNotNull { i ->
                        val o = arr.optJSONObject(i) ?: return@mapNotNull null
                        val subject = o.optString("subject")
                        if (subject.isBlank()) return@mapNotNull null
                        Lesson(
                            number = o.optInt("n"),
                            subject = subject,
                            room = o.optString("room")
                        )
                    }
                    if (lessons.isNotEmpty()) days[day] = lessons
                }
            }
            return Schedule(bells, days)
        }
    }
}
