package pos

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * الاسترجاع من ملف تصدير حقيقي: محل عنده صنف بالكيلو وفاتورة عليه، نصدّر الأقسام ونستوردها
 * في محل فاضي. لازم الاسترجاع يكمّل من غير ما يرفض قسم.
 *
 * العيب اللي التست ده بيمسكه (RestoreTest.fullRoundTrip بيفشل عليه على جهاز فيه محل تجربة):
 * قسم «الأصناف» بيتفلتر بوحدات **النشاط الحالي للمحل الفاضي**، وقسم «الإعدادات» بييجي آخر واحد.
 * فالأصناف اللي بالكيلو بتتخطى، وبعدها الفواتير بتترفض «أصناف مش موجودة» — يعني استرجاع ناقص صامت.
 */
class RestoreOrderTest {

    private fun store(): Store = Store(Files.createTempDirectory("restore-order").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    /** محل مصدر: سوبر ماركت فيه صنف بالكيلو وصنف بالقطعة، وفاتورة على الاتنين */
    private fun source(): Store {
        val s = store()
        s.updateSettings { it.copy(businessType = "super") }
        val m = manager(s)
        s.startShift(m, 5000.0)
        val tomato = s.addItem("طماطم", "خضار وفاكهة", 12.0, 8.0, "", 0, 2)
        s.upsertItem(s.db.items.first { it.id == tomato.id }.copy(unitType = "kg"))
        val rice = s.addItem("رز", "بقالة جافة", 30.0, 25.0, "", 0, 2)
        s.receiveGoods(listOf(GoodsLine(tomato.id, 10, 1, 8.0, expiry = "2027-01-01"),
            GoodsLine(rice.id, 10, 1, 25.0)), "مورد", "", Pay.OUTSIDE, m)
        s.sell(listOf(SaleLine(tomato.id, tomato.name, 12.0, 2), SaleLine(rice.id, rice.name, 30.0, 1)), m, null, Pay.CASH, 100.0)
        return s
    }

    @Test fun aFullBackupRestoresInOneGoWithSettingsFirst() {
        val a = source()
        val b = store()
        manager(b)
        val file = ExcelExport.saveAll(a, "1111") ?: error("التصدير الكامل فشل")
        val r = ExcelImport.restoreAll(b, file, "1111")
        assertTrue(r.issues.none { it.row == 0 }, "الاسترجاع اترفض: ${r.issues.filter { it.row == 0 }.map { it.text }}")
        assertEquals(a.db.items.size, b.db.items.size, "عدد الأصناف بعد الاسترجاع — المتخطى: ${r.issues.map { it.text }}")
        assertEquals(a.db.invoices.count { it.status == "sale" }, b.db.invoices.count { it.status == "sale" }, "عدد الفواتير بعد الاسترجاع")
        // الصنف اللي بالكيلو لازم يفضل بالكيلو — ده اللي كان بيتخطى قبل الإصلاح
        val tomatoB = b.db.items.firstOrNull { it.name == "طماطم" } ?: error("الطماطم اتخطت في الاسترجاع")
        assertEquals("kg", tomatoB.unitType, "وحدة الطماطم بعد الاسترجاع")
        assertEquals("super", BusinessTypes.effective(b.db.settings), "النشاط بعد الاسترجاع")
        // الكتابة الذرّية: نسخة من shop.json القديم محفوظة، ومفيش ملف مؤقت سايبه
        val bak = java.io.File(b.dir, "shop.json.bak")
        assertTrue(bak.exists(), "لازم تتحفظ نسخة من shop.json القديم قبل الاستبدال")
        assertTrue(Json.parseToJsonElement(bak.readText()).jsonObject.isNotEmpty(), "نسخة الاحتياطي لازم تكون ملف محل صالح")
        assertTrue(!java.io.File(b.dir, "shop.json.restore").exists(), "مفيش ملف مؤقت سايب بعد الاسترجاع")
    }

    @Test fun aDifferentActivityOnANonEmptyShopIsRefusedBeforeAnyWrite() {
        val a = source()
        val file = ExcelExport.saveAll(a, "1111") ?: error("التصدير الكامل فشل")
        // محل فيه بيانات بالفعل بنشاط تاني
        val b = store()
        b.updateSettings { it.copy(businessType = "clothes") }
        val m = manager(b)
        b.addItem("تيشيرت", "تيشيرتات", 200.0, 120.0, "", 5, 2)
        val itemsBefore = b.db.items.size
        val r = ExcelImport.restoreAll(b, file, "1111")
        assertTrue(r.issues.any { it.row == 0 }, "لازم يترفض بكلام واضح — اللي رجع: ${r.issues.map { it.text }}")
        assertEquals(itemsBefore, b.db.items.size, "مفيش أي كتابة في المحل بعد الرفض")
        assertEquals("clothes", BusinessTypes.effective(b.db.settings), "نشاط المحل ماتغيّرش")
        assertTrue(b.db.items.none { it.name == "طماطم" }, "مفيش صنف من النسخة اتسجل")
    }

    /**
     * جهاز بيرفض الاستبدال الذري: الاسترجاع لازم يفشل **مُغلق** — مفيش أي كتابة على shop.json،
     * مفيش ملف `shop.json.restore` سايب، ورسالة صريحة. التست ده بيفشل على الكود اللي كان
     * بيعمل بديل غير ذري (كان بيستبدل الملف فعلًا).
     */
    @Test fun restoreFailsClosedWhenTheSystemRefusesAtomicReplace() {
        val a = source()
        val file = ExcelExport.saveAll(a, "1111") ?: error("التصدير الكامل فشل")
        val b = store()
        manager(b)
        b.updateSettings { it.copy(shopName = "محل البرهان") }
        val shop = java.io.File(b.dir, "shop.json")
        assertTrue(shop.exists(), "لازم يكون فيه shop.json على القرص قبل التجربة")
        val before = sha256(shop)
        val oldMover = ExcelImport.atomicMover
        ExcelImport.atomicMover = { from, to ->
            throw java.nio.file.AtomicMoveNotSupportedException(from.toString(), to.toString(), "الجهاز مش بيدعم الاستبدال الذري")
        }
        val r = try { ExcelImport.restoreAll(b, file, "1111") } finally { ExcelImport.atomicMover = oldMover }
        assertTrue(r.issues.any { it.row == 0 && it.text.contains("بأمان") },
            "لازم يفشل برسالة صريحة — اللي رجع: ${r.issues.map { it.text }}")
        assertEquals(before, sha256(shop), "shop.json لازم يفضل بايت ببايت زي ما هو")
        assertTrue(!java.io.File(b.dir, "shop.json.restore").exists(), "مفيش ملف استبدال سايب")
        assertTrue(b.db.items.none { it.name == "طماطم" }, "مفيش صنف من النسخة اتسجل في المحل")
    }

    private fun sha256(f: java.io.File): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
}
