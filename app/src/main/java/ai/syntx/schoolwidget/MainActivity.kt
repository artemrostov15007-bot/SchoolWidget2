package ai.syntx.schoolwidget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.syntx.schoolwidget.data.Lesson
import ai.syntx.schoolwidget.data.Schedule
import ai.syntx.schoolwidget.data.ScheduleStore
import ai.syntx.schoolwidget.ocr.ScheduleOcr
import ai.syntx.schoolwidget.ocr.ScheduleParser
import ai.syntx.schoolwidget.widget.WidgetUpdater
import java.time.DayOfWeek

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = ScheduleStore(this)
        setContent { App(store) }
        WidgetUpdater.updateAll(this)
    }
}

private val WEEKDAYS = listOf(
    DayOfWeek.MONDAY to "Пн",
    DayOfWeek.TUESDAY to "Вт",
    DayOfWeek.WEDNESDAY to "Ср",
    DayOfWeek.THURSDAY to "Чт",
    DayOfWeek.FRIDAY to "Пт",
    DayOfWeek.SATURDAY to "Сб"
)

private val Bg = Color(0xFF0B1220)
private val SurfaceColor = Color(0xFF131D2E)
private val Accent = Color(0xFF63D2F7)
private val Muted = Color(0xFF8FA6BD)

@Composable
fun App(store: ScheduleStore) {
    val context = LocalContext.current
    var schedule by remember { mutableStateOf(store.load()) }
    var day by remember { mutableStateOf(DayOfWeek.MONDAY) }
    var showImport by remember { mutableStateOf(false) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color(0xFF04121C),
            background = Bg,
            surface = SurfaceColor,
            onBackground = Color(0xFFE8F1FA),
            onSurface = Color(0xFFE8F1FA),
            secondary = Color(0xFF5B7CFF)
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            if (showImport) {
                ImportScreen(
                    base = schedule,
                    onBack = { showImport = false },
                    onApply = { updated ->
                        store.save(updated)
                        schedule = store.load()
                        showImport = false
                        WidgetUpdater.updateAll(context)
                    }
                )
            } else {
                EditorScreen(
                    schedule = schedule,
                    day = day,
                    onDayChange = { day = it },
                    onSaveDay = { lessons ->
                        val map = schedule.days.toMutableMap()
                        if (lessons.isEmpty()) map.remove(day) else map[day] = lessons
                        store.save(schedule.copy(days = map))
                        schedule = store.load()
                        WidgetUpdater.updateAll(context)
                    },
                    onImport = { showImport = true },
                    onClear = {
                        store.clear()
                        schedule = store.load()
                        WidgetUpdater.updateAll(context)
                    }
                )
            }
        }
    }
}

@Composable
private fun EditorScreen(
    schedule: Schedule,
    day: DayOfWeek,
    onDayChange: (DayOfWeek) -> Unit,
    onSaveDay: (List<Lesson>) -> Unit,
    onImport: () -> Unit,
    onClear: () -> Unit
) {
    val drafts = remember(day, schedule) {
        mutableStateListOf<Lesson>().apply {
            val existing = schedule.lessonsFor(day)
            schedule.bells.forEach { bell ->
                add(existing.firstOrNull { it.number == bell.number } ?: Lesson(bell.number, "", ""))
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Расписание",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onImport) { Text("Импорт") }
            TextButton(onClick = onClear) { Text("Сброс", color = Muted) }
        }

        Text(
            "Данные лежат только в памяти телефона, интернет приложению не нужен — " +
                "поэтому заблокировать аккаунт дневника нечем.",
            fontSize = 11.sp,
            color = Muted,
            lineHeight = 15.sp
        )

        Spacer(Modifier.height(12.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WEEKDAYS.forEach { (d, label) ->
                val selected = d == day
                Surface(
                    color = if (selected) Accent.copy(alpha = 0.22f) else SurfaceColor,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.width(52.dp)
                ) {
                    TextButton(onClick = { onDayChange(d) }) {
                        Text(
                            label,
                            color = if (selected) Accent else Muted,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            schedule.bells.forEachIndexed { index, bell ->
                val lesson = drafts.getOrNull(index) ?: return@forEachIndexed
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(Modifier.width(64.dp)) {
                        Text(
                            "${bell.number}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Accent
                        )
                        Text(bell.range, fontSize = 9.sp, color = Muted)
                    }
                    OutlinedTextField(
                        value = lesson.subject,
                        onValueChange = { drafts[index] = lesson.copy(subject = it) },
                        singleLine = true,
                        label = { Text("Предмет", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(
                        value = lesson.room,
                        onValueChange = { drafts[index] = lesson.copy(room = it) },
                        singleLine = true,
                        label = { Text("Каб.", fontSize = 11.sp) },
                        modifier = Modifier.width(82.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onSaveDay(drafts.filter { it.subject.isNotBlank() }) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Сохранить день и обновить виджет")
        }
    }
}

@Composable
private fun ImportScreen(
    base: Schedule,
    onBack: () -> Unit,
    onApply: (Schedule) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            message = "Распознаю на телефоне…"
            ScheduleOcr.recognize(
                context = context,
                uri = uri,
                onDone = { recognized ->
                    text = recognized
                    message = "Готово. Проверь текст ниже — OCR путает кабинеты — и жми «Разобрать»."
                },
                onError = { message = "Не вышло распознать: ${it.message}" }
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Импорт",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("Назад") }
        }

        Text(
            "Скриншот из «Моей школы» → распознавание → проверка → сохранение. " +
                "Всё офлайн, в дневник никто не логинится.",
            fontSize = 11.sp,
            color = Muted,
            lineHeight = 15.sp
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch("image/*") }) { Text("Скриншот") }
            Button(onClick = {
                clipboard.getText()?.text?.let {
                    text = it
                    message = "Вставил из буфера."
                }
            }) { Text("Из буфера") }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = { Text("Текст расписания или JSON") },
            textStyle = MaterialTheme.typography.bodySmall
        )

        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, fontSize = 11.sp, color = Accent)
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val parsed = ScheduleParser.parse(text, base.bells)
                    if (parsed.isEmpty()) {
                        message = "Не нашёл ни одного урока. Проверь, что есть строки вида «1. Алгебра 201» " +
                            "и названия дней недели."
                    } else {
                        onApply(base.copy(days = base.days + parsed))
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Разобрать текст") }

            Button(
                onClick = {
                    runCatching { Schedule.fromJson(text) }
                        .onSuccess { onApply(it) }
                        .onFailure { message = "Это не похоже на JSON расписания." }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Это JSON") }
        }
    }
}
