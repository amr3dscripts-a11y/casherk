package pos

import pos.data.*
import kotlinx.serialization.json.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * السلات المعلقة: تعليق باسم (اختياري) ومين علّقها، استكمال من أي كاشير، إلغاء،
 * سطر سجل في cartLog (hold / resume / drop)، وتوافق مع ملف قديم من غير الحقل.
 * والتقرير X بيقراها قراءة بس — مش بتدخل التقفيل.
 */
class HeldCartTest {

    private fun store(): Store = Store(Files.createTempDirectory("heldcart").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun cashier(s: Store) = User("e1", "منى", "employee", "2222", "emp").also { s.upsertUser(it) }

    // h1) التعليق بيكتب سطر hold بالاسم والمين والإجمالي وعدد البنود، والفاتورة تبقى معلقة والكمية تتحجز
    @Test fun holdWritesLogRowAndReservesStock() {
        val s = store(); val m = manager(s)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 10, 2)
        val rice = s.addItem("أرز", "بقالة", 30.0, 25.0, "", 10, 2)
        val lines = listOf(SaleLine(milk.id, milk.name, 20.0, 2), SaleLine(rice.id, rice.name, 30.0, 1))

        assertTrue(s.hold(lines, "أحمد علي", m))

        val held = s.heldInvoices()
        assertEquals(1, held.size, "سلة واحدة معلقة")
        assertEquals("held", held[0].status, "الفاتورة اتخزنت بحالة معلقة")
        assertEquals("أحمد علي", held[0].customerName, "الاسم اتخزن على الفاتورة")
        assertEquals("مدير", held[0].sellerName, "مين علّقها اتخزن")
        assertEquals(70.0, held[0].total, "إجمالي السلة المعلقة")

        val log = s.cartLogAll()
        assertEquals(1, log.size, "سطر سجل واحد للتعليق")
        assertEquals("hold", log[0].action)
        assertEquals("أحمد علي", log[0].name)
        assertEquals("مدير", log[0].who)
        assertEquals(70.0, log[0].total)
        assertEquals(2, log[0].lines, "عدد البنود")
        assertEquals(held[0].id, log[0].invoiceId, "السطر مربوط بالفاتورة")

        assertEquals(8, s.available(milk.id), "الكمية المعلقة محجوزة — 10 ناقص 2")
        assertEquals(9, s.available(rice.id), "الكمية المعلقة محجوزة — 10 ناقص 1")
    }

