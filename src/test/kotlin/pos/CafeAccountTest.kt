package pos

import pos.data.Pay
import pos.data.GoodsLine
import pos.data.SaleLine
import pos.data.Store
import pos.data.User
import pos.data.cafeAccount
import pos.data.reportFor
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * حساب الكافيه: مشتريات كافيه + مصروفات كافيه مقابل مبيعات الأصناف المصنّعة.
 *
 * القواعد اللي التست بيقفلها:
 * - المصاريف العامة (كهربا) **مش** داخلة في صافي الكافيه، وبتظهر في سطر منفصل.
 * - أي مصروف بيدخل مكان واحد بس: كافيه أو عام، مش الاتنين.
 * - الأصناف اللي بباركود (بيبسي) مش داخلة في الإيراد — بس اللي عليها «معمول في المحل».
 * - مرتجع الصنف المصنّع بيخصم من الإيراد.
 * - مفيش وصفة ومفيش استهلاك: المشتريات بتتحسب في الفترة اللي اتسجلت فيها.
 */
class CafeAccountTest {

    private fun dir(): File = Files.createTempDirectory("cafe").toFile()

    private class Shop(val s: Store, val m: User, val tea: String, val pepsi: String, val coffee: String)

    /** محل بلايستيشن: صنف «شاي» معمول في المحل، و«بيبسي» بضاعة بباركود، و«بن» خامة */
    private fun shop(type: String = "play"): Shop {
        val s = Store(dir())
        assertTrue(s.setBusinessType(type, true))
        val m = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
        s.startShift(m, 5000.0)
        val tea = s.addItem("شاي", "مشروبات", 20.0, 0.0, "2026-01-01", 0, 0, noStock = true)
        val pepsi = s.addItem("بيبسي", "مشروبات", 25.0, 14.0, "2026-01-01", 48, 0)
        val coffee = s.addItem("بن", "مشروبات", 0.0, 300.0, "2026-01-01", 0, 0)
        return Shop(s, m, tea.id, pepsi.id, coffee.id)
    }

    @Test fun theCafeAccountIsolatesCafeFromTheShopAndIgnoresBarcodeGoods() {
        val sh = shop()
        // مشتريات: 600 خامات كافيه + 1000 بضاعة عادية
        assertEquals(null, sh.s.receiveGoods(listOf(GoodsLine(sh.coffee, 2, 1, 300.0)), "shop", "مورد البن", Pay.CASH, sh.m, "", 0.0, 0L, -1.0, cafe = true))
        assertEquals(null, sh.s.receiveGoods(listOf(GoodsLine(sh.pepsi, 40, 1, 25.0)), "shop", "مورد البيبسي", Pay.CASH, sh.m, "", 0.0, 0L, -1.0, cafe = false))
        // مصروفات: 100 غاز (كافيه) + 300 كهربا (عام)
        assertEquals(null, sh.s.addExpense("أنبوبة غاز", 100.0, "", sh.m, Pay.CASH, "", cafe = true))
        assertEquals(null, sh.s.addExpense("كهربا", 300.0, "", sh.m, Pay.CASH, "", cafe = false))
        // مبيعات: 20 شاي (مصنّع) + 10 بيبسي (باركود)
        assertTrue(sh.s.sell(listOf(SaleLine(sh.tea, "شاي", 20.0, 20)), sh.m, null, Pay.CASH, 400.0) > 0)
        assertTrue(sh.s.sell(listOf(SaleLine(sh.pepsi, "بيبسي", 25.0, 10)), sh.m, null, Pay.CASH, 250.0) > 0)

        val a = sh.s.cafeAccount(LocalDate.now(), LocalDate.now())
        assertEquals(600.0, a.purchases, "مشتريات الكافيه بس (البضاعة العادية بره)")
        assertEquals(100.0, a.expenses, "مصروف الغاز بس")
        assertEquals(300.0, a.generalExpenses, "الكهربا في سطر المصاريف العامة")
        assertEquals(400.0, a.sales, "إيراد المصنّع بس — البيبسي مش داخل")
        assertEquals(700.0, a.cost, "التكلفة = مشتريات + مصروفات كافيه")
        assertEquals(-300.0, a.net, "الصافي = إيراد − تكلفة، ومن غير أي مصروف عام")
        assertEquals(1, a.lines.size, "سطر واحد: الشاي")
        assertEquals("شاي", a.lines[0].name)
        assertEquals(20, a.lines[0].qty)
        assertEquals(400.0, a.lines[0].value)
    }

