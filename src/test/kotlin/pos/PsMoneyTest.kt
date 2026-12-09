package pos

import pos.data.PsDevice
import pos.data.PsSession
import pos.data.PsTierChange
import pos.data.Store
import java.nio.file.Files
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * فلوس الجلسة: الإيقاف مش بيتحسب، أقل مدة، مضاعف المساء، التقريب، وتغيير الشريحة.
 * كل رقم محسوب على وقت ثابت (until) عشان الاختبار مايعتمدش على الساعة.
 */
class PsMoneyTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("psmoney").toFile())

    private fun stamp(minusMinutes: Long): String =
        LocalDateTime.now().withNano(0).minusMinutes(minusMinutes).toString()

    private fun nowS(): String = LocalDateTime.now().withNano(0).toString()

    @Test fun pauseMinutesAreNotCharged() {
        val s = newStore()
        val sess = PsSession(id = 1, deviceId = 1, ratePerHour = 60.0, startTs = stamp(60), pausedTotalMin = 15)
        assertEquals(45, s.psMinutes(sess, nowS()), "الدقايق الموقوفة مش على العميل")
    }

    @Test fun minimumDurationFloorsTheBill() {
        val s = newStore()
        s.updateSettings { it.copy(psMinMinutes = 30) }
        val sess = PsSession(id = 1, deviceId = 1, ratePerHour = 20.0, startTs = stamp(10))
        assertEquals(10.0, s.psSessionTimeTotal(sess, 10, nowS()), 0.01, "١٠ دقايق بتتحسب ٣٠ بسعر ٢٠/س")
    }

    @Test fun vipHasItsOwnMinimum() {
        val s = newStore()
        s.psSaveDevice(PsDevice(id = 0, name = "جهاز VIP", kind = "VIP", singleRate = 60.0))
        val dev = s.psDevices().first()
        s.updateSettings { it.copy(psMinMinutes = 30, psVipMinMinutes = 60) }
        val sess = PsSession(id = 1, deviceId = dev.id, ratePerHour = 60.0, startTs = stamp(5))
        assertEquals(60.0, s.psSessionTimeTotal(sess, 5, nowS()), 0.01, "VIP أقل مدة ٦٠ دقيقة")
    }

    @Test fun eveningFactorMultipliesOnlyTheEveningShare() {
        val s = newStore()
        s.updateSettings { it.copy(psEveningFromHour = 18, psEveningFactor = 1.25) }
        // الجلسة نفسها من ١٧:٠٠ لـ ١٩:٠٠ بالظبط، والوقت الثابت هو اللي بيتحسب (مش الساعة الحالية)
        val start = LocalDateTime.now().withNano(0).toLocalDate().atTime(17, 0)
        val until = start.plusHours(2)
        val sess = PsSession(id = 1, deviceId = 1, ratePerHour = 20.0, startTs = start.toString())
        assertEquals(45.0, s.psSessionTimeTotal(sess, 120, until.toString()), 0.01, "ساعة بـ٢٠ + ساعة بـ٢٥ = ٤٥")
    }

    @Test fun roundingToThePound() {
        val s = newStore()
        s.updateSettings { it.copy(psRoundToPound = true) }
        val sess = PsSession(id = 1, deviceId = 1, ratePerHour = 20.0, startTs = stamp(7))
        assertEquals(2.0, s.psSessionTimeTotal(sess, 7, nowS()), 0.01, "٢.٣٣ بتتقرب لـ ٢")
    }

    @Test fun tierSwitchBillsEachSegmentAtItsOwnRate() {
        val s = newStore()
        val now = LocalDateTime.now().withNano(0)
        val start = now.minusMinutes(60)
        val changeAt = start.plusMinutes(30)
        val sess = PsSession(
            id = 1, deviceId = 1, ratePerHour = 20.0, startTs = start.toString(),
            tierLog = listOf(PsTierChange(ts = changeAt.toString(), from = "single", to = "multi", fromRate = 10.0, rate = 20.0, user = "مدير"))
        )
        assertEquals(15.0, s.psSessionTimeTotal(sess, 60, now.toString()), 0.01, "نص ساعة بـ١٠ + نص ساعة بـ٢٠ = ١٥")
    }
}
