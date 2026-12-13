package pos

import pos.data.BizSchema
import pos.data.BusinessTypes
import pos.data.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * مفتاح «النشاط ليه مخزون» (ملف ٠٦): خانة واحدة في مخطط النشاط، وشرط واحد في الكود.
 * الذهب مالوش مخزون: مابيشوفش تابات المخزون ولا الجرد ولا الراكد.
 */
class StockKeyTest {

    @Test
    fun goldHasNoStock() {
        val s = Settings(businessType = "gold")
        assertEquals("gold", BusinessTypes.effective(s))
        assertEquals(false, BizSchema.stockOn(s), "الذهب مالوش مخزون")

        val tabs = BizSchema.tabsOf(s)
        assertTrue("stock" !in tabs, "تاب المخزون لازم يختفي في الذهب")
        assertTrue("stocktake" !in tabs, "الجرد لازم يختفي")
        assertTrue("deadstock" !in tabs, "الراكد لازم يختفي")

        // اللي بيفضل (ملف ٠٦ §٥): البيع والفاتورة والعملاء والموردين والورديات والتقارير
        listOf("sale", "invoices", "customers", "suppliers", "shifts", "reports", "settings").forEach {
            assertTrue(it in tabs, "«$it» لازم يفضل في الذهب")
        }
    }

    @Test
    fun supermarketKeepsStock() {
        val s = Settings(businessType = "super")
        assertEquals(true, BizSchema.stockOn(s))
        val tabs = BizSchema.tabsOf(s)
        listOf("stock", "stocktake", "deadstock").forEach { assertTrue(it in tabs, "«$it» لازم يفضل في السوبر ماركت") }
    }

    @Test
    fun everyStockActivityKeepsItsStockTabs() {
        // كل الأنشطة اللي ليها مخزون في المواصفة، ما عدا الذهب
        listOf("super", "clothes", "restaurant", "sweets", "spare", "mobile", "electric", "vape", "camera", "general").forEach { t ->
            val s = Settings(businessType = t)
            assertEquals(true, BizSchema.stockOn(s), "«$t» المفروض ليه مخزون")
            assertTrue("stock" in BizSchema.tabsOf(s), "«$t» لازم يشوف تاب المخزون")
        }
    }
}
