package pos

import pos.print.EscPos
import java.awt.Color
import java.awt.image.BufferedImage
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EscPosTest {
    /** فاتورة تجريبية 576 بكسل (ورق 80 مم) وفيها حبر عشان الصورة النقطية تبقى فيها نقط سودا */
    private fun receipt(h: Int = 300): BufferedImage {
        val img = BufferedImage(576, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, 576, h)
        g.color = Color.BLACK
        g.fillRect(40, 40, 200, 60)
        g.dispose()
        return img
    }

    @Test fun startsWithInitThenRasterHeader() {
        val b = EscPos.encode(receipt())
        assertEquals(0x1B, b[0].toInt() and 0xFF)          // ESC @
        assertEquals(0x40, b[1].toInt() and 0xFF)
        assertEquals(0x1D, b[2].toInt() and 0xFF)          // GS v 0
        assertEquals(0x76, b[3].toInt() and 0xFF)
        assertEquals(0x30, b[4].toInt() and 0xFF)
        assertEquals(0x00, b[5].toInt() and 0xFF)
        val bytesPerRow = (b[6].toInt() and 0xFF) or ((b[7].toInt() and 0xFF) shl 8)
        val rows = (b[8].toInt() and 0xFF) or ((b[9].toInt() and 0xFF) shl 8)
        assertEquals(72, bytesPerRow)                      // 576 ÷ 8
        assertEquals(24, rows)
    }

    @Test fun bandsCoverEveryRowAndEndWithCut() {
        val b = EscPos.encode(receipt(300))
        val bands = (300 + 23) / 24                        // 13 شريط
        assertEquals(2 + bands * (8 + 24 * 72) + 3 + 4, b.size)
        assertEquals(listOf(0x1D, 0x56, 0x42, 0x00), b.takeLast(4).map { it.toInt() and 0xFF })
    }

    @Test fun legacyStarHeaderUsesImageWidth() {
        val b = EscPos.encode(receipt(), legacy = true)
        assertEquals(0x1B, b[0].toInt() and 0xFF)
        assertEquals(0x1B, b[2].toInt() and 0xFF)          // ESC *
        assertEquals(0x2A, b[3].toInt() and 0xFF)
        assertEquals(33, b[4].toInt() and 0xFF)            // 24 نقطة
        val cols = (b[5].toInt() and 0xFF) or ((b[6].toInt() and 0xFF) shl 8)
        assertEquals(576, cols)
    }

    @Test fun networkSendDeliversTheSameBytes() {
        val bytes = EscPos.encode(receipt())
        ServerSocket(0).use { srv ->
            var got: ByteArray? = null
            val t = thread { srv.accept().use { c -> got = c.getInputStream().readBytes() } }
            val err = EscPos.sendNet(bytes, "127.0.0.1", srv.localPort)
            assertNull(err)
            t.join(5000)
            assertNotNull(got)
            assertTrue(got!!.contentEquals(bytes))
            assertEquals(0x1B, got!![0].toInt() and 0xFF)
        }
    }

    @Test fun networkFailureComesBackAsArabicMessage() {
        val err = EscPos.sendNet(EscPos.encode(receipt()), "127.0.0.1", 1, 1500)
        assertNotNull(err)
        assertTrue(err.contains("مش قادر"))
    }
}
