package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** الملابس: بيع المصفوفة بيطلّع تيكيت، سعر التيكيت هو الحاكم، والمرتجع استبدال أو رصيد (١٤ يوم + تيكيت) */
class ClothesTicketTest {
    private fun store(): Store = Store(Files.createTempDirectory("clothes").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    /** تيشيرت بمقاسين ولونين، وسعر الخلية ٢٥٠، وسعر الصنف ٢٠٠ */
    private fun shirt(s: Store): Item {
        val it = s.addItem("تيشيرت", "ملابس", 200.0, 100.0, "2026-01-01", 0, 0)
        assertNull(s.setMatrix(it.id, listOf("M", "L"), listOf("أسود", "أبيض")))
        assertNull(s.setVariantQty(it.id, "M", "أسود", 5, 250.0))
        assertNull(s.setVariantQty(it.id, "L", "أبيض", 4, 250.0))
        return s.db.items.first { i -> i.id == it.id }
    }

    // ct1) بيع مقاس/لون بيطلّع تيكيت بسعره وبالمقاس واللون والكاشير
    @Test fun matrixSaleIssuesATicket() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val t = shirt(s)
        val inv = s.sell(listOf(SaleLine(t.id, t.name, 250.0, 1, 1, size = "M", color = "أسود")), m, null, Pay.CASH, 250.0)
        assertTrue(inv > 0)
        val ticks = s.clothesTicketOf(inv)
        assertEquals(1, ticks.size)
        val tk = ticks.first()
        assertEquals("M", tk.size)
        assertEquals("أسود", tk.color)
        assertEquals(250.0, tk.price)
        assertEquals(250.0, tk.listPrice)
        assertEquals(0.0, tk.diff)
        assertTrue(!tk.hasDiff)
        assertTrue(tk.no.startsWith("T-"))
        assertEquals("مدير", tk.sellerName)
        assertEquals(1, tk.qty)
        // صنف عادي من غير مقاس مابيطلعش تيكيت
        val plain = s.addItem("كوب", "أخرى", 50.0, 20.0, "2026-01-01", 5, 0)
        val inv2 = s.sell(listOf(SaleLine(plain.id, plain.name, 50.0, 1)), m, null, Pay.CASH, 50.0)
        assertTrue(inv2 > 0)
        assertTrue(s.clothesTicketOf(inv2).isEmpty())
        // مايتكررش: نفس الفاتورة لو اتنادى عليها تاني مابتزوّدش تيكيت
        assertEquals(0, s.issueClothesTickets(inv, m))
        assertEquals(1, s.clothesTicketOf(inv).size)
    }

    // ct2) سعر التيكيت هو الحاكم: لو اتحاسب بسعر غير سعر النظام، الفرق بيتسجل وبيتنبّه عليه
    @Test fun ticketPriceGovernsAndTheDifferenceIsFlagged() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val t = shirt(s)
        // الكاشير حاسب على ٢٧٥ (سعر التيكيت اللي على القطعة) بدل ٢٥٠ في النظام
        val inv = s.sell(listOf(SaleLine(t.id, t.name, 275.0, 1, 1, size = "L", color = "أبيض")), m, null, Pay.CASH, 275.0)
        assertTrue(inv > 0)
        val tk = s.clothesTicketOf(inv).first()
        assertEquals(275.0, tk.price, "التيكيت بيسجل اللي اتحاسب عليه")
        assertEquals(250.0, tk.listPrice)
        assertEquals(25.0, tk.diff)
        assertTrue(tk.hasDiff)
        val diffs = s.clothesTicketDiffs()
        assertEquals(1, diffs.size)
        assertEquals(25.0, diffs.first().diff)
        // والفاتورة نفسها اتحصّل عليها ٢٧٥ — التيكيت هو الحاكم مش سعر الصنف
        assertEquals(275.0, s.db.invoices.first { it.id == inv }.total)
    }

    // ct3) مرتجع الملابس: مفيش كاش، والتيكيت شرط، والمدة ١٤ يوم
    @Test fun clothesReturnIsExchangeOrCreditWithATicketOnly() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val t = shirt(s)
        val inv = s.sell(listOf(SaleLine(t.id, t.name, 250.0, 1, 1, size = "M", color = "أسود")), m, null, Pay.CASH, 250.0)
        val line = s.db.invoices.first { it.id == inv }.lines.first()
        val back = listOf(line.copy(qty = 1))
        // كاش مرفوض
        val cashErr = s.returnItems(inv, back, Pay.CASH, m, reason = "مقوقسش")
        assertNotNull(cashErr)
        assertTrue(cashErr.contains("استبدال أو رصيد"), cashErr)
        // رصيد من غير عميل مرفوض (الفاتورة مش على عميل)
        assertNotNull(s.returnItems(inv, back, "balance", m, reason = "مقوقسش"))
        // استبدال مسموح
        assertNull(s.returnItems(inv, back, "exchange", m, reason = "مقوقسش"))
        assertEquals(1, s.returnRecs().count { it.invoiceId == inv })
        // تيكيت قديم (١٥ يوم) مرفوض — نفس حساب العمر اللي الحاجز بيستخدمه
        val tk = s.clothesTicketOf(inv).first()
        val old = tk.copy(workDay = java.time.LocalDate.now().minusDays(15).toString(), ts = java.time.LocalDate.now().minusDays(15).toString() + "T10:00")
        assertEquals(15, s.clothesTicketAgeDays(old))
        val oldErr = s.clothesReturnAgeProblem(s.clothesTicketAgeDays(old))
        assertNotNull(oldErr)
        assertTrue(oldErr.contains("مفيش مرتجع"), oldErr)
        assertNull(s.clothesReturnAgeProblem(s.clothesTicketAgeDays(tk)))   // تيكيت النهاردة تمام
    }

    // ct4) تقفيل يوم الملابس: التيكيتات والفرق والمرتجعات، وفواتير بمقاسات من غير تيكيت
    @Test fun dayCloseCountsTicketsDiffsAndReturns() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val t = shirt(s)
        val a = s.sell(listOf(SaleLine(t.id, t.name, 250.0, 1, 1, size = "M", color = "أسود")), m, null, Pay.CASH, 250.0)
        val b = s.sell(listOf(SaleLine(t.id, t.name, 275.0, 1, 1, size = "L", color = "أبيض")), m, null, Pay.CASH, 275.0)
        assertTrue(a > 0 && b > 0)
        val line = s.db.invoices.first { it.id == a }.lines.first()
        assertNull(s.returnItems(a, listOf(line.copy(qty = 1)), "exchange", m, reason = "مقاس غلط"))
        val c = s.clothesDayClose()
        assertEquals(2, c.tickets)
        assertEquals(2, c.pieces)
        assertEquals(525.0, c.total)
        assertEquals(1, c.diffTickets)
        assertEquals(25.0, c.diffTotal)
        assertEquals(1, c.exchanges)
        assertEquals(0, c.cashRefunds)
        assertEquals(2, c.invoicesWithSizes)
        assertEquals(0, c.invoicesWithoutTicket)
        // مفيش فاتورة مقاسات من غير تيكيت في محل شغال بالميزة
        assertEquals(0, s.clothesDayClose().invoicesWithoutTicket)
    }
}
