package pos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import pos.data.Db
import pos.data.DemoSeed
import pos.data.Item
import pos.data.Settings
import pos.data.Supplier
import pos.data.User

/**
 * المحل التجريبي اللي نوعه اتحدد قبل إصلاح السيد: مخزونه فضل أصناف النوع القديم
 * (كشري ومشويات وعصير مانجا في محل بلايستيشن) وكل صنف «بلا نشاط» لأن `type` فاضي.
 *
 * **الهوية هي علامة المحل في مجلده** (`demo-shop.marker`، بتتكتب مرة واحدة لما المحل يتعمل من
 * نسخة التجربة) — مش متغير بيئة. السبب: محل حقيقي ممكن يتجهّز بمخزون ومستخدمين وموردين ولسه
 * صفر فواتير؛ «مفيش فواتير» مش دليل إن مفيش بيانات، ومتغير بيئة ممكن يتشغّل على محل حقيقي.
 * التست السلبي تحت بيقفل الباب ده: نسخة بيانات حقيقية بنفس الشكل (مخزون + مستخدمين + موردين +
 * صفر فواتير + مخزون مش مطابق للنوع) لازم تخرج زي ما دخلت بالحرف، والمحل التجريبي هو اللي بيتجدد.
 */
class DemoStockRefreshTest {

    private fun item(name: String, type: String = "", qty: Int = 10) = Item(
        id = name.hashCode().toString(), name = name, group = "أكل",
        salePrice = 60.0, buyPrice = 30.0, qty = qty, type = type
    )

    private fun playShop(vararg items: Item) = Db(
        settings = Settings(businessType = "play", shopName = "بلايستيشن النور"),
        items = items.toList(),
        nextCode = 9
    )

    private fun realShop(vararg items: Item) = playShop(*items).copy(
        settings = Settings(businessType = "play", shopName = "محل النور للموبايلات"),
        users = listOf(User(id = "u1", name = "أحمد", role = "manager", username = "manager")),
        suppliers = listOf(Supplier(id = "s1", name = "مورد الجملة", phone = "01000000000"))
    )

    private fun bytes(d: Db) = pos.data.json.encodeToString(Db.serializer(), d)

    @Test fun aRealShopWithStockUsersAndSuppliersIsNotTouchedEvenWithNoInvoices() {
        // الحالة اللي اتخوّف منها: محل حقيقي متجهّز، مخزونه مش مطابق للنوع، ولسه صفر فواتير
        val d = realShop(item("مشويات مشكلة"), item("عصير مانجا"), item("كشري"))
        assertTrue(d.invoices.isEmpty(), "التست لازم يكون على صفر فواتير — دي الحالة الخطرة")
        val before = bytes(d)
        val out = DemoSeed.refreshStock(d, demoShop = false)
        assertSame(d, out, "محل حقيقي: نفس الكائن زي ما هو")
        assertEquals(before, bytes(out), "ولا بايت اتغير في بيانات المحل الحقيقي")
        assertEquals(3, out.items.size, "ولا صنف اتمسح")
        assertEquals(1, out.users.size, "ولا مستخدم اتمسح")
        assertEquals(1, out.suppliers.size, "ولا مورد اتمسح")
    }

    @Test fun theDemoShopIsTheOneThatGetsRefreshed() {
        val d = playShop(item("مشويات مشكلة"), item("عصير مانجا"), item("كشري"))
        val out = DemoSeed.refreshStock(d, demoShop = true)
        assertEquals(5, out.items.size, "المحل التجريبي = أصناف نوعه")
        assertTrue(out.items.all { it.type == "play" }, "كل صنف مختوم بنوع المحل")
        assertTrue(out.items.none { it.name.contains("مشويات") || it.name.contains("عصير مانجا") || it.name.contains("كشري") },
            "أصناف المطعم اتشالت من محل البلايستيشن")
        assertTrue(out.nextCode > 9, "أكواد الأصناف الجديدة بتبدأ من بعد آخر كود — مفيش تكرار")
    }

    @Test fun aDemoShopWithInvoicesIsLeftAlone() {
        val d = playShop(item("شاي")).copy(invoices = listOf(
            pos.data.Invoice(id = 1, ts = "2026-12-17", lines = emptyList(), total = 50.0, status = "sale")))
        val before = bytes(d)
        assertEquals(before, bytes(DemoSeed.refreshStock(d, demoShop = true)), "محل فيه فواتير: مسح الأصناف بيضيّع أرقام")
    }

