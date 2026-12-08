package pos

import pos.data.PsDevice
import pos.data.Store
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** الجلسة المجهّزة: العدّاد مابيمشيش غير لما الكاشير يدوس «بدء الجلسة» */
class PsPendingStartTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("pstest").toFile())

    @Test fun preparedSessionDoesNotRunTheClock() {
        val s = newStore()
        s.psSaveDevice(PsDevice(name = "جهاز 1", singleRate = 20.0, multiRate = 30.0))
        val dev = s.psDevices().first()
        val id = s.psStart(dev, false, "مدير", customerName = "أحمد", pending = true)
        assertTrue(id > 0, "الجلسة المجهّزة لازم تتسجل")
        val ss = s.db.psSessions.first { it.id == id }
        assertTrue(ss.pending)
        assertEquals("", ss.startTs, "من غير وقت بداية = العدّاد واقف")
        assertEquals(0, s.psMinutes(ss))
        assertEquals(0, s.psSeconds(ss))
    }

    @Test fun startNowBeginsTheClock() {
        val s = newStore()
        s.psSaveDevice(PsDevice(name = "جهاز 1", singleRate = 20.0, multiRate = 30.0))
        val dev = s.psDevices().first()
        val id = s.psStart(dev, true, "مدير", pending = true)
        assertNull(s.psStartNow(id))
        val after = s.db.psSessions.first { it.id == id }
        assertFalse(after.pending, "بعد البدء مابقاش مجهّز")
        assertTrue(after.startTs.isNotBlank(), "الوقت بيبدأ من لحظة البدء")
        assertTrue(after.multi, "نوع الجلسة (ملتي) بيفضل زي ما اتجهّز")
    }

    @Test fun startNowOnRunningSessionChangesNothing() {
        val s = newStore()
        s.psSaveDevice(PsDevice(name = "جهاز 1", singleRate = 20.0))
        val dev = s.psDevices().first()
        val id = s.psStart(dev, false, "مدير")
        val before = s.db.psSessions.first { it.id == id }.startTs
        assertNull(s.psStartNow(id))
        assertEquals(before, s.db.psSessions.first { it.id == id }.startTs)
    }
}

class PsSecondsParseTest {
    @Test fun nineDigitFractionStillCounts() {
        val s = Store(java.nio.file.Files.createTempDirectory("pstest2").toFile())
        val sess = pos.data.PsSession(id = 1, deviceId = 1, deviceName = "جهاز 1", startTs = "2026-12-08T05:21:55.054265984")
        val secs = s.psSeconds(sess, until = "2026-12-08T05:22:30.100000000")
        assertEquals(35, secs, "العدّاد لازم يحسب الثواني مهما كانت دقة الكسر")
    }
}
