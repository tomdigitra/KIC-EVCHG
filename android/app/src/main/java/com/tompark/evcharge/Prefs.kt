package com.tompark.evcharge

import android.content.Context

/** 앱 설정 (폰 안에만 저장). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var webhookUrl: String
        get() = sp.getString("webhookUrl", null) ?: BuildConfig.DEFAULT_WEBHOOK
        set(v) = sp.edit().putString("webhookUrl", v.trim()).apply()

    var imgbbKey: String
        get() = sp.getString("imgbbKey", null) ?: BuildConfig.DEFAULT_IMGBB_KEY
        set(v) = sp.edit().putString("imgbbKey", v.trim()).apply()

    var car1: String
        get() = sp.getString("car1", null) ?: "GV70"
        set(v) = sp.edit().putString("car1", v.trim()).apply()

    var car2: String
        get() = sp.getString("car2", null) ?: "PV5"
        set(v) = sp.edit().putString("car2", v.trim()).apply()

    var reporter: String
        get() = sp.getString("reporter", "")!!
        set(v) = sp.edit().putString("reporter", v.trim()).apply()

    /** 마지막으로 고른 차량 (1 또는 2, 0 = 없음) */
    var lastCar: Int
        get() = sp.getInt("lastCar", 0)
        set(v) = sp.edit().putInt("lastCar", v).apply()

    /** 이 폰에서 잔디에 올린 기록 (최신이 앞). "일시|차량|kWh" 형식, 최대 10개 보관 */
    var history: List<String>
        get() = sp.getString("history", "")!!.split("\n").filter { it.isNotBlank() }
        set(v) = sp.edit().putString("history", v.take(10).joinToString("\n")).apply()

    fun addHistory(whenText: String, car: String, kwh: String) {
        history = listOf("$whenText|$car|$kwh") + history
    }

    val isReady: Boolean
        get() = webhookUrl.startsWith("https://") && imgbbKey.isNotEmpty() &&
            car1.isNotEmpty() && car2.isNotEmpty() && reporter.isNotEmpty()
}
