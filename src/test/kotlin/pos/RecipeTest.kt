package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** وصفة الصنف: التكلفة من الخامات، الهامش، وخصم التارة من الوزن */
class RecipeTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("recipe").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun costAndMarginFromRecipe() {
        val s = newStore(); val m = manager(s)
        s.addItem("تورتة شوكولاتة", "تورت", 300.0, 0.0, "2026-12-01", 10, 1)
        val it0 = s.db.items.first { it.name == "تورتة شوكولاتة" }
        val lines = listOf(
            RecipeLine("دقيق", 500.0, "جم", 0.04),      // 20
            RecipeLine("شوكولاتة", 250.0, "جم", 0.20),   // 50
            RecipeLine("كريمة", 200.0, "جم", 0.10)       // 20
        )
        assertNull(s.setRecipe(it0.id, lines))
        val after = s.db.items.first { it.id == it0.id }
        assertEquals(90.0, s.recipeCost(after), 0.001)
        assertEquals(70.0, s.itemMarginPct(after), 0.01)   // (300-90)/300
    }

    @Test fun refusesBadRecipeLines() {
        val s = newStore(); val m = manager(s)
        s.addItem("بوكس بتيفور", "بتيفور", 200.0, 0.0, "2026-12-01", 5, 1)
        val it0 = s.db.items.first { it.name == "بوكس بتيفور" }
        assertNotNull(s.setRecipe(it0.id, listOf(RecipeLine("", 1.0, "جم", 1.0))))
        assertNotNull(s.setRecipe(it0.id, listOf(RecipeLine("سكر", 0.0, "جم", 1.0))))
        assertNotNull(s.setRecipe(it0.id, listOf(RecipeLine("سكر", 10.0, "جم", -1.0))))
        assertNull(s.setRecipe(it0.id, listOf(RecipeLine("سكر", 10.0, "جم", 0.5))))
    }

    @Test fun tareIsDeductedFromWeight() {
        val s = newStore(); val m = manager(s)
        s.addItem("كنافة", "شرقي", 120.0, 0.0, "2026-12-01", 20, 1)
        val it0 = s.db.items.first { it.name == "كنافة" }
        s.upsertItem(it0.copy(tareG = 150.0))
        val withTare = s.db.items.first { it.id == it0.id }
        assertEquals(850.0, s.netWeight(withTare, 1000.0), 0.001)
        assertEquals(0.0, s.netWeight(withTare, 100.0), 0.001)   // مينفعش يبقى سالب
    }
}
