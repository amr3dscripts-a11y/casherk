package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * الصلاحيات: الكتالوج بيتقفل بالنشاط (اللي مالهاش معنى في المحل مايتعرضش)،
 * وكل تغيير بيتسجل بمين غيّر ولمين وأنهي صلاحية.
 */
class PermsCatalogTest {

    private fun store(): Store = Store(Files.createTempDirectory("permscat").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun cashier(s: Store) = User("e1", "منى", "employee", "2222", "emp").also { s.upsertUser(it) }

    // pc1) الكتالوج مقفول بالنشاط
    @Test fun catalogFollowsTheActivity() {
        val s = store()
        val general = s.permsForActivity("general").map { it.first }
        assertTrue(general.contains("stock"), "المخزون في كل الأنشطة")
        assertTrue(general.contains("invoices"), "الفواتير في كل الأنشطة")
        assertFalse(general.contains("session.cancel"), "إلغاء جلسة بلايستيشن مالوش معنى في محل عام")
        assertFalse(general.contains("gold.price"), "سعر الجرام مالوش معنى في محل عام")
        assertFalse(general.contains("cheque"), "الشيك مقفول على الذهب والجملة")

        val play = s.permsForActivity("play").map { it.first }
        assertTrue(play.contains("session.cancel"), "البلايستيشن عنده إلغاء جلسة")
        assertTrue(play.contains("session.discount"))
        assertFalse(play.contains("gold.price"))

        val gold = s.permsForActivity("gold").map { it.first }
        assertTrue(gold.contains("gold.price"))
        assertTrue(gold.contains("cheque"))
        assertFalse(gold.contains("session.cancel"))

        val wholesale = s.permsForActivity("wholesale").map { it.first }
        assertTrue(wholesale.contains("cheque"))
        assertTrue(wholesale.contains("price.tier"))
        assertFalse(wholesale.contains("workorder.close"), "أوامر الشغل مش في الجملة")
    }

    // pc2) تغيير الصلاحية بيتسجل: مين غيّر، لمين، أنهي صلاحية، وفتح ولا قفل
    @Test fun everyChangeIsLogged() {
        val s = store(); val m = manager(s); val e = cashier(s)
        assertEquals(0, s.permLogOf().size, "السجل فاضي في الأول")

        assertTrue(s.setPerm(e.id, "stock", true, m))
        assertEquals(1, s.permLogOf().size, "تغيير واحد = سطر واحد")
        val r = s.permLogOf()[0]
        assertEquals("منى", r.userName, "لمين")
        assertEquals("مدير", r.byName, "مين غيّر")
        assertEquals("stock", r.key)
        assertEquals("فتح شاشة المخزون", r.label)
        assertTrue(r.on, "فتح")
        assertTrue(s.db.users.first { it.id == e.id }.perms.contains("stock"), "الصلاحية اتفتحت فعلاً")

        // نفس القيمة تاني = مفيش سطر جديد
        assertTrue(s.setPerm(e.id, "stock", true, m))
        assertEquals(1, s.permLogOf().size, "مفيش تكرار لما القيمة ما اتغيرتش")

        assertTrue(s.setPerm(e.id, "stock", false, m))
        assertEquals(2, s.permLogOf().size)
        assertFalse(s.permLogOf()[0].on, "قفل")
        assertFalse(s.db.users.first { it.id == e.id }.perms.contains("stock"), "الصلاحية اتقفلت فعلاً")

        assertFalse(s.setPerm("مش-موجود", "stock", true, m), "موظف مش موجود = مفيش تغيير")

        // الصلاحية القديمة (علم في الحساب) بتتسجل في نفس السجل
        s.logPermChange(e.name, "legacy.expense", "تسجيل مصروف", true, m)
        assertEquals(3, s.permLogOf().size)
        assertEquals("تسجيل مصروف", s.permLogOf()[0].label)
    }
}
