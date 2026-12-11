package pos

import pos.data.*
import java.nio.file.Files
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * تسوية لاعب في نص جلسة الملتي: كل فترة بعدد لاعبينها تتقاسم عليهم،
 * ونصيب اللي مشي = مجموع فتراته، والجلسة تكمل والعدّاد مايقفش.
 * البند اختياري: الجلسة العادية (لاعب واحد، من غير تسويات) بتقفل زي ما هي بالظبط.
 */
class PlayerSettleTest {
    private fun store(): Store = Store(Files.createTempDirectory("psplayer").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun stamp(mins: Int): String = LocalDateTime.now().plusMinutes(mins.toLong()).withNano(0).toString()

    // ١) الحساب بالفترات: ٤ لاعبين نص ساعة، وبعدها ٣ نص ساعة
    @Test fun shareFollowsTheIntervals() {
        val s = store()
        val start = LocalDateTime.now().minusMinutes(60).withNano(0).toString()
        val change = LocalDateTime.now().minusMinutes(30).withNano(0).toString()
        val sess = PsSession(id = 1, deviceId = 1, deviceName = "جهاز 1", multi = true, tier = "multi",
            ratePerHour = 60.0, startTs = start, open = true, players = 4,
            playerLog = listOf(PsPlayerChange(change, 4, 3, 4, "مدير")))
        val until = LocalDateTime.now().withNano(0).toString()
        val p1 = s.psPlayerShare(sess, 1, until)
        val p4 = s.psPlayerShare(sess, 4, until)
        assertEquals(17.5, p1, "اللي قعد للساعة كلها: نصيبه في أول نص ساعة ربع السعر + تلت السعر في التاني")
        assertEquals(7.5, p4, "اللي مشي بعد نص ساعة: نصيبه ربع السعر نص ساعة بس")
        assertEquals(60.0, Math.round((p1 * 3 + p4) * 100.0) / 100.0, "مجموع أنصبة اللاعبين = إجمالي وقت الجلسة")
    }

    // ٢) تسوية لاعب في النص: فاتورة لوحده، الجلسة تكمل، العدد ينزل، وأصنافه تخرج معاه
    @Test fun settlePlayerMidSession() {
        val s = store(); val m = manager(s)
        s.startShift(m, 1000.0)
        s.psSaveDevice(PsDevice(id = 1, name = "جهاز 1", kind = "PS5", singleRate = 40.0, multiRate = 60.0))
        s.addItem("شاي", "مشروبات", 15.0, 5.0, "2026-01-01", 10, 2)
        val item = s.db.items.first()
        val dev = s.psDevices().first()
        val id = s.psStart(dev, multi = true, user = m.name, tier = "multi")
        assertTrue(id > 0)
        assertNull(s.psSetPlayers(id, 4, m.name))
        assertNull(s.psAddItem(id, item.id, 2))
        // وقت محدد من بداية الجلسة بالظبط (٣٠ دقيقة) عشان الحساب يبقى ثابت
        val until = LocalDateTime.parse(s.db.psSessions.first { it.id == id }.startTs).plusMinutes(30).toString()
        val (inv, err) = s.psSettlePlayer(id, 2, Pay.CASH, m, until)
        assertNull(err, "التسوية المفروض تتم: $err")
        assertTrue(inv > 0, "اللاعب لازم تطلع له فاتورة")
        val sess = s.db.psSessions.first { it.id == id }
        assertTrue(sess.open, "الجلسة بتكمل للباقي")
        assertEquals(3, sess.players, "العدد نزل ٤ لـ٣")
        assertEquals(1, sess.settlements.size, "التسوية مسجلة على الجلسة")
        assertTrue(sess.lines.none { it.player == 2 }, "أصناف اللاعب خرجت معاه")
        val st = sess.settlements.first()
        assertEquals(2, st.player)
        assertEquals(7.5, st.timeShare, "نصيبه من الوقت: ٤ لاعبين نص ساعة")
        assertEquals(15.0, st.linesTotal, "أصنافه هو")
        assertEquals(22.5, st.amount, "اللي اتحصّل منه")
        assertEquals(inv, st.invoiceId)
        assertTrue(s.db.invoices.any { it.id == inv && it.total == 22.5 }, "الفاتورة بمبلغه بالظبط")
    }

    // ٣) عند الإغلاق: الإجمالي ناقص اللي اتحصّل من اللي مشي، والجلسة العادية زي ما هي
    @Test fun finalSettleDeductsSettledPlayers() {
        val s = store(); val m = manager(s)
        s.startShift(m, 1000.0)
        s.psSaveDevice(PsDevice(id = 1, name = "جهاز 1", kind = "PS5", singleRate = 40.0, multiRate = 60.0))
        val dev = s.psDevices().first()
        val id = s.psStart(dev, multi = true, user = m.name, tier = "multi")
        assertNull(s.psSetPlayers(id, 4, m.name))
        val until = LocalDateTime.parse(s.db.psSessions.first { it.id == id }.startTs).plusMinutes(30).toString()
        assertNull(s.psSettlePlayer(id, 4, Pay.CASH, m, until).second)
        val sess = s.db.psSessions.first { it.id == id }
        val settled = s.psSettledTime(sess)
        val full = s.psSessionTimeTotal(sess, s.psMinutes(sess))
        val (inv, err) = s.psSettle(id, Pay.CASH, by = m)
        assertNull(err, "الإغلاق المفروض يتم: $err")
        val finalInv = s.db.invoices.first { it.id == inv }
        val expected = Math.round((full - settled) * 100.0) / 100.0
        assertEquals(expected, Math.round(finalInv.lines.filter { it.itemId.startsWith("ps:time") }.sumOf { it.total } * 100.0) / 100.0,
            "الفاتورة النهائية = إجمالي الوقت ناقص اللي اتحصّل من اللاعب اللي مشي")
        assertTrue(s.db.psSessions.first { it.id == id }.settlements.isNotEmpty(), "التسويات محفوظة على الجلسة")

        // جلسة عادية من غير أي تسويات: نفس السلوك القديم بالظبط
        val s2 = store(); val m2 = manager(s2)
        s2.startShift(m2, 1000.0)
        s2.psSaveDevice(PsDevice(id = 1, name = "جهاز 1", kind = "PS5", singleRate = 40.0, multiRate = 60.0))
        val id2 = s2.psStart(s2.psDevices().first(), multi = false, user = m2.name, tier = "single")
        val sess2 = s2.db.psSessions.first { it.id == id2 }
        assertEquals(1, s2.psPlayers(sess2), "جلسة عادية = لاعب واحد")
        assertEquals(0.0, s2.psSettledTime(sess2), "مفيش تسويات في الجلسة العادية")
        assertNotNull(s2.psSettlePlayer(id2, 1, Pay.CASH, m2).second, "مايتعملش تسوية لاعب في جلسة لاعب واحد")
    }

    // ٤) الرقم اللي الشيت بيوريه للكاشير = الرقم اللي الفاتورة النهائية بتحصّله بالظبط
    @Test fun sheetAndCloseReadTheSameNumber() {
        val s = store(); val m = manager(s)
        s.startShift(m, 1000.0)
        s.psSaveDevice(PsDevice(id = 1, name = "جهاز 1", kind = "PS5", singleRate = 40.0, multiRate = 60.0))
        val id = s.psStart(s.psDevices().first(), multi = true, user = m.name, tier = "multi")
        assertNull(s.psSetPlayers(id, 4, m.name))
        val sess0 = s.db.psSessions.first { it.id == id }
        val at = LocalDateTime.parse(sess0.startTs).plusMinutes(30).toString()
        assertNull(s.psSettlePlayer(id, 1, Pay.CASH, m, at).second)
        val sess = s.db.psSessions.first { it.id == id }
        // بعد ما لاعب مشي: المطلوب في الشيت = وقت الجلسة ناقص اللي اتحصّل (مش الوقت كامل)
        val full = s.psSessionTimeTotal(sess, 30)
        val remaining = s.psRemainingTime(sess, 30)
        assertEquals(22.5, remaining, "٤ لاعبين نص ساعة = ٣٠، اتحصّل ٧.٥ من لاعب، الباقي ٢٢.٥")
        assertEquals(Math.round((full - s.psSettledTime(sess)) * 100.0) / 100.0, remaining,
            "الشيت والقفل بيقروا نفس الرقم")
        val (inv, err) = s.psSettle(id, Pay.CASH, by = m)
        assertNull(err, "الإغلاق المفروض يتم: $err")
        val finalInv = s.db.invoices.first { it.id == inv }
        val onBill = Math.round(finalInv.lines.filter { it.itemId.startsWith("ps:time") }.sumOf { it.total } * 100.0) / 100.0
        assertEquals(remaining, onBill, "الفاتورة النهائية = نفس رقم الشيت بالقرش")
    }
}
