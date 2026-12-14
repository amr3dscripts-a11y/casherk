package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * قرار أمر ١: سعر التركيب سطر لوحده في الفاتورة، مش مدموج في سعر الجهاز.
 * والسطر ده مايخصمش مخزون تاني — المخزون بيتخصم على سطر الجهاز بس.
 */
class CameraInstallLineTest {

    private fun store(): Store = Store(Files.createTempDirectory("camline").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun installIsItsOwnInvoiceLineAndStockDropsOnce() {
        val s = store(); val m = manager(s)
        s.setBusinessType("camera", true)
        val made = s.addItem("كاميرا Hikvision", "كاميرات", 890.0, 610.0, "2026-12-01", 5, 1)
        s.upsertItem(s.db.items.first { it.id == made.id }.copy(deviceKind = "كاميرا", installPrice = 150.0))
        val cam = s.db.items.first { it.id == made.id }
        val before = s.qtyAt(cam, "shop")

        val lines = listOf(
            SaleLine(cam.id, cam.name, 890.0, 1, 1, serials = listOf("SN-1")),
            SaleLine("", "تركيب — " + cam.name, 150.0, 1, 1, cost = 0.0)
        )
        val inv = s.sell(lines, m, null, Pay.CASH, 1040.0)
        assertTrue(inv > 0L, "الفاتورة لازم تتعمل")

        val saved = s.db.invoices.first { it.id == inv }
        assertEquals(2, saved.lines.size, "سطرين: الجهاز والتركيب")
        assertEquals(890.0, saved.lines[0].total, "سطر الجهاز بسعره")
        assertEquals(150.0, saved.lines[1].total, "سطر التركيب بسعره لوحده")
        assertEquals(1040.0, saved.total, "الإجمالي = الجهاز + التركيب")

        assertEquals(before - 1, s.qtyAt(s.db.items.first { it.id == cam.id }, "shop"), "المخزون نزل قطعة واحدة بس")
    }
}
