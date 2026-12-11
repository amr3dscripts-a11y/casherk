package pos

import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** مقاومة القفل: الملف بيتكتب كامل أو مايتكتبش، ولو الملف الأساسي تلف بنرجّع آخر نسخة سليمة مش محل فاضي */
class CrashSafeTest {
    private fun dir(): File = Files.createTempDirectory("crash").toFile()
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    /** محل فيه بيع ونسخة احتياطية جوه backups/ */
    private fun shopWithData(): File {
        val d = dir()
        val s = Store(d)
        val m = manager(s)
        s.startShift(m, 1000.0)
        val it0 = s.addItem("صنف", "أخرى", 25.0, 10.0, "2026-01-01", 100, 0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 25.0, 1)), m, null, Pay.CASH, 25.0) > 0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 25.0, 1)), m, null, Pay.CASH, 25.0) > 0)
        return d
    }

    // cr1) الملف الأساسي تالف → بنرجّع آخر نسخة سليمة، ومش بنفتح محل فاضي
    @Test fun aBrokenMainFileComesBackFromTheBackup() {
        val d = shopWithData()
        val main = File(d, "shop.json")
        assertTrue(main.length() > 100)
        main.writeText(main.readText().take(60))       // قطع الكهربا وسط الكتابة: ملف مقطوع
        val s2 = Store(d)
        assertTrue(!s2.loadFailed)
        assertTrue(s2.recoveredFrom.isNotBlank())
        // مش محل فاضي: الأصناف والمستخدمين والوردية رجعوا
        assertTrue(s2.db.items.any { it.name == "صنف" })
        assertTrue(s2.db.users.any { it.role == "manager" })
        assertTrue(s2.db.shifts.isNotEmpty())
        // الملف الأساسي رجع سليم بعد الاسترجاع
        assertTrue(File(d, "shop.json").length() > 100)
        assertTrue(!Store(d).loadFailed)
    }

    // cr2) الملف الأساسي مش موجود خالص والملف المؤقت سليم → بنستخدمه
    @Test fun aMissingMainFileComesBackFromTheTempCopy() {
        val d = shopWithData()
        val main = File(d, "shop.json")
        val tmp = File(d, "shop.tmp")
        tmp.writeText(main.readText())
        assertTrue(main.delete())
        val s2 = Store(d)
        assertTrue(!s2.loadFailed)
        assertEquals(2, s2.db.invoices.size)
        assertEquals("shop.tmp", s2.recoveredFrom)
    }

    // cr3) مفيش أساسي ولا مؤقت ولا نسخة سليمة → بنقول إن الفتح فشل، مابنكتبش فوق أي حاجة
    @Test fun withNothingGoodLeftTheStoreRefusesInsteadOfOverwriting() {
        val d = shopWithData()
        File(d, "shop.json").writeText("{ مش JSON")
        File(d, "shop.tmp").writeText("{ مش JSON")
        File(d, "backups").listFiles()?.forEach { it.delete() }
        File(d, "shop.prev.json").delete()
        val s2 = Store(d)
        assertTrue(s2.loadFailed)
        // الملف التالف اتحفظ جنبه زي ما هو للمراجعة
        assertTrue((d.listFiles() ?: emptyArray()).any { it.name.startsWith("shop-broken-") })
    }

    // cr4) بعد أي حفظ: الملف الأساسي JSON سليم كامل، ومفيش ملف نص-نص
    @Test fun everySaveLeavesOneCompleteFile() {
        val d = shopWithData()
        val txt = File(d, "shop.json").readText()
        assertTrue(txt.trim().startsWith("{"))
        assertTrue(txt.trim().endsWith("}"))
        val s2 = Store(d)
        assertTrue(!s2.loadFailed)
        assertTrue(s2.saveError.isEmpty(), s2.saveError)
    }
}
