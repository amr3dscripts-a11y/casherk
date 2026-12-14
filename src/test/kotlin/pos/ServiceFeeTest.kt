package pos

import pos.data.Pay
import pos.data.SaleLine
import pos.data.Store
import pos.data.User
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * رسوم الخدمة اختيارية: مفتاح في الإعدادات + نسبة.
 * المفتاح مقفول = مفيش سطر خدمة والإجمالي من غيرها · شغال = النسبة اللي في الإعداد (مش ١٢٪ مثبتة في الكود).
 * وكل حساب بيمشي على دالة واحدة في الـStore.
 */
class ServiceFeeTest {

    private fun store(pct: Double = 12.0, on: Boolean = true): Store {
        val s = Store(Files.createTempDirectory("svc").toFile())
        s.updateSettings { it.copy(servicePct = pct, serviceOn = on) }
        return s
    }

    @Test
    fun switchOffMeansNoServiceAtAll() {
        val s = store(12.0, on = false)
        assertEquals(0.0, s.serviceFor(1000.0), "المفتاح مقفول والخدمة اتحسبت")
        assertEquals(0.0, s.servicePctNow(), "النسبة بتتعرض والخدمة مقفولة")
        // حتى لو النسبة متظبطة على ١٢: مفيش خدمة
        s.updateSettings { it.copy(servicePct = 25.0) }
        assertEquals(0.0, s.serviceFor(1000.0))
    }

    @Test
    fun switchOnUsesTheConfiguredPercentage() {
        assertEquals(120.0, store(12.0).serviceFor(1000.0), "١٢٪ من ١٠٠٠ = ١٢٠")
        assertEquals(75.0, store(7.5).serviceFor(1000.0), "النسبة من الإعداد مش ١٢٪ مثبتة")
        assertEquals(12.0, store(12.0).servicePctNow())
        // تقريب لقرشين
        assertEquals(3.33, store(3.33).serviceFor(100.0))
    }

    @Test
    fun takeawayAndCounterSalesNeverGetService() {
        val s = store(12.0)
        assertEquals(0.0, s.serviceFor(1000.0, onTables = false), "السفري أخد خدمة")
        assertEquals(120.0, s.serviceFor(1000.0, onTables = true))
    }

    @Test
    fun theInvoiceFollowsTheSwitch() {
        val lines = listOf(SaleLine(itemId = "i1", name = "كباب", price = 100.0, qty = 2))
        val gross = 200.0

        // المفتاح شغال: الفاتورة فيها خدمة والإجمالي شاملها
        val on = store(12.0, on = true)
        val m1 = User("m1", "مدير", "manager", "1111", "manager").also { on.upsertUser(it) }
        on.startShift(m1, 0.0)
        val svc = on.serviceFor(gross)
        val id1 = on.sell(lines, m1, null, Pay.CASH, gross + svc, service = svc, table = 1)
        val inv1 = on.db.invoices.first { it.id == id1 }
        assertEquals(24.0, inv1.service, "الخدمة مش مسجلة على الفاتورة")
        assertEquals(gross + svc, inv1.total, "الإجمالي مش شامل الخدمة")

        // المفتاح مقفول: مفيش خدمة والإجمالي = الأصناف بس
        val off = store(12.0, on = false)
        val m2 = User("m2", "مدير", "manager", "1111", "manager").also { off.upsertUser(it) }
        off.startShift(m2, 0.0)
        val svcOff = off.serviceFor(gross)
        assertEquals(0.0, svcOff)
        val id2 = off.sell(lines, m2, null, Pay.CASH, gross, service = svcOff, table = 1)
        val inv2 = off.db.invoices.first { it.id == id2 }
        assertEquals(0.0, inv2.service, "خدمة اتسجلت والمفتاح مقفول")
        assertEquals(gross, inv2.total, "الإجمالي فيه خدمة والمفتاح مقفول")
    }

    @Test
    fun minimumBillKeepsSmallBillsFree() {
        val s = store(12.0, on = true)
        s.updateSettings { it.copy(serviceMinBill = 50.0) }
        assertEquals(0.0, s.serviceFor(49.0), "شيك أقل من الحد الأدنى أخد خدمة")
        assertEquals(6.0, s.serviceFor(50.0), "عند الحد الأدنى المفروض تتحسب")
        assertEquals(12.0, s.serviceFor(100.0))
    }

    /** مفيش مكان تاني في الكود بيحسب النسبة بنفسه — الحساب كله في Store.serviceFor */
    @Test
    fun nobodyElseComputesThePercentage() {
        val bad = ArrayList<String>()
        File("src/main/kotlin/pos").walkTopDown().filter { it.name.endsWith(".kt") }.forEach { f ->
            if (f.name == "Store.kt") return@forEach
            f.readLines().forEachIndexed { i, line ->
                val t = line.trim()
                if (t.startsWith("//") || t.startsWith("*")) return@forEachIndexed
                if (t.contains("servicePct / 100") || t.contains("servicePct/100")) bad += "${f.name}:${i + 1}"
            }
        }
        assertTrue(bad.isEmpty(), "فيه مكان بيحسب نسبة الخدمة بنفسه بدل Store.serviceFor: $bad")
    }
}
