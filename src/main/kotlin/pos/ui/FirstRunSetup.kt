package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pos.AppInfo
import pos.data.BizType
import pos.data.BusinessTypes
import pos.data.Store

/**
 * أول تثبيت: مسار واحد بدل صفحة طويلة.
 * ١) يختار القسم من كروت كبيرة. ٢) الصفحة تتحرك لكارت تأكيد بسطرين عربي بسيطين وزرار «تأكيد».
 * ٣) بعد التأكيد الكروت التانية تختفي، القسم المختار يفضل مثبت فوق كعنوان صغير، والصفحة تتحرك لوحدها
 *    على فورم بيانات المحل لوحده.
 * مفيش أي حاجة بتتحفظ قبل «إنشاء المحل»: لو قفل البرنامج في أي خطوة، التشغيل الجاي يبدأ من الأول
 * (الكروت من جديد)، ومفيش محل نص-متكريت على الجهاز.
 */
@Composable
fun FirstRunSetup(store: Store) {
    var picked by remember { mutableStateOf<BizType?>(null) }
    var confirmed by remember { mutableStateOf(false) }
    var shop by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    fun go() {
        error = when {
            shop.isBlank() -> "اكتب اسم المحل"
            name.isBlank() -> "اكتب اسمك"
            username.isBlank() -> "اكتب اسم الدخول"
            pin.length != 4 -> "الكود لازم 4 أرقام"
            pin != pin2 -> "الكودين مش زي بعض"
            else -> ""
        }
        val t = picked
        if (error.isEmpty() && t != null) {
            store.completeSetup(shop, name, username, pin)
            store.setBusinessType(t.id, true)
        }
    }

    // الصفحة تتحرك لوحدها: على كارت التأكيد أول ما يختار، وعلى أول الفورم بعد التأكيد
    LaunchedEffect(picked) { if (picked != null) scroll.animateScrollTo(scroll.maxValue) }
    LaunchedEffect(confirmed) { if (confirmed) scroll.animateScrollTo(0) }

    Box(Modifier.fillMaxSize().background(Pal.sand)) {
        Column(Modifier.fillMaxSize().padding(horizontal = dp(26)).padding(top = dp(52), bottom = dp(14))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandMark(46)
                Spacer(Modifier.width(dp(12)))
                Column(Modifier.weight(1f)) {
                    Text(AppInfo.NAME, color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (confirmed) "بيانات المحل" else "تجهيز المحل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        Spacer(Modifier.width(dp(10)))
                        Pill(if (confirmed) "خطوة ٢ من ٢" else "خطوة ١ من ٢", Pal.tealDeep, Pal.tealSoft)
                    }
                }
            }
            Spacer(Modifier.height(dp(10)))
            if (confirmed) picked?.let { PinnedType(it) }
            Spacer(Modifier.height(dp(10)))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.align(Alignment.TopCenter).widthIn(max = dp(880)).fillMaxWidth()
                        .verticalScroll(scroll).padding(bottom = dp(30))
                ) {
                    if (!confirmed) {
                        Text("نشاط المحل إيه؟", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Spacer(Modifier.height(dp(4)))
                        Text("اختار نوع نشاطك — بيفتح لك الشاشات اللي تخصك، وبيتقفل بعد كده.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Spacer(Modifier.height(dp(14)))
                        BusinessTypes.all.forEach { t ->
                            TypeCard(t, picked?.id == t.id) {
                                if (picked?.id != t.id) { picked = t; error = "" }
                            }
                            Spacer(Modifier.height(dp(10)))
                        }
                        picked?.let { t ->
                            Spacer(Modifier.height(dp(6)))
                            CardBox(Modifier.fillMaxWidth(), border = Pal.tealDeep, pad = 18) {
                                Text(t.label, color = Pal.tealDeep, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                                Spacer(Modifier.height(dp(8)))
                                Text(t.line1.ifBlank { t.hint }, color = Pal.ink, fontSize = fs(19), fontFamily = Body)
                                Spacer(Modifier.height(dp(4)))
                                Text(t.line2, color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
                                Spacer(Modifier.height(dp(14)))
                                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                                    PrimaryBtn("تأكيد", { confirmed = true }, Modifier.width(dp(240)), color = Pal.tealBtn, height = 58)
                                    GhostBtn("رجوع", { picked = null }, Modifier.width(dp(160)), height = 58)
                                }
                            }
                        }
                    } else {
                        Text("بيانات المحل", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Spacer(Modifier.height(dp(4)))
                        Text("البيانات دي بتظهر على الفاتورة، وبها تدخل البرنامج.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Spacer(Modifier.height(dp(16)))
                        CardBox(Modifier.fillMaxWidth()) {
                            Lab("اسم المحل (بيظهر على الفاتورة)")
                            BigField(shop, { shop = it; error = "" }, "مثال: محل النور للموبايلات", Modifier.fillMaxWidth(), height = 56)
                            Spacer(Modifier.height(dp(10)))
                            Lab("اسمك (المدير)")
                            BigField(name, { name = it; error = "" }, "الاسم", Modifier.fillMaxWidth(), height = 56)
                            Spacer(Modifier.height(dp(10)))
                            Lab("اسم الدخول (بدون مسافات)")
                            BigField(username, { username = it.filter { c -> !c.isWhitespace() }; error = "" }, "مثال: manager", Modifier.fillMaxWidth(), height = 56)
                            Spacer(Modifier.height(dp(10)))
                            Lab("الكود (4 أرقام)")
                            BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); error = "" }, "٤ أرقام", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                            Spacer(Modifier.height(dp(10)))
                            Lab("أعد كتابة الكود")
                            BigField(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(4); error = "" }, "نفس الكود تاني", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                            if (error.isNotEmpty()) {
                                Spacer(Modifier.height(dp(10)))
                                Text(error, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                            Spacer(Modifier.height(dp(16)))
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                                PrimaryBtn("إنشاء المحل وابدأ", { go() }, Modifier.width(dp(320)), color = Pal.tealBtn, height = 60)
                                GhostBtn("رجوع للنوع", { confirmed = false }, Modifier.width(dp(180)), height = 60)
                            }
                        }
                        Spacer(Modifier.height(dp(12)))
                        // في نسخة التجربة بس: خمس دوسات على السطر ده بتفتح نافذة المالك (بيانات تجربة + نوع النشاط)
                        TrialVersionText(store,
                            "البيانات بتتحفظ على الجهاز وحساب ويندوز ده بس. لو اتفرمت أو دخلت بحساب تاني هتبدأ فاضي، واسترجع نسختك من جوجل بالزرار اللي تحت.",
                            Pal.amber, fs(15))
                        Spacer(Modifier.height(dp(10)))
                        RestoreFromGoogle(store)
                    }
                }
            }
        }
    }
}

@Composable
private fun Lab(t: String) {
    Text(t, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
    Spacer(Modifier.height(dp(5)))
}

/** كارت قسم في أول خطوة: اسم النشاط وسطر واحد يشرحه */
@Composable
private fun TypeCard(t: BizType, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14)))
            .background(if (on) Pal.tealSoft else Pal.white)
            .border(BorderStroke(dp(if (on) 2.6f else 1.4f), if (on) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(14)))
            .clickable { onClick() }
            .padding(horizontal = dp(16), vertical = dp(12))
    ) {
        Text(t.label, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(2)))
        Text(t.hint, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
    }
}

/** القسم المختار مثبت فوق كعنوان صغير بعد التأكيد */
@Composable
private fun PinnedType(t: BizType) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.tealSoft)
            .border(BorderStroke(dp(1.6f), Pal.tealDeep), RoundedCornerShape(dp(12)))
            .padding(horizontal = dp(14), vertical = dp(9)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("✓", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
        Spacer(Modifier.width(dp(8)))
        Text(t.label, color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f))
        Text(t.line1.ifBlank { t.hint }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, textAlign = TextAlign.End)
    }
}
