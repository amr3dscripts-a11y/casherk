package pos

import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** النسخة الاحتياطية والاسترجاع المتجرب: الأرقام قبل = الأرقام بعد، ومفيش حاجة تضيع في الطريق */
class BackupRestoreTest {
    private fun dir(): File = Files.createTempDirectory("bk").toFile()
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun shop(d: File): Store {
        val s = Store(d)
        val m = manager(s)
        s.startShift(m, 1000.0)
        val a = s.addItem("صنف أ", "أخرى", 25.0, 10.0, "2026-01-01", 100, 0)
        val b = s.addItem("صنف ب", "أخرى", 40.0, 15.0, "2026-01-01", 50, 0)
        s.newCustomer("عميل", "0100")
        assertTrue(s.sell(listOf(SaleLine(a.id, a.name, 25.0, 3)), m, null, Pay.CASH, 75.0) > 0)
        assertTrue(s.sell(listOf(SaleLine(b.id, b.name, 40.0, 2)), m, null, Pay.CASH, 80.0) > 0)
        return s
    }

    // bk1) نسخة دلوقتي: بتتحفظ وبأرقام مطابقة للجهاز
    @Test fun aBackupNowMatchesTheDeviceNumbers() {
        val d = dir(); val s = shop(d)
        assertNull(s.backupNowLocal())
        val list = s.localBackupList()
        assertTrue(list.isNotEmpty())
        val live = s.liveSummary()
        val top = list.first()
        assertEquals(live.invoices, top.invoices)
        assertEquals(live.salesTotal, top.salesTotal)
        assertEquals(live.items, top.items)
        assertEquals(live.customers, top.customers)
        assertTrue(top.sizeKb > 0)
        assertTrue(top.whenTs.isNotBlank())
    }

    // bk2) استرجاع متجرب: نمسح كل حاجة (محل جديد فاضي) وبعدين نسترجع — نفس الأرقام بالقرش
    @Test fun restoringGivesBackTheSameNumbers() {
        val d = dir(); val s = shop(d)
        val before = s.liveSummary()
        assertNull(s.backupNowLocal())
        val name = s.localBackupList().first().file
        s.startFresh()
        assertEquals(0, s.db.invoices.size)
        assertNull(s.restoreFromLocal(name))
        val after = s.liveSummary()
        assertEquals(before.invoices, after.invoices)
        assertEquals(before.salesTotal, after.salesTotal)
        assertEquals(before.items, after.items)
        assertEquals(before.customers, after.customers)
        assertEquals(before.shifts, after.shifts)
        // ولسه شغال بعد الاسترجاع: بيع جديد بيمشي عادي
        val m = s.db.users.first { it.role == "manager" }
        val it0 = s.db.items.first()
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, it0.salePrice, 1)), m, null, Pay.CASH, it0.salePrice) > 0)
    }

    // bk3) نسخة مش موجودة: رسالة واضحة والبيانات ما تتغيّرش
    @Test fun aMissingBackupChangesNothing() {
        val d = dir(); val s = shop(d)
        val before = s.liveSummary()
        assertEquals("النسخة مش موجودة", s.restoreFromLocal("shop-لا-يوجد.json"))
        assertEquals(before.invoices, s.liveSummary().invoices)
    }

    // bk4) قبل أي استرجاع بنحتفظ بالحالي جنبه
    @Test fun theRestoreKeepsTheOldFileNextToIt() {
        val d = dir(); val s = shop(d)
        assertNull(s.backupNowLocal())
        val name = s.localBackupList().first().file
        assertNull(s.restoreFromLocal(name))
        assertTrue((d.listFiles() ?: emptyArray()).any { it.name.startsWith("shop-before-restore-") })
    }

    // bk5) نسخة تالفة في مجلد النسخ ما تظهرش في القايمة
    @Test fun aBrokenBackupFileIsNotOffered() {
        val d = dir(); val s = shop(d)
        assertNull(s.backupNowLocal())
        val good = s.localBackupList().size
        File(d, "backups/shop-2020-01-01-00.json").writeText("{ مش JSON")
        assertEquals(good, s.localBackupList().size)
    }
}
