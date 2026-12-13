package com.tompark.evcharge

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tompark.evcharge.databinding.ActivitySettingsBinding
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)

        applyInsets(b.root, b.header)
        b.btnBack.setOnClickListener { finish() }

        b.editCar1.setText(prefs.car1)
        b.editCar2.setText(prefs.car2)
        b.editReporter.setText(prefs.reporter)
        b.editWebhook.setText(prefs.webhookUrl)
        b.editImgbb.setText(prefs.imgbbKey)

        // 앱에 미리 넣은 값은 화면에서 숨긴다. (사용자는 이름만 입력하면 됨)
        if (BuildConfig.DEFAULT_WEBHOOK.isNotEmpty()) b.layoutWebhook.visibility = android.view.View.GONE
        if (BuildConfig.DEFAULT_IMGBB_KEY.isNotEmpty()) b.layoutImgbb.visibility = android.view.View.GONE

        b.btnSave.setOnClickListener {
            save()
            if (prefs.isReady) {
                toast("저장했습니다")
                finish()
            } else {
                toast("내 이름, 차량 2대 이름, 웹훅 URL(https://...), ImgBB 키를 모두 입력해 주세요")
            }
        }

        b.btnTest.setOnClickListener {
            save()
            if (!prefs.webhookUrl.startsWith("https://")) {
                toast("웹훅 URL을 먼저 입력해 주세요"); return@setOnClickListener
            }
            b.btnTest.isEnabled = false
            lifecycleScope.launch {
                try {
                    JandiClient.postTest(prefs.webhookUrl, prefs.reporter)
                    toast("잔디로 보냈습니다. 토픽을 확인해 주세요")
                } catch (e: Exception) {
                    toast("실패: ${e.message}")
                } finally {
                    b.btnTest.isEnabled = true
                }
            }
        }
    }

    private fun save() {
        prefs.car1 = b.editCar1.text.toString()
        prefs.car2 = b.editCar2.text.toString()
        prefs.reporter = b.editReporter.text.toString()
        prefs.webhookUrl = b.editWebhook.text.toString()
        prefs.imgbbKey = b.editImgbb.text.toString()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