    @Test fun aDemoShopWhereSomebodyAddedAnItemOfItsOwnTypeIsLeftAlone() {
        // الصنف اللي بيتضاف من الشاشة بياخد نوع المحل — فوجوده معناه شغل حقيقي
        val d = playShop(item("مشويات مشكلة"), item("شاي بلبن", type = "play"))
        val before = bytes(d)
        assertEquals(before, bytes(DemoSeed.refreshStock(d, demoShop = true)), "فيه صنف بنوع المحل — مفيش تجديد")
    }

    @Test fun aDemoShopWhoseLeftoversAreFromAnotherActivityStillGetsRefreshed() {
        // بقايا السيد القديم: أصناف بلا نوع وأصناف من نشاط تاني — دول بالظبط اللي بيتشالوا
        val d = playShop(item("مشويات مشكلة"), item("عصير مانجا", type = "restaurant"))
        val out = DemoSeed.refreshStock(d, demoShop = true)
        assertEquals(5, out.items.size, "بقايا نشاط تاني بتتشال")
        assertTrue(out.items.all { it.type == "play" })
    }

    @Test fun aDemoShopWhoseStockAlreadyMatchesItsActivityIsNotRebuilt() {
        val (seeded, _) = DemoSeed.build("play", 9, "2026-12-17")
        val d = playShop(*seeded.toTypedArray())
        val before = bytes(d)
        assertEquals(before, bytes(DemoSeed.refreshStock(d, demoShop = true)), "المخزون مطابق للنوع — مفيش إعادة بناء")
    }

    @Test fun aShopWithNoActivityTypeYetIsLeftAlone() {
        val d = Db(settings = Settings(shopName = ""), items = listOf(item("مشويات مشكلة")))
        val before = bytes(d)
        assertEquals(before, bytes(DemoSeed.refreshStock(d, demoShop = true)), "لسه مفيش نوع نشاط — السيد بيحصل عند تحديد النوع")
    }

    @Test fun anEmptyShopIsNotGivenItemsBehindTheOwnersBack() {
        val d = Db(settings = Settings(businessType = "play"), items = emptyList())
        assertTrue(DemoSeed.refreshStock(d, demoShop = true).items.isEmpty(), "محل فاضي بيتسيب فاضي")
    }

    @Test fun theDemoIdentityIsAMarkerInTheShopFolderNotAnEnvironmentVariable() {
        val demo = SrcFiles.read("src/main/kotlin/pos/data/DemoSeed.kt")
        val i = demo.indexOf("fun refreshStock(")
        assertTrue(i >= 0, "مش لاقي refreshStock")
        val body = demo.substring(i, demo.indexOf("\n    }", i))
        assertFalse(body.contains("getenv"), "قرار المسح مايقراش متغير بيئة خالص")
        assertFalse(body.contains("settings.demoShop"), "ولا علامة جوه بيانات المحل")

        val store = SrcFiles.read("src/main/kotlin/pos/data/Store.kt")
        assertTrue(store.contains("fun demoMarker(): File = File(dir, \"demo-shop.marker\")"),
            "العلامة ملف في مجلد المحل نفسه")
        val call = store.substring(store.indexOf("DemoSeed.refreshStock(")).substringBefore("\n")
        assertTrue(call.contains("refreshStock(dd, isDemoShop())"), "التحميل بيقرأ علامة المحل")
        assertFalse(call.contains("getenv"), "ومن غير شرط بيئة")

        val seed = store.substring(store.indexOf("private fun seed(): Db {")).substringBefore("\n    }")
        assertTrue(seed.contains("demoMarker().writeText"), "المحل اللي بيتعمل من نسخة التجربة بيتختم بالعلامة")
        assertTrue(seed.contains("CASHERK_DEMO"), "والعلامة بتتكتب بس في نسخة التجربة")

        val sbt = store.substring(store.indexOf("fun setBusinessType(")).substringBefore("\n    }")
        assertTrue(sbt.contains("isDemoShop() && items.isEmpty()"), "السيد بيتحدد بعلامة المحل مش بالبيئة")
    }
}
