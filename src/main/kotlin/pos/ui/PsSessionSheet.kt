package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.PsSession
import pos.data.Store
import pos.data.User
import pos.data.allows
import pos.data.money

/**
 * تفاصيل جلسة البلايستيشن: أصنافها اللي على الجهاز، حذف صنف، وإلغاء الجلسة بسبب إجباري.
 * كل حذف/إلغاء بيطلع ورقة بوفيه بنفس رقم الروم عشان البوفيه مايجهزش حاجة ملغية.
 */
@Composable
fun PsSessionSheet(store: Store, user: User, session: PsSession, toast: (String) -> Unit, onClose: () -> Unit) {
    val live = store.db.psSessions.firstOrNull { it.id == session.id } ?: session
    var reason by remember { mutableStateOf("") }
    var confirmCancel by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    val dev = store.db.psDevices.firstOrNull { it.id == live.deviceId }
    val linesTotal = live.lines.sumOf { it.price * it.qty }
    val canCancel = user.role == "manager" || user.allows("refund")

    WideAlertDialog(
        width = 720,
        maxHeight = 760,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "قفل", onClick = onClose) {
                Text("قفل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        title = {
            Text("جلسة " + live.deviceName + (if ((dev?.room ?: "").isNotBlank()) " · روم ${dev!!.room}" else ""),
                fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head)
        },
        text = {
            Column(Modifier.width(dp(672)).heightIn(max = dp(600))) {
                Text("أصناف على الجهاز: ${live.lines.sumOf { it.qty }} · بحساب ${money(linesTotal)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                if (live.lines.isEmpty()) {
                    Text("مفيش أصناف على الجهاز لسه.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                }
                ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(240))) {
                    live.lines.forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("× " + l.qty, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.width(dp(14)))
                            Text(money(l.price * l.qty) + " ج.م", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                            Spacer(Modifier.width(dp(12)))
                            GhostBtn("حذف", {
                                store.psRemoveLine(live.id, l.itemId)
                                Thread {
                                    val warn = pos.print.Buffet.send(store, live, listOf(pos.print.Buffet.Line(l.name, l.qty)), "remove")
                                    if (warn != null) toast(warn)
                                }.start()
                                toast("اتحذف ${l.name} من ${live.deviceName} — ورقة إلغاء للبوفيه")
                            }, Modifier.width(dp(96)), height = 42)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(8)))
                GhostBtn("أضف صنف كافيه على الجلسة", { addOpen = true }, Modifier.width(dp(300)), height = 50)
                Spacer(Modifier.height(dp(14)))
                HLine()
                Spacer(Modifier.height(dp(10)))
                if (!confirmCancel) {
                    GhostBtn("إلغاء الجلسة", {
                        if (!canCancel) toast("إلغاء الجلسة للمدير أو اللي عنده صلاحية الإلغاء")
                        else confirmCancel = true
                    }, Modifier.width(dp(220)), height = 50)
                } else {
                    Text("سبب الإلغاء (إجباري) — الأصناف هترجع للمخزون والجلسة تتقفل من غير فاتورة", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(reason, { reason = it.take(120) }, "ليه بنلغي الجلسة؟", Modifier.fillMaxWidth(), 54)
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        GhostBtn("أيوه الغي الجلسة", {
                            val err = store.psCancelSession(live.id, reason, user.name)
                            if (err != null) toast(err)
                            else {
                                val all = live.lines.map { pos.print.Buffet.Line(it.name, it.qty) }
                                Thread {
                                    val warn = pos.print.Buffet.send(store, live, all, "cancel")
                                    if (warn != null) toast(warn)
                                }.start()
                                toast("الجلسة اتلغت ورجعت الأصناف للمخزون — ورقة إلغاء للبوفيه")
                                onClose()
                            }
                        }, Modifier.width(dp(240)), height = 52)
                        GhostBtn("رجوع", { confirmCancel = false; reason = "" }, Modifier.width(dp(140)), height = 52)
                    }
                }
            }
        }
    )

    if (addOpen) {
        DrinkPickerDialog(store, live, toast) { addOpen = false }
    }
}
