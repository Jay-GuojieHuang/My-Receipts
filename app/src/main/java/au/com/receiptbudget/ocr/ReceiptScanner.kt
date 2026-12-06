package au.com.receiptbudget.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** ML Kit 端侧文字识别，不联网、不上传图片。 */
class ReceiptScanner(private val context: Context) {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun scan(uri: Uri): Result<DraftReceipt> = runCatching {
        // 图片先落到应用内部目录并按 EXIF 修正旋转：
        // 同一张图既用于识别，也用于确认页显示与记录关联。
        val imagePath = persistImage(uri)
        val bitmap = BitmapFactory.decodeFile(imagePath)
            ?: throw IllegalStateException("无法读取图片")
        val image = InputImage.fromBitmap(bitmap, 0)
        val text = recognizer.process(image).await().text
        if (text.isBlank()) throw IllegalStateException("图片中没有可识别的文字")

        ReceiptParser.parse(text, imagePath)
    }

    /**
     * 把相册/相机图片持久化到应用内部目录，返回绝对路径。
     * 手动录入也可以复用此方法给账目附加照片。
     */
    fun persistImage(uri: Uri): String {
        val dir = File(context.filesDir, "receipts").apply { if (!exists()) mkdirs() }
        val target = File(dir, "receipt_${UUID.randomUUID()}.jpg")
        val bitmap = loadRotatedBitmap(uri)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        return target.absolutePath
    }

    private fun loadRotatedBitmap(uri: Uri): Bitmap {
        val original = (context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取图片")).use { stream ->
            BitmapFactory.decodeStream(stream)
                ?: throw IllegalStateException("无法读取图片")
        }
        val rotation = (context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取图片")).use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        }
        val degrees = when (rotation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return original
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
        original.recycle()
        return rotated
    }

    fun close() = recognizer.close()
}
