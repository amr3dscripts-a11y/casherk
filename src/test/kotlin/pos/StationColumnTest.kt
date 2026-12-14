package pos

import pos.ui.stationColumnThin
import kotlin.test.Test
import kotlin.test.assertEquals

/** العمود الفاضي في شاشة المطبخ يبقى شريط رفيع، مش نص الشاشة فاضي. */
class StationColumnTest {
    @Test
    fun `البار فاضي فبيبقى شريط والمطبخ ياخد العرض`() {
        assertEquals(Pair(false, true), stationColumnThin(kitchen = 4, bar = 0))
    }

    @Test
    fun `المطبخ فاضي فبيبقى شريط والبار ياخد العرض`() {
        assertEquals(Pair(true, false), stationColumnThin(kitchen = 0, bar = 3))
    }

    @Test
    fun `الاتنين فيهم تكتات فبيفضلوا متساويين`() {
        assertEquals(Pair(false, false), stationColumnThin(kitchen = 2, bar = 5))
    }

    @Test
    fun `الاتنين فاضيين زي التصميم`() {
        assertEquals(Pair(false, false), stationColumnThin(kitchen = 0, bar = 0))
    }
}
