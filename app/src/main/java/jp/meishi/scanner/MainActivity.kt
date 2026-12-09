
package jp.meishi.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions

class MainActivity : AppCompatActivity() {

    private var selectedUri: Uri? = null
    private var rotationDegrees = 0
    private var currentBitmap: Bitmap? = null

    private lateinit var preview: ImageView
    private lateinit var status: TextView
    private lateinit var result: TextView
    private lateinit var ocrButton: Button

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedUri = uri
                rotationDegrees = 0

                try {
                    currentBitmap = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }

                    preview.setImageBitmap(currentBitmap)
                    status.text = "画像を読み込みました。"
                    result.text = "日本語OCRを実行してください。"
                    ocrButton.isEnabled = currentBitmap != null

                } catch (e: Exception) {
                    status.text = "画像を開けませんでした: ${e.localizedMessage}"
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        preview = findViewById(R.id.previewImage)
        status = findViewById(R.id.statusText)
        result = findViewById(R.id.resultText)
        ocrButton = findViewById(R.id.ocrButton)

        ocrButton.isEnabled = false

        findViewById<Button>(R.id.selectButton).setOnClickListener {
            imagePicker.launch("image/*")
        }

        findViewById<Button>(R.id.rotateButton).setOnClickListener {
            rotatePreview()
        }

        ocrButton.setOnClickListener {
            runJapaneseOcr()
        }
    }

    private fun rotatePreview() {
        val bitmap = currentBitmap ?: return

        val matrix = Matrix().apply {
            postRotate(90f)
        }

        currentBitmap = Bitmap.createBitmap(
            bitmap, 0, 0,
            bitmap.width, bitmap.height,
            matrix, true
        )

        rotationDegrees = (rotationDegrees + 90) % 360
        preview.setImageBitmap(currentBitmap)
        status.text = "画像を${rotationDegrees}°回転しました。"
    }

    private fun runJapaneseOcr() {
        val bitmap = currentBitmap ?: return

        status.text = "日本語OCRを実行中…"
        ocrButton.isEnabled = false

        val image = InputImage.fromBitmap(bitmap, 0)

        val recognizer = TextRecognition.getClient(
            JapaneseTextRecognizerOptions.Builder().build()
        )

        recognizer.process(image)
            .addOnSuccessListener { visionText: Text ->
                result.text = visionText.text.ifBlank {
                    "文字を認識できませんでした。"
                }
                status.text = "読み取り完了。結果を確認してください。"
            }
            .addOnFailureListener { e ->
                status.text = "OCRエラー: ${e.localizedMessage}"
            }
            .addOnCompleteListener {
                ocrButton.isEnabled = true
                recognizer.close()
            }
    }
}
