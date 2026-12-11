package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** لفات الكهربا: البيع بالمتر بيقص من اللفة الأقل متبقيًا، ومجموع اللفات لازم يطابق المخزون */
class RollTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("rolltest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun sellCutsFromTheSmallestRoll() {
        val s = newStore(); val m = manager(s)
        val wire = s.addItem("سلك ٢٫٥", "أسلاك وكابلات", 12.5, 8.0, "2026-01-01", 7000, 1)
        s.upsertItem(s.db.items.first { it.id == wire.id }.copy(unitType = "m"))
        assertNull(s.addRoll(wire.id, 40.0, "لفة ١", m))
        assertNull(s.addRoll(wire.id, 30.0, "لفة ٢", m))
        assertEquals(0, s.rollMismatchCm(wire.id))   // ٧٠ م مخزون = ٤٠ + ٣٠
        s.startShift(m, 100.0)
        val id = s.sell(listOf(SaleLine(wire.id, "سلك ٢٫٥", 12.5, 2500, scale = 100)), m, method = Pay.CASH, paid = 400.0)
        assertTrue(id > 0)
        // القص من اللفة الأقل (٣٠ م) الأول: فضل فيها ٥ م، والـ٤٠ م زي ما هي
        assertEquals(500, s.rollsOf(wire.id).first { it.label == "لفة ٢" }.remainingCm)
        assertEquals(4000, s.rollsOf(wire.id).first { it.label == "لفة ١" }.remainingCm)
        assertEquals(0, s.rollMismatchCm(wire.id))
        assertEquals(4500, s.db.items.first { it.id == wire.id }.qty)
    }

    @Test fun wasteComesOutOfTheRollAndTheStock() {
        val s = newStore(); val m = manager(s)
        val wire = s.addItem("سلك ٤", "أسلاك وكابلات", 20.0, 14.0, "2026-01-01", 4000, 1)
        s.upsertItem(s.db.items.first { it.id == wire.id }.copy(unitType = "m"))
        assertNull(s.addRoll(wire.id, 40.0, "لفة ١", m))
        val roll = s.rollsOf(wire.id).first()
        assertNull(s.rollWaste(roll.id, 2.0, "أطراف", m))
        assertEquals(3800, s.rollsOf(wire.id).first().remainingCm)
        assertEquals(3800, s.db.items.first { it.id == wire.id }.qty)
        assertEquals(0, s.rollMismatchCm(wire.id))
        assertTrue(s.db.wastes.any { it.itemId == wire.id && it.reason == "أطراف" })
        // هالك أكبر من المتبقي بيترفض
        assertNotNull(s.rollWaste(roll.id, 100.0, "غلط", m))
    }

    @Test fun closesWhenEmpty() {
        val s = newStore(); val m = manager(s)
        val wire = s.addItem("سلك ٦", "أسلاك وكابلات", 30.0, 20.0, "2026-01-01", 1000, 1)
        s.upsertItem(s.db.items.first { it.id == wire.id }.copy(unitType = "m"))
        s.addRoll(wire.id, 10.0, "لفة وحيدة", m)
        s.startShift(m, 100.0)
        assertTrue(s.sell(listOf(SaleLine(wire.id, "سلك ٦", 30.0, 1000, scale = 100)), m, method = Pay.CASH, paid = 300.0) > 0)
        val r = s.rollsOf(wire.id).first()
        assertEquals(0, r.remainingCm)
        assertTrue(!r.isOpen)
        assertEquals(0, s.openRolls(wire.id).size)
    }
}
