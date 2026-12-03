package pos

import pos.data.Invoice
import pos.data.SaleLine
import pos.print.Receipt
import pos.ui.Logo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LogoTest {
    @Test fun logoOnReceiptAndShrink() {
        val big = java.awt.image.BufferedImage(1000, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g = big.createGraphics(); g.color = java.awt.Color(20, 60, 120); g.fillRoundRect(0, 0, 1000, 600, 120, 120)
        g.color = java.awt.Color(255, 200, 40); g.fillOval(350, 100, 300, 300); g.dispose()
        val f = File.createTempFile("logo", ".png"); javax.imageio.ImageIO.write(big, "png", f)
        val b64 = Logo.fromFile(f)
        assertNotNull(b64)
        val small = Logo.buffered(b64)!!
        assertTrue(maxOf(small.width, small.height) <= Logo.MAX_PX)
        assertTrue(Logo.fromFile(File.createTempFile("xxx", ".txt").also { it.writeText("no") }) == null)
        val inv = Invoice(id = 7, ts = "2026-12-03T00:00:00", lines = listOf(SaleLine("a", "مكرونة", 12.0, 2)), total = 24.0)
        val without = Receipt.render(inv, "محل التجربة")
        val with = Receipt.render(inv, "محل التجربة", logo = small)
        assertTrue(with.height > without.height)
    }

    @Test fun summaryCarriesLogoMode() {
        val st = pos.data.Store(java.nio.file.Files.createTempDirectory("postest").toFile())
        st.setBrandMode("image")
        val j = kotlinx.serialization.json.Json.parseToJsonElement(pos.data.Summary.build(st, "1.0.test")).let { it as kotlinx.serialization.json.JsonObject }
        assertTrue(j["logoMode"].toString() == "\"image\"")
        assertTrue(j.containsKey("shopName"))
    }
}
