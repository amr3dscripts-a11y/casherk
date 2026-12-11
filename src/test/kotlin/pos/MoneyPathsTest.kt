package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * مسارات الفلوس الأربعة اللي كان فيها نجاح كاذب: صيانة الموبايلات، أوامر الشغل، عربون حجز الطاولة، عقود الصيانة.
 * القاعدة اللي الاختبارات دي بتحرسها: أي عملية ليها سعر لازم تنتهي بفاتورة أو حركة درج مسمّاة،
 * وتغيير الحالة لوحده مايحملش فلوس، والإقفال من غير فلوس محتاج سبب مكتوب ومفيش عمولة عليه.
 */
class MoneyPathsTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("moneypaths").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // ---------- ١) صيانة الموبايلات ----------

    @Test fun rp1_repairCollectionMakesAnInvoiceAndADrawerMove() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val id = s.repairAdd(Repair(customerName = "منى", device = "سامسونج A15", fault = "شاشة مكسورة", inspectionFee = 50.0, estimate = 400.0), by = m.name)
        assertTrue(id > 0)
        val (inv, err) = s.collectRepair(id, 50.0, 400.0, 0.0, Pay.CASH, m)
        assertNull(err)
        assertTrue(inv > 0, "التحصيل ما عملش فاتورة")
        val r = s.repairById(id)!!
        assertEquals("delivered", r.status, "الجهاز ما اتسلّمش بعد التحصيل")
        assertEquals(inv, r.invoiceId, "الفاتورة ما اتربطتش بالجهاز")
        assertEquals(450.0, r.collected, 0.001)
        val inv0 = s.db.invoices.first { it.id == inv }
        assertEquals(450.0, inv0.total, 0.001)
        assertEquals(m.name, inv0.sellerName, "الفاتورة من غير اسم اللي حصّل")
        assertTrue(s.db.txns.any { it.invoiceId == inv && it.amount == 450.0 }, "فلوس التصليح مش في حركة الدرج")
        assertNotNull(s.collectRepair(id, 50.0, 400.0, 0.0, Pay.CASH, m), "نفس الجهاز اتحصّل مرتين")
    }

    @Test fun rp2_aRepairCannotLeaveWithoutMoneyOrAReason() {
        val s = newStore(); val m = manager(s)
        val id = s.repairAdd(Repair(customerName = "علي", device = "ايفون 13", fault = "بطارية"), by = m.name)
        assertNotNull(s.repairSetStatus(id, "delivered"), "تسليم بتغيير الحالة من غير فلوس ولا سبب")
        assertEquals("in", s.repairById(id)!!.status)
        assertNotNull(s.deliverRepairFree(id, "  ", m), "تسليم من غير فلوس بسبب فاضي")
        assertNull(s.deliverRepairFree(id, "ضمان — نفس العيب رجع تاني", m))
        val r = s.repairById(id)!!
        assertEquals("delivered", r.status)
        assertTrue(r.note.contains("ضمان"), "السبب ما اتكتبش على الجهاز")
        assertTrue(r.note.contains(m.name), "اسم اللي سلّم ما اتكتبش")
        assertTrue(r.deliveredAt.isNotBlank(), "وقت التسليم ما اتسجلش")
        assertTrue(s.db.invoices.isEmpty(), "تسليم من غير فلوس عمل فاتورة")
        assertNotNull(s.collectRepair(id, 50.0, 0.0, 0.0, Pay.CASH, m), "جهاز اتسلّم من غير فلوس اتحصّل عليه بعد كده")
    }

    // ---------- ٢) أوامر الشغل ----------

    @Test fun wo1_workOrderMoneyCountsOnlyWhenItIsCollected() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val o = s.addWorkOrder(WorkOrder(kind = "install", customerName = "شركة النور", technician = "حسن", works = "تركيب ٤ كاميرات"), m)
        assertNull(s.setWorkOrderValue(o.id, 2000.0, 10.0))
        assertTrue(s.techCommissions("2000-01-01", "2099-12-31").isEmpty(), "عمولة على قيمة شغل عمرها ما دخلت الدرج")
        assertNotNull(s.setWorkOrderStatus(o.id, "done", m), "أمر اتقفل بتغيير الحالة من غير تحصيل")
        val (inv, err) = s.collectWorkOrder(o.id, 2000.0, Pay.CASH, m)
        assertNull(err)
        assertTrue(inv > 0, "التحصيل ما عملش فاتورة")
        val o2 = s.db.workOrders.first { it.id == o.id }
        assertEquals("done", o2.status)
        assertEquals(2000.0, o2.collected, 0.001)
        assertEquals(inv, o2.invoiceId)
        assertTrue(s.db.txns.any { it.invoiceId == inv && it.amount == 2000.0 }, "فلوس الأمر مش في الدرج")
        assertEquals(200.0, s.techCommissions("2000-01-01", "2099-12-31")["حسن"] ?: 0.0, 0.001, "العمولة مش ١٠٪ من المحصّل")
    }

    @Test fun wo2_aWorkOrderClosesFreeOnlyWithAReasonAndNoCommission() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val o = s.addWorkOrder(WorkOrder(kind = "service", customerName = "كافيه السلام", technician = "حسن", works = "صيانة كاميرا"), m)
        assertNull(s.setWorkOrderValue(o.id, 800.0, 10.0))
        assertNotNull(s.closeWorkOrderFree(o.id, "", m), "إقفال من غير تحصيل بسبب فاضي")
        assertNull(s.closeWorkOrderFree(o.id, "ضمان — الصيانة على حسابنا", m))
        val o2 = s.db.workOrders.first { it.id == o.id }
        assertEquals("done", o2.status)
        assertEquals(0.0, o2.collected, 0.001)
        assertTrue(o2.report.contains("ضمان"), "سبب الإقفال ما اتكتبش في تقرير الأمر")
        assertTrue(o2.report.contains(m.name), "اسم اللي قفل ما اتكتبش")
        assertTrue(s.db.invoices.isEmpty(), "إقفال من غير تحصيل عمل فاتورة")
        assertTrue(s.techCommissions("2000-01-01", "2099-12-31").isEmpty(), "عمولة على أمر اتقفل من غير فلوس")
    }

    // ---------- ٣) حجز الطاولات ----------

    @Test fun tb1_aBookingDepositIsDeductedFromTheTableBill() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        assertNull(s.bookTable(1, today(), "20:30", 4, "أسرة محمد", "0100", "", 200.0, Pay.CASH, m))
        val b = s.db.tableBookings.first()
        assertTrue(s.db.drawerDeposits.any { it.amount == 200.0 && it.note.contains("أسرة محمد") }, "العربون ما دخلش الدرج")
        assertEquals(1, s.arriveTableBooking(b.id))
        // العربون بيتلقط لما الطاولة تتفتح من أي باب
        val found = s.bookingDepositForTable(1)
        assertNotNull(found, "العربون المفتوح ما اتلقاش على الطاولة")
        assertEquals(200.0, found.second, 0.001)
        val inv = s.sell(listOf(SaleLine(itemId = "", name = "مشويات مشكلة", price = 700.0, qty = 1, cost = 0.0)),
            seller = m, method = Pay.CASH, paid = 500.0, table = 1, prepaid = found.second)
        assertTrue(inv > 0, "فاتورة الطاولة ما اتعملتش")
        val inv0 = s.db.invoices.first { it.id == inv }
        assertEquals(700.0, inv0.total, 0.001)
        assertEquals(200.0, inv0.prepaid, 0.001, "العربون ما اتخصمش من الفاتورة")
        assertEquals(500.0, s.db.txns.filter { it.invoiceId == inv }.sumOf { it.amount }, 0.001, "الكاش اللي اتاخد غلط")
        s.markBookingDepositUsed(b.id, inv, inv0.prepaid)
        assertEquals(0.0, s.bookingDepositRest(b.id), 0.001)
        assertNull(s.bookingDepositOpen(b.id), "نفس العربون لسه بيتعرض كأنه مااتخصمش")
    }

    @Test fun tb2_aDepositBiggerThanTheBillStaysOwingToTheCustomer() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        assertNull(s.bookTable(2, today(), "21:00", 2, "مصطفى", "", "", 500.0, Pay.CASH, m))
        val b = s.db.tableBookings.first()
        val open = s.bookingDepositOpen(b.id)!!.second
        val inv = s.sell(listOf(SaleLine(itemId = "", name = "قهوة وحلويات", price = 300.0, qty = 1, cost = 0.0)),
            seller = m, method = Pay.CASH, paid = 0.0, table = 2, prepaid = open)
        assertTrue(inv > 0)
        val inv0 = s.db.invoices.first { it.id == inv }
        assertEquals(300.0, inv0.prepaid, 0.001, "العربون اتخصم أكتر من الفاتورة")
        s.markBookingDepositUsed(b.id, inv, inv0.prepaid)
        assertEquals(200.0, s.bookingDepositRest(b.id), 0.001, "باقي العربون ضاع")
        assertNull(s.refundBookingDepositRest(b.id, m), "رد الباقي ما اتعملش")
        assertEquals(0.0, s.bookingDepositRest(b.id), 0.001)
        assertTrue(s.db.expenses.any { it.type == "رد باقي عربون حجز" && it.amount == 200.0 }, "رد الباقي مش مسجّل مصروف")
        assertNotNull(s.refundBookingDepositRest(b.id, m), "الباقي اترد مرتين")
    }

    // ---------- ٤) عقود الصيانة ----------

    @Test fun mc1_aContractIsPaidWhenItIsMadeAndWhenItIsRenewed() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val (err, inv) = s.addContract(MaintenanceContract(customerName = "مصنع الدلتا", startDate = today(), months = 12, price = 1500.0), m, Pay.CASH)
        assertNull(err)
        assertTrue(inv > 0, "العقد ما عملش فاتورة")
        assertEquals(1500.0, s.db.invoices.first { it.id == inv }.total, 0.001)
        assertTrue(s.db.txns.any { it.invoiceId == inv && it.amount == 1500.0 }, "فلوس العقد مش في الدرج")
        val c = s.db.maintenanceContracts.first()
        assertEquals(m.name, c.byName, "مين عمل العقد ما اتكتبش")
        assertTrue(c.ts.isNotBlank(), "وقت العقد ما اتسجلش")
        val (err2, inv2) = s.renewContract(c.id, m, Pay.CASH)
        assertNull(err2)
        assertTrue(inv2 > 0 && inv2 != inv, "التجديد ما عملش فاتورة جديدة")
        assertEquals(1500.0, s.db.invoices.first { it.id == inv2 }.total, 0.001)
        val c2 = s.db.maintenanceContracts.first { it.id == c.id }
        assertEquals(inv2, c2.invoiceId)
        assertTrue(c2.lastRenewedTs.isNotBlank(), "وقت التجديد ما اتسجلش")
        assertEquals(m.name, c2.lastRenewedByName, "مين جدد ما اتكتبش")
    }

    @Test fun mc2_aPricedContractRefusesAnUnknownPaymentMethodAndAFreeOneIsRecorded() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val (bad, badInv) = s.addContract(MaintenanceContract(customerName = "ورشة", startDate = today(), months = 6, price = 900.0), m, "نقدي غلط")
        assertNotNull(bad, "عقد بسعر بطريقة دفع مش معروفة")
        assertEquals(0L, badInv)
        val (err, inv) = s.addContract(MaintenanceContract(customerName = "محل صغير", startDate = today(), months = 6, price = 0.0), m, Pay.CASH)
        assertNull(err)
        assertEquals(0L, inv, "عقد من غير سعر عمل فاتورة")
        val c = s.db.maintenanceContracts.first()
        assertEquals(m.name, c.byName)
        val (err2, inv2) = s.renewContract(c.id, m, Pay.CASH)
        assertNull(err2)
        assertEquals(0L, inv2, "عقد من غير سعر عمل فاتورة في التجديد")
    }
}
