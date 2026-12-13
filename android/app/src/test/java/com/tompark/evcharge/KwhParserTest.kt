package com.tompark.evcharge

import com.tompark.evcharge.KwhParser.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KwhParserTest {

    @Test fun picksSessionNotCumulative() {
        val lines = listOf(
            OcrLine("충전완료", 40, 760),
            OcrLine("Completed", 30, 805),
            OcrLine("20.68 kwh", 28, 840),
            OcrLine("1573.68kwh ver230721", 16, 880),
        )
        assertEquals(20.68, KwhParser.pick(lines)!!, 1e-9)
    }

    @Test fun cumulativeSplitFromVersion() {
        val lines = listOf(
            OcrLine("20.68kwh", 28, 840),
            OcrLine("1573.68wh", 16, 880),
            OcrLine("ver230721", 16, 880),
        )
        assertEquals(20.68, KwhParser.pick(lines)!!, 1e-9)
    }

    @Test fun smallCumulativeStillLosesOnHeight() {
        // 새 충전기라 누적량이 작아도 글씨 크기로 구분
        val lines = listOf(
            OcrLine("12.40 kWh", 30, 840),
            OcrLine("85.20 kWh", 15, 880),
        )
        assertEquals(12.40, KwhParser.pick(lines)!!, 1e-9)
    }

    @Test fun commaAndOcrConfusion() {
        assertEquals(20.68, KwhParser.pick(listOf(OcrLine("2O,68 kwh", 28, 0)))!!, 1e-9)
        assertEquals(31.05, KwhParser.pick(listOf(OcrLine("31.O5kWh", 28, 0)))!!, 1e-9)
    }

    @Test fun nothingFound() {
        assertNull(KwhParser.pick(listOf(OcrLine("Completed", 30, 0), OcrLine("ver230721", 16, 0))))
        assertNull(KwhParser.pick(emptyList()))
    }

    @Test fun format() {
        assertEquals("20.60", KwhParser.format(20.6))
    }

    @Test fun chargingScreen() {
        val lines = listOf(
            OcrLine("충전중", 30, 600),
            OcrLine("Charging", 22, 625),
            OcrLine("2.36 kwh", 18, 640),
            OcrLine("1595.84kwh ver230721", 12, 657),
        )
        assertEquals(KwhParser.Status.CHARGING, KwhParser.status(lines))
        assertEquals(2.36, KwhParser.pick(lines)!!, 1e-9)
    }

    @Test fun completedScreen() {
        assertEquals(KwhParser.Status.COMPLETED,
            KwhParser.status(listOf(OcrLine("Completed", 30, 0), OcrLine("20.68 kwh", 28, 0))))
        assertEquals(KwhParser.Status.COMPLETED,
            KwhParser.status(listOf(OcrLine("C0mpleted", 30, 0))))
        assertEquals(KwhParser.Status.UNKNOWN,
            KwhParser.status(listOf(OcrLine("20.68 kwh", 28, 0))))
    }

    @Test fun displayBoxAroundScreenText() {
        // 1116x1533 사진 속 충전기 화면 글자 위치 (첫 번째 예시 사진 기준)
        val lines = listOf(
            OcrLine("RFID", 30, 115, 430, 520),
            OcrLine("충전완료", 40, 755, 430, 580),
            OcrLine("Completed", 30, 800, 428, 578),
            OcrLine("20.68kwh", 27, 838, 487, 600),
            OcrLine("1573.68kwh", 22, 880, 397, 515),
            OcrLine("ver230721", 22, 880, 543, 650),
        )
        val box = KwhParser.displayBox(lines, 1116, 1533)!!
        // RFID 로고는 빠지고 화면 부분만
        assert(box.top > 600 && box.top < 700) { "top=${box.top}" }
        assert(box.bottom in 900..1000) { "bottom=${box.bottom}" }
        assert(box.left in 300..400) { "left=${box.left}" }
        assert(box.right in 650..760) { "right=${box.right}" }
    }

    @Test fun noDisplayTextNoCrop() {
        assertNull(KwhParser.displayBox(listOf(OcrLine("RFID", 30, 115, 430, 520)), 1116, 1533))
    }
}

