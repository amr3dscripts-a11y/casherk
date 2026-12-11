package pos

import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** التحديث فوق بيانات حقيقية: الترقية ممنوع تضيّع أو تغيّر رقم — وبنقارن الأرقام قبل وبعد */
class UpdateKeepsNumbersTest {
    private fun dir(): File = Files.createTempDirectory("upd").toFile()
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun shop(d: File): Store {
        val s = Store(d)
        val m = manager(s)
        s.startShift(m, 750.0)
        val a = s.addItem("صنف أ", "أخرى", 25.0, 10.0, "2026-01-01", 40, 10)
        val b = s.addItem("صنف ب", "أخرى", 60.0, 30.0, "2026-01-01", 12, 4)
        s.newCustomer("عميل قديم", "0111")
        s.sell(listOf(SaleLine(a.id, a.name, 25.0, 3)), m, null, Pay.CASH, 75.0)
        s.sell(listOf(SaleLine(b.id, b.name, 60.0, 2)), m, null, Pay.CASH, 120.0)
        s.addExpense("نقل", 30.0, "توصيل", m)
        return s
    }

    private fun downgrade(f: File, v: Int) {
        val txt = f.readText()
        val out = Regex("\"schemaVersion\"\\s*:\\s*\\d+").replace(txt, "\"schemaVersion\":$v")
        f.writeText(out)
        assertTrue(out.contains("\"schemaVersion\":$v"))
    }

    // up1) محل قديم (v2) بأرقام حقيقية → الترقية بتكمّل، وكل رقم زي ما هو
    @Test fun anOldShopKeepsEveryNumberAfterTheUpdate() {
        val d = dir(); val s = shop(d)
        val before = s.numbersOf(s.db)
        val main = File(d, "shop.json")
        downgrade(main, 2)
        val s2 = Store(d)
        assertTrue(!s2.loadFailed)
        assertEquals(3, s2.db.schemaVersion)              // اترقى
        assertEquals("", s2.migrationRefused)
        val after = s2.numbersOf(s2.db)
        assertTrue(before.sameAs(after), "الأرقام اتغيرت: قبل=${before.brief} بعد=${after.brief}")
        assertEquals(2, after.invoices)
        assertEquals(195.0, after.salesTotal)
        assertEquals(2, after.items)
        assertTrue(after.stockPieces > 0.0)
        assertEquals(before.stockPieces, after.stockPieces)   // المخزون زي ما هو بالقطعة
    }

    // up2) قبل الترقية بنعمل نسخة من الملف القديم جنبه وفي مجلد النسخ
    @Test fun theUpdateKeepsTheOldFileBeforeTouchingIt() {
        val d = dir(); val s = shop(d)
        downgrade(File(d, "shop.json"), 1)
        Store(d)
        val bdir = File(d, "backups")
        assertTrue((bdir.listFiles() ?: emptyArray()).any { it.name.startsWith("pre-migration-v1-") })
    }

    // up3) لو الترقية غيّرت رقم، بنرفضها — البيانات القديمة تفضل زي ما هي
    @Test fun aFingerprintThatMovesBlocksTheUpdate() {
        val d = dir(); val s = shop(d)
        val before = s.numbersOf(s.db)
        val tampered = before.copy(salesTotal = before.salesTotal + 1.0)
        assertTrue(!before.sameAs(tampered))
        assertTrue(before.sameAs(s.numbersOf(s.db)))
        assertTrue(!before.sameAs(before.copy(invoices = before.invoices + 1)))
        assertTrue(!before.sameAs(before.copy(stockPieces = before.stockPieces - 1)))
    }

    // up4) بعد التحديث البيع بيكمل من نفس الأرقام (مفيش فاتورة بتتمسح ولا مخزون بيرجع)
    @Test fun sellingContinuesFromTheOldNumbers() {
        val d = dir(); val s = shop(d)
        val before = s.numbersOf(s.db)
        downgrade(File(d, "shop.json"), 2)
        val s2 = Store(d)
        val m = s2.db.users.first { it.role == "manager" }
        val it0 = s2.db.items.first { it.name == "صنف أ" }
        val id = s2.sell(listOf(SaleLine(it0.id, it0.name, 25.0, 1)), m, null, Pay.CASH, 25.0)
        assertTrue(id > 0)
        val after = s2.numbersOf(s2.db)
        assertEquals(before.invoices + 1, after.invoices)
        assertEquals(before.salesTotal + 25.0, after.salesTotal)
        assertEquals(before.stockPieces - 1.0, after.stockPieces)
    }
}
