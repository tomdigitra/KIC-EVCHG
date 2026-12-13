package com.tompark.evcharge

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tompark.evcharge.databinding.ActivityMainBinding
import com.tompark.evcharge.databinding.ItemHistoryBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs

    private var pendingPhoto: Uri? = null
    private var photo: Bitmap? = null
    private var photoTime: Date? = null
    /** 같은 사진을 다시 보낼 때 또 올리지 않도록 업로드 주소를 기억한다. */
    private var uploadedUrl: String? = null
    /** 앱을 열 때 카메라를 한 번 자동으로 띄웠는지 */
    private var autoCameraDone = false
    /** 선택된 차량 (0 = 없음, 1, 2) */
    private var selectedCar = 0

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingPhoto
        if (ok && uri != null) onPhoto(uri)
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPhoto(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)
        applyInsets(b.root, b.header)

        // 카메라 앱으로 가 있는 동안 이 앱이 종료돼도 이어서 처리할 수 있게 복원한다.
        if (savedInstanceState != null) {
            autoCameraDone = savedInstanceState.getBoolean("autoCameraDone")
            pendingPhoto = savedInstanceState.getString("pendingPhoto")?.let(Uri::parse)
        }

        b.btnSettings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.btnClose.setOnClickListener { finishAndRemoveTask() }
        b.btnCar1.setOnClickListener { selectCar(1) }
        b.btnCar2.setOnClickListener { selectCar(2) }

        b.btnCamera.setOnClickListener { openCamera() }
        b.btnGallery.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        b.btnSend.setOnClickListener { confirmAndSend() }

        if (!prefs.isReady) startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("autoCameraDone", autoCameraDone)
        pendingPhoto?.let { outState.putString("pendingPhoto", it.toString()) }
    }

    override fun onResume() {
        super.onResume()
        showHistory()
        b.headerSub.text = if (prefs.reporter.isNotEmpty()) "ITAD · ${prefs.reporter}" else "ITAD"
        b.btnCar1.text = prefs.car1.ifEmpty { "차량 1" }
        b.btnCar2.text = prefs.car2.ifEmpty { "차량 2" }
        // 사람마다 보통 같은 차를 충전하므로, 이 폰에서 지난번 올린 차를 기본으로 고른다.
        if (selectedCar == 0) selectCar(prefs.lastCar)
        // 앱을 열면 바로 촬영 화면으로. (설정이 끝나지 않았으면 설정을 마친 뒤)
        if (!autoCameraDone && prefs.isReady && photo == null) {
            autoCameraDone = true
            openCamera()
        }
    }

    private fun openCamera() {
        val dir = File(cacheDir, "photos").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }   // 지난 사진 정리
        val file = File(dir, "charge_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        pendingPhoto = uri
        takePicture.launch(uri)
    }

    private fun onPhoto(uri: Uri) {
        uploadedUrl = null
        photoTime = Date()
        showStatus("충전량을 읽는 중...")
        lifecycleScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) { ImageUtil.load(this@MainActivity, uri) }
                val lines = recognize(bmp)
                // 충전기 디스플레이 부분만 잘라 확대 (못 찾으면 원본)
                val box = KwhParser.displayBox(lines, bmp.width, bmp.height)
                val shown = if (box != null) withContext(Dispatchers.Default) { ImageUtil.crop(bmp, box) } else bmp
                photo = shown
                b.preview.setImageBitmap(shown)
                b.previewHint.visibility = View.GONE
                val kwh = KwhParser.pick(lines)
                when (KwhParser.status(lines)) {
                    KwhParser.Status.CHARGING -> {
                        showBadge("충전중 화면", R.color.warn)
                        warnNotCompleted("충전중(Charging) 화면으로 보입니다.")
                    }
                    KwhParser.Status.UNKNOWN -> {
                        showBadge("화면 상태 확인 안 됨", R.color.warn)
                        warnNotCompleted("충전완료 화면인지 확인하지 못했습니다.")
                    }
                    KwhParser.Status.COMPLETED -> showBadge("충전완료 화면 확인됨", R.color.mint)
                }
                if (kwh != null) {
                    b.editKwh.setText(KwhParser.format(kwh))
                    b.kwhLabel.text = "충전량 (자동 인식)"
                    showStatus(if (box == null) "화면 영역을 찾지 못해 사진 전체를 올립니다." else null)
                } else {
                    b.editKwh.setText("")
                    b.kwhLabel.text = "충전량 (직접 입력)"
                    showStatus("충전량을 읽지 못했습니다. 직접 입력해 주세요.")
                    b.editKwh.requestFocus()
                }
            } catch (e: Exception) {
                showStatus("사진 처리 실패: ${e.message}")
            }
        }
    }

    private suspend fun recognize(bmp: Bitmap): List<KwhParser.OcrLine> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val result = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
            result.textBlocks.flatMap { it.lines }.map {
                val box = it.boundingBox
                KwhParser.OcrLine(it.text, box?.height() ?: 0, box?.top ?: 0, box?.left ?: 0, box?.right ?: 0)
            }
        } finally {
            recognizer.close()
        }
    }

    /** 충전완료 화면이 아니면 다시 찍을지, 그대로 쓸지 고르게 한다. */
    private fun warnNotCompleted(reason: String) {
        AlertDialog.Builder(this)
            .setTitle("충전완료 사진이 아닌 것 같습니다")
            .setMessage("$reason\n\n충전이 끝난 뒤 충전완료 화면을 다시 찍을까요?")
            .setPositiveButton("다시 촬영") { _, _ -> openCamera() }
            .setNegativeButton("그대로 사용", null)
            .setCancelable(false)
            .show()
    }

    private fun showHistory() {
        val items = prefs.history.take(3)
        b.historyList.removeAllViews()
        if (items.isEmpty()) {
            val row = ItemHistoryBinding.inflate(layoutInflater, b.historyList, true)
            row.dot.visibility = View.GONE
            row.`when`.text = "아직 올린 기록이 없습니다."
            return
        }
        items.forEachIndexed { i, item ->
            val p = item.split("|")
            val row = ItemHistoryBinding.inflate(layoutInflater, b.historyList, true)
            // "2026-12-11 (금) 11:29" → "12-11 (금) 11:29"
            row.`when`.text = p.getOrElse(0) { "" }.let { if (it.length > 5) it.substring(5) else it }
            row.car.text = p.getOrElse(1) { "" }
            row.kwh.text = p.getOrNull(2)?.let { "$it kWh" } ?: ""
            row.dot.setColorFilter(ContextCompat.getColor(this, if (i == 0) R.color.mint else R.color.line))
            if (i > 0) {
                val divider = View(this).apply { setBackgroundColor(ContextCompat.getColor(context, R.color.surface)) }
                b.historyList.addView(divider, b.historyList.childCount - 1,
                    android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 1))
            }
        }
    }

    private fun selectCar(n: Int) {
        selectedCar = n
        b.btnCar1.isChecked = n == 1
        b.btnCar2.isChecked = n == 2
    }

    private fun showBadge(text: String, colorRes: Int) {
        b.badge.text = text
        b.badge.setTextColor(ContextCompat.getColor(this, colorRes))
        b.badge.visibility = View.VISIBLE
    }

    private fun showStatus(text: String?) {
        b.ocrStatus.text = text ?: ""
        b.ocrStatus.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    private fun confirmAndSend() {
        if (!prefs.isReady) {
            toast("설정을 먼저 완료해 주세요")
            startActivity(Intent(this, SettingsActivity::class.java)); return
        }
        val bmp = photo ?: run { toast("충전기 화면 사진을 먼저 찍어 주세요"); return }
        val car = when (selectedCar) {
            1 -> prefs.car1
            2 -> prefs.car2
            else -> { toast("차량을 골라 주세요"); return }
        }
        val kwhValue = b.editKwh.text.toString().replace(',', '.').toDoubleOrNull()
        if (kwhValue == null || kwhValue <= 0 || kwhValue > 300) {
            b.editKwh.error = "충전량을 확인해 주세요"; return
        }
        val kwh = KwhParser.format(kwhValue)
        val whenText = SimpleDateFormat("yyyy-MM-dd (E) HH:mm", Locale.KOREA).format(photoTime ?: Date())
        val memo = b.editMemo.text.toString().trim()

        AlertDialog.Builder(this)
            .setTitle("잔디에 올릴까요?")
            .setMessage("차량: $car\n충전량: $kwh kWh\n일시: $whenText")
            .setPositiveButton("올리기") { _, _ -> send(bmp, car, kwh, whenText, memo) }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun send(bmp: Bitmap, car: String, kwh: String, whenText: String, memo: String) {
        setBusy(true)
        lifecycleScope.launch {
            try {
                val url = uploadedUrl ?: run {
                    val jpeg = withContext(Dispatchers.Default) { ImageUtil.toJpeg(bmp) }
                    val name = "ev_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(photoTime ?: Date())
                    JandiClient.uploadImage(prefs.imgbbKey, jpeg, name).also { uploadedUrl = it }
                }
                JandiClient.postRecord(prefs.webhookUrl, car, kwh, whenText, prefs.reporter, memo, url)
                prefs.lastCar = if (car == prefs.car1) 1 else 2
                prefs.addHistory(whenText, car, kwh)
                showHistory()
                toast("잔디에 올렸습니다")
                reset()
            } catch (e: Exception) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("전송 실패")
                    .setMessage("${e.message}\n\n인터넷 연결을 확인하고 다시 눌러 주세요.")
                    .setPositiveButton("확인", null)
                    .show()
            } finally {
                setBusy(false)
            }
        }
    }

    private fun reset() {
        photo = null
        uploadedUrl = null
        b.preview.setImageDrawable(null)
        b.previewHint.visibility = View.VISIBLE
        b.badge.visibility = View.GONE
        b.editKwh.setText("")
        b.editMemo.setText("")
        b.kwhLabel.text = "충전량"
        showStatus(null)
        // 다음에도 같은 차일 가능성이 높으므로 방금 올린 차를 그대로 선택해 둔다.
        selectCar(prefs.lastCar)
    }

    private fun setBusy(busy: Boolean) {
        b.btnSend.isEnabled = !busy
        b.btnCamera.isEnabled = !busy
        b.btnGallery.isEnabled = !busy
        b.progress.visibility = if (busy) View.VISIBLE else View.GONE
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
