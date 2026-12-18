package pos

import pos.ui.narrowWarehouseLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * سطر «المخزن ٤٠» تحت كمية المحل على الشاشة الضيقة.
 *
 * العيب اللي التست بيمسكه: عمود «في المخزن» بيتخفي لما الشاشة ضيقة (`narrow`)،
 * فالصنف اللي في المحل صفر والمخزن ٤٠ كان بيبان كأنه خلص، والمخزن كله مختفي.
 */
class StockWhLabelTest {

    /** ١) صنف محل ٠ ومخزن ٤٠ على شاشة ضيقة = سطر «المخزن ٤٠» */
    @Test fun aShopEmptyWarehouseFullShowsTheWarehouseLine() {
        assertEquals("المخزن 40", narrowWarehouseLabel(0, 40, stockOn = true, wqtyText = "40"))
    }

    /** ٢) الاتنين صفر = مفيش سطر (ضجيج) */
    @Test fun bothEmptyShowsNothing() {
        assertNull(narrowWarehouseLabel(0, 0, stockOn = true, wqtyText = "0"))
    }

    /** ٣) نشاط مالوش مخزون (الذهب) = مفيش سطر مهما كانت الأرقام */
    @Test fun anActivityWithoutStockNeverShowsIt() {
        assertNull(narrowWarehouseLabel(0, 40, stockOn = false, wqtyText = "40"))
    }

    /** ٤) المحل فيه بضاعة والمخزن صفر: السطر بيظهر وبيقوا «المخزن 0» — الرقم الحقيقي مش بيختفي */
    @Test fun aStockedShopStillShowsAnEmptyWarehouse() {
        assertEquals("المخزن 0", narrowWarehouseLabel(12, 0, stockOn = true, wqtyText = "0"))
    }
}
