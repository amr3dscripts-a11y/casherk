package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * الموبايلات: خانة «بيتطلب سيريال» على الصنف، والتعبئة مرة واحدة للأصناف القديمة،
 * وسطر التعدية بموافقة المدير على الإيصال.
 */
class SerialSaleTest {
    private fun store(): Store = Store(Files.createTempDirectory("serial").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // ١) الصنف الجديد في «موبايلات» بيطلب سيريال لوحده، والإكسسوار لأ، والكاميرا زي ما هي
    @Test fun newItemsGetTheFlagFromTheirGroup() {
        val s = store()
        val phone = s.addItem("آيفون ١٣", "موبايلات", 20000.0, 18000.0, "2026-12-17", 1, 1)
        assertTrue(phone.serialOnSale, "صنف جديد في قسم موبايلات لازم يطلب سيريال")
        val cover = s.addItem("جراب", "إكسسوارات", 50.0, 20.0, "2026-12-17", 3, 1)
        assertTrue(!cover.serialOnSale, "الإكسسوار مش بيتطلب له سيريال")
        val cam = s.addItem("كاميرا", "كاميرات", 900.0, 700.0, "2026-12-17", 1, 1)
        assertTrue(cam.serialOnSale, "الكاميرات بتفضل تطلب سيريال زي الأول")
    }

    // ٢) التعبئة مرة واحدة: بتعلّم الأصناف القديمة، ومابترجعش علامة شالها صاحب المحل
    @Test fun backfillRunsOnceAndNeverUndoesTheOwnersChoice() {
        val s = store()
        val old = s.addItem("آيفون قديم", "موبايلات", 5000.0, 4000.0, "2026-01-01", 1, 1, serialOnSale = false)
        assertTrue(!s.db.items.first { it.id == old.id }.serialOnSale, "الصنف القديم بيبدأ من غير علامة")
        s.backfillSerialFlags()
        assertTrue(s.db.items.first { it.id == old.id }.serialOnSale, "التعبئة بتعلّم الصنف القديم اللي قسمه موبايلات")
        // صاحب المحل شال العلامة بنفسه
        s.upsertItem(s.db.items.first { it.id == old.id }.copy(serialOnSale = false))
        s.backfillSerialFlags()
        assertTrue(!s.db.items.first { it.id == old.id }.serialOnSale, "التعبئة مالهاش حق ترجع علامة صاحب المحل شالها")
    }

    // ٣) الضمان بيتحفظ على سجل السيريال نفسه
    @Test fun warrantyIsSavedOnTheSerialRecord() {
        val s = store()
        assertEquals(null, s.addSerialUnit("SN-1", "i1", "آيفون", "", ""))
        assertEquals(null, s.setSerialWarranty("SN-1", 12))
        val u = s.db.serialUnits.first { it.serial == "SN-1" }
        assertEquals(12, u.warrantyMonths)
        assertTrue(u.warrantyUntil.isNotBlank(), "الضمان لازم يبقى له تاريخ نهاية")
        assertTrue(u.warrantyActive(today()))
    }

    // ٤) سطر اتعدّى بموافقة المدير: العلامة بتتحفظ في الفاتورة
    @Test fun invoiceLineRemembersTheManagerOverride() {
        val s = store()
        val m = manager(s)
        val id = s.sell(listOf(SaleLine("i9", "آيفون", 1000.0, 1, 1, serialOverride = true)), seller = m, method = Pay.CASH, stockAlreadyOut = true)
        assertTrue(id > 0, "الفاتورة لازم تتسجل")
        val inv = s.db.invoices.first { it.id == id }
        assertTrue(inv.lines.single().serialOverride, "الفاتورة لازم تفضل عارفة إن السيريال اتعدّى")
    }

    // ٥) التعدية بتطبع على البون — مش مسجلة في البرنامج بس
    @Test fun receiptPrintsTheOverrideLine() {
        val inv = pos.print.SampleReceipt.invoice()
        val plain = pos.print.Receipt.render(inv, "محل", opts = pos.print.PrintOpts())
        val over = pos.print.Receipt.render(inv.copy(lines = inv.lines.map { it.copy(serialOverride = true) }), "محل", opts = pos.print.PrintOpts())
        assertTrue(over.height > plain.height, "سطر «سيريال مش مسجل» لازم يزود سطر على البون")
    }
}
