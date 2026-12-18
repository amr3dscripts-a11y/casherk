package pos

import pos.data.MobileCount
import pos.data.MobileCountLine
import pos.data.nowStamp
import pos.data.Store
import pos.licence.LicPhase
import pos.licence.Licence
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * النجاح الكاذب في المسارات اللي بتأثر على حسابات وبيانات:
 * قفل الشيفت، اعتماد الجرد (والجرد من الموبايل)، ورفع الأسعار.
 *
 * القاعدة: لو الكتابة اترفضت (ترخيص قراءة فقط) أو الحفظ على القرص فشل،
 * الدالة **ماتقولش نجاحش** — ترجّع فشل، والشاشة تفضل مفتوحة والرسالة تقول السبب.
 * والنجاح الطبيعي لازم يفضل شغال.
 */
class FalseSuccessTest {

    private fun dir(): File = Files.createTempDirectory("fs").toFile()

    /** قرص بيفشل في الكتابة: مجلد مكان الملف المؤقت (زي ما MutationGuardTest بيعمل) */
    private fun brokenDisk(d: File) { File(d, "shop.tmp").mkdirs() }

    private fun manager(s: Store) = pos.data.User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun withLicence(phase: LicPhase, body: () -> Unit) {
        val saved = Licence.phase
        try { Licence.phase = phase; body() } finally { Licence.phase = saved }
    }

    // ---------- ١) قفل الشيفت ----------

    /** ترخيص قراءة فقط: القفلة ماترجّعش شيفت مقفول، والوردية تفضل مفتوحة */
    @Test fun closingAShiftUnderAReadOnlyLicenceDoesNotPretendToClose() {
        val s = Store(dir())
        val m = manager(s)
        s.startShift(m, 500.0)
        assertNotNull(s.openShiftOf(m), "الوردية مش مفتوحة أصلًا")
        withLicence(LicPhase.READ_ONLY) {
            val closed = s.closeShift(m, 500.0)
            assertNull(closed, "closeShift رجّع شيفت مقفول والكتابة مرفوضة — نجاح كاذب")
        }
        assertNotNull(s.openShiftOf(m), "الوردية اتقفلت في الذاكرة رغم إن الكتابة اترفضت")
    }

    /** فشل الحفظ على القرص: نفس القاعدة */
    @Test fun closingAShiftWhenTheDiskSaveFailsDoesNotPretendToClose() {
        val d = dir()
        val s = Store(d)
        val m = manager(s)
        s.startShift(m, 500.0)
        brokenDisk(d)
        val closed = s.closeShift(m, 500.0)
        assertNull(closed, "closeShift قال إنه قفل والحفظ فشل — نجاح كاذب")
        assertTrue(s.writeFailed() != null, "مفيش رسالة فشل حفظ")
        assertTrue(!s.saveFailureKeptPendingChange)
        assertNotNull(s.openShiftOf(m))
        assertNotNull(Store(d).openShiftOf(m))
    }

    /** النجاح الطبيعي لسه شغال: الوردية بتتقفل فعلًا وبتتحفظ */
    @Test fun closingAShiftNormallyStillCloses() {
        val s = Store(dir())
        val m = manager(s)
        s.startShift(m, 500.0)
        val closed = s.closeShift(m, 500.0)
        assertNotNull(closed, "القفلة الطبيعية فشلت")
        assertTrue(closed!!.closed, "الشيفت مش متعلم عليه مقفول")
        assertNull(s.openShiftOf(m), "الوردية لسه مفتوحة بعد القفلة")
    }

    // ---------- ٢) اعتماد الجرد ----------

    /** ترخيص قراءة فقط: confirmCount ماترجعش صفر (اللي الشاشة بتقراه «مفيش فروق») — ترجّع فشل */
    @Test fun confirmingAStocktakeUnderAReadOnlyLicenceReportsFailureNotZero() {
        val s = Store(dir())
        val m = manager(s)
        val it0 = s.addItem("أرز", "بقالة", 20.0, 10.0, "2026-01-01", 10, 0)
        s.startCount(m, "shop")
        s.setCount(it0.id, 7)
        withLicence(LicPhase.READ_ONLY) {
            val n = s.confirmCount(m, emptyMap(), m.name)
            assertTrue(n < 0, "confirmCount رجّع $n والكتابة مرفوضة — الشاشة هتقول «مفيش فروق»")
        }
        assertNotNull(s.db.stocktake, "الجرد اتشال من الذاكرة رغم إن الاعتماد ماتسجّلش")
    }

    /** فشل الحفظ: نفس القاعدة */
    @Test fun confirmingAStocktakeWhenTheSaveFailsReportsFailure() {
        val d = dir()
        val s = Store(d)
        val m = manager(s)
        val it0 = s.addItem("سكر", "بقالة", 20.0, 10.0, "2026-01-01", 10, 0)
        s.startCount(m, "shop")
        s.setCount(it0.id, 4)
        brokenDisk(d)
        val n = s.confirmCount(m, mapOf(it0.id to "جرد"), m.name)
        assertTrue(n < 0, "confirmCount رجّع $n والحفظ فشل")
        assertNotNull(s.db.stocktake)
        assertNotNull(Store(d).db.stocktake)
        assertEquals(10, s.db.items.first { it.id == it0.id }.qty)
    }

