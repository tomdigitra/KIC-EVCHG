package com.tompark.evcharge

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 사진을 ImgBB에 올리고, 그 주소를 붙여 잔디 Incoming Webhook으로 보낸다. */
object JandiClient {

    /** ImgBB에 JPEG를 올리고 이미지 직접 주소를 돌려준다. */
    suspend fun uploadImage(apiKey: String, jpeg: ByteArray, name: String): String =
        withContext(Dispatchers.IO) {
            val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
            val form = "image=" + URLEncoder.encode(b64, "UTF-8") +
                "&name=" + URLEncoder.encode(name, "UTF-8")
            val url = "https://api.imgbb.com/1/upload?key=" + URLEncoder.encode(apiKey, "UTF-8")
            val (code, body) = post(url, "application/x-www-form-urlencoded", form.toByteArray())
            if (code !in 200..299) throw IOException("사진 업로드 실패 ($code): ${body.take(200)}")
            val data = JSONObject(body).getJSONObject("data")
            data.optString("url").ifEmpty { data.getString("display_url") }
        }

    /** 잔디 토픽에 충전 기록을 올린다. imageUrl이 null이면 글만 올린다. */
    suspend fun postRecord(
        webhookUrl: String,
        car: String,
        kwh: String,
        whenText: String,
        reporter: String,
        memo: String,
        imageUrl: String?,
    ) = withContext(Dispatchers.IO) {
        val info = JSONArray()
        fun item(title: String, desc: String, img: String? = null) {
            val o = JSONObject().put("title", title).put("description", desc)
            if (img != null) o.put("imageUrl", img)
            info.put(o)
        }
        item("차량", car)
        item("충전량", "$kwh kWh")
        item("충전 일시", whenText)
        if (reporter.isNotEmpty()) item("기록자", reporter)
        if (memo.isNotEmpty()) item("메모", memo)
        if (imageUrl != null) item("충전 완료 사진", "[원본 보기]($imageUrl)", imageUrl)

        val json = JSONObject()
            .put("body", if (reporter.isNotEmpty()) "[전기차 충전] $car · $kwh kWh · $reporter" else "[전기차 충전] $car · $kwh kWh")
            .put("connectColor", "#1E8E3E")
            .put("connectInfo", info)
        send(webhookUrl, json)
    }

    /** 설정 화면의 '시험 전송'. */
    suspend fun postTest(webhookUrl: String, reporter: String) = withContext(Dispatchers.IO) {
        send(webhookUrl, JSONObject().put("body", "[전기차 충전] 앱 연결 시험 메시지입니다. ($reporter)"))
    }

    private fun send(webhookUrl: String, json: JSONObject) {
        val conn = (URL(webhookUrl).openConnection() as HttpURLConnection)
        conn.setRequestProperty("Accept", "application/vnd.tosslab.jandi-v2+json")
        val (code, body) = post(conn, "application/json", json.toString().toByteArray())
        if (code !in 200..299) throw IOException("잔디 전송 실패 ($code): ${body.take(200)}")
    }

    private fun post(url: String, type: String, data: ByteArray): Pair<Int, String> =
        post(URL(url).openConnection() as HttpURLConnection, type, data)

    private fun post(conn: HttpURLConnection, type: String, data: ByteArray): Pair<Int, String> {
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "$type; charset=utf-8")
            conn.outputStream.use { it.write(data) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return code to body
        } finally {
            conn.disconnect()
        }
    }
}
