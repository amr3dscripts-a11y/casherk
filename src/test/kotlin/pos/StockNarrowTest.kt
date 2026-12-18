package pos

import pos.ui.narrowMoreActions
import pos.ui.narrowPriceLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * الشاشة الضيقة (٩٠٠×٦٠٠): مفيش حاجة تختفي عشان المقاس.
 *
 * العيب اللي التست بيمسكه: أعمدة البيع/الشراء/التاريخ كلها `if (!narrow)`،
 * فصاحب المحل مكانش شايف سعر أي صنف، و«هالك» و«طبقات» كانوا مختفيين خالص.
 */
class StockNarrowTest {

    /** ١) صنف ليه سعر: السطر بيظهر بسعره */
    @Test fun aPricedItemShowsItsPriceOnTheNarrowScreen() {
        assertEquals("25 ج.م", narrowPriceLabel(25.0))
    }

    /** ٢) صنف من غير سعر بيع (مش للبيع): مفيش سطر فاضي */
    @Test fun anItemWithoutASalePriceShowsNothing() {
        assertNull(narrowPriceLabel(0.0))
    }

    /** ٣) «هالك» موجود في القايمة لصنف بالوزن فيه رصيد — ده اللي بيسجل التالف */
    @Test fun wastingIsStillReachableOnTheNarrowScreen() {
        assertTrue("هالك" in narrowMoreActions(qty = 5, loose = true, warehouseHas = false))
    }

    /** ٤) «طبقات» موجودة دايمًا */
    @Test fun layersAreAlwaysReachable() {
        assertTrue("طبقات" in narrowMoreActions(qty = 0, loose = false, warehouseHas = false))
    }

    /** ٥) «نقل» بيدخل القايمة لما فيه مخزن فيه بضاعة، ومايظهرش من غيرها */
    @Test fun transferIsInTheMenuOnlyWhenThereIsWarehouseStock() {
        assertTrue("نقل" in narrowMoreActions(qty = 0, loose = false, warehouseHas = true))
        assertTrue("نقل" !in narrowMoreActions(qty = 0, loose = false, warehouseHas = false))
    }

    /** ٦) صنف من غير رصيد في المحل مش محتاج «هالك» */
    @Test fun noWastingForAnEmptyItem() {
        assertTrue("هالك" !in narrowMoreActions(qty = 0, loose = true, warehouseHas = false))
    }
}
