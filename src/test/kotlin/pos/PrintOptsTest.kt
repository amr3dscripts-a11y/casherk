package pos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import pos.data.Settings
import pos.print.PrintOpts
import pos.print.SampleReceipt

class PrintOptsTest {
    @Test fun paperWidthMapsToDots() {
        assertEquals(576, PrintOpts(paperMm = 80).widthPx)
        assertEquals(384, PrintOpts(paperMm = 58).widthPx)
        assertEquals(80, PrintOpts.DEFAULT.paperMm)
    }

    @Test fun settingsBecomePrintOptions() {
        val s = Settings(paperMm = 58, printLogo = false, printSeller = false, printFooterText = "التوصيل 01000000000")
        val o = PrintOpts.of(s)
        assertEquals(58, o.paperMm)
        assertEquals(384, o.widthPx)
        assertTrue(!o.logo)
        assertTrue(!o.seller)
        assertEquals("التوصيل 01000000000", o.footerText)
        assertTrue(o.shopName && o.time && o.payMethod && o.footer)
    }

    @Test fun narrowPaperNarrowsTheReceipt() {
        val inv = SampleReceipt.invoice()
        val wide = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts(paperMm = 80))
        val narrow = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts(paperMm = 58))
        assertEquals(576, wide.width)
        assertEquals(384, narrow.width)
        assertTrue(narrow.height > 0)
    }

    @Test fun switchingElementsOffShrinksTheReceipt() {
        val inv = SampleReceipt.invoice()
        val full = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts())
        val noFooter = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts(footer = false))
        val noNameNoSub = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts(shopName = false, sub = false))
        assertTrue(noFooter.height < full.height, "التذييل المقفول لازم يقصّر البون")
        assertTrue(noNameNoSub.height < full.height, "من غير الاسم والعنوان البون بيقصر")
    }

    @Test fun footerTextAddsALine() {
        val inv = SampleReceipt.invoice()
        val plain = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts())
        val extra = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts(footerText = "التوصيل 01000000000"))
        assertTrue(extra.height > plain.height)
    }
}
