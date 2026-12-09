package pos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.OwnerCode
import pos.data.Store
import pos.licence.LicPhase
import pos.licence.Licence

/**
 * نسخة الإصدار: مفيش تغيير لنوع النشاط هنا (ده في نسخة الاختبار بس).
 * اللي موجود بكود المالك: فك حجب الساعة لما ساعة الويندوز تطلع للمستقبل وترجع،
 * لأن الحجب ده أوفلاين مايتفكش لوحده، والمحل كان بيقعد قراءة فقط للأبد.
 * ده مايمدّدش ترخيص ولا تجربة: الاتنين ليهم نهاية مطلقة، والحالة بتتحسب من الأول بعد الفك.
 */
@Composable
fun OwnerTypeSwitchDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val clocked = Licence.phase == LicPhase.CLOCK
    WideAlertDialog(width = 520,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد", onClick = {
                if (!OwnerCode.check(code)) { err = "الكود غلط"; return@TextButton }
                if (Licence.clearClockByOwner()) { toast("اتفك حجب الساعة — ظبط تاريخ الجهاز"); onClose() } else err = "مفيش حجب ساعة اتفك"
            }) { Text("تأكيد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("كود المالك", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text(
                    if (clocked) "الجهاز واقف قراءة فقط لأن ساعة الويندوز كانت قدام ورجعت. ظبط التاريخ من الويندوز الأول، وبعدين اكتب الكود."
                    else "مفيش حاجة محتاجة كود المالك على الجهاز ده.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                )
                BigField(code, { code = it.filter { c -> c.isDigit() }.take(8); err = "" }, "الكود", Modifier.width(dp(240)), height = 58, keyboardNumbers = true, password = true)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
