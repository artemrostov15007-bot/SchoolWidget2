package ai.syntx.schoolwidget.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Распознавание текста со скриншота.
 * ML Kit работает офлайн — модель вшита в APK, картинка никуда не уходит.
 */
object ScheduleOcr {

    fun recognize(
        context: Context,
        uri: Uri,
        onDone: (String) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (t: Throwable) {
            onError(t)
            return
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                onDone(result.text)
                recognizer.close()
            }
            .addOnFailureListener { error ->
                onError(error)
                recognizer.close()
            }
    }
}
