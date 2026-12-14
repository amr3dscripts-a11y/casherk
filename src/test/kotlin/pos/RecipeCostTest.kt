package pos

import pos.data.RecipeLine
import pos.data.Store
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «تحديث أسعار الخامات»: بيحدّث السطور المربوطة بصنف في المخزون، وبيسيب اللي وحدته مختلفة للمراجعة */
class RecipeCostTest {

    private fun store(): Store = Store(Files.createTempDirectory("recipe").toFile())

    @Test
    fun linkedIngredientsTakeTheStockPurchasePrice() {
        val s = store()
        val meat = s.addItem("لحمة ضاني", "خامات", 0.0, 90.0, "2026-12-01", 10, 0)
        val dish = s.addItem("كباب حلبي", "أكل", 180.0, 0.0, "2026-12-01", 0, 0)
        s.setRecipe(dish.id, listOf(RecipeLine("لحمة ضاني", 1.0, meat.unitWord, 80.0, meat.id)))

        val (done, skipped) = s.refreshRecipeCosts()
        assertEquals(1, done, "السطر المربوط ما اتحدّثش")
        assertEquals(0, skipped)
        assertEquals(90.0, s.db.items.first { it.id == dish.id }.recipe.first().unitCost)
        assertEquals(90.0, s.recipeCost(s.db.items.first { it.id == dish.id }))
    }

    @Test
    fun differentUnitIsLeftForReview() {
        val s = store()
        val meat = s.addItem("لحمة ضاني", "خامات", 0.0, 90.0, "2026-12-01", 10, 0)   // الوحدة «قطعة»
        val dish = s.addItem("كباب حلبي", "أكل", 180.0, 0.0, "2026-12-01", 0, 0)
        s.setRecipe(dish.id, listOf(RecipeLine("لحمة ضاني", 180.0, "جم", 84.0, meat.id)))   // الوصفة بالجرام

        val (done, skipped) = s.refreshRecipeCosts()
        assertEquals(0, done, "وحدة مختلفة اتحدّثت من غير مراجعة")
        assertEquals(1, skipped)
        assertEquals(84.0, s.db.items.first { it.id == dish.id }.recipe.first().unitCost, "التكلفة اليدوية اتلمست")
    }

    @Test
    fun freeTextIngredientsAreNotTouched() {
        val s = store()
        val dish = s.addItem("حمص", "أكل", 45.0, 0.0, "2026-12-01", 0, 0)
        s.setRecipe(dish.id, listOf(RecipeLine("طحينة", 30.0, "جم", 12.0)))
        val (done, skipped) = s.refreshRecipeCosts()
        assertEquals(0, done)
        assertEquals(0, skipped)
        assertEquals(12.0, s.db.items.first { it.id == dish.id }.recipe.first().unitCost)
    }

    @Test
    fun marginFollowsTheUpdatedCost() {
        val s = store()
        val meat = s.addItem("لحمة ضاني", "خامات", 0.0, 112.0, "2026-12-01", 10, 0)
        val dish = s.addItem("كباب حلبي", "أكل", 180.0, 0.0, "2026-12-01", 0, 0)
        s.setRecipe(dish.id, listOf(RecipeLine("لحمة ضاني", 1.0, meat.unitWord, 100.0, meat.id)))
        val before = s.itemMarginPct(s.db.items.first { it.id == dish.id })
        s.refreshRecipeCosts()
        val after = s.itemMarginPct(s.db.items.first { it.id == dish.id })
        assertTrue(after < before, "الهامش ما اتغيرش بعد زيادة التكلفة")
        assertEquals(37.8, after)   // (180 − 112) ÷ 180 = 37.8%
    }
}
