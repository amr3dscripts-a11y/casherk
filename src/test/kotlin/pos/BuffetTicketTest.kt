package pos

import kotlin.test.Test
import kotlin.test.assertTrue
import pos.print.Buffet
import java.io.File
import javax.imageio.ImageIO

/** ورقة البوفيه: بنرسمها هنا بنفس الكود اللي بيطبع، ونحفظها صورة عشان تتراجع بالعين */
class BuffetTicketTest {
    @Test fun rendersNewAndAddTickets() {
        val items = listOf(Buffet.Line("شاي", 2), Buffet.Line("قهوة سنجل", 1), Buffet.Line("ساندوتش جبنة", 2))
        val img = Buffet.render("محل عمرو", "3", "جهاز 1", items, "new", "2026-12-08T09:30")
        assertTrue(img.width > 300 && img.height > 400, "مقاس الورقة مش منطقي: ${img.width}x${img.height}")
        ImageIO.write(img, "png", File("/tmp/buffet-ticket-new.png"))

        val add = Buffet.render("محل عمرو", "3", "جهاز 1", listOf(Buffet.Line("قهوة دبل", 1)), "add", "2026-12-08T09:41")
        ImageIO.write(add, "png", File("/tmp/buffet-ticket-add.png"))

        val cancel = Buffet.render("محل عمرو", "3", "جهاز 1", listOf(Buffet.Line("ساندوتش جبنة", 2)), "cancel", "2026-12-08T09:45")
        ImageIO.write(cancel, "png", File("/tmp/buffet-ticket-cancel.png"))
    }
}
