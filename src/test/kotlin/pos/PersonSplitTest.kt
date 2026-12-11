package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * تقسيم الفاتورة على أفراد: الأنصبة بتتقسم بالتساوي، وآخر نصيب بياخد فرق القروش،
 * ومجموع الأنصبة = إجمالي الفاتورة بالقرش. الفاتورة تفضل واحدة ومكتوب فيها كل نصيب وطريقته.
 */
class PersonSplitTest {
    private fun store(): Store = Store(Files.createTempDirectory("personsplit").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // ١) أي إجمالي وأي عدد أفراد: مجموع الأنصبة = الإجمالي بالقرش
    @Test fun sharesAlwaysAddUpToTheTotal() {
        val cases = listOf(100.0 to 3, 99.99 to 7, 1.0 to 3, 0.05 to 2, 1000.0 to 10, 250.5 to 4, 33.33 to 6)
        cases.forEach { (total, n) ->
            val sh = PersonSplit.shares(total, n)
            assertEquals(n, sh.size, "عدد الأنصبة غلط لـ $total على $n")
            assertEquals(Math.round(total * 100.0) / 100.0, Math.round(sh.sum() * 100.0) / 100.0, "مجموع الأنصبة مش مطابق لـ $total على $n")
            assertTrue(sh.all { it >= 0.0 }, "نصيب سالب")
        }
        assertEquals(listOf(33.33, 33.33, 33.34), PersonSplit.shares(100.0, 3), "آخر نصيب بياخد فرق القروش")
        assertTrue(PersonSplit.shares(100.0, 0).isEmpty(), "صفر أفراد = مفيش أنصبة")
    }

    // ٢) الفاتورة واحدة، وكل نصيب مسجل بطريقته ورقم فرده، ومجموعها = الإجمالي
    @Test fun personSplitIsOneInvoiceWithEveryShare() {
        val s = store(); val m = manager(s)
        s.addItem("شاشة", "أخرى", 100.0, 50.0, "2026-01-01", 10, 1)
        val item = s.db.items.first()
        val parts = listOf(
            PayPart(Pay.CASH, 33.33, 0.0, "", 1),
            PayPart(Pay.VISA, 33.33, 0.0, "", 2),
            PayPart(Pay.VODAFONE, 33.34, 0.0, "", 3)
        )
        val id = s.sell(listOf(SaleLine(item.id, item.name, 100.0, 1)), seller = m, splits = parts, stockAlreadyOut = true)
        assertTrue(id > 0, "الفاتورة ما اتعملتش")
        val inv = s.db.invoices.first { it.id == id }
        assertEquals(3, inv.parts.size, "كل نصيب بيتسجل لوحده")
        assertEquals(3, inv.persons, "عدد الأفراد بيتحفظ على الفاتورة")
        assertEquals(100.0, Math.round(inv.parts.sumOf { it.amount } * 100.0) / 100.0, "مجموع الأنصبة = إجمالي الفاتورة")
        assertEquals(100.0, inv.total)
        assertEquals(33.34, inv.viaMethod(Pay.VODAFONE), "طريقة كل فرد متسجلة")
        assertEquals(listOf(1, 2, 3), inv.parts.map { it.person }, "أرقام الأفراد محفوظة بالترتيب")
    }

    // ٣) مجموع أنصبة مش مطابق للإجمالي = مفيش فاتورة (مش بنسجل فاتورة ناقصة قرش)
    @Test fun sharesMustMatchTheTotal() {
        val s = store(); val m = manager(s)
        s.addItem("شاشة", "أخرى", 100.0, 50.0, "2026-01-01", 10, 1)
        val item = s.db.items.first()
        // الفرق المسموح قرش واحد تقريب (زي باقي حسابات البرنامج)، وأي فرق أكبر بيترفض
        val bad = listOf(PayPart(Pay.CASH, 33.30, 0.0, "", 1), PayPart(Pay.VISA, 33.30, 0.0, "", 2), PayPart(Pay.VODAFONE, 33.30, 0.0, "", 3))
        assertEquals(0L, s.sell(listOf(SaleLine(item.id, item.name, 100.0, 1)), seller = m, splits = bad, stockAlreadyOut = true), "مجموع 99.90 مش 100")
    }
}
