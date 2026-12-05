package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import pos.data.money

/**
 * بحث الصفحة: نفس الشكل ونفس السلوك في كل الشاشات اللي فيها قايمة.
 * بيدوّر في أي مكان في الكلمة (مش أولها بس)، وبيتجاهل التشكيل والتطويل واختلافات الهمزة والتاء المربوطة،
 * والأرقام العربية بتتكتب زي الإنجليزية. F5 بيفتحه وEsc بينضّفه.
 */

/** توحيد النص العربي قبل المقارنة: شيل التشكيل والتطويل، ووحّد الألف/الهمزة والتاء المربوطة والياء */
fun searchNorm(s: String): String {
    if (s.isEmpty()) return ""
    val sb = StringBuilder(s.length)
    for (ch in s) {
        when (ch) {
            'أ', 'إ', 'آ', 'ٱ', 'ا' -> sb.append('ا')
            'ة' -> sb.append('ه')
            'ى', 'ئ' -> sb.append('ي')
            'ؤ' -> sb.append('و')
            'ـ' -> { }
            '٠','۰' -> sb.append('0'); '١','۱' -> sb.append('1'); '٢','۲' -> sb.append('2')
            '٣','۳' -> sb.append('3'); '٤','۴' -> sb.append('4'); '٥','۵' -> sb.append('5')
            '٦','۶' -> sb.append('6'); '٧','۷' -> sb.append('7'); '٨','۸' -> sb.append('8'); '٩','۹' -> sb.append('9')
            else -> {
                val c = ch.code
                val skip = (c in 0x064B..0x065F) || c == 0x0670 || (c in 0x06D6..0x06ED) || c == 0x200C || c == 0x200D
                if (!skip) sb.append(ch.lowercaseChar())
            }
        }
    }
    return sb.toString()
}

/** كل كلمة في البحث لازم تلقى في النص (مش شرط تكون في أول الكلمة) */
fun searchHit(q: String, vararg fields: String?): Boolean {
    val nq = searchNorm(q).trim()
    if (nq.isEmpty()) return true
    val hay = searchNorm(fields.filterNotNull().joinToString(" "))
    return nq.split(' ', '\u00A0').filter { it.isNotEmpty() }.all { hay.contains(it) }
}

/** مطابقة مبلغ: 434 و 434.00 و 1,254 كلهم يشتغلوا */
fun searchHitAmount(q: String, amount: Double): Boolean {
    val n = searchNorm(q).replace(" ", "").replace(",", "")
    if (n.isEmpty()) return false
    if (!n.all { it.isDigit() || it == '.' }) return false
    val plain = if (amount == Math.floor(amount) && !amount.isInfinite()) amount.toLong().toString() else amount.toString()
    val grouped = money(amount).replace(",", "")
    return plain.contains(n) || grouped.contains(n)
}

/** البحث الموحّد: بيدوّر في النصوص، ولو الرقم اللي اتكتب مبلغ بيدوّر في المبلغ كمان */
fun searchRow(q: String, amount: Double?, vararg fields: String?): Boolean =
    searchHit(q, *fields) || (amount != null && searchHitAmount(q, amount))

@Composable
fun PageSearchField(
    q: String,
    onQ: (String) -> Unit,
    hint: String,
    keyLabel: String = "F5",
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(dp(14))
    Row(
        modifier.fillMaxWidth().height(dp(56)).clip(shape).background(Pal.white)
            .border(BorderStroke(dp(1.5f), if (q.isBlank()) Pal.hair else Pal.teal), shape)
            .padding(horizontal = dp(12)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dp(10))
    ) {
        KeyHint(keyLabel)
        Box(Modifier.weight(1f)) {
            if (q.isEmpty()) {
                Text(hint, color = Pal.ink2, fontSize = fs(18), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = q,
                onValueChange = onQ,
                singleLine = true,
                textStyle = TextStyle(color = Pal.ink, fontSize = fs(19), fontFamily = Body, textAlign = TextAlign.Start),
                cursorBrush = SolidColor(Pal.teal),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Text, imeAction = ImeAction.Search
                ),
                modifier = Modifier.fillMaxWidth().let { m -> if (focusRequester != null) m.focusRequester(focusRequester) else m }
            )
        }
        if (q.isNotEmpty()) {
            Box(
                Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.chipBg)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onQ("") }
                    .padding(horizontal = dp(10), vertical = dp(5))
            ) { Text("✕", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
        }
    }
}

/** سطر «المعروض» اللي بيظهر تحت البحث لما يكون فيه فلتر شغال */
@Composable
fun PageSearchCount(shown: Int, all: Int, total: Double, unit: String) {
    Text(
        "المعروض $shown من $all $unit — إجمالي المعروض ${money(total)} ج.م",
        color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
    )
}
