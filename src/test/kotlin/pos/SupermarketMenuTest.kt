package pos

import pos.data.BusinessTypes
import pos.data.Perm
import pos.data.Store
import pos.data.TabAccess
import pos.data.User
import pos.ui.menuGroups
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * حراسة السوبر ماركت: قايمة تاباته وكتالوج صلاحياته مقفولين بالظبط.
 *
 * السبب: تاب «المقاسات والألوان» بتاع الملابس كان بيتسرّب لموظف السوبر ماركت
 * (`7f303c3`)، لأن القايمة كانت مكتوبة جوه الشاشة ومفيش تست بيقراها. التست ده
 * بيقرا القايمة الحقيقية اللي بتترسم (`menuGroups`) وبيقفلها بالاسم — مرة قبل
 * فلتر النشاط (القايمة الخام) ومرة بعده (اللي المستخدم بيشوفه فعلاً).
 *
 * القاعدة اللي التست بيفرضها: أي تاب أو صلاحية جديدة في أي نشاط تاني بتفشّل
 * التست ده لحد ما سطر السوبر ماركت هنا يتحدّث بوعي — مش بالغلط.
 */
class SupermarketMenuTest {

    private val manager = User(id = "u-m", name = "مدير", role = "manager")
    private val everyPerm = User(id = "u-e", name = "موظف", role = "employee", perms = Perm.all.map { it.first })

    private fun supermarket() =
        Store(Files.createTempDirectory("supermenu").toFile()).db.settings.copy(businessType = "super")

    /** القايمة الخام زي ما بتتبني، قبل فلتر أقسام النشاط. */
    private fun rawTabs(user: User, isManager: Boolean): List<String> {
        val s = supermarket()
        return menuGroups(s, user, isManager, chequesOn = false, expLabel = "المصروفات")
            .flatMap { (_, items) -> items }
            .map { it.first }
    }

    /** التابات اللي بتوصل فعلاً للسوبر ماركت: القايمة الخام مفلترة بأقسام النشاط. */
    private fun visibleTabs(user: User, isManager: Boolean): List<String> {
        val s = supermarket()
        val owned = BusinessTypes.sectionsOf(s)
        return menuGroups(s, user, isManager, chequesOn = false, expLabel = "المصروفات")
            .flatMap { (_, items) -> items.filter { it.first in owned } }
            .map { it.first }
    }

    @Test fun managerMenuIsExactlyTheSupermarketMenu() {
        assertEquals(
            listOf("sale", "stock", "purchases", "stocktake", "deadstock", "orders", "suppliers", "expenses", "customers", "day", "invoices", "shifts", "summary", "reports", "cafeacct", "exceptions", "staff", "attendance", "offers", "raise", "settings", "perms"),
            visibleTabs(manager, true),
            "قايمة المدير في السوبر ماركت اتغيرت"
        )
    }

    @Test fun employeeWithEveryPermissionGetsNoMoreThanTheSupermarketMenu() {
        assertEquals(
            listOf("sale", "stock", "deadstock", "orders", "suppliers", "purchases", "customers", "invoices", "day", "shifts", "summary", "reports", "cafeacct", "exceptions", "staff", "offers", "raise", "settings", "perms"),
            visibleTabs(everyPerm, false),
            "قايمة الموظف في السوبر ماركت اتغيرت"
        )
    }

    @Test fun rawManagerMenuIsExactlyThis() {
        assertEquals(
            listOf("sale", "ps", "stock", "purchases", "stocktake", "deadstock", "orders", "suppliers", "expenses", "customers", "day", "invoices", "shifts", "summary", "reports", "cafeacct", "exceptions", "staff", "attendance", "offers", "raise", "settings", "perms"),
            rawTabs(manager, true),
            "القايمة الخام للمدير اتغيرت — تاب جديد في أي نشاط"
        )
    }

    @Test fun rawEmployeeMenuIsExactlyThis() {
        assertEquals(
            listOf("sale", "stock", "deadstock", "orders", "suppliers", "purchases", "customers", "invoices", "day", "shifts", "summary", "reports", "cafeacct", "exceptions", "staff", "offers", "raise", "settings", "perms"),
            rawTabs(everyPerm, false),
            "القايمة الخام للموظف اتغيرت — تاب جديد في أي نشاط"
        )
    }

    @Test fun permissionsCatalogIsExactlyTheSupermarketCatalog() {
        val s = Store(Files.createTempDirectory("superperm").toFile())
        assertEquals(
            listOf("stock", "item.add", "item.edit", "item.delete", "till.add", "till.add.off", "stock.adjust", "manu.pull", "prices", "offers", "invoices", "void", "reports", "customers", "collect", "suppliers", "staff", "settings", "approve.other"),
            s.permsForActivity("super").map { it.first },
            "كتالوج صلاحيات السوبر ماركت اتغير"
        )
    }

    @Test fun everyTabInTheSnapshotHasAnAccessRule() {
        val missing = visibleTabs(manager, true).filter { it !in TabAccess.rules.keys }
        assertTrue(missing.isEmpty(), "تابات في قايمة السوبر ماركت ومفيش لها قاعدة وصول: $missing")
    }

    /**
     * التست اللي بيمسك عيب المقاسات: تاب بتاع الملابس مايتبناش أصلاً في السوبر ماركت،
     * حتى قبل فلتر النشاط. («ps» مستثنى هنا لأنه تاب «القاعة» اللي بيتفلتر بالنشاط.)
     */
    @Test fun clothesAndManufacturingTabsAreAbsentEvenBeforeTheActivityFilter() {
        val tabs = rawTabs(manager, true)
        listOf("sizes", "exchange", "recipes", "ritem", "servicepct", "rsummary", "coils", "liquids")
            .forEach { assertTrue(it !in tabs, "تاب «$it» بتاع نشاط تاني وظهر في السوبر ماركت") }
    }

    /** اللي المستخدم بيشوفه فعلاً: مفيش تاب نشاط تاني خالص. */
    @Test fun noForeignTabReachesTheVisibleMenu() {
        val tabs = visibleTabs(manager, true)
        listOf("sizes", "exchange", "recipes", "ritem", "servicepct", "rsummary", "ps", "coils", "liquids", "hall")
            .forEach { assertTrue(it !in tabs, "تاب «$it» بتاع نشاط تاني وظهر في قايمة السوبر ماركت") }
    }
}