    // h2) الاسم اختياري: فاضي = «سلة N» والأرقام بتزيد مع كل تعليق
    @Test fun nameIsOptional() {
        val s = store(); val m = manager(s)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 10, 2)
        s.hold(listOf(SaleLine(milk.id, milk.name, 20.0, 1)), "", m)
        s.hold(listOf(SaleLine(milk.id, milk.name, 20.0, 1)), "   ", m)
        assertEquals(listOf("سلة 1", "سلة 2"), s.heldInvoices().map { it.customerName }, "الاسم الافتراضي لما يتساب فاضي")
        assertEquals(listOf("سلة 1", "سلة 2"), s.cartLogAll().sortedBy { it.id }.map { it.name }, "السجل بياخد نفس الاسم")
    }

    // h3) أي كاشير يستكمل: البنود ترجع زي ما هي، السلة تتشال، ويتكتب سطر resume — وسطر hold مابيتلمسش
    @Test fun anyCashierCanResumeAndLogIsAppendOnly() {
        val s = store(); val m = manager(s); val c = cashier(s)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 10, 2)
        s.hold(listOf(SaleLine(milk.id, milk.name, 20.0, 3)), "سلة الشاي", m)
        val id = s.heldInvoices()[0].id

        val back = s.resumeHeld(id, c)
        assertNotNull(back, "الاستكمال بيرجع الفاتورة")
        assertEquals(3, back!!.lines.sumOf { it.qty }, "البنود رجعت كاملة")
        assertEquals(0, s.heldInvoices().size, "السلة اتشالت من المعلقة")
        assertEquals(10, s.available(milk.id), "الحجز اتفك — الكمية رجعت متاحة")
        assertNull(s.resumeHeld(id, c), "نفس السلة ما تتستكملش تاني")

        val log = s.cartLogAll().sortedBy { it.id }
        assertEquals(listOf("hold", "resume"), log.map { it.action }, "سطرين: تعليق وبعده استكمال")
        assertEquals("منى", log[1].who, "الاستكمال اتسجل باسم اللي عمله")
        assertEquals("مدير", log[0].who, "سطر التعليق زي ما هو — السجل إضافة بس")
    }

    // h4) إلغاء سلة معلقة = سطر drop والقطع ترجع متاحة
    @Test fun dropLogsDropAndFreesStock() {
        val s = store(); val m = manager(s)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 10, 2)
        s.hold(listOf(SaleLine(milk.id, milk.name, 20.0, 4)), "سلة تتلغي", m)
        val id = s.heldInvoices()[0].id
        s.dropHeld(id, m)
        assertEquals(0, s.heldInvoices().size, "السلة اتلغت")
        assertEquals(10, s.available(milk.id), "القطع رجعت متاحة")
        val log = s.cartLogAll().sortedBy { it.id }
        assertEquals(listOf("hold", "drop"), log.map { it.action })
        assertEquals("سلة تتلغي", log[1].name, "اسم السلة في سطر الإلغاء")
    }

    // h5) توافق: ملف قديم من غير cartLog خالص — بيتقرا عادي، السجل فاضي، وأول تعليق بياخد id 1
    @Test fun oldShopFileWithoutCartLogStillLoads() {
        val s = store(); val m = manager(s)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 10, 2)
        s.upsertUser(m)
        s.sell(listOf(SaleLine(milk.id, milk.name, 20.0, 2)), m, null, Pay.CASH, 40.0)

        // نشيل الحقلين من الملف — بالظبط زي ملف محل اتعمل بنسخة قديمة
        val src = File(s.dir, "shop.json")
        assertTrue(src.exists(), "shop.json موجود قبل الاختبار")
        val obj = Json.parseToJsonElement(src.readText()).jsonObject
        val old = JsonObject(obj - "cartLog" - "nextCartLog")
        val dir2 = Files.createTempDirectory("heldcart-old").toFile()
        File(dir2, "shop.json").writeText(Json.encodeToString(JsonObject.serializer(), old))

        val s2 = Store(dir2)
        assertEquals(0, s2.db.cartLog.size, "ملف قديم = سجل فاضي مش خطأ")
        assertEquals(1L, s2.db.nextCartLog, "الترقيم يبدأ من 1")
        assertEquals(1, s2.db.items.size, "الأصناف القديمة اتقرت زي ما هي")
        assertEquals(1, s2.db.invoices.size, "الفواتير القديمة اتقرت زي ما هي")

        s2.hold(listOf(SaleLine(milk.id, milk.name, 20.0, 1)), "أول سلة", m)
        assertEquals(1, s2.cartLogAll().size, "أول تعليق على ملف قديم بيتسجل")
        assertEquals(1L, s2.cartLogAll()[0].id, "وبياخد id 1")
    }

    // h6) السلات المعلقة مش في التقفيل: قراءة التقرير مابتغيّرش الملف ومابتزيدش المتوقع في الدرج
    @Test fun heldCartsAreReadOnlyAndNotInTheDrawer() {
        val s = store(); val m = manager(s)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 20, 2)
        s.startShift(m, 500.0)
        s.sell(listOf(SaleLine(milk.id, milk.name, 20.0, 2)), m, null, Pay.CASH, 40.0)
        val sh = s.db.shifts.first { !it.closed }
        val before = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)

        s.hold(listOf(SaleLine(milk.id, milk.name, 20.0, 5)), "سلة معلقة", m)
        val shop = File(s.dir, "shop.json")
        val bytes = Files.readAllBytes(shop.toPath())

        // نفس اللي التقرير بيعمله: يقرا السلات المعلقة والأرقام
        val held = s.heldInvoices()
        val after = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertEquals(1, held.size, "التقرير بيشوف السلة المعلقة")
        assertEquals(before.expected, after.expected, "السلة المعلقة مالهاش دخل بالمتوقع في الدرج")
        assertEquals(before.cashSales, after.cashSales, "وما بتحسبش مبيعات")
        assertTrue(Files.readAllBytes(shop.toPath()).contentEquals(bytes), "قراءة التقرير ماغيّرتش shop.json")
        assertEquals(1, s.heldInvoices().size, "والسلة لسه معلقة بعد التقرير")
    }
}
