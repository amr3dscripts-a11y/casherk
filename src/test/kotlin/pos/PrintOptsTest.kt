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

    @Test fun restaurantReceiptHasNoReturnLine() {
        val inv = SampleReceipt.invoice()
        val rest = Settings(businessType = "restaurant", returnDays = 14, returnDaysDefective = 30)
        val shop = Settings(businessType = "super", returnDays = 14, returnDaysDefective = 30)
        assertTrue(!PrintOpts.of(rest).returnsOffered, "المطعم مفيش عنده مرتجع")
        assertTrue(PrintOpts.of(shop).returnsOffered, "السوبر ماركت عنده مرتجع")
        val restImg = pos.print.Receipt.render(inv, "مطعم البيت الشامي", opts = PrintOpts.of(rest))
        val shopImg = pos.print.Receipt.render(inv, "سوبر ماركت النور", opts = PrintOpts.of(shop))
        assertTrue(restImg.height < shopImg.height, "إيصال المطعم لازم يبقى أقصر — مفيش سطر استبدال/إرجاع")
    }

    @Test fun zeroReturnDaysStillPrintsTheNegativeLineForShopsThatHaveReturns() {
        val inv = SampleReceipt.invoice()
        val closed = Settings(businessType = "super", returnDays = 0)
        val open = Settings(businessType = "super", returnDays = 14)
        assertTrue(PrintOpts.of(closed).returnsOffered, "السوبر ماركت عنده مرتجع حتى لو الصفر مقفّله")
        val a = pos.print.Receipt.render(inv, "سوبر ماركت النور", opts = PrintOpts.of(closed))
        val b = pos.print.Receipt.render(inv, "سوبر ماركت النور", opts = PrintOpts.of(open))
        assertTrue(a.height < b.height, "صفر = سطر واحد بدل تلاتة، فالبون بيقصر")
    }

    @Test fun footerTextAddsALine() {
        val inv = SampleReceipt.invoice()
        val plain = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts())
        val extra = pos.print.Receipt.render(inv, "كافيه النور", opts = PrintOpts(footerText = "التوصيل 01000000000"))
        assertTrue(extra.height > plain.height)
    }
}
