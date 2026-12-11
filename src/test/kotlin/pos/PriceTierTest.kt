package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** شرائح السعر: زبون / فني / مقاول، وشريحة العميل للجملة */
class PriceTierTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("tiertest").toFile())

    @Test fun techAndContractorPricesAreUsedWhenSet() {
        val s = newStore()
        val it0 = s.addItem("سلك ٢٫٥", "أسلاك وكابلات", 12.0, 8.0, "2026-01-01", 10000, 1)
        s.upsertItem(s.db.items.first { it.id == it0.id }.copy(unitType = "m", techPrice = 10.0, contractorPrice = 8.5))
        val item = s.db.items.first { it.id == it0.id }
        assertEquals(12.0, s.priceFor(item, "customer"))
        assertEquals(10.0, s.priceFor(item, "tech"))
        assertEquals(8.5, s.priceFor(item, "contractor"))
        // صنف من غير سعر فني: بيرجع سعر البيع
        val plain = s.addItem("مفتاح", "مفاتيح وبريزات", 15.0, 9.0, "2026-01-01", 10, 1)
        val p = s.db.items.first { it.id == plain.id }
        assertEquals(15.0, s.priceFor(p, "tech"))
        assertEquals(15.0, s.priceFor(p, "contractor"))
    }

    @Test fun customerTierPicksTheTierPrice() {
        val s = newStore()
        val c = s.newCustomer("مقاولات النور", "01000000000", 0.0)
        val it0 = s.addItem("سلك ٤", "أسلاك وكابلات", 20.0, 14.0, "2026-01-01", 1000, 1)
        val id = s.db.items.first { it.id == it0.id }.id
        s.upsertItem(s.db.items.first { it.id == id }.copy(tierPrices = listOf(18.0, 16.0, 14.0)))
        s.setCustomerTier(c.id, 1)
        assertEquals(18.0, s.priceForCustomer(s.db.items.first { it.id == id }, c.id))
        s.setCustomerTier(c.id, 3)
        assertEquals(14.0, s.priceForCustomer(s.db.items.first { it.id == id }, c.id))
    }
}
