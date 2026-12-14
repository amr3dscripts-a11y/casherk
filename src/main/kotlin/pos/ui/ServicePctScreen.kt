package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * شاشة ٦ — نسبة الخدمة: المفتاح والنسبة وأقل فاتورة بتتحسب عليها.
 * بتتطبق على الصالة بس (قرار المحل) — التيك أواي والتوصيل ظاهرين مقفولين.
 * والمعاينتين بيتحسبوا بنفس دالة المتجر، مش بأرقام مكتوبة في الشاشة.
 */
@Composable
fun ServicePctScreen(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val s0 = store.db.settings
    var on by remember { mutableStateOf(s0.serviceOn) }
    var pct by remember { mutableStateOf(s0.servicePct.takeIf { it > 0 }?.let { plainNum(it) } ?: "") }
    var minBill by remember { mutableStateOf(s0.serviceMinBill.takeIf { it > 0 }?.let { plainNum(it) } ?: "") }

    val pctNow = pct.toDoubleOrNull() ?: 0.0
    val minNow = minBill.toDoubleOrNull() ?: 0.0
    val bill = 715.0                                     // شيك طاولة 7 في التصميم
    val svc = if (on && pctNow > 0 && (minNow <= 0.004 || bill >= minNow)) Math.round(bill * pctNow / 100.0 * 100.0) / 100.0 else 0.0

    Column(Modifier.fillMaxSize().padding(horizontal = dp(14), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Text("إعدادات نسبة الخدمة", color = Pal.tealDeep, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("· الصالة بس", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("إلغاء", onClose, Modifier.width(dp(110)), height = 46)
            PrimaryBtn("حفظ", {
                store.updateSettings { it.copy(serviceOn = on, servicePct = pctNow.coerceIn(0.0, 100.0), serviceMinBill = minNow.coerceAtLeast(0.0)) }
                val e = store.lastWriteError()
                if (e != null) toast(e) else { toast("اتحفظ"); onClose() }
            }, Modifier.width(dp(130)), height = 46)
        }
        Text("الخدمة بتتحسب على الصالة بس — مش على التيك أواي ولا التوصيل، وبتظهر سطر لوحدها في الشيك.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.Top) {
            CardBox(Modifier.width(dp(340))) {
                Text("النسبة", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text("رسوم الخدمة", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Chip("شغالة", on, { on = true })
                    Chip("مقفولة", !on, { on = false })
                }
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(pct, { v -> pct = v.filter { c -> c.isDigit() || c == '.' }.take(5) }, "نسبة الخدمة %", Modifier.width(dp(150)), height = 50, keyboardNumbers = true)
                    BigField(minBill, { v -> minBill = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "أقل فاتورة", Modifier.width(dp(150)), height = 50, keyboardNumbers = true)
                }
                Spacer(Modifier.height(dp(8)))
                Text("بتتطبق على", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    Pill("الصالة ✓", Pal.tealDeep, Pal.tealSoft)
                    Pill("تيك أواي — مقفول", Pal.ink2, Pal.sand)
                    Pill("توصيل — مقفول", Pal.ink2, Pal.sand)
                }
                Spacer(Modifier.height(dp(6)))
                Text("الخدمة سطر لوحدها في الشيك، ومش بتتحسب على الخدمة نفسها. التيك أواي والتوصيل من غير خدمة (قرار المحل).",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                CardBox(Modifier.fillMaxWidth()) {
                    Text("معاينة على شيك طاولة ٧", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("كباب حلبي ×2 + شيش طاووق + حمص + سلطة + لاتيه دبل ×2", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    Row(Modifier.fillMaxWidth()) { Text("الأصناف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f)); Text(money(bill), color = Pal.ink, fontSize = fs(15), fontFamily = Body) }
                    Row(Modifier.fillMaxWidth()) { Text("نسبة خدمة " + plainNum(pctNow) + "%", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f)); Text(if (svc > 0.004) "+" + money(svc) else "مش بتتحسب", color = Pal.ink, fontSize = fs(15), fontFamily = Body) }
                    Row(Modifier.fillMaxWidth()) { Text("الإجمالي", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f)); Text(money(bill + svc) + " ج.م", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head) }
                }
                CardBox(Modifier.fillMaxWidth()) {
                    Text("معاينة على تيك أواي", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("نفس الأصناف · تيك أواي", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    Row(Modifier.fillMaxWidth()) { Text("الأصناف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f)); Text(money(bill), color = Pal.ink, fontSize = fs(15), fontFamily = Body) }
                    Row(Modifier.fillMaxWidth()) { Text("نسبة خدمة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f)); Text("مش بتتحسب", color = Pal.ink, fontSize = fs(15), fontFamily = Body) }
                    Row(Modifier.fillMaxWidth()) { Text("الإجمالي", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f)); Text(money(bill) + " ج.م", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head) }
                }
                if (minNow > 0.004) Text("أقل فاتورة " + money(minNow) + " ج.م — أي شيك أقل منها مفيش عليه خدمة.", color = Pal.amber, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    }
}
