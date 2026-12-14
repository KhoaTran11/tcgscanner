package au.cardprice.scanner.camera

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Reads text from camera frames (about 3 per second). A set code or card name only
 * counts once it is read the same in two frames in a row, so a blurry misread doesn't count.
 */
class SetCodeAnalyzer(private val onRead: (ScanRead) -> Unit) : ImageAnalysis.Analyzer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastCode: String? = null
    private var lastName: String? = null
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
                val read = result.toScanRead()
                val code = read.code?.takeIf { it == lastCode }
                val name = read.name?.takeIf { it.equals(lastName, ignoreCase = true) }
                if (code != null || name != null) onRead(ScanRead(code, name))
                lastCode = read.code
                lastName = read.name
            }
            .addOnCompleteListener { proxy.close() }
    }

    fun close() = recognizer.close()
}
