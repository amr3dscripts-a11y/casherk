package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** حد القص في الكهربا: متر واحد على الأقل للسلك */
class MinCutTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("cuttest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun meterLineBelowOneMeterIsRefused() {
        val s = newStore(); val m = manager(s)
        val wire = s.addItem("سلك ٢٫٥", "أسلاك وكابلات", 12.0, 8.0, "2026-01-01", 10000, 1)
        s.upsertItem(s.db.items.first { it.id == wire.id }.copy(unitType = "m"))
        s.startShift(m, 100.0)
        // ٥٠ سم: مرفوض
        assertNotNull(s.minCutProblem(listOf(SaleLine(wire.id, "سلك ٢٫٥", 12.0, 50, scale = 100))))
        assertEquals(0L, s.sell(listOf(SaleLine(wire.id, "سلك ٢٫٥", 12.0, 50, scale = 100)), m, method = Pay.CASH, paid = 100.0))
        // متر بالظبط: مقبول
        assertNull(s.minCutProblem(listOf(SaleLine(wire.id, "سلك ٢٫٥", 12.0, 100, scale = 100))))
        assertTrue(s.sell(listOf(SaleLine(wire.id, "سلك ٢٫٥", 12.0, 100, scale = 100)), m, method = Pay.CASH, paid = 100.0) > 0)
        // الكيلو مش خاضع لحد القص
        val rice = s.addItem("رز", "بقالة", 30.0, 20.0, "2026-01-01", 5000, 1)
        assertNull(s.minCutProblem(listOf(SaleLine(rice.id, "رز", 30.0, 50, scale = 1000))))
    }
}
