package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * السلة المحفوظة بترجع بسعر النهاردة، مش بسعر وقت الحفظ.
 *
 * العيب اللي التست بيمسكه: `cartDrafts` كانت بترجع السطور بسعرها القديم، و`sell`
 * بيحسب الفاتورة من أسعار السطور — يعني سلة اتسابت مفتوحة قبل ما سعر الجرام يتغير
 * كانت بتتقفل بسعر امبارح. في الذهب ده بيحصل كل يوم.
 */
class DraftRepriceTest {

    private fun newStore(): Store = Store(Files.createTempDirectory("draftreprice").toFile())

    private fun goldPiece(s: Store, weight: Double = 5.0, karat: Int = 21, making: Double = 50.0): Item {
        val it0 = s.addItem("خاتم", "خواتم", 0.0, 0.0, "", 1, 1)
        s.setItemGold(it0.id, karat, weight, making, 0.0)
        return s.db.items.first { it.id == it0.id }
    }

    /** ١) ذهب: سلة محفوظة + سعر جرام اتغير = الفاتورة بالسعر الجديد، والفرق متسجل */
    @Test fun aSavedGoldCartIsRepricedWhenTheGramPriceChanges() {
        val s = newStore()
        s.setGoldPrice24(4000.0)
        val piece = goldPiece(s)
        val user = User(id = "u-1", name = "موظف", role = "employee")
        // السلة اتحفظت بسعر اليوم الأول
        val oldPrice = piece.salePrice
        assertEquals(17750.0, oldPrice, "٥ جم × ٣٥٠٠ + ٢٥٠")
        s.saveCartDraft(user.id, user.name, listOf(SaleLine(piece.id, piece.name, oldPrice, 1, 1, karat = 21, weightG = 5.0)))

        // تاني يوم، سعر الجرام طلع
        s.setGoldPrice24(4400.0)

        val draft = s.cartDraftOf(user.id)!!
        val (fixed, changes) = s.repriceDraft(draft.lines)

        assertEquals(1, changes.size, "المفروض تغيير واحد")
        assertEquals(oldPrice, changes[0].from)
        assertEquals(19500.0, changes[0].to, "٥ جم × ٣٨٥٠ + ٢٥٠")
        assertEquals(19500.0, fixed[0].price, "السطر لازم يتحاسب بسعر النهاردة")
        // والفاتورة (اللي بتتحسب من أسعار السطور) بقت بالسعر الجديد
        assertEquals(19500.0, fixed.sumOf { it.total }, "إجمالي الفاتورة بالسعر الجديد")
    }

    /** ٢) أي صنف: رفع السعر والسلة محفوظة = السطر بيتحدّث */
    @Test fun aSavedCartFollowsARaisedPrice() {
        val s = newStore()
        val user = User(id = "u-1", name = "موظف", role = "employee")
        val milk = s.addItem("لبن", "ألبان", 20.0, 15.0, "", 10, 1)
        s.saveCartDraft(user.id, user.name, listOf(SaleLine(milk.id, milk.name, 20.0, 2, 1)))

        s.upsertItem(s.db.items.first { it.id == milk.id }.copy(salePrice = 25.0))

        val (fixed, changes) = s.repriceDraft(s.cartDraftOf(user.id)!!.lines)
        assertEquals(1, changes.size)
        assertEquals(20.0, changes[0].from)
        assertEquals(25.0, changes[0].to)
        assertEquals(50.0, fixed.sumOf { it.total }, "٢ × ٢٥")
    }

    /** ٣) السعر زي ما هو = مفيش أي تغيير ولا رسالة */
    @Test fun anUnchangedCartComesBackExactlyAsItWas() {
        val s = newStore()
        val user = User(id = "u-1", name = "موظف", role = "employee")
        val milk = s.addItem("لبن", "ألبان", 20.0, 15.0, "", 10, 1)
        s.saveCartDraft(user.id, user.name, listOf(SaleLine(milk.id, milk.name, 20.0, 1, 1)))
        val lines = s.cartDraftOf(user.id)!!.lines
        val (fixed, changes) = s.repriceDraft(lines)
        assertTrue(changes.isEmpty(), "مفيش تغيير سعر ومفيش رسالة")
        assertEquals(lines, fixed)
    }

    /** ٤) سطر لصنف اتمسح: بنسيبه زي ما هو بدل ما نكسره */
    @Test fun aLineForAMissingItemIsLeftAlone() {
        val s = newStore()
        val line = SaleLine("item-gone", "صنف قديم", 33.0, 1, 1)
        val (fixed, changes) = s.repriceDraft(listOf(line))
        assertTrue(changes.isEmpty())
        assertEquals(33.0, fixed[0].price)
    }
}