    @Test fun theGeneralExpensesNeverChangeTheCafeNet() {
        val sh = shop()
        val before = sh.s.cafeAccount(LocalDate.now(), LocalDate.now())
        assertEquals(null, sh.s.addExpense("صيانة", 900.0, "", sh.m, Pay.CASH, "", cafe = false))
        val after = sh.s.cafeAccount(LocalDate.now(), LocalDate.now())
        assertEquals(before.net, after.net, "مصروف عام مايلمسش صافي الكافيه")
        assertEquals(900.0, after.generalExpenses, "وبيظهر في السطر العام")
    }

    @Test fun aReturnOfAManufacturedItemReducesTheCafeRevenue() {
        val sh = shop()
        assertTrue(sh.s.sell(listOf(SaleLine(sh.tea, "شاي", 20.0, 10)), sh.m, null, Pay.CASH, 200.0) > 0)
        val inv = sh.s.db.invoices.first { it.status == "sale" }
        sh.s.returnItems(inv.id, listOf(SaleLine(sh.tea, "شاي", 20.0, 4)), Pay.CASH, sh.m, reason = "عيب")
        val a = sh.s.cafeAccount(LocalDate.now(), LocalDate.now())
        assertEquals(120.0, a.sales, "6 شاي صافي بعد المرتجع")
        assertEquals(80.0, a.returns, "المرتجع ظاهر لوحده (4 × 20)")
        assertEquals(6, a.lines.single().qty)
    }

    @Test fun theAccountOnlyShowsInActivitiesWithManufacturing() {
        val schema = SrcFiles.read("src/main/resources/biz-schema.json")
        for (t in listOf("super", "general", "restaurant", "play", "sweets")) {
            val i = schema.indexOf("\"$t\"")
            assertTrue(i >= 0, "نوع $t مش موجود")
        }
        assertTrue(schema.contains("\"cafeacct\""), "التاب مسجّل في مخطط الأنشطة")
        val ui = SrcFiles.read("src/main/kotlin/pos/ui/ExpensesScreen.kt")
        assertTrue(ui.contains("BusinessTypes.hasField(store.db.settings, \"madeInShop\")"),
            "خانة مصروف الكافيه بتظهر بس في نشاط فيه تصنيع")
        val recv = SrcFiles.read("src/main/kotlin/pos/ui/ReceiveGoods.kt")
        assertTrue(recv.contains("BusinessTypes.hasField(store.db.settings, \"madeInShop\")"),
            "وسم مشتريات الكافيه كمان")
    }

    @Test fun aStockTransferToManufacturingIsAnInputButNeverASaleOrExpense() {
        val sh = shop("super")
        assertEquals(null, sh.s.receiveGoods(listOf(GoodsLine(sh.coffee, 2, 1, 300.0)), "shop", "مورد البن", Pay.CASH, sh.m, "", 0.0, 0L, -1.0, cafe = false))
        assertEquals(2, sh.s.db.items.first { it.id == sh.coffee }.qty, "الرصيد قبل التحويل")

        assertEquals(null, sh.s.transferToManufacturing(sh.coffee, 1, sh.m), "التحويل بيتم")

        assertEquals(1, sh.s.db.items.first { it.id == sh.coffee }.qty, "الكمية خرجت من المخزون")
        assertEquals(1, sh.s.db.manuTransfers.size, "التحويل اتسجل")
        assertEquals(300.0, sh.s.db.manuTransfers[0].cost, "بتكلفة FIFO وقت التحويل")

        val a = sh.s.cafeAccount(LocalDate.now(), LocalDate.now())
        assertEquals(300.0, a.transfers, "مدخل تصنيع بقيمته")
        assertEquals(0.0, a.purchases, "ومش داخل في المشتريات")
        assertEquals(0.0, a.expenses, "ولا في المصروفات")
        assertEquals(300.0, a.cost, "التكلفة = التحويلات بس")
        assertEquals(-300.0, a.net)

        val r = sh.s.reportFor(LocalDate.now(), LocalDate.now())
        assertEquals(0.0, r.sales, "مفيش مبيعات")
        assertEquals(0.0, r.expensesTotal, "مفيش مصروف جديد")
        assertEquals(0, sh.s.db.invoices.size, "مفيش فاتورة اتعملت")
    }

