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
    val me = store.db.users.firstOrNull { it.role == "manager" }
    val biz = BusinessTypes.effective(store.db.settings)
    class P(val key: String, val label: String, val get: (User) -> Boolean, val set: (User, Boolean) -> User)
    fun ps(key: String, label: String) = P(key, label, { it.perms.contains(key) }, { u, on -> u.copy(perms = if (on) (u.perms + key).distinct() else u.perms - key) })
    val legacy = listOf(
        P("legacy.custReturn", "مرتجع من عميل", { it.canCustReturn }, { u, on -> u.copy(canCustReturn = on) }),
        P("legacy.stocktake", "جرد المخزون", { it.canStocktake }, { u, on -> u.copy(canStocktake = on) }),
        P("legacy.receive", "استلام بضاعة من الموردين", { it.canReceive }, { u, on -> u.copy(canReceive = on) }),
        P("legacy.supReturn", "مرتجع لمورد", { it.canSupReturn }, { u, on -> u.copy(canSupReturn = on) }),
        P("legacy.expense", "تسجيل مصروف", { it.canExpense }, { u, on -> u.copy(canExpense = on) })
    )
    // الكتالوج مقفول بالنشاط: الصلاحية اللي مالهاش معنى في المحل ده مايتعرضش
    val all = legacy + store.permsForActivity(biz).map { ps(it.first, it.second) }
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
                            Chip((if (p.get(e)) "✓ " else "") + p.label, p.get(e), {
                                val now = !p.get(e)
                                if (p.key.startsWith("legacy.")) {
                                    save(p.set(e, now))
                                    store.logPermChange(e.name, p.key, p.label, now, me)
                                } else store.setPerm(e.id, p.key, now, me)
                            }, Modifier.weight(1f))
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(dp(14)))
        }
        // سجل تغيير الصلاحيات: مين غيّر، لمين، وأنهي صلاحية
        val log = store.permLogOf().take(12)
        if (log.isNotEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("آخر تغييرات الصلاحيات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(8)))
                log.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(bottom = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                        Text((if (r.on) "فتح " else "قفل ") + r.label, color = Pal.ink, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text(r.userName + " · " + (if (r.byName.isBlank()) "—" else r.byName) + " · " + fmtDate(r.ts.take(10)), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                }
            }
        }
    }
}
