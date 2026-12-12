package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 1.1.72 — كاميرات المراقبة على قد فيديو التسويق:
 * حقول الجهاز، السيريال على الفاتورة، شريحة سعر المشروع والهامش، أمر تركيب بضغطة من الفاتورة،
 * وسجل تجديد عقد الصيانة. والمقاسات مالهاش وجود برّه نشاط الملابس.
 */
class Camera172Test {
    private fun store(): Store = Store(Files.createTempDirectory("camera172").toFile())
    private fun manager(): User = User(id = "u1", name = "أحمد سالم", role = "manager")

    @Test fun cameraActivityCarriesDeviceFieldsAndOnlyClothesCarriesSizes() {
        val s = store()
        val cam = s.db.settings.copy(businessType = "camera")
        assertTrue(BusinessTypes.hasField(cam, "device"), "الكاميرات لازم يكون فيها بيانات جهاز")
        assertTrue(BusinessTypes.hasField(cam, "project"), "الكاميرات لازم يكون فيها شريحة مشروع")
        assertTrue(BusinessTypes.hasField(cam, "serials"), "الكاميرات لازم تطلب سيريال")
        assertTrue(BusinessTypes.hasField(s.db.settings.copy(businessType = "clothes"), "sizes"))
        listOf("mobile", "gold", "super", "electric", "camera").forEach { t ->
            assertFalse(BusinessTypes.hasField(s.db.settings.copy(businessType = t), "sizes"), "نشاط «$t» مالهوش مقاسات هدوم")
        }
    }

    @Test fun projectPriceAndBothMarginsAreComputedFromTheSupplyPrice() {
        val s = store()
        s.setBusinessType("camera", true)
        val made = s.addItem("كاميرا Hikvision", "كاميرات", 900.0, 700.0, "2026-12-01", 5, 1)
        s.upsertItem(s.db.items.first { it.id == made.id }.copy(
            projectPrice = 820.0, brand = "Hikvision", modelName = "DS-2CE16", deviceKind = "كاميرا",
            specs = mapOf("الدقة" to "5MP", "قنوات" to "8")
        ))
        val it = s.db.items.first { it.id == made.id }
        assertEquals(200.0, it.margin, "هامش التجزئة = 900 − 700")
        assertEquals(120.0, it.projectMargin, "هامش المشروع = 820 − 700")
        assertEquals(820.0, s.priceFor(it, "project"), "شريحة المشروع بتسعّر بسعر المشروع")
        assertEquals(900.0, s.priceFor(it, "customer"), "الزبون بيفضل بسعر البيع")
        assertEquals("Hikvision", it.brand)
        assertEquals("5MP", it.specs["الدقة"])
    }

    @Test fun theSerialRidesOnTheInvoiceLineAndTheInstallOrderIsOneClick() {
        val s = store()
        val m = manager()
        s.setBusinessType("camera", true)
        val made = s.addItem("كاميرا Hikvision", "كاميرات", 900.0, 700.0, "2026-12-01", 5, 1)
        s.upsertItem(s.db.items.first { it.id == made.id }.copy(deviceKind = "كاميرا"))
        val it = s.db.items.first { it.id == made.id }
        val line = SaleLine(it.id, it.name, 900.0, 1, 1, serials = listOf("SN-777"))
        val inv = s.sell(listOf(line), m, null, Pay.CASH, 900.0)
        assertTrue(inv > 0L, "الفاتورة لازم تتعمل")
        val saved = s.db.invoices.first { it.id == inv }
        assertEquals(listOf("SN-777"), saved.lines.first().serials, "السيريال لازم يتحفظ على سطر الفاتورة")

        val (wo, err) = s.invoiceToWorkOrder(saved, "محمود", "2026-12-15", 250.0, m)
        assertNull(err, "أمر التركيب لازم يتعمل: $err")
        assertNotNull(wo)
        assertEquals(saved.id, wo!!.sourceInvoiceId, "أمر التركيب مربوط بفاتورة البيع")
        assertEquals(250.0, wo.value, "قيمة المصنعية على أمر التركيب")
        assertEquals("محمود", wo.technician)
        assertTrue(wo.works.contains("SN-777"), "سيريال الجهاز لازم يبان في أعمال أمر التركيب")

        // نفس الفاتورة مالهاش أمر تركيب تاني
        val (again, err2) = s.invoiceToWorkOrder(saved, "محمود", "", 0.0, m)
        assertNull(again)
        assertNotNull(err2)
    }

    @Test fun renewingAContractLeavesALineInTheRenewalLog() {
        val s = store()
        val m = manager()
        val (err, inv) = s.addContract(MaintenanceContract(customerName = "مصنع النور", phone = "01000000000", startDate = "2026-01-01", months = 12, price = 600.0), m, Pay.CASH)
        assertNull(err)
        assertTrue(inv > 0L, "عقد بفلوس لازم يطلع فاتورة")
        val c0 = s.db.maintenanceContracts.first()
        assertEquals(0, c0.renewals.size, "عقد جديد مالهوش سجل تجديد")

        val (err2, inv2) = s.renewContract(c0.id, m, Pay.CASH)
        assertNull(err2)
        assertTrue(inv2 > 0L)
        val c1 = s.db.maintenanceContracts.first { it.id == c0.id }
        assertEquals(1, c1.renewals.size, "التجديد لازم يتسجل في السجل")
        assertEquals(600.0, c1.renewals.first().amount)
        assertEquals("أحمد سالم", c1.renewals.first().byName)
        assertEquals(inv2, c1.renewals.first().invoiceId, "سطر السجل مربوط بفاتورة التجديد")
        assertEquals(c1.lastRenewedTs, c1.renewals.first().ts)
    }
}
