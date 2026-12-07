package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/** اختيار نوع النشاط. التغيير بيسأل الأول ويقول إيه اللي هيتطبق وكام صنف بالوزن هيتخفي. */
@Composable
fun BusinessTypeChooser(store: Store, toast: (String) -> Unit, firstRun: Boolean = false, onDone: () -> Unit = {}, owner: Boolean = false) {
    val cur = BusinessTypes.effective(store.db.settings)
    var pending by remember { mutableStateOf<BizType?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
        BusinessTypes.all.forEach { t ->
            val on = cur == t.id && store.db.settings.businessType.isNotBlank()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (on) Pal.tealSoft else Pal.white)
                    .border(BorderStroke(dp(if (on) 2.4f else 1.2f), if (on) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(12)))
                    .clickable {
                        if (!owner && store.db.settings.businessType == t.id) return@clickable
                        if (owner) {
                            // تغيير عرض بس: نفس البيانات ونفس الأرقام، الأقسام اللي مش للنوع بتختفي من القوايم
                            store.switchBusinessType(t.id); toast("نوع النشاط: ${t.label}"); onDone()
                        } else if (firstRun && t.id == "general") { store.setBusinessType("general", false); toast("اتحفظ: عام"); onDone() } else pending = t
                    }.padding(horizontal = dp(16), vertical = dp(10))
            ) {
                Text(t.label, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text(t.hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    }
    pending?.let { t ->
        val hidden = store.looseCountHiddenBy(t.id)
        WideAlertDialog(width = 528, 
            onDismissRequest = { pending = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "اطبّق", onClick = { store.setBusinessType(t.id, true); pending = null; toast("نوع النشاط: ${t.label}"); onDone() }) {
                    Text("اطبّق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { pending = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("نوع النشاط: ${t.label}؟", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(480)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    val parts = buildList {
                        when (t.loose) { true -> add("تشغيل الأصناف بالوزن واللتر"); false -> add("قفل الأصناف بالوزن واللتر والهالك"); null -> {} }
                        if (t.groups.isNotEmpty()) add("إضافة المجموعات الناقصة: " + t.groups.filter { it !in store.allGroups }.joinToString("، ").ifBlank { "(كلها موجودة)" })
                    }
                    Text(if (parts.isEmpty()) "مفيش تغيير في شاشات المحل." else "هيتطبق: " + parts.joinToString("، "), color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                    if (hidden > 0) Text("تنبيه: $hidden صنف بالوزن/اللتر هيتخفوا من الشاشات (بياناتهم مابتتمسحش، ولو رجّعت النوع بيرجعوا).", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("مفيش أصناف أو بيانات بتتمسح، وتقدر تغيّر النوع في أي وقت من الإعدادات.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
            }
        )
    }
}

/** مرة واحدة للمدير لو النوع لسه ما اتختارش (المحلات القديمة بتفضل «عام» لحد ما يختار) */
@Composable
fun BusinessTypeFirstRun(store: Store, toast: (String) -> Unit) {
    var later by remember { mutableStateOf(false) }
    if (later) return
    WideAlertDialog(width = 568, 
        onDismissRequest = { }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "اختار بعدين", onClick = { later = true }) { Text("اختار بعدين", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("نشاط المحل إيه؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { ScrollCol(Modifier.width(dp(520)).heightIn(max = dp(430))) { BusinessTypeChooser(store, toast, firstRun = true, onDone = { later = true }) } }
    )
}

/**
 * تغيير نوع النشاط بكود المالك. نقطة الدخول مخفية (٥ دوسات على رقم النسخة في الإعدادات)،
 * والكود كود مالك مش كود مدير، ومش بيظهر في أي شاشة. كود غلط = مفيش تغيير خالص.
 */
@Composable
fun OwnerTypeSwitchDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    if (ok) {
        WideAlertDialog(width = 568,
            onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {},
            dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(19), fontFamily = Body) } },
            title = { Text("تغيير نوع النشاط", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("بيتغيّر اللي بيظهر في القوايم بس. الأصناف والفواتير والحسابات بتفضل زي ما هي، وبتتحسب وبتتصدّر عادي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    ScrollCol(Modifier.width(dp(520)).heightIn(max = dp(380))) { BusinessTypeChooser(store, toast, owner = true, onDone = onClose) }
                }
            })
        return
    }
    WideAlertDialog(width = 520,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد", onClick = { if (OwnerCode.check(code)) { ok = true; err = "" } else err = "الكود غلط" }) {
                Text("تأكيد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("كود المالك", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("كود المالك غير كود المدير، وبيتكتب هنا بس.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(code, { code = it.filter { c -> c.isDigit() }.take(8); err = "" }, "الكود", Modifier.width(dp(240)), height = 58, keyboardNumbers = true, password = true)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
