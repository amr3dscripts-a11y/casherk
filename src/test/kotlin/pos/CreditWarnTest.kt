package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * حد الائتمان: بيحذّر ومش بيمنع البيع (قاعدة أمر).
 * التحذير بيقول اسم العميل والرصيد والحد، والبيع بيكمّل عادي.
 */
class CreditWarnTest {

    private fun store(): Store = Store(Files.createTempDirectory("creditwarn").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun warningIsClearAndTheSaleStillGoesThrough() {
        val s = store(); val m = manager(s)
        val it0 = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 100, 5)
        val c = s.newCustomer("عمرو حسن", "01000000001", 100.0)

        // فاتورة آجل ٤٠: تحت الحد ⇒ مفيش تحذير
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 2)), m, null, Pay.CREDIT, 0.0,
            customerId = c.id, owed = 40.0) > 0)
        assertNull(s.creditWarning(c.id, 40.0), "تحت الحد مفيش تحذير")

        // فاتورة آجل ٩٠: الرصيد ٤٠ + ٩٠ = ١٣٠ فوق حد ١٠٠ ⇒ تحذير واضح
        val warn = s.creditWarning(c.id, 90.0)
        assertNotNull(warn, "فوق الحد لازم تحذير")
        assertTrue(warn!!.contains("عمرو حسن"), "اسم العميل في التحذير: $warn")
        assertTrue(warn.contains("100"), "الحد في التحذير: $warn")
        assertTrue(warn.contains("تحذير بس"), "بيقول صريح إنه تحذير مش منع: $warn")

        // والبيع بيكمّل: مفيش رفض
        val id = s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 5)), m, null, Pay.CREDIT, 0.0,
            customerId = c.id, owed = 100.0)
        assertTrue(id > 0, "البيع متمش رغم إنه فوق الحد")
        assertEquals(140.0, Math.round(s.balanceOf(c.id) * 100.0) / 100.0, "الرصيد بقى ١٤٠ والفاتورة اتسجلت")

        // عميل من غير حد مسجل = مفيش تحذير خالص
        val free = s.newCustomer("عميل بلا حد", "01000000002")
        assertNull(s.creditWarning(free.id, 500.0), "مفيش حد مسجل = مفيش تحذير")
    }
}
