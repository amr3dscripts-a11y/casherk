package pos

import pos.data.Pay
import pos.data.SaleLine
import pos.data.Store
import pos.data.User
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * زرار «إعادة ضبط بيانات المحل التجريبي»: بيمسح بيانات المحل التجريبي ويبدأ من الأول،
 * **وبس** في محل عليه علامة نسخة التجربة (`demo-shop.marker` جوّه مجلد المحل).
 * محل صاحب محل حقيقي مالوش علامة → الزرار مايبانش (الشرط في الواجهة) والدالة بترفض،
 * وبياناته مابتتلمسش ولا بايت.
 */
class DemoResetTest {

    private fun dir(): File = Files.createTempDirectory("demoreset").toFile()
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    /** محل فيه صنف وبيع وعلامة تجريبي */
    private fun demoShopWithData(): File {
        val d = dir()
        File(d, "demo-shop.marker").writeText("demo")
        val s = Store(d)
        val m = manager(s)
        s.startShift(m, 1000.0)
        val it0 = s.addItem("مشويات مشكلة", "أكل", 60.0, 30.0, "2026-01-01", 10, 0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 60.0, 1)), m, null, Pay.CASH, 60.0) > 0)
        return d
    }

    @Test fun theDemoShopGoesBackToAFreshStartAndTheOldFileIsKept() {
        val d = demoShopWithData()
        val s = Store(d)
        assertTrue(s.isDemoShop(), "المحل عليه علامة التجربة")
        assertTrue(s.db.items.isNotEmpty(), "قبل الضبط فيه أصناف")
        assertTrue(s.db.invoices.isNotEmpty(), "وقبل الضبط فيه فواتير")

        assertNull(s.resetDemoShop(), "الضبط بيتم من غير خطأ")

        assertTrue(s.db.items.isEmpty(), "الأصناف اتمسحت")
        assertTrue(s.db.invoices.isEmpty(), "الفواتير اتمسحت")
        assertTrue(s.db.shifts.isEmpty(), "الورديات اتمسحت")
        assertTrue(s.db.settings.businessType.isBlank(), "نوع النشاط رجع فاضي — يختاره من الأول")
        assertEquals(3, s.db.users.size, "حسابات السيد التجريبي رجعت (3)")
        assertTrue(s.isDemoShop(), "العلامة فضلت — المحل لسه تجريبي")
        val kept = d.listFiles()?.filter { it.name.startsWith("shop-discarded-") } ?: emptyList()
        assertTrue(kept.isNotEmpty(), "ملف بالبيانات القديمة اتحفظ جنبه قبل المسح")

        // واللي بعد إعادة التشغيل زي ما هو: الضبط بيتحفظ فعلًا على القرص
        val s2 = Store(d)
        assertTrue(s2.db.items.isEmpty() && s2.db.invoices.isEmpty(), "الضبط محفوظ على الملف")
    }

    @Test fun aRealShopIsRefusedAndItsDataIsNotTouched() {
        val d = dir()   // من غير علامة تجريبي
        val s = Store(d)
        val m = manager(s)
        val it0 = s.addItem("أرز", "بقالة", 30.0, 20.0, "2026-01-01", 5, 0)
        val before = s.rawJson()

        assertTrue(!s.isDemoShop(), "محل حقيقي مالوش علامة")
        assertNotNull(s.resetDemoShop(), "الدالة بترفض وتقول السبب")
        assertEquals(before, s.rawJson(), "ولا بايت اتغير في بيانات المحل الحقيقي")
        assertTrue(s.db.items.any { it.id == it0.id }, "الصنف زي ما هو")
        assertEquals(1, s.db.users.size, "الحساب زي ما هو")
    }

    @Test fun theButtonIsShownOnlyForTheDemoShop() {
        val settings = SrcFiles.read("src/main/kotlin/pos/ui/SettingsScreen.kt")
        val i = settings.indexOf("إعادة ضبط بيانات المحل التجريبي")
        assertTrue(i >= 0, "الزرار مش موجود في الإعدادات")
        val block = settings.substring(settings.lastIndexOf("if (store.isDemoShop())", i), i)
        assertTrue(block.contains("if (store.isDemoShop())"), "الزرار ملفوف في شرط علامة المحل")
        assertTrue(!block.contains("getenv"), "ومش على متغير بيئة")

        val store = SrcFiles.read("src/main/kotlin/pos/data/Store.kt")
        val fn = store.substring(store.indexOf("fun resetDemoShop()"))
            .substringBefore("\n    }")
        assertTrue(fn.contains("if (!isDemoShop()) return"), "الدالة نفسها بترفض أي محل مالوش علامة")
        assertTrue(fn.contains("shop-discarded-"), "بتحفظ ملف بالحالي قبل المسح")
        assertTrue(fn.contains("licenceAnchor("), "والترخيص مايتصفرش")
    }
}
