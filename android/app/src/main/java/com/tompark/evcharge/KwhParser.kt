package com.tompark.evcharge

/**
 * 충전기 화면 OCR 결과에서 "이번 충전량(kWh)"을 골라낸다.
 *
 * 충전기 화면 예:
 *   충전완료 / Completed
 *   20.68 kwh              ← 이번 충전량 (큰 글씨)
 *   1573.68 kwh  ver230721 ← 누적 사용량, 펌웨어 버전 (작은 글씨)
 *
 * 규칙
 *  1. "ver"가 들어간 줄(버전 표시)은 버린다.
 *  2. 소수점 숫자(예: 20.68, 20,68)만 후보로 삼는다.
 *  3. 한 번 충전으로 나올 수 없는 값(MAX_SESSION_KWH 초과)은 버린다. → 누적량 제거
 *  4. 남은 후보 중 글자 높이가 가장 큰 것(= 가장 큰 글씨)을 고른다.
 *     높이가 비슷하면(15% 이내) kWh 표시가 붙은 줄, 그다음 화면 위쪽 줄을 우선한다.
 */
object KwhParser {

    /** 한 번 충전으로 나올 수 있는 최대값. 회사 차량 배터리 용량보다 넉넉히 크게. */
    const val MAX_SESSION_KWH = 150.0

    data class OcrLine(
        val text: String,
        val height: Int,
        val top: Int,
        val left: Int = 0,
        val right: Int = 0,
    ) {
        val bottom: Int get() = top + height
    }

    /** 잘라낼 영역 (픽셀) */
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    private val DISPLAY_WORDS = Regex("""c[o0]mpl|charg|충전|kw|ver\s?\d|\d[.,]\d""", RegexOption.IGNORE_CASE)

    /**
     * 충전기 디스플레이 부분의 영역을 찾는다.
     * 화면 글자(충전완료/Completed/Charging, kWh 숫자, ver…)의 위치를 모두 감싸는 사각형을
     * 위아래·좌우로 넉넉히 넓혀 돌려준다. 디스플레이 글자를 못 찾으면 null (원본 그대로 사용).
     */
    fun displayBox(lines: List<OcrLine>, imageWidth: Int, imageHeight: Int): Box? {
        val hits = lines.filter { it.right > it.left && DISPLAY_WORDS.containsMatchIn(it.text) }
        if (hits.size < 2) return null
        var l = hits.minOf { it.left }
        var t = hits.minOf { it.top }
        var r = hits.maxOf { it.right }
        var b = hits.maxOf { it.bottom }
        // 글자 영역 둘레로 여백: 좌우 25%, 위 45%(아이콘 자리), 아래 25%
        val w = r - l
        val h = b - t
        l -= (w * 0.25).toInt(); r += (w * 0.25).toInt()
        t -= (h * 0.45).toInt(); b += (h * 0.25).toInt()
        // 너무 납작하지 않게 가로:세로 4:3 이상으로 세로를 늘린다
        val minH = ((r - l) * 0.75).toInt()
        if (b - t < minH) {
            val extra = (minH - (b - t)) / 2
            t -= extra; b += extra
        }
        val box = Box(
            l.coerceAtLeast(0), t.coerceAtLeast(0),
            r.coerceAtMost(imageWidth), b.coerceAtMost(imageHeight),
        )
        // 잘라도 거의 원본 크기면 자를 의미가 없다
        if (box.width * box.height > imageWidth * imageHeight * 0.8) return null
        return box
    }

    private val NUMBER = Regex("""(\d{1,4})\s?[.,·]\s?(\d{1,2})(?!\d)""")

    fun pick(lines: List<OcrLine>): Double? {
        data class Cand(val value: Double, val height: Int, val top: Int, val hasKwh: Boolean)

        val cands = mutableListOf<Cand>()
        for (line in lines) {
            val raw = line.text
            if (raw.contains("ver", ignoreCase = true)) continue
            val text = fixDigits(raw)
            val hasKwh = text.contains("kw", ignoreCase = true)
            for (m in NUMBER.findAll(text)) {
                val v = "${m.groupValues[1]}.${m.groupValues[2]}".toDoubleOrNull() ?: continue
                if (v <= 0.0 || v > MAX_SESSION_KWH) continue
                cands += Cand(v, line.height, line.top, hasKwh)
            }
        }
        if (cands.isEmpty()) return null

        val maxH = cands.maxOf { it.height }
        val big = cands.filter { it.height >= maxH * 0.85 }
        val best = big.sortedWith(
            compareByDescending<Cand> { it.hasKwh }
                .thenBy { it.top }
        ).first()
        return best.value
    }

    /** 숫자 사이에 끼어 있는 O/o/D → 0, l/I/| → 1, S → 5 같은 흔한 오인식을 고친다. */
    internal fun fixDigits(s: String): String {
        val map = mapOf('O' to '0', 'o' to '0', 'D' to '0', 'l' to '1', 'I' to '1', '|' to '1', 'S' to '5')
        val chars = s.toCharArray()
        fun isNumLike(c: Char) = c.isDigit() || c == '.' || c == ','
        for (i in chars.indices) {
            val r = map[chars[i]] ?: continue
            val prev = if (i > 0) chars[i - 1] else ' '
            val next = if (i < chars.size - 1) chars[i + 1] else ' '
            if (isNumLike(prev) && isNumLike(next)) {
                chars[i] = r
            }
        }
        return String(chars)
    }

    enum class Status { COMPLETED, CHARGING, UNKNOWN }

    /**
     * 화면 상태 판단. 충전기 화면에는 영문 "Completed"(충전완료) 또는 "Charging"(충전중)이 함께 나온다.
     * OCR이 글자를 조금 틀려도 잡히도록 앞부분만 본다.
     */
    fun status(lines: List<OcrLine>): Status {
        val all = lines.joinToString(" ") { it.text }.lowercase()
        return when {
            Regex("""c[o0]mpl|ompleted|충전\s?완료""").containsMatchIn(all) -> Status.COMPLETED
            Regex("""charg|harging|충전\s?중""").containsMatchIn(all) -> Status.CHARGING
            else -> Status.UNKNOWN
        }
    }

    fun format(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
}
