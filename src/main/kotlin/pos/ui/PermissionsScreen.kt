package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/** شاشة الصلاحيات: المدير يفتح أو يقفل كل صلاحية لكل موظف لوحدها. كل صلاحية بتتفحص في مكان استخدامها مش في الشاشة بس. */
@Composable
fun PermissionsScreen(store: Store, toast: (String) -> Unit) {
    val emps = store.db.users.filter { it.role == "employee" }
    // الصلاحيات القديمة (أعلام في الحساب) + الجديدة (قايمة perms) في شاشة واحدة
    class P(val label: String, val get: (User) -> Boolean, val set: (User, Boolean) -> User)
    fun ps(key: String, label: String) = P(label, { it.perms.contains(key) }, { u, on -> u.copy(perms = if (on) (u.perms + key).distinct() else u.perms - key) })
    val legacy = listOf(
        P("البيع بالفاتورة", { true }, { u, _ -> u }),
        P("مرتجع من عميل", { it.canCustReturn }, { u, on -> u.copy(canCustReturn = on) }),
        P("جرد المخزون", { it.canStocktake }, { u, on -> u.copy(canStocktake = on) }),
        P("استلام بضاعة من الموردين", { it.canReceive }, { u, on -> u.copy(canReceive = on) }),
        P("مرتجع لمورد", { it.canSupReturn }, { u, on -> u.copy(canSupReturn = on) }),
        P("تسجيل مصروف", { it.canExpense }, { u, on -> u.copy(canExpense = on) })
    ).filter { it.label != "البيع بالفاتورة" }
    val all = legacy + Perm.all.map { ps(it.first, it.second) }
    fun save(u: User) = store.upsertUser(u)
    ScrollCol(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("الصلاحيات", "كل صلاحية لوحدها. افتح للموظف اللي تحب وقفل اللي مش عايزه. البيع متاح لكل الموظفين.")
        Spacer(Modifier.height(dp(14)))
        if (emps.isEmpty()) {
            Text("مفيش موظفين لسه. ضيف حساب موظف من الإعدادات.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
        }
        emps.forEach { e0 ->
            val e = store.db.users.first { it.id == e0.id }
            val on = all.count { it.get(e) }
            CardBox(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text("$on من ${all.size} صلاحية مفتوحة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    GhostBtn("كل الصلاحيات (زي المدير)", {
                        var u = e; all.forEach { p -> u = p.set(u, true) }; save(u); toast("${e.name}: كل الصلاحيات مفتوحة")
                    }, Modifier.width(dp(260)), height = 46)
                    GhostBtn("كاشير فقط", {
                        var u = e; all.forEach { p -> u = p.set(u, false) }; u = u.copy(canCustReturn = true); save(u); toast("${e.name}: كاشير فقط")
                    }, Modifier.width(dp(140)), height = 46)
                }
                Spacer(Modifier.height(dp(12)))
                all.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = dp(8)), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        row.forEach { p ->
                            Chip((if (p.get(e)) "✓ " else "") + p.label, p.get(e), { save(p.set(e, !p.get(e))) }, Modifier.weight(1f))
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(dp(14)))
        }
    }
}
