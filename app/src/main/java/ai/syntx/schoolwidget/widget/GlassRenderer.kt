package ai.syntx.schoolwidget.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.random.Random

/**
 * Рисует "liquid glass" подложку виджета в Bitmap.
 *
 * Честное ограничение Android: размыть настоящие обои под виджетом нельзя —
 * RemoteViews живёт в процессе лончера и доступа к фону не имеет.
 * Поэтому стекло имитируется: полупрозрачная база + градиентные блики +
 * светлая обводка + лёгкий шум. Глазом читается как стекло, стоит 0 батареи
 * (картинка рисуется один раз и кешируется).
 */
object GlassRenderer {

    fun render(widthPx: Int, heightPx: Int, radiusPx: Float = 56f): Bitmap {
        val w = widthPx.coerceAtLeast(2)
        val h = heightPx.coerceAtLeast(2)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val rect = RectF(1f, 1f, w - 1f, h - 1f)
        val rounded = Path().apply {
            addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)
        }

        // 1. База: тёмное полупрозрачное стекло.
        canvas.drawRoundRect(
            rect, radiusPx, radiusPx,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE60D1626.toInt() }
        )

        canvas.save()
        canvas.clipPath(rounded)

        // 2. Диагональный блик сверху-слева.
        canvas.drawRect(
            0f, 0f, w.toFloat(), h.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w * 0.85f, h * 1.15f,
                    intArrayOf(
                        0x38FFFFFF,
                        0x10FFFFFF,
                        0x00FFFFFF,
                        0x14FFFFFF
                    ),
                    floatArrayOf(0f, 0.30f, 0.62f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        )

        // 3. Спекуляр — мягкое пятно света в левом верхнем углу.
        val spec = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                w * 0.18f, h * 0.05f, w * 0.55f,
                intArrayOf(0x2EFFFFFF, 0x00FFFFFF),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), spec)

        // 4. Холодный отсвет снизу-справа (даёт "толщину" стекла).
        canvas.drawRect(
            0f, 0f, w.toFloat(), h.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    w.toFloat(), h.toFloat(), w * 0.35f, h * 0.15f,
                    intArrayOf(0x1A4C7BFF, 0x00000000),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
        )

        // 5. Микрошум — убирает "пластиковость" градиента.
        val noise = Paint().apply { strokeWidth = 1f }
        val rnd = Random(42)
        val dots = (w * h) / 900
        repeat(dots) {
            noise.color = (rnd.nextInt(0x00, 0x18) shl 24) or 0xFFFFFF
            val x = rnd.nextFloat() * w
            val y = rnd.nextFloat() * h
            canvas.drawPoint(x, y, noise)
        }

        canvas.restore()

        // 6. Обводка — главная деталь, дающая край стекла.
        canvas.drawRoundRect(
            rect, radiusPx, radiusPx,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        0x59FFFFFF,
                        0x14FFFFFF,
                        0x0AFFFFFF,
                        0x2EFFFFFF
                    ),
                    floatArrayOf(0f, 0.45f, 0.8f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        )

        return bmp
    }
}
