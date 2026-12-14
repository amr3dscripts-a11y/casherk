package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * عزل الأنشطة (P0-3): كل نشاط بيشوف بتاعه بس، من كل مدخل بنقدر نختبره من غير شاشة:
 * المخطط نفسه، القايمة، حفظ الصنف، ختم النشاط، التحويل بين الأنشطة، التصدير والاستيراد.
 *
 * أي شاشة خاصة بتتضاف لنشاط، لازم تتسجل في `exclusive` تحت — وإلا الاختبار هيعتبرها مسرّبة.
 */
class IsolationTest {
    private fun store(): Store = Store(Files.createTempDirectory("iso").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun settingsOf(type: String): Settings = store().db.settings.copy(businessType = type)

    /** الشاشات الخاصة: مين مسموح له يشوفها. «exchange» و«ps» وغيره مايظهروش عند حد تاني. */
    private val exclusive = mapOf(
        "ps" to setOf("play"),
        "coils" to setOf("vape"),
        "liquids" to setOf("vape"),
        "preorders" to setOf("sweets"),
        "workorders" to setOf("camera"),
        "contracts" to setOf("camera"),
        "quotes" to setOf("camera"),
        "dayschedule" to setOf("camera"),
        "repairs" to setOf("mobile"),
        "serial" to setOf("mobile", "camera", "spare"),
        "serialunits" to setOf("mobile", "camera", "spare"),
        "testing" to setOf("spare"),
        "exchange" to setOf("clothes")
    )

    // ١) الشاشات: المخطط الحقيقي (اللي جاي من الملف) ما بيدي أي نشاط شاشة مش بتاعته
    @Test fun screensDontLeakBetweenActivities() {
        val bad = ArrayList<String>()
        BusinessTypes.all.forEach { t ->
            val tabs = BizSchema.of(t.id).tabs
            assertTrue(tabs.isNotEmpty(), "نشاط ${t.id} من غير شاشات")
            val unknown = tabs.filter { it !in BizTabs.all }
            assertTrue(unknown.isEmpty(), "نشاط ${t.id} فيه شاشة مش في القايمة المرجعية: $unknown")
            exclusive.forEach { (tab, owners) -> if (tab in tabs && t.id !in owners) bad += t.id + ":" + tab }
        }
        assertTrue(bad.isEmpty(), "شاشات بتتسرّب لنشاط مش بتاعها: " + bad.joinToString("، "))
    }

    // ٢) كل شاشة خاصة ليها مالك بيشوفها فعلًا، ومربوطة بالقايمة (مش مقفولة على الكل ومش ميتة)
    @Test fun everyExclusiveScreenIsReachableByItsOwner() {
        exclusive.forEach { (tab, owners) ->
            assertTrue(tab in BizTabs.usedByMenu, "الشاشة $tab مش مربوطة بقايمة البرنامج")
            owners.forEach { o ->
                assertTrue(BusinessTypes.all.any { it.id == o }, "مالك $tab مش نشاط معروف: $o")
                assertTrue(tab in BizSchema.of(o).tabs, "النشاط $o مالك $tab ومش شايفها")
            }
        }
    }

    // ٣) المشتركة: كل نشاط بيشوف الشاشات المشتركة، و«عام» هو الوحيد من غير العروض
    @Test fun commonScreensReachEveryActivity() {
        BusinessTypes.all.forEach { t ->
            val tabs = BizSchema.of(t.id).tabs
            // مفتاح المخزون (ملف ٠٦): النشاط اللي مالوش مخزون مابيشوفش تابات المخزون — الاستثناء صريح هنا
            var must = BizTabs.common
            if (t.id == "general") must = must - "offers"
            if (!BizSchema.of(t.id).stock) must = must - BizTabs.stockTabs
            val missing = must.filter { it !in tabs }
            assertTrue(missing.isEmpty(), "نشاط ${t.id} ناقصه شاشات مشتركة: $missing")
            if (t.id == "general") assertFalse("offers" in tabs, "«عام» من غير عروض زي ما هو مكتوب")
        }
    }

    // مفتاح المخزون (ملف ٠٦): تأكيدين بالاسم على السلوك نفسه، من غير أي حساب استثناء —
    // عشان لو قاعدة الاستثناء في of() اتغيّرت، التست يمسكها بدل ما يحسبها بنفس الطريقة.
    @Test fun goldShowsNoStockTab() {
        assertTrue(BizTabs.stockTabs.isNotEmpty(), "قايمة تابات المخزون فاضية — التأكيد تحت هيبقى فاضي")
        val tabs = BizSchema.of("gold").tabs
        BizTabs.stockTabs.forEach { assertTrue(it !in tabs, "الذهب مالوش «$it»") }
    }

    @Test fun supermarketShowsEveryStockTab() {
        assertTrue(BizTabs.stockTabs.isNotEmpty(), "قايمة تابات المخزون فاضية — التأكيد تحت هيبقى فاضي")
        val tabs = BizSchema.of("super").tabs
        BizTabs.stockTabs.forEach { assertTrue(it in tabs, "السوبر ماركت لازم يشوف «$it»") }
    }

    // ٤) الكود والملف متطابقين: قسم النشاط في Kotlin لازم يساوي الشاشات اللي الملف بيديها
    @Test fun codeAndFileAgreeOnEveryActivity() {
        BusinessTypes.all.forEach { t ->
            // تابات المخزون بتتشال في of() لما النشاط مالوش مخزون — فالمقارنة بتشيلها من طرف الكود كمان
            val expected = if (BizSchema.of(t.id).stock) t.sections else t.sections - BizTabs.stockTabs
            assertEquals(BizSchema.of(t.id).tabs, expected, "نشاط ${t.id}: الكود والملف مختلفين")
        }
    }

    // ٥) الصنف: كل نشاط بيقبل وحداته وأقسامه، وبيرفض أي وحدة أو قسم من نشاط تاني
    @Test fun everyActivityAcceptsOnlyItsOwnItemShape() {
        val allUnits = setOf("piece", "kg", "l", "m")
        val allGroups = BusinessTypes.all.flatMap { it.groups }.toSet()
        BusinessTypes.all.forEach { t ->
            val sch = BizSchema.of(t.id)
            val s = settingsOf(t.id)
            val own = Item(id = "x", name = "صنف", group = sch.groups.first(), unitType = sch.units.first(), type = t.id)
            assertNull(BizSchema.checkItem(s, own, isNew = true), "نشاط ${t.id} رفض صنفه هو: " + BizSchema.checkItem(s, own, isNew = true))
            (allUnits - sch.units).forEach { fu ->
                assertNotNull(BizSchema.checkItem(s, own.copy(unitType = fu)), "نشاط ${t.id} قبل وحدة غريبة: $fu")
            }
            // القسم مش قايمة مقفولة: أي قسم من نشاط تاني بيتقبل زي ما هو (المنع على الوحدة والنشاط)
            val fg = allGroups.first { it !in sch.groups }
            assertNull(BizSchema.checkItem(s, own.copy(group = fg)), "نشاط ${t.id} قفل قسم من برّه: $fg")
        }
    }

    // ٦) الختم: صنف مختوم على نشاط تاني مايتحفظش في أي نشاط (كل الأزواج)
    @Test fun foreignStampIsRefusedOnEveryActivity() {
        val bad = ArrayList<String>()
        BusinessTypes.all.forEach { a ->
            val s = settingsOf(a.id)
            BusinessTypes.all.filter { it.id != a.id }.forEach { b ->
                val item = Item(id = "x", name = "صنف", group = "أخرى", unitType = "piece", type = b.id)
                if (BizSchema.checkItem(s, item, isNew = true) == null) bad += a.id + "<-" + b.id
            }
        }
        assertTrue(bad.isEmpty(), "أصناف من نشاط بتتحفظ في نشاط تاني: " + bad.joinToString("، "))
    }

    // ٧) التحويل: بيتقفل لو فيه صنف مش من النشاط الجديد، والنشاط القديم بيفضل زي ما هو
    @Test fun switchingTypeIsBlockedByForeignItems() {
        val s = store()
        manager(s)
        // سوبر ماركت فيه صنف بالكيلو، والتحويل لهدوم (قطعة بس) لازم يتقفل ويسمّي الصنف
        assertTrue(s.setBusinessType("super", true))
        s.addItem("أرز", "بقالة جافة", 38.0, 26.0, "2026-01-01", 10, 2).let { }
        val rice = s.db.items.first()
        assertNull(s.upsertItem(rice.copy(unitType = "kg")), "الكيلو مسموح في السوبر")
        // (الملابس بقت تقبل الكيلو بقرار أمر، فبنجرّب التحويل لنشاط فعلاً مش بيقبل الكيلو: الكهربا)
        val why = s.switchBusinessTypeWhy("electric")
        assertNotNull(why, "التحويل المفروض يتقفل: فيه صنف بالكيلو")
        assertEquals("super", s.db.settings.businessType, "النشاط ما اتغيرش")
        assertTrue(why!!.contains("أرز"), "السبب لازم يسمّي الصنف: $why")
        // والقسم مش سبب قفل: صنف بقسم من برّه النشاط مابيمنعش التحويل
        assertNull(s.upsertItem(s.db.items.first { it.id == rice.id }.copy(unitType = "piece", group = "سكريتات")))
        assertNull(s.switchBusinessTypeWhy("electric"), "قسم من برّه النشاط مايقفلش التحويل")
    }

    // ٨) التصدير: كل نشاط بيصدّر أقسامه من غير ما يقع، والملفات بتطلع فيها بيانات
    @Test fun everyActivityExportsEverySection() {
        val core = listOf("items", "invoices", "reports", "settings")
        val full = listOf("customers", "purchases", "returns", "expenses", "debts", "wastes", "shifts",
            "cashtakes", "suppliers", "stocktake", "offers", "attendance", "orders")
        BusinessTypes.all.forEach { t ->
            val s = store()
            manager(s)
            assertTrue(s.setBusinessType(t.id, true), "مش عارف يحط نوع ${t.id}")
            s.addItem("صنف", BizSchema.of(t.id).groups.first(), 50.0, 25.0, "2026-01-01", 3, 1)
            val sections = if (t.id == "clothes" || t.id == "electric") core + full else core
            sections.forEach { section ->
                val f = ExcelExport.saveSection(s, section, "1111")
                assertNotNull(f, "نشاط ${t.id}: قسم $section ماطلعش ملف")
                assertTrue(f!!.length() > 0, "نشاط ${t.id}: ملف $section فاضي")
            }
        }
    }

    // ٩) الاستيراد: صنف بوحدة من نشاط تاني مايتستوردش (بيتقال السبب، وما بيتضافش)
    @Test fun importRefusesForeignActivityItems() {
        val el = store()
        manager(el)
        assertTrue(el.setBusinessType("electric", true))
        el.addItem("سلك", "أسلاك وكابلات", 20.0, 12.0, "2026-01-01", 100, 10)
        // الوحدة بالمتر على صنف الكهربا
        val it0 = el.db.items.first()
        el.upsertItem(it0.copy(unitType = "m"))
        val file = ExcelExport.saveSection(el, "items", "1111")
        assertNotNull(file)

        val cl = store()
        manager(cl)
        assertTrue(cl.setBusinessType("clothes", true))
        val before = cl.db.items.size
        val res = ExcelImport.run(cl, "items", file!!, "1111")
        assertEquals(before, cl.db.items.size, "صنف المتر اتستورد في محل ملابس")
        assertTrue(res.issues.any { it.text.contains("متر") || it.text.contains("وحدة") }, "السبب لازم يبان: " + res.issues.joinToString { it.text })
    }
}
