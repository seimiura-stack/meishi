
package jp.meishi.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions

class MainActivity : AppCompatActivity() {

    private var currentBitmap: Bitmap? = null
    private lateinit var preview: ImageView
    private lateinit var status: TextView
    private lateinit var rawResult: TextView
    private lateinit var ocrButton: Button
    private lateinit var fieldsContainer: LinearLayout

    private val inputs = linkedMapOf<String, EditText>()

    private val labels = listOf(
        "会社名", "氏名", "部署", "役職",
        "携帯電話", "電話番号", "FAX",
        "郵便番号", "住所", "メールアドレス", "URL"
    )

    private val picker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                try {
                    currentBitmap = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                    preview.setImageBitmap(currentBitmap)
                    status.text = if (currentBitmap != null)
                        "画像を読み込みました。OCRを実行してください。"
                    else
                        "画像を読み込めませんでした。"

                    ocrButton.isEnabled = currentBitmap != null
                    clearFields()
                    rawResult.text = "OCR実行後、認識した原文をここに表示します。"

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
        rawResult = findViewById(R.id.rawResultText)
        ocrButton = findViewById(R.id.ocrButton)
        fieldsContainer = findViewById(R.id.fieldsContainer)

        createFields()

        ocrButton.isEnabled = false

        findViewById<Button>(R.id.selectButton).setOnClickListener {
            picker.launch("image/*")
        }

        findViewById<Button>(R.id.rotateButton).setOnClickListener {
            rotatePreview()
        }

        ocrButton.setOnClickListener {
            runOcr()
        }

        findViewById<Button>(R.id.clearButton).setOnClickListener {
            clearFields()
            status.text = "入力内容をクリアしました。"
        }
    }

    private fun createFields() {
        labels.forEach { label ->

            fieldsContainer.addView(TextView(this).apply {
                text = label
                setTextColor(0xFF52D6D0.toInt())
                textSize = 13f
                setPadding(2, 12, 2, 3)
            })

            val edit = EditText(this).apply {
                hint = "$label を入力"
                setTextColor(0xFFEAF1FB.toInt())
                setHintTextColor(0xFF8294AB.toInt())
                textSize = 15f
                setPadding(14, 8, 14, 8)
                setBackgroundColor(0xFF111E31.toInt())
                minHeight = 48
                setSingleLine(label != "住所")
            }

            fieldsContainer.addView(edit)
            inputs[label] = edit
        }
    }

    private fun rotatePreview() {
        val bitmap = currentBitmap ?: return
        val matrix = Matrix().apply {
            postRotate(90f)
        }

        currentBitmap = Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
        )

        preview.setImageBitmap(currentBitmap)
        status.text = "画像を90°回転しました。"
    }

    private fun runOcr() {
        val bitmap = currentBitmap ?: return

        status.text = "日本語OCRを実行中…"
        ocrButton.isEnabled = false

        val recognizer = TextRecognition.getClient(
            JapaneseTextRecognizerOptions.Builder().build()
        )

        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result: Text ->
                rawResult.text = result.text.ifBlank {
                    "文字を認識できませんでした。"
                }

                if (result.text.isNotBlank()) {
                    classify(result.text)
                    status.text = "読み取り完了。項目を確認・修正してください。"
                } else {
                    status.text = "文字を認識できませんでした。画像を確認してください。"
                }
            }
            .addOnFailureListener { e ->
                status.text = "OCRエラー: ${e.localizedMessage}"
            }
            .addOnCompleteListener {
                ocrButton.isEnabled = true
                recognizer.close()
            }
    }

    private fun classify(text: String) {
        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val all = lines.joinToString("\n")

        fun put(label: String, value: String?) {
            if (!value.isNullOrBlank()) {
                inputs[label]?.setText(value.trim())
            }
        }

        put(
            "メールアドレス",
            Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
                .find(all)?.value
        )

        put(
            "URL",
            Regex("(https?://)?(www\\.)?[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
                .findAll(all)
                .map { it.value.trimEnd('.', ',') }
                .firstOrNull { !it.contains("@") && !it.contains("JCSS", true) }
        )

        val mobile = Regex("0[789]0[-ー ]?\\d{4}[-ー ]?\\d{4}")
            .find(all)?.value

        put("携帯電話", mobile)

        val telLine = lines.firstOrNull { it.contains("TEL", true) }
        val faxLine = lines.firstOrNull { it.contains("FAX", true) }

        val phonePattern = Regex("0\\d{1,4}[-ー ]\\d{1,4}[-ー ]\\d{3,4}")

        put("電話番号", telLine?.let { phonePattern.find(it)?.value })
        put("FAX", faxLine?.let { phonePattern.find(it)?.value })

        put(
            "郵便番号",
            Regex("〒?\\s*\\d{3}-\\d{4}")
                .find(all)?.value?.replace("〒", "")?.trim()
        )

        put(
            "住所",
            lines.firstOrNull {
                it.contains("市") || it.contains("区") ||
                it.contains("町") || it.contains("村")
            }?.replace(Regex("^〒?\\s*\\d{3}-\\d{4}\\s*"), "")
        )

        put(
            "会社名",
            lines.firstOrNull {
                it.contains("株式会社") ||
                it.contains("有限会社") ||
                it.contains("合同会社")
            }
        )

        val dept = lines.firstOrNull {
            it.contains("課") || it.contains("部") ||
            it.contains("室") || it.contains("グループ")
        }

        put("部署", dept)

        val title = lines.firstOrNull { line ->
            listOf(
                "社長", "代表", "取締役", "部長", "課長",
                "係長", "主任", "所長", "担当"
            ).any { word -> line.contains(word) }
        }

        if (title != null) {
            put("役職", if (dept != null) title.replace(dept, "").trim() else title)
        }

        put(
            "氏名",
            lines.firstOrNull {
                it.matches(Regex("^[一-龯ぁ-んァ-ヶー\\s]{2,12}$")) &&
                !it.contains("課") &&
                !it.contains("部") &&
                !it.contains("株式会社")
            }
        )
    }

    private fun clearFields() {
        inputs.values.forEach {
            it.text.clear()
        }
    }
}
