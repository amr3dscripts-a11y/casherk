package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * نسخة الاختبار بس: تغيير نوع النشاط بكود المالك (أمرو) عشان يجرب مجموعات الأقسام.
 * بيتغيّر اللي بيظهر في القوايم بس: مفيش صنف ولا فاتورة ولا رقم بيتغير.
 */
@Composable
fun OwnerTypeSwitchDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    if (!ok) {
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
                    Text("نسخة اختبار: بيغيّر الشاشات اللي بتظهر بس، والبيانات كلها بتفضل زي ما هي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(code, { code = it.filter { c -> c.isDigit() }.take(8); err = "" }, "الكود", Modifier.width(dp(240)), height = 58, keyboardNumbers = true, password = true)
                    if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    // ساعة الجهاز لو طلعت للمستقبل واتظبطت، الحجب مايتفكش لوحده أوفلاين — الفك بكود المالك، ولساعة بس
                    if (pos.licence.Licence.phase == pos.licence.LicPhase.CLOCK) {
                        Text("الجهاز واقف قراءة فقط لأن ساعة الويندوز كانت قدام ورجعت. ظبط التاريخ من الويندوز، وبعدين:", color = Pal.red, fontSize = fs(16), fontFamily = Body)
                        TextButton(tip = "فك حجب الساعة", onClick = {
                            if (OwnerCode.check(code) && pos.licence.Licence.clearClockByOwner()) { err = ""; toast("اتفك حجب الساعة — ظبط تاريخ الجهاز"); onClose() } else err = "الكود غلط"
                        }) { Text("فك حجب الساعة", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
                    }
                }
            })
        return
    }
    WideAlertDialog(width = 568,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تغيير نوع النشاط", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                BusinessTypes.all.forEach { t ->
                    val on = BusinessTypes.effective(store.db.settings) == t.id
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (on) Pal.tealSoft else Pal.white)
                        .border(BorderStroke(dp(if (on) 2.4f else 1.2f), if (on) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(12)))
                        .clickable { store.switchBusinessType(t.id); toast("نوع النشاط: ${t.label}"); onClose() }
                        .padding(horizontal = dp(16), vertical = dp(10))) {
                        Text(t.label, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text(t.hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                }
            }
        })
}
