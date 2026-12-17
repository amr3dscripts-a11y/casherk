package pos

import pos.data.BizTabs
import pos.data.TabAccess
import pos.data.User
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * بوابة الصلاحيات: لكل تاب، لكل مستوى صلاحية، النتيجة لازم تكون واحدة من اتنين —
 * إما الشاشة بتفتح، أو رسالة واضحة. ممنوع الشاشة الفاضية وممنوع السقوط الصامت للبيع.
 *
 * الاختبار ده بيقرا App.kt نفسه، عشان أي تاب جديد يتضاف للشاشة من غير سطر في TabAccess يوقف البناء.
 */
class TabAccessTest {

    /**
     * App.kt الحقيقي: سكربت التشغيل ممكن يغيّر مجلد العمل، فلازم نلاقي الملف اللي فيه الشغل الجديد
     * (اللي فيه TabAccess.deniedMessage) مش أي نسخة قديمة على الجهاز.
     */
    private val app: File by lazy {
        val rel = "src/main/kotlin/pos/ui/App.kt"
        val roots = listOfNotNull(System.getProperty("user.dir"), "/tmp/pos/wtqa")
        val cands = roots.map { File(it, rel) } + File(rel)
        cands.firstOrNull { it.isFile && it.readText().contains("TabAccess.deniedMessage") }
            ?: cands.firstOrNull { it.isFile } ?: File(rel)
    }

    private val manager = User(id = "m1", name = "مدير", role = "manager")
    private val full = User(
        id = "e1", name = "منى", role = "employee",
        perms = listOf("stock", "reports", "suppliers", "customers", "collect", "cheque", "stocktake", "expense", "staff", "offers", "prices", "settings", "invoices")
    )
    private val limited = User(id = "e2", name = "سيد", role = "employee", perms = listOf("stock"))
    private val bare = User(id = "e3", name = "علي", role = "employee")
    private val profiles = listOf(manager, full, limited, bare)

    /** مفاتيح التابات اللي App.kt بيرسمها فعلًا: السطور اللي شكلها "key" -> */
    private fun branchKeys(): Set<String> {
        val re = Regex("^\\s*\"([a-z]+)\"\\s*->\\s")
        return app.readLines().mapNotNull { re.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun everyBranchHasAccessRule() {
        assertTrue(app.isFile, "App.kt مش موجود — الاختبار لازم يقرا الملف الحقيقي")
        val missing = branchKeys() - TabAccess.rules.keys
        assertTrue(missing.isEmpty(), "تابات بتترسم في App.kt ومفيش لها سطر في TabAccess: $missing")
    }

    @Test
    fun everyMenuTabHasAccessRule() {
        val missing = BizTabs.usedByMenu - TabAccess.rules.keys
        assertTrue(missing.isEmpty(), "تابات في قايمة البرنامج ومفيش لها سطر في TabAccess: $missing")
    }

    @Test
    fun everyRuleIsARealTab() {
        val unknown = TabAccess.rules.keys - BizTabs.all.toSet()
        assertTrue(unknown.isEmpty(), "TabAccess فيه مفاتيح مش من تابات البرنامج: $unknown")
    }

    @Test
    fun branchesUseTheSingleSourceNotTheirOwnConditions() {
        val re = Regex("^\\s*\"[a-z]+\"\\s*->\\s+if \\(")
        val branchLines = app.readLines().filter { re.containsMatchIn(it) }
        assertTrue(branchLines.size >= 20, "مفيش سطور فروع اتقرت من App.kt — الملف مش في مسار التشغيل (عدد: " + branchLines.size + ")")
        for (l in branchLines) {
            val ok = l.contains("TabAccess.allows(") || l.contains("BusinessTypes.effective(") || l.contains("if (spare)")
            assertTrue(ok, "فرع لسه بيقرا صلاحيته بنفسه: " + l.trim().take(90))
        }
        assertTrue(app.readText().contains("TabAccess.deniedMessage"), "مفيش رسالة صلاحية في App.kt — السقوط الصامت رجع")
    }

    @Test
    fun everyTabEitherOpensOrExplains() {
        for (p in profiles) {
            for (tab in TabAccess.rules.keys) {
                val ok = TabAccess.allows(p, tab)
                if (ok) continue
                val msg = TabAccess.deniedMessage(p, tab)
                assertTrue(msg.isNotBlank(), "رسالة فاضية للتاب $tab للمستخدم ${p.name}")
                assertTrue(
                    msg.contains(TabAccess.label(tab)),
                    "الرسالة مش فيها اسم الشاشة ($tab): $msg"
                )
                assertTrue(msg.contains("صلاحية"), "الرسالة مش بتقول إن مفيش صلاحية ($tab): $msg")
            }
        }
    }

    @Test
    fun managerOpensEverythingExceptSupplierReceive() {
        for (tab in TabAccess.rules.keys) {
            if (tab == "receive") {
                assertFalse(TabAccess.allows(manager, tab), "المدير مالوش شاشة استلام موردين")
            } else {
                assertTrue(TabAccess.allows(manager, tab), "المدير لازم يفتح $tab")
            }
        }
    }

    @Test
    fun openTabsOpenForEveryoneAndPermTabsDoNot() {
        for (tab in TabAccess.rules.keys) {
            val r = TabAccess.rules.getValue(tab)
            if (r.open) {
                assertTrue(TabAccess.allows(bare, tab), "تاب مفتوح للكل ومقفول على موظف من غير صلاحيات: $tab")
            }
            if (r.mgrOnly) {
                assertFalse(TabAccess.allows(full, tab), "تاب للمدير بس واتفتح لموظف: $tab")
            }
        }
        assertTrue(TabAccess.allows(limited, "stock"), "صلاحية المخزون لازم تفتح تاب المخزون")
        assertFalse(TabAccess.allows(limited, "reports"), "صلاحية المخزون لوحدها مش بتفتح التقارير")
    }

    @Test
    fun deniedMessageNamesTheRequiredPermission() {
        val m = TabAccess.deniedMessage(bare, "reports")
        assertTrue(m.contains("التقارير"), "رسالة التقارير لازم تسمّي الصلاحية: $m")
        assertEquals("شاشة «التقارير» مش عندك صلاحية عليها. الشاشة دي للمدير أو لموظف عنده صلاحية «التقارير».", m)
    }
}
