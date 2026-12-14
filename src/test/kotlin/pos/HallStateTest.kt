package pos

import pos.ui.HallBookingLabel
import pos.ui.HallState
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * حالة الطاولة في لوحة الصالة (restaurant-01) بتتقرا من البيانات اللي عندنا بس:
 * طلب مفتوح > حجز النهاردة > فاضية. الترتيب مهم: طاولة عليها شيك وحجز في نفس الوقت
 * لازم تبان مشغولة، لأن الشيك هو اللي بيمنع فتح شيك جديد عليها.
 */
class HallStateTest {

    @Test
    fun billRequestedWinsOverBusy() {
        assertEquals(HallState.IN_ACCOUNT, HallState.of(hasOrder = true, hasBooking = false, hasBill = true))
        assertEquals(HallState.IN_ACCOUNT, HallState.of(hasOrder = true, hasBooking = true, hasBill = true))
    }

    @Test
    fun openOrderWinsOverBooking() {
        assertEquals(HallState.BUSY, HallState.of(hasOrder = true, hasBooking = true))
        assertEquals(HallState.BUSY, HallState.of(hasOrder = true, hasBooking = false))
    }

    @Test
    fun bookingWithoutOrderIsReserved() {
        assertEquals(HallState.RESERVED, HallState.of(hasOrder = false, hasBooking = true))
    }

    @Test
    fun nothingIsFree() {
        assertEquals(HallState.FREE, HallState.of(hasOrder = false, hasBooking = false))
    }

    @Test
    fun labelsAreTheOnesOnScreen() {
        assertEquals("مشغولة", HallState.label(HallState.BUSY))
        assertEquals("محجوزة", HallState.label(HallState.RESERVED))
        assertEquals("فاضية", HallState.label(HallState.FREE))
        assertEquals("في الحساب", HallState.label(HallState.IN_ACCOUNT))
    }

    @Test
    fun bookingStatusWords() {
        assertEquals("وصل", HallBookingLabel("arrived"))
        assertEquals("ملغي", HallBookingLabel("cancelled"))
        assertEquals("محجوز", HallBookingLabel("booked"))
        assertEquals("محجوز", HallBookingLabel(""))
    }
}