    @Test fun pullingStockNeedsThePermission() {
        val sh = shop("super")
        assertEquals(null, sh.s.receiveGoods(listOf(GoodsLine(sh.coffee, 2, 1, 300.0)), "shop", "مورد البن", Pay.CASH, sh.m, "", 0.0, 0L, -1.0, cafe = false))
        val cashier = User("c1", "كاشير", "cashier", "2222", "oday")
        sh.s.upsertUser(cashier)

        // من غير صلاحية: مرفوض من الـStore نفسه، والرصيد مايتلمسش
        val err = sh.s.transferToManufacturing(sh.coffee, 1, cashier)
        assertTrue(err != null, "السحب من غير صلاحية لازم يترفض")
        assertEquals(2, sh.s.db.items.first { it.id == sh.coffee }.qty, "الرصيد مااتلمسش")
        assertTrue(sh.s.db.manuTransfers.isEmpty(), "ومفيش سحب اتسجل")

        // بالصلاحية: بيتم والرصيد ينقص
        assertTrue(sh.s.setPerm(cashier.id, "manu.pull", true))
        val allowed = sh.s.db.users.first { it.id == cashier.id }
        assertEquals(null, sh.s.transferToManufacturing(sh.coffee, 1, allowed), "بالصلااحية السحب بيتم")
        assertEquals(1, sh.s.db.items.first { it.id == sh.coffee }.qty, "الرصيد نقص")
        assertEquals(1, sh.s.db.manuTransfers.size, "والسحب اتسجل")
    }

    @Test fun transferToManufacturingIsSupermarketOnly() {
        val sh = shop("play")
        assertEquals(null, sh.s.receiveGoods(listOf(GoodsLine(sh.coffee, 1, 1, 300.0)), "shop", "مورد البن", Pay.CASH, sh.m, "", 0.0, 0L, -1.0, cafe = false))
        assertEquals("السحب للتصنيع للسوبر ماركت بس", sh.s.transferToManufacturing(sh.coffee, 1, sh.m),
            "البلايستيشن مش بيعمل تحويل تصنيع")
        assertTrue(sh.s.db.manuTransfers.isEmpty(), "ومفيش تحويل اتسجل")
        assertEquals(1, sh.s.db.items.first { it.id == sh.coffee }.qty, "والرصيد مااتلمسش")
    }

    @Test fun aTransferBiggerThanTheStockOrOfAMadeItemIsRefused() {
        val sh = shop("super")
        assertEquals(null, sh.s.receiveGoods(listOf(GoodsLine(sh.coffee, 1, 1, 300.0)), "shop", "مورد البن", Pay.CASH, sh.m, "", 0.0, 0L, -1.0, cafe = false))
        assertTrue(sh.s.transferToManufacturing(sh.coffee, 5, sh.m) != null, "كمية أكبر من الرصيد مرفوضة")
        assertTrue(sh.s.transferToManufacturing(sh.tea, 1, sh.m) != null, "الصنف المعمول في المحل مالوش رصيد — مرفوض")
        assertEquals(1, sh.s.db.items.first { it.id == sh.coffee }.qty, "الرصيد مااتلمسش")
        assertTrue(sh.s.db.manuTransfers.isEmpty(), "ومفيش تحويل اتسجل")
    }
}
