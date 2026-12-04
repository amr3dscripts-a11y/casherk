package pos

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test
import pos.print.Printers

class PrintersTest {
    @Test fun textOnlyDriversAreDetected() {
        assertTrue(Printers.looksTextOnly("Generic / Text Only"))
        assertTrue(Printers.looksTextOnly("generic/text only"))
        assertTrue(Printers.looksTextOnly("Generic Text Only Printer"))
        assertTrue(Printers.looksTextOnly("Text Only"))
    }

    @Test fun realReceiptPrintersAreNotFlagged() {
        assertFalse(Printers.looksTextOnly("POS-80"))
        assertFalse(Printers.looksTextOnly("XP-58IIH"))
        assertFalse(Printers.looksTextOnly("Microsoft Print to PDF"))
        assertFalse(Printers.looksTextOnly("EPSON TM-T20III Receipt"))
        assertFalse(Printers.looksTextOnly(""))
    }

    @Test fun defaultPrinterLookupNeverThrows() {
        val n = Printers.defaultPrinterName()
        // في بيئة التيست ممكن يكون فيه طابعة أو مفيش، المهم إنه بيرجع من غير ما يرمي
        assertTrue(n.isNotEmpty() || n.isEmpty())
    }
}
