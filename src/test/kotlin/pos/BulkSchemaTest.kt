package pos

import pos.data.BulkRow
import pos.data.Store
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * الإدخال بالجملة لازم يعدي على نفس بوابة إضافة الصنف الواحد (BizSchema.checkItem).
 *
 * العيب اللي كان: addItemsBulk كان بيحفظ كل سطر زي ما هو، فمحل بلايستيشن (وحدته المسموحة
 * «قطعة» بس) كان يقبل سطر «شاي | 20 | 10 | 1 | كيلو» — والدايلوج العادي بيرفض نفس الصنف.
 * السطر المرفوض بيترجع برقم سطره وسببه، والسطور السليمة بتتسجل.
 */
class BulkSchemaTest {

    private fun dir(): File = Files.createTempDirectory("bulk").toFile()

    private fun playShop(): Store {
        val s = Store(dir())
        assertTrue(s.setBusinessType("play", true), "اتحفظ نوع النشاط")
        return s
    }

    @Test fun aKiloRowIsRejectedInAPlayStationShopAndAPieceRowIsAccepted() {
        val s = playShop()
        val res = s.addItemsBulk(listOf(
            BulkRow("شاي بالكيلو", 200.0, 150.0, 1000, "kg", "مشروبات", line = 1),
            BulkRow("شاي", 20.0, 10.0, 10, "piece", "مشروبات", line = 2)
        ))
        assertEquals(1, res.added, "السطر السليم بس اللي اتسجل")
        assertEquals(1, res.rejected.size, "سطر واحد اترفض")
        val r = res.rejected[0]
        assertEquals(1, r.line, "الرسالة بتقول رقم السطر")
        assertEquals("شاي بالكيلو", r.name, "واسم الصنف")
        assertTrue(r.why.contains("كيلو"), "وسبب الرفض: ${r.why}")
        assertTrue(s.db.items.none { it.name == "شاي بالكيلو" }, "السطر المرفوض مااتسجلش في المحل")
        assertTrue(s.db.items.any { it.name == "شاي" && it.type == "play" && it.unitType == "piece" },
            "السطر السليم اتسجل بنوع المحل ووحدته")
    }

    @Test fun everyRowIsCheckedNotJustTheFirst() {
        val s = playShop()
        val res = s.addItemsBulk(listOf(
            BulkRow("سكر كيلو", 35.0, 30.0, 1000, "kg", "مشروبات", line = 1),
            BulkRow("لبن لتر", 32.0, 28.0, 1000, "l", "مشروبات", line = 2),
            BulkRow("بيبسي", 25.0, 14.0, 48, "piece", "مشروبات", line = 3)
        ))
        assertEquals(1, res.added)
        assertEquals(listOf(1, 2), res.rejected.map { it.line }, "رقم كل سطر مرفوض زي ما هو في الخانة")
        assertEquals(1, s.db.items.size, "اللي اتسجل صنف واحد بس")
    }

    @Test fun aShopWithoutActivityTypeStillAcceptsUnitsAsBefore() {
        // نوع النشاط لسه ما اتحددش = مفيش قيود (نفس سلوك checkItem)، فالسلوك القديم مايتغيرش
        val s = Store(dir())
        val res = s.addItemsBulk(listOf(BulkRow("أرز كيلو", 32.0, 26.0, 1000, "kg", "بقالة", line = 1)))
        assertEquals(1, res.added, "من غير نوع نشاط الكيلو مقبول زي الأول")
        assertTrue(res.rejected.isEmpty())
        assertTrue(s.db.items.single().unitType == "kg")
    }

    @Test fun theDialogUsesTheSameGateAsTheSingleItemDialog() {
        val store = SrcFiles.read("src/main/kotlin/pos/data/Store.kt")
        val fn = store.substring(store.indexOf("fun addItemsBulk(")).substringBefore("\n    /** أصناف النوع الحالي")
        assertTrue(fn.contains("BizSchema.checkItem(d0.settings, item, isNew = true)"),
            "كل سطر بيعدي على نفس بوابة إضافة الصنف الواحد")
        assertTrue(fn.contains("BulkReject(r.line"), "والسطر المرفوض بيرجع برقمه")
        val ui = SrcFiles.read("src/main/kotlin/pos/ui/BulkItems.kt")
        assertTrue(ui.contains("rejects = res.rejected"), "الشاشة بتعرض السطور المرفوضة")
        assertTrue(ui.contains("سطر ") && ui.contains("r.line"), "وبرقم السطر وسبب الرفض")
    }
}
