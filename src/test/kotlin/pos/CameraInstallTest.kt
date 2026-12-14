package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * شاشة صنف الكاميرا (cameras-02): سعر التركيب سطر لوحده مش مدموج في سعر المشروع،
 * بداية الضمان (من التركيب أو من البيع)، وصنف الخدمة اللي بيتباع من غير مخزون.
 * والتلاتة بيفضلوا موجودين بعد ما الملف يتقفل ويتفتح تاني.
 */
class CameraInstallTest {

    private fun dir() = Files.createTempDirectory("caminstall")

    @Test fun installPriceWarrantyStartAndServiceKindSurviveASaveAndReopen() {
        val d = dir()
        val s = Store(d.toFile())
        s.setBusinessType("camera", true)

        val made = s.addItem("كاميرا Hikvision", "كاميرات", 900.0, 700.0, "2026-12-01", 5, 1)
        s.upsertItem(s.db.items.first { it.id == made.id }.copy(
            deviceKind = "كاميرا", projectPrice = 820.0,
            installPrice = 150.0, warrantyFrom = "install"
        ))

        val svc = s.addItem("تركيب كاميرا", "خدمات", 200.0, 0.0, "", 0, 0)
        s.upsertItem(s.db.items.first { it.id == svc.id }.copy(
            serviceKind = "تركيب", noStock = true
        ))

        // الملف اتقفل واتفتح تاني
        val s2 = Store(d.toFile())
        val cam = s2.db.items.first { it.id == made.id }
        assertEquals(150.0, cam.installPrice, "سعر التركيب محفوظ")
        assertEquals("install", cam.warrantyFrom, "بداية الضمان محفوظة")
        assertEquals(820.0, cam.projectPrice, "سعر المشروع زي ما هو")
        assertEquals(820.0, s2.priceFor(cam, "project"), "التركيب مش مدموج في سعر المشروع")
        assertEquals(900.0, s2.priceFor(cam, "customer"), "سعر الزبون زي ما هو")

        val sv = s2.db.items.first { it.id == svc.id }
        assertEquals("تركيب", sv.serviceKind, "نوع الخدمة محفوظ")
        assertTrue(sv.noStock, "صنف الخدمة بيتباع من غير مخزون")
    }
}
