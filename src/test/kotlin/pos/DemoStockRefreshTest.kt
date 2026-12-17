package pos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import pos.data.Db
import pos.data.DemoSeed
import pos.data.Item
import pos.data.Settings

/**
 * المحل التجريبي اللي نوعه اتحدد قبل إصلاح السيد: مخزونه فضل أصناف النوع القديم
 * (كشري ومشويات وعصير مانجا في محل بلايستيشن) وكل صنف «بلا نشاط» لأن `type` فاضي.
 *
 * القاعدة اللي بنختبرها: التجديد بيحصل **بس** في نسخة التجربة، **وبس** لمحل لسه مافيهوش فواتير،
 * **وبس** لما المخزون مش مطابق للنوع. محل صاحب المحل وشغل حقيقي مايتلمسش.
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

    @Test fun theDemoShopWhoseStockIsFromAnotherActivityGetsItsOwnItems() {
        val d = playShop(item("مشويات مشكلة"), item("عصير مانجا"), item("كشري"))
        val out = DemoSeed.refreshStock(d, demo = true)
        assertEquals(5, out.items.size, "مخزون المحل التجريبي = أصناف نوعه")
        assertTrue(out.items.all { it.type == "play" }, "كل صنف مختوم بنوع المحل")
        assertTrue(out.items.none { it.name.contains("مشويات") || it.name.contains("عصير مانجا") || it.name.contains("كشري") },
            "أصناف المطعم اتشالت من محل البلايستيشن")
        assertTrue(out.nextCode > 9, "أكواد الأصناف الجديدة بتبدأ من بعد آخر كود — مفيش تكرار")
    }

    @Test fun theRealShopIsNeverTouchedEvenWhenItsStockHasNoType() {
        val d = playShop(item("مشويات مشكلة"), item("عصير مانجا"))
        val out = DemoSeed.refreshStock(d, demo = false)
        assertEquals(d.items, out.items, "نسخة صاحب المحل مش تجربة — مفيش أي مسح")
        assertSame(d, out, "ولا حتى كوبي — نفس البيانات زي ما هي")
    }

    @Test fun aDemoShopWithInvoicesIsLeftAlone() {
        val d = playShop(item("شاي")).copy(invoices = listOf(pos.data.Invoice(id = 1, ts = "2026-12-17", lines = emptyList(), total = 50.0, status = "sale")))
        val out = DemoSeed.refreshStock(d, demo = true)
        assertEquals(d.items, out.items, "محل فيه فواتير: مسح الأصناف بيضيّع أرقام — مابنلمسش")
    }

    @Test fun aShopWhoseStockAlreadyMatchesItsActivityIsNotRebuilt() {
        val (seeded, _) = DemoSeed.build("play", 9, "2026-12-17")
        val d = playShop(*seeded.toTypedArray())
        val out = DemoSeed.refreshStock(d, demo = true)
        assertEquals(seeded, out.items, "المخزون مطابق للنوع — مفيش إعادة بناء (يعني بيتنفذ مرة واحدة)")
    }

    @Test fun aShopWithNoActivityTypeYetIsLeftAlone() {
        val d = Db(settings = Settings(shopName = ""), items = listOf(item("مشويات مشكلة")))
        val out = DemoSeed.refreshStock(d, demo = true)
        assertEquals(d.items, out.items, "لسه مفيش نوع نشاط — السيد بيحصل عند تحديد النوع مش قبلها")
    }

    @Test fun anEmptyShopIsNotGivenItemsBehindTheOwnersBack() {
        val d = Db(settings = Settings(businessType = "play"), items = emptyList())
        val out = DemoSeed.refreshStock(d, demo = true)
        assertTrue(out.items.isEmpty(), "محل فاضي بيتسيب فاضي — السيد بيحصل عند تحديد النوع بس")
    }

    @Test fun theLoadPathRunsTheRefreshOnlyInTheDemoBuild() {
        val store = SrcFiles.read("src/main/kotlin/pos/data/Store.kt")
        val i = store.indexOf("DemoSeed.refreshStock(")
        assertTrue(i >= 0, "التحميل بينادي refreshStock — من غير كده المحل الموجود مش هيتصلح")
        val call = store.substring(i, store.indexOf("\n", i))
        assertTrue(call.contains("System.getenv(\"CASHERK_DEMO\") == \"1\""),
            "الشرط لازم يكون نسخة التجربة نفسها، مش أي حاجة تانية")
    }
}
