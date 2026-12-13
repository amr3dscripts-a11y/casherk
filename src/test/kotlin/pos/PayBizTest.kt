package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * قاعدة أمر: مش كل الأنشطة بتتعامل بالشيكات.
 * الشيك طريقة دفع للنشاط، الافتراضي مقفول، والمدير بيفتحه لنشاط واحد بس —
 * والنشاط التاني مايتأثرش، والزرار مايظهرش أصلاً في النشاط المقفول.
 */
class PayBizTest {
    private fun store(): Store = Store(Files.createTempDirectory("paybiz").toFile())

    // ١) الافتراضي: مفيش شيك في أي نشاط
    @Test fun chequeIsClosedInEveryActivityByDefault() {
        val s = store()
        BusinessTypes.all.forEach { b ->
            assertFalse(s.methodsFor(b.id).contains(Pay.CHEQUE), "الشيك المفروض مقفول في ${b.label}")
            assertTrue(s.methodsFor(b.id).contains(Pay.CASH), "الكاش لازم يفضل في ${b.label}")
        }
    }

    // ٢) المدير يفتحه لنشاط واحد: التاني مايتأثرش
    @Test fun openingChequeForOneActivityLeavesTheOthersClosed() {
        val s = store()
        // العزل الحقيقي: الشيك بيتفتح في الذهب، ومايتفتحش في الجملة ولا في أي نشاط تاني
        s.setActivityMethod("gold", Pay.CHEQUE, true)
        assertTrue(s.methodsFor("gold").contains(Pay.CHEQUE), "الذهب المفروض الشيك اتفتح فيه")
        listOf("wholesale", "super", "play", "restaurant", "mobile", "clothes").forEach {
            assertFalse(s.methodsFor(it).contains(Pay.CHEQUE), "الشيك مافتحش في $it")
        }
        assertTrue(s.methodsFor("gold").contains(Pay.CASH), "الكاش لسه موجود")
    }

    // ٣) نشاطين مفتوحين، وقفل واحد مايقفلش التاني
    @Test fun twoActivitiesKeepTheirOwnLists() {
        val s = store()
        s.setActivityMethod("super", Pay.CHEQUE, true)
        s.setActivityMethod("wholesale", Pay.CHEQUE, true)
        s.setActivityMethod("super", Pay.CHEQUE, false)
        assertFalse(s.methodsFor("super").contains(Pay.CHEQUE), "قفلت السوبر")
        assertTrue(s.methodsFor("wholesale").contains(Pay.CHEQUE), "الجملة لسه مفتوحة")
    }

    // ٤) النشاط الحالي هو اللي بيحدد طرق الدفع في شاشة البيع
    @Test fun theCurrentActivityDecidesWhatTheSaleScreenShows() {
        val s = store()
        // الشيك في الذهب والجملة بس (قرار أمر 122390977): السوبر ماركت مايظهرش فيه حتى لو المفتاح اتفتح
        s.setActivityMethod("super", Pay.CHEQUE, true)
        s.switchBusinessType("super")
        assertFalse(s.isMethodOn(Pay.CHEQUE), "في السوبر ماركت الشيك مايظهرش حتى لو المفتاح اتفتح")
        s.setActivityMethod("gold", Pay.CHEQUE, true)
        s.switchBusinessType("gold")
        assertTrue(s.isMethodOn(Pay.CHEQUE), "في الذهب الشيك المفروض يظهر لما المفتاح يتفتح")
    }

    // ٥) الكاش مايتشالش من النشاط: القفل بيشيل التحويلات، والكاش بيفضل
    @Test fun cashAlwaysStays() {
        val s = store()
        s.setActivityMethod("restaurant", Pay.CASH, false)
        s.setActivityMethod("restaurant", Pay.VODAFONE, false)
        val m = s.methodsFor("restaurant")
        assertTrue(m.contains(Pay.CASH), "الكاش لازم يفضل موجود")
        assertFalse(m.contains(Pay.VODAFONE), "فودافون اتقفل")
        assertFalse(m.contains(Pay.CHEQUE), "الشيك لسه مقفول")
    }
}
