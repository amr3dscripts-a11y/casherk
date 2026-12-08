package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** تقسيم فاتورة الترابيزة بالأصناف: الجزء المختار بيتحصل، والباقي يفضل على الترابيزة */
class TableSplitTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("splittest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun paysChosenItemsAndKeepsTheRest() {
        val s = newStore(); val m = manager(s)
        s.addItem("شاي", "مشروبات", 10.0, 0.0, "2026-01-01", 100, 1)
        s.addItem("قهوة", "مشروبات", 20.0, 0.0, "2026-01-01", 100, 1)
        val tea = s.db.items.first { it.name == "شاي" }
        val cof = s.db.items.first { it.name == "قهوة" }
        s.saveTableOrder(5, listOf(SaleLine(tea.id, "شاي", 10.0, 2), SaleLine(cof.id, "قهوة", 20.0, 1)))

        val inv = s.tableSplitByItems(5, listOf(SaleLine(cof.id, "قهوة", 20.0, 1)), m, Pay.CASH, 20.0)
        assertTrue(inv > 0, "الفاتورة ما اتسجلتش")
        assertEquals(20.0, s.db.invoices.first { it.id == inv }.total, 0.001)
        assertEquals(5, s.db.invoices.first { it.id == inv }.table)

        val rest = s.orderOf(5)!!
        assertEquals(1, rest.lines.size, "الباقي على الترابيزة غلط")
        assertEquals(tea.id, rest.lines[0].itemId)
        assertEquals(2, rest.lines[0].qty)
    }

    @Test fun refusesItemsNotOnTheTable() {
        val s = newStore(); val m = manager(s)
        s.addItem("شاي", "مشروبات", 10.0, 0.0, "2026-01-01", 100, 1)
        val tea = s.db.items.first { it.name == "شاي" }
        s.saveTableOrder(7, listOf(SaleLine(tea.id, "شاي", 10.0, 1)))
        val inv = s.tableSplitByItems(7, listOf(SaleLine(tea.id, "شاي", 10.0, 3)), m, Pay.CASH, 30.0)
        assertEquals(0L, inv, "قبل كمية أكبر من اللي على الترابيزة")
        assertEquals(1, s.orderOf(7)!!.lines.size)
    }
}
