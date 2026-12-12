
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
import androidx.appcompat.app.AlertDialog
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

                    status.text = if (currentBitmap != null) {
                        "画像を読み込みました。OCRを実行してください。"
                    } else {
                        "画像を読み込めませんでした。"
                    }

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

        findViewById<Button>(R.id.aboutButton).setOnClickListener {
            showAboutDialog()
        }
    }

    private fun showAboutDialog() {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
                ?: "不明"
        } catch (e: Exception) {
            "不明"
        }

        val message = """
            MEISHI
            
            BUSINESS CARD SCANNER
            
            名刺画像から文字を読み取り、
            連絡先情報を整理するためのアプリです。
            
            【主な機能】
            ・名刺画像の読み込み
            ・画像の90°回転
            ・日本語OCR読み取り
            ・読み取り結果の確認・編集
            ・OCR原文の表示
            
            【アプリ情報】
            バージョン：$version
            
            Developed by
            Seiichiro Miura
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("このアプリについて")
            .setMessage(message)
            .setPositiveButton("閉じる", null)
            .show()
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
            .map { it.replace('\u3000', ' ').trim() }
            .filter { it.isNotBlank() }

        val all = lines.joinToString("\n")

        fun put(label: String, value: String?) {
            if (!value.isNullOrBlank()) {
                inputs[label]?.setText(value.trim())
            }
        }

        fun clean(value: String): String {
            return value
                .replace(Regex("^[\\s:：・|｜]+|[\\s:：・|｜]+$"), "")
                .trim()
        }

        val emailRegex = Regex(
            "[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}",
            RegexOption.IGNORE_CASE
        )
        put("メールアドレス", emailRegex.find(all)?.value)

        val correctedUrlText = all.replace(
            Regex("(https?://[^\\s,，]+),([a-zA-Z]{2,})"),
            "$1.$2"
        )

        val urlRegex = Regex(
            "(?:https?://)?(?:www\\.)?[A-Z0-9-]+(?:\\.[A-Z0-9-]+)+(?:/[A-Z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]*)?",
            RegexOption.IGNORE_CASE
        )

        val url = urlRegex.findAll(correctedUrlText)
            .map { it.value.trimEnd('.', ',', '。', ')', '）') }
            .firstOrNull {
                !it.contains("@") && !it.contains("JCSS", true)
            }

        put("URL", url)

        val mobileRegex = Regex("0[789]0[-ー－ ]?\\d{4}[-ー－ ]?\\d{4}")
        val phoneRegex = Regex("0\\d{1,4}[-ー－ ]\\d{1,4}[-ー－ ]\\d{3,4}")

        val faxLine = lines.firstOrNull {
            it.contains("FAX", true) || it.contains("ファクス")
        }

        val telLine = lines.firstOrNull {
            (it.contains("TEL", true) || it.contains("電話")) &&
                !it.contains("FAX", true)
        }

        put("携帯電話", mobileRegex.find(all)?.value)
        put("FAX", faxLine?.let { phoneRegex.find(it)?.value })

        put(
            "電話番号",
            telLine?.let { phoneRegex.find(it)?.value }
                ?: phoneRegex.findAll(all).map { it.value }
                    .firstOrNull { !mobileRegex.matches(it) }
        )

        val postalRegex = Regex("〒?\\s*(\\d{3})[-ー－](\\d{4})")

        val postalLine = lines.firstOrNull { line ->
            line.contains("〒") && postalRegex.containsMatchIn(line)
        } ?: lines.firstOrNull { line ->
            postalRegex.containsMatchIn(line) &&
                (line.contains("市") || line.contains("区") ||
                 line.contains("町") || line.contains("村")) &&
                !line.contains("TEL", true) &&
                !line.contains("FAX", true) &&
                !mobileRegex.containsMatchIn(line)
        }

        val postalMatch = postalLine?.let {
            postalRegex.find(it)
        }

        val postal = postalMatch?.let {
            "${it.groupValues[1]}-${it.groupValues[2]}"
        }

        put("郵便番号", postal)

        val addressLine = lines.firstOrNull { line ->
            (line.contains("市") || line.contains("区") ||
                line.contains("町") || line.contains("村")) &&
                !line.contains("営業部") &&
                !line.contains("技術部")
        }

        val address = addressLine?.let { line ->
            clean(
                postalRegex.replace(line, "")
                    .replace(Regex("^〒\\s*"), "")
            )
        }

        put("住所", address)

        val companyLine = lines.firstOrNull { line ->
            listOf(
                "株式会社", "有限会社", "合同会社",
                "合資会社", "合名会社"
            ).any { line.contains(it) }
        }

        put("会社名", companyLine)

        val departmentWords = listOf(
            "計量計測課", "分銅チーム", "品質保証部",
            "営業部", "技術部", "総務部", "管理部",
            "製造部", "開発部", "営業課", "技術課",
            "総務課", "管理課", "開発課", "事業部",
            "グループ", "支店", "営業所", "研究所"
        )

        val departmentLine = lines.firstOrNull { line ->
            departmentWords.any { line.contains(it) }
        }

        val titleWords = listOf(
            "代表取締役", "取締役社長", "執行役員",
            "本部長", "専務", "常務", "取締役",
            "社長", "部長", "次長", "課長", "係長",
            "主任", "所長", "室長", "マネージャー",
            "リーダー", "代表"
        )

        val titleLine = lines.firstOrNull { line ->
            titleWords.any { line.contains(it) }
        }

        val title = titleLine?.let { line ->
            titleWords.sortedByDescending { it.length }
                .firstOrNull { line.contains(it) }
        }

        put("役職", title)

        val department = departmentLine?.let { line ->
            var value = line
            titleWords.forEach { word ->
                value = value.replace(word, "")
            }
            clean(value)
        }

        put("部署", department)

        val excludedWords = listOf(
            "株式会社", "有限会社", "合同会社",
            "計量計測課", "分銅チーム",
            "営業部", "技術部", "総務部", "管理部",
            "品質保証", "TEL", "FAX", "〒",
            "http", "www", "代表", "社長",
            "取締役", "部長", "課長", "係長",
            "主任", "所長", "室長", "JCSS",
            "認定事業", "センター"
        )

        val nameCandidate = lines.asSequence()
            .map {
                clean(it.replace(Regex("(様|殿)$"), ""))
                    .replace(Regex("\\s+"), "")
            }
            .filter { line ->
                excludedWords.none { line.contains(it, true) }
            }
            .filter { !emailRegex.containsMatchIn(it) }
            .filter { !phoneRegex.containsMatchIn(it) }
            .filter { !mobileRegex.containsMatchIn(it) }
            .filter { !urlRegex.containsMatchIn(it) }
            .filter {
                it.matches(Regex("^[一-龯々ぁ-んァ-ヶー]{2,12}$"))
            }
            .firstOrNull()

        put("氏名", nameCandidate)
    }

    private fun clearFields() {
        inputs.values.forEach {
            it.text.clear()
        }
    }
}