    /** النجاح الطبيعي: الفرق بيتطبق ويتسجل */
    @Test fun confirmingAStocktakeNormallyStillAppliesTheDifference() {
        val s = Store(dir())
        val m = manager(s)
        val it0 = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 10, 0)
        s.startCount(m, "shop")
        s.setCount(it0.id, 6)
        val n = s.confirmCount(m, mapOf(it0.id to "تالف"), m.name)
        assertTrue(n > 0, "الاعتماد الطبيعي مارجّعش عدد تعديلات: $n")
        assertEquals(6, s.db.items.first { it.id == it0.id }.qty, "الكمية ماتعدلتش")
        assertNull(s.db.stocktake, "الجرد مازال مفتوح بعد الاعتماد")
    }

    // ---------- ٣) رفع الأسعار ----------

    /** ترخيص قراءة فقط: applyRaise ماترجّعش عدد الأصناف اللي «اترفعت» — ترجّع فشل */
    @Test fun raisingPricesUnderAReadOnlyLicenceReportsFailure() {
        val s = Store(dir())
        val m = manager(s)
        val it0 = s.addItem("جبنة", "بقالة", 100.0, 60.0, "2026-01-01", 5, 0)
        withLicence(LicPhase.READ_ONLY) {
            val n = s.applyRaise(setOf("بقالة"), 10.0, false)
            assertTrue(n < 0, "applyRaise رجّع $n والكتابة مرفوضة — الشاشة هتقول «اترفعت الأسعار»")
        }
        assertEquals(100.0, s.db.items.first { it.id == it0.id }.salePrice, "السعر اتغير في الذاكرة رغم إن الكتابة اترفضت")
    }

    /** فشل الحفظ: نفس القاعدة */
    @Test fun raisingPricesWhenTheSaveFailsReportsFailure() {
        val d = dir()
        val s = Store(d)
        val item = s.addItem("لبن", "بقالة", 50.0, 30.0, "2026-01-01", 5, 0)
        brokenDisk(d)
        val n = s.applyRaise(setOf("بقالة"), 10.0, false)
        assertTrue(n < 0, "applyRaise رجّع $n والحفظ فشل")
        assertEquals(50.0, s.db.items.first { it.id == item.id }.salePrice)
        assertEquals(50.0, Store(d).db.items.first { it.id == item.id }.salePrice)
        assertTrue(File(d, "shop.tmp").delete())
        assertEquals(1, s.applyRaise(setOf("بقالة"), 10.0, false))
        assertEquals(55.0, Store(d).db.items.first { it.id == item.id }.salePrice)
    }

    /** النجاح الطبيعي: الأسعار بتترفع فعلًا */
    @Test fun raisingPricesNormallyStillRaisesThem() {
        val s = Store(dir())
        val it0 = s.addItem("زيت", "بقالة", 100.0, 60.0, "2026-01-01", 5, 0)
        val n = s.applyRaise(setOf("بقالة"), 10.0, false)
        assertEquals(1, n, "عدد الأصناف اللي اترفعت غلط")
        assertEquals(110.0, s.db.items.first { it.id == it0.id }.salePrice, "السعر ماترفعش")
    }

    @Test fun managerForcedCloseStaysOpenUntilSaveSucceeds() {
        val d = dir()
        val s = Store(d)
        val manager = manager(s)
        val employee = pos.data.User("c1", "موظف", "cashier", "2222", "cashier").also { s.upsertUser(it) }
        assertNull(s.startShift(employee, 500.0))
        withLicence(LicPhase.READ_ONLY) { assertNull(s.closeShift(employee, 500.0, manager)) }
        assertNotNull(s.openShiftOf(employee))
        brokenDisk(d)
        assertNull(s.closeShift(employee, 500.0, manager))
        assertNotNull(s.openShiftOf(employee))
        assertNotNull(Store(d).openShiftOf(employee))
        assertTrue(File(d, "shop.tmp").delete())
        assertEquals(manager.name, s.closeShift(employee, 500.0, manager)?.closedBy)
        assertNull(Store(d).openShiftOf(employee))
    }

    @Test fun mobileCountStaysInReviewUntilSaveSucceeds() {
        val d = dir()
        val s = Store(d)
        val m = manager(s)
        val item = s.addItem("أرز", "بقالة", 20.0, 10.0, "2026-01-01", 10, 0, "555")
        s.importMobileCount(MobileCount(uuid = "c1", createdAt = nowStamp(), place = "shop",
            lines = listOf(MobileCountLine(lineId = "l1", name = "أرز", barcode = "555", countedQty = 7.0, note = "جرد"))))
        val apply = mapOf("l1" to 7)
        withLicence(LicPhase.READ_ONLY) { assertEquals(-1, s.applyMobileCount("c1", m, apply)) }
        assertEquals("submitted", s.db.mobileCounts.single().status)
        assertTrue(!s.countsDirty)
        brokenDisk(d)
        assertEquals(-1, s.applyMobileCount("c1", m, apply))
        assertEquals("submitted", s.db.mobileCounts.single().status)
        assertEquals(10, s.db.items.first { it.id == item.id }.qty)
        assertEquals("submitted", Store(d).db.mobileCounts.single().status)
        assertTrue(File(d, "shop.tmp").delete())
        assertEquals(1, s.applyMobileCount("c1", m, apply))
        val fresh = Store(d)
        assertEquals("applied", fresh.db.mobileCounts.single().status)
        assertEquals(7, fresh.db.items.first { it.id == item.id }.qty)
    }

}
