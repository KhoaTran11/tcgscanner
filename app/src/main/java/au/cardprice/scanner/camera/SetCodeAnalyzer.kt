package au.cardprice.scanner.camera

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Reads text from camera frames (about 3 per second) and reports a set code
 * once it has been seen in two frames in a row, so a blurry misread doesn't count.
 */
class SetCodeAnalyzer(private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastCode: String? = null
    private var lastRun = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val now = System.currentTimeMillis()
        val media = proxy.image
        if (now - lastRun < 300 || media == null) {
            proxy.close()
            return
        }
        lastRun = now
        val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val code = SetCode.find(result.text)
                if (code != null && code == lastCode) onCode(code)
                lastCode = code
            }
            .addOnCompleteListener { proxy.close() }
    }

    fun close() = recognizer.close()
}
