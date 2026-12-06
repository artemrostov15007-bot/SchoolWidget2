package ai.syntx.schoolwidget.ocr

import ai.syntx.schoolwidget.data.Bell
import ai.syntx.schoolwidget.data.Lesson
import java.time.DayOfWeek

/**
 * Разбор текста (из OCR или из буфера обмена) в расписание по дням.
 *
 * Сознательно «глупый» и предсказуемый парсер: понимает частый формат
 *     Понедельник
 *     1. Алгебра 201
 *     2. Русский язык каб. 202
 * и не пытается угадать сложные таблицы. Всё, что не понял, пользователь
 * видит в тексте и правит руками на экране редактирования.
 */
object ScheduleParser {

    private val dayAliases: List<Pair<String, DayOfWeek>> = listOf(
        "понедельник" to DayOfWeek.MONDAY,
        "вторник" to DayOfWeek.TUESDAY,
        "среда" to DayOfWeek.WEDNESDAY,
        "среду" to DayOfWeek.WEDNESDAY,
        "четверг" to DayOfWeek.THURSDAY,
        "пятница" to DayOfWeek.FRIDAY,
        "пятницу" to DayOfWeek.FRIDAY,
        "суббота" to DayOfWeek.SATURDAY,
        "субботу" to DayOfWeek.SATURDAY,
        "пн" to DayOfWeek.MONDAY,
        "вт" to DayOfWeek.TUESDAY,
        "ср" to DayOfWeek.WEDNESDAY,
        "чт" to DayOfWeek.THURSDAY,
        "пт" to DayOfWeek.FRIDAY,
        "сб" to DayOfWeek.SATURDAY
    ).sortedByDescending { it.first.length }

    private val lessonLine = Regex("""^\s*(\d{1,2})\s*[.)\-–—]?\s+(.+)$""")
    private val timeRange = Regex("""\d{1,2}[:.]\d{2}\s*[-–—]\s*\d{1,2}[:.]\d{2}""")
    private val roomPrefix = Regex(
        """(?:каб(?:инет)?\.?|к\.|ауд(?:итория)?\.?|класс)\s*№?\s*([0-9]{1,3}[а-яa-zА-Я]?)""",
        RegexOption.IGNORE_CASE
    )
    private val trailingRoom = Regex("""\s(?:№\s*)?([0-9]{1,3}[а-яa-zА-Я]?)\s*$""")

    fun parse(raw: String, bells: List<Bell>): Map<DayOfWeek, List<Lesson>> {
        val knownNumbers = bells.map { it.number }.toSet()
        val result = mutableMapOf<DayOfWeek, MutableList<Lesson>>()
        var currentDay: DayOfWeek? = null
        var lastNumber = -1

        raw.lines().forEach { lineRaw ->
            val line = lineRaw.trim()
            if (line.isEmpty()) return@forEach

            // Служебные строки — время звонков, подписи.
            if (timeRange.containsMatchIn(line) && !line.replace(timeRange, "").any { it.isLetter() }) {
                return@forEach
            }

            // Заголовок дня недели.
            val dayHit = detectDay(line)
            if (dayHit != null) {
                currentDay = dayHit
                lastNumber = -1
                return@forEach
            }

            val day = currentDay ?: return@forEach

            val match = lessonLine.find(line)
            val number: Int
            val body: String

            if (match != null) {
                val candidate = match.groupValues[1].toIntOrNull()
                val rest = match.groupValues[2].trim()
                if (candidate != null && (knownNumbers.isEmpty() || candidate in knownNumbers) && rest.any { it.isLetter() }) {
                    number = candidate
                    body = rest
                } else {
                    number = nextNumber(lastNumber, knownNumbers)
                    body = line
                }
            } else {
                number = nextNumber(lastNumber, knownNumbers)
                body = line
            }

            if (body.any { it.isLetter() }) {
                val (subject, room) = splitSubjectRoom(body)
                if (subject.isNotBlank()) {
                    result.getOrPut(day) { mutableListOf() }
                        .add(Lesson(number = number, subject = subject, room = room))
                    lastNumber = number
                }
            }
        }

        return result.mapValues { (_, lessons) ->
            lessons.distinctBy { it.number }.sortedBy { it.number }
        }.filterValues { it.isNotEmpty() }
    }

    private fun detectDay(line: String): DayOfWeek? {
        val low = line.lowercase().trim().trim('.', ':', ',')
        // Точное совпадение заголовка.
        dayAliases.forEach { (alias, day) ->
            if (low == alias) return day
        }
        // "Понедельник 1. Алгебра" в одну строку.
        dayAliases.forEach { (alias, day) ->
            if (low.startsWith("$alias ") || low.startsWith("$alias,")) return day
        }
        return null
    }

    private fun nextNumber(last: Int, known: Set<Int>): Int {
        val candidate = last + 1
        return if (known.isEmpty() || candidate in known) candidate else (known.maxOrNull() ?: candidate)
    }

    private fun splitSubjectRoom(body: String): Pair<String, String> {
        var subject = body
        var room = ""

        roomPrefix.find(body)?.let { m ->
            room = m.groupValues[1]
            subject = subject.replace(m.value, " ")
        }

        if (room.isBlank()) {
            trailingRoom.find(body.trim())?.let { m ->
                val value = m.groupValues[1]
                val without = body.trim().substringBeforeLast(value, "").trim()
                // Берём как кабинет, только если там остался осмысленный предмет.
                if (without.count { it.isLetter() } >= 3) {
                    room = value
                    subject = without
                }
            }
        }

        subject = subject
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.', ',', '-', '·', '–', '—')
            .trim()

        return subject to room
    }
}
