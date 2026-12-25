package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toComposeImageBitmap
import pos.data.money
import pos.data.maySeeManagerFigures
import pos.data.Pay
import pos.data.fmtQty
import pos.data.Store
import pos.data.User
import pos.data.allows
import pos.data.BusinessTypes
import java.util.UUID

@Composable
fun SettingsScreen(store: Store, me: User, toast: (String) -> Unit) {
    // نقطة دخول مخفية لكود المالك: ٥ دوسات على رقم النسخة (مش ظاهرة كزرار ولا مكتوب عليها حاجة)
    var ownerTaps by remember { mutableStateOf(0) }
    var ownerOpen by remember { mutableStateOf(false) }
    val s = store.db.settings
    val biz = pos.data.BusinessTypes.effective(s)
    val users = store.db.users
    var edit by remember { mutableStateOf<User?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showRecovery by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<pos.update.Update.Latest?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var lastChecked by remember { mutableStateOf<java.time.LocalDateTime?>(null) }
    var lastPublished by remember { mutableStateOf<pos.update.Update.Latest?>(null) }
    var checkFailed by remember { mutableStateOf(false) }
    var importResult by remember { mutableStateOf<pos.data.ImportResult?>(null) }
    var labelItem by remember { mutableStateOf<Pair<pos.data.Item, String>?>(null) }
    var pickFor by remember { mutableStateOf<String?>(null) }
    // بوابة المدير للتصدير والاستيراد: (عنوان العملية) + اللي هيتنفذ بالكود
    var gateAsk by remember { mutableStateOf<Pair<String, (String) -> Unit>?>(null) }
    var gatePin by remember { mutableStateOf("") }
    // «نسبة الخدمة» بقت من هنا: إعداد مش تاب يومي (قرار أمر ١٥/١٢)
    var svcOpen by remember { mutableStateOf(false) }
    // تأكيد إعادة ضبط المحل التجريبي (الزرار بيبان في محل عليه علامة نسخة التجربة بس)
    var demoReset by remember { mutableStateOf(false) }

    if (svcOpen) { ServicePctScreen(store, me, toast) { svcOpen = false }; return }

    fun checkNow(manual: Boolean) {
        if (updateChecking) return
        updateChecking = true
        Thread {
            val all = pos.update.Update.fetchLatest()
            val newer = all?.takeIf { pos.update.Update.isNewer(it.versionText, pos.update.Update.currentText()) }
            lastPublished = all
            checkFailed = all == null
            lastChecked = java.time.LocalDateTime.now()
            updateChecking = false
            if (newer != null && manual) updateInfo = newer
            else if (manual) toast(if (all == null) "مقدرناش نتحقق من التحديث — اتأكد من النت" else "إنت على آخر إصدار ✓")
        }.start()
    }
    LaunchedEffect(Unit) { checkNow(false) }

    fun toggleCheque(on: Boolean) {
        val biz = BusinessTypes.effective(store.db.settings)
        store.setActivityMethod(biz, Pay.CHEQUE, on)
        toast(if (on) "الشيك اتفتح في ${BusinessTypes.of(biz).label} — هيظهر في شاشة الدفع للنشاط ده بس"
              else "الشيك اتقفل في ${BusinessTypes.of(biz).label} — مش هيظهر في شاشة الدفع")
    }

    fun toggle(method: String, on: Boolean) {
        if (!on && store.enabledMethods().size <= 1 && store.enabledMethods().contains(method)) {
            toast("لازم تفضل طريقة دفع واحدة على الأقل شغالة")
            return
        }
        store.setPayMethod(method, on)
        toast(if (on) "${Pay.label(method)} اتفتحت" else "${Pay.label(method)} اتقفلت ومش هتظهر للكاشير")
    }

    ScrollCol(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("الإعدادات", "ظبط المحل مرة واحدة — طرق الدفع والحسابات")
        Spacer(Modifier.height(dp(18)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("شعار المحل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("ارفع الشعار مرة واحدة: بيظهر فوق في الشاشة وعلى الفاتورة المطبوعة، وبيتبعت لتابلت الأسعار على درايف.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(12)), verticalAlignment = Alignment.CenterVertically) {
                if (store.db.settings.logoPng.isNotBlank()) LogoImage(store.db.settings.logoPng, 96)
                PrimaryBtn(if (store.db.settings.logoPng.isBlank()) "اختار صورة الشعار" else "غيّر الشعار", {
                    val b = Logo.pick()
                    if (b != null) { store.setLogo(b); toast(store.lastWriteError() ?: ("الشعار اتحفظ")) } else toast("⚠️ مقدرتش أقرا الصورة دي")
                }, Modifier.width(dp(240)), height = 56)
                if (store.db.settings.logoPng.isNotBlank()) GhostBtn("شيل الشعار", { store.setLogo(""); toast("الشعار اتشال") }, Modifier.width(dp(170)), height = 56)
            }
            Spacer(Modifier.height(dp(14)))
            Text("الشكل اللي يظهر (على الشاشة والفاتورة وتابلت الأسعار)", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                listOf("both" to "صورة واسم", "image" to "صورة بس", "name" to "اسم بس").forEach { (k, n) ->
                    Chip(n, store.db.settings.brandMode == k, { store.setBrandMode(k); toast("اتغيّر: $n") })
                }
            }
            if (store.db.settings.logoPng.isBlank() && store.db.settings.brandMode != "name") {
                Spacer(Modifier.height(dp(6)))
                Text("لسه مفيش صورة، فهيظهر الاسم لحد ما ترفع الشعار.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("كيبورد على الشاشة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("لوحة أرقام كبيرة وحروف عربي بتظهر لما تضغط على أي خانة، علشان تشتغل بالماوس أو اللمس بس. الإعداد ده على الجهاز ده بس.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            MethodRow("الكيبورد على الشاشة", if (Kb.enabled) "شغال" else "مقفول", Kb.enabled) { Kb.turn(!Kb.enabled) }
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("حجم الكيبورد", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                listOf("صغير", "وسط", "كبير").forEachIndexed { i, n ->
                    val on = Kb.size == i
                    Box(Modifier.clip(RoundedCornerShape(dp(10))).background(if (on) Pal.tealBtn else Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))).clickable { Kb.pickSize(i) }
                        .padding(horizontal = dp(18), vertical = dp(10)), contentAlignment = Alignment.Center) {
                        Text(n, color = if (on) Pal.onAccent else Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            }
        }
        if (s.businessType == "restaurant") {
            Spacer(Modifier.height(dp(14)))
            CardBox(Modifier.fillMaxWidth()) {
                Text("رسوم الخدمة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("اختيارية: المفتاح بيشيلها من الفاتورة خالص. لما يكون شغال، النسبة بتتضاف على الأكل في المطعم بس (الطاولات) ومش على السفري، وبتظهر سطر لوحدها قبل الإجمالي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                MethodRow("رسوم الخدمة", if (s.serviceOn) "شغالة" else "مقفولة", s.serviceOn) {
                    // لو المفتاح بيتفتح والنسبة فاضية: نبدأ بـ ١٢٪ بدل صفر
                    store.updateSettings { st -> st.copy(serviceOn = !st.serviceOn, servicePct = if (!st.serviceOn && st.servicePct <= 0) 12.0 else st.servicePct) }
                }
                Spacer(Modifier.height(dp(10)))
                var sp by remember { mutableStateOf(s.servicePct.takeIf { it > 0 }?.let { v -> if (v == Math.floor(v)) v.toInt().toString() else v.toString() } ?: "") }
                BigField(sp, { sp = it.filter { c -> c.isDigit() || c == '.' }.take(5); store.updateSettings { st -> st.copy(servicePct = (sp.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)) } }, "النسبة %", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
                if (!s.serviceOn) Text("المفتاح مقفول — النسبة محفوظة بس مش بتتحسب ولا بتظهر في أي فاتورة.", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                GhostBtn("فتح شاشة نسبة الخدمة", { svcOpen = true }, Modifier.width(dp(280)), height = 52)
                Spacer(Modifier.height(dp(14)))
                Text("عدد الطاولات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("عدد الطاولات اللي بتظهر في شاشة الطاولات (من 1 لـ 99). ينفع تزوّدها كمان من «طاولة +» جوه الشاشة، ومش بينفع تنقص تحت أعلى طاولة مفتوحة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                var tc by remember { mutableStateOf(store.tablesN().toString()) }
                BigField(tc, { v -> tc = v.filter { it.isDigit() }.take(2); tc.toIntOrNull()?.let { store.setTables(it) } }, "عدد الطاولات", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
                Spacer(Modifier.height(dp(14)))
                Text("وقت التحضير المتوقع", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("كام دقيقة المتوقع إن الطلب يخلص في المطبخ. شاشة المطبخ بتلوّن الطلب أصفر لما يعدّي الوقت ده، وأحمر لما يتأخر أكتر.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                var kp by remember { mutableStateOf(s.kitchenPrepMin.toString()) }
                BigField(kp, { v -> kp = v.filter { it.isDigit() }.take(3); store.updateSettings { st -> st.copy(kitchenPrepMin = (kp.toIntOrNull() ?: 15).coerceIn(1, 240)) } }, "دقيقة", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("الضريبة (اختيارية)", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("مقفولة افتراضيًا. لو فعّلتها بتتحسب بعد الخصم والخدمة: أصناف ← خصم ← خدمة ← ضريبة ← إجمالي. «شاملة» = جوه السعر، «غير شاملة» = بتتضاف على الإجمالي. الفيب معفى دايمًا، ومفيش أي إرسال لأي جهة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            MethodRow("الضريبة", if (s.taxEnabled) "شغالة" else "مقفولة", s.taxEnabled) { store.updateSettings { it.copy(taxEnabled = !it.taxEnabled) } }
            if (s.taxEnabled) {
                Spacer(Modifier.height(dp(10)))
                var tp by remember { mutableStateOf(if (s.taxPct > 0) (if (s.taxPct == Math.floor(s.taxPct)) s.taxPct.toInt().toString() else s.taxPct.toString()) else "") }
                BigField(tp, { v -> tp = v.filter { c -> c.isDigit() || c == '.' }.take(5); store.updateSettings { st -> st.copy(taxPct = (tp.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)) } }, "النسبة %", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("شاملة (جوه السعر)", s.taxInclusive, { store.updateSettings { it.copy(taxInclusive = true) } })
                    Chip("غير شاملة (تتضاف)", !s.taxInclusive, { store.updateSettings { it.copy(taxInclusive = false) } })
                }
                Spacer(Modifier.height(dp(10)))
                Text("النسبة الحالية: ${if (s.taxPct > 0) s.taxPct.toString() else "٠"}% · ${if (s.taxInclusive) "شاملة" else "غير شاملة"}", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(14)))
        // تواريخ الصلاحية: تظهر بس للأنشطة اللي أقسامها بتفسد (سوبر ماركت)
        if (pos.data.BizSchema.perishableOf(s).isNotEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("تواريخ الصلاحية", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("لما تكون مقفولة: مفيش تواريخ صلاحية على الاستلام، ومفيش تنبيهات، ومفيش تقرير صلاحيات — الخانات كلها بتختفي. لما تتفتح: الاستلام بيطلب تاريخ للأقسام اللي بتفسد، وبيظهر تنبيه وتقرير باللي قرب ينتهي.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                MethodRow("تواريخ الصلاحية", if (store.expiryOn()) "شغالة" else "مقفولة", store.expiryOn()) {
                    store.updateSettings { it.copy(expiryOn = !store.expiryOn()) }
                }
            }
            Spacer(Modifier.height(dp(14)))
        }
        // مدة المرتجع: خانة نشاط، بتظهر للأنشطة اللي بتبيع حاجة ليها مرتجع بس (سوبر ماركت، ملابس، موبايلات، قطع غيار، كاميرات)
        if (BusinessTypes.offersReturns(biz)) CardBox(Modifier.fillMaxWidth()) {
            Text("مدة المرتجع", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("عدد الأيام اللي العميل يقدر يرجع فيها البضاعة بفاتورة الشراء. الرقم ده بيظهر على الإيصال وفي شاشة المرتجع — رقم واحد للاتنين.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            var rd by remember { mutableStateOf(store.returnDays().toString()) }
            var rdd by remember { mutableStateOf(store.returnDaysDefective().toString()) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("السليم", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(rd, { v -> rd = v.filter { it.isDigit() }.take(3); rd.toIntOrNull()?.let { d -> if (d in 0..365) store.updateSettings { st -> st.copy(returnDays = d) } } }, "أيام السليم", Modifier.width(dp(170)), height = 54, keyboardNumbers = true)
                Text("المعيب", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(rdd, { v -> rdd = v.filter { it.isDigit() }.take(3); rdd.toIntOrNull()?.let { d -> if (d in 0..365) store.updateSettings { st -> st.copy(returnDaysDefective = d) } } }, "أيام المعيب", Modifier.width(dp(170)), height = 54, keyboardNumbers = true)
            }
            Spacer(Modifier.height(dp(10)))
            Text(if (store.returnsClosed()) "دلوقتي: مفيش استبدال ولا إرجاع (صفر = مقفول)" else "دلوقتي: السليم ${store.returnDays()} يوم · المعيب ${store.returnDaysDefective()} يوم", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            // الاستثناءات دي بتاعة الملابس بس — كانت ظاهرة في كل نشاط
            if (biz == "clothes") {
                Spacer(Modifier.height(dp(10)))
                Text("الاستثناءات (بتتكتب على الإيصال كسطر قصير):", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("الملابس الداخلية مستثناة", store.db.settings.excludeUnderwear, { store.updateSettings { it.copy(excludeUnderwear = !it.excludeUnderwear) } })
                    Chip("فستان الزفاف لو الغلاف اتشال", store.db.settings.excludeWeddingDressIfOpened, { store.updateSettings { it.copy(excludeWeddingDressIfOpened = !it.excludeWeddingDressIfOpened) } })
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("الوردية قبل البيع", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text(
                "لما يكون مقفول: مفيش أي بيعة من غير وردية مفتوحة، والكاشير بيشوف رسالة وزرار يفتح الوردية من نفس الشاشة. " +
                    "الافتراضي: مقفول للسوبر ماركت بس، ومفتوح لباقي الأنشطة. الفواتير القديمة اللي اتعملت من غير وردية مش بتتلمس.",
                color = Pal.ink2, fontSize = fs(16), fontFamily = Body
            )
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                Chip("إجباري قبل أي بيعة", store.shiftRequiredForSale(), { store.updateSettings { it.copy(shiftRequiredForSale = !store.shiftRequiredForSale()) }; toast(if (store.shiftRequiredForSale()) "الوردية بقت إجبارية قبل البيع" else "البيع بقى من غير وردية زي الأول") })
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("ساعة قفل اليوم", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("الساعة اللي بعدها اليوم بيتقفل: أي فاتورة بعدها بتتحسب على اليوم اللي بعده. الافتراضي ٥ الصبح للبلايستيشن والكافيه، و١٢ بالليل لغيره — وتقدر تغيّرها من هنا (من ٠ لـ ٢٣).", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            var dh by remember { mutableStateOf(if (s.dayCloseHour in 0..23) s.dayCloseHour.toString() else "") }
            BigField(dh, { v -> dh = v.filter { it.isDigit() }.take(2); dh.toIntOrNull()?.let { h -> if (h in 0..23) store.updateSettings { st -> st.copy(dayCloseHour = h) } } }, "الساعة (٠–٢٣)", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
            Spacer(Modifier.height(dp(10)))
            Text("اليوم بيتقفل الساعة ${store.closeHour()}:٠٠ — سيب الخانة فاضية للافتراضي.", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        if (s.businessType == "sweets") {
            Spacer(Modifier.height(dp(14)))
            CardBox(Modifier.fillMaxWidth()) {
                Text("الصالة والترابيزات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("لو عندك صالة قعدة، شغّل المفتاح ده: بتظهر شاشة الطاولات والطلبات المفتوحة زي المطعم. مقفول = بيع وخلاص (تورته تاخدها وتمشي).", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                MethodRow("فيه صالة", if (s.hasHall) "شغالة" else "مقفولة", s.hasHall) { store.updateSettings { it.copy(hasHall = !it.hasHall) } }
                if (s.hasHall) {
                    Spacer(Modifier.height(dp(14)))
                    Text("عدد الطاولات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(6)))
                    Text("عدد الطاولات اللي بتظهر في شاشة الطاولات (من 1 لـ 99). ينفع تزوّدها كمان من «طاولة +» جوه الشاشة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    var tc by remember { mutableStateOf(store.tablesN().toString()) }
                    BigField(tc, { v -> tc = v.filter { it.isDigit() }.take(2); tc.toIntOrNull()?.let { store.setTables(it) } }, "عدد الطاولات", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(14)))
                    Text("وقت التحضير المتوقع", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(6)))
                    Text("كام دقيقة المتوقع إن الطلب يخلص. شاشة المطبخ بتلوّن الطلب أصفر لما يعدّي الوقت ده، وأحمر لما يتأخر أكتر.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    var kp by remember { mutableStateOf(s.kitchenPrepMin.toString()) }
                    BigField(kp, { v -> kp = v.filter { it.isDigit() }.take(3); store.updateSettings { st -> st.copy(kitchenPrepMin = (kp.toIntOrNull() ?: 15).coerceIn(1, 240)) } }, "دقيقة", Modifier.width(dp(200)), height = 58, keyboardNumbers = true)
                }
            }
        }
        if (s.businessType == "gold") {
            Spacer(Modifier.height(dp(14)))
            CardBox(Modifier.fillMaxWidth()) {
                Text("سعر جرام الذهب النهاردة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("اكتب سعر جرام عيار ٢٤. باقي العيارات بتتحسب لوحدها (٢١ = ٨٧.٥٪، ١٨ = ٧٥٪)، وأول ما تحفظ كل قطع الذهب في المخزون بتتسعّر من جديد.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                var gp by remember { mutableStateOf(s.goldPrice24.takeIf { it > 0 }?.let { v -> if (v == Math.floor(v)) v.toInt().toString() else v.toString() } ?: "") }
                if (me.role == "manager" || me.allows("gold.price"))
                    BigField(gp, { v ->
                        gp = v.filter { c -> c.isDigit() || c == '.' }.take(8)
                        store.setGoldPrice24(gp.toDoubleOrNull() ?: 0.0, me)?.let { toast(it) }
                    }, "سعر الجرام ٢٤", Modifier.width(dp(220)), height = 58, keyboardNumbers = true)
                else Text("سعر الجرام بيتعدّل بصلاحية «تعديل سعر جرام الذهب» من المدير", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                Text("عيار ٢١: " + money(store.goldGramPrice(21)) + " ج.م · عيار ١٨: " + money(store.goldGramPrice(18)) + " ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("حد الفرق في الدرج", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("لو الفرق في قفلة الوردية عدّى المبلغ ده، القفلة محتاجة كود شخص تاني معاه تيك «الموافقة على استثناء شخص تاني»، والموافقة بتتسجل في سجل الاستثناءات. صفر = مفيش حد.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            var sd by remember { mutableStateOf(if (s.shiftDiffLimit > 0.004) { if (s.shiftDiffLimit == Math.floor(s.shiftDiffLimit)) s.shiftDiffLimit.toInt().toString() else s.shiftDiffLimit.toString() } else "") }
            if (me.role == "manager")
                BigField(sd, { v ->
                    sd = v.filter { c -> c.isDigit() || c == '.' }.take(8)
                    store.setShiftDiffLimit(sd.toDoubleOrNull() ?: 0.0)
                }, "الحد بالجنيه (صفر = مفيش حد)", Modifier.width(dp(300)), height = 58, keyboardNumbers = true)
            else Text("الحد بيتعدّل من المدير بس", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(14)))
        // الوزن بيظهر بس في نوع بيسمح بوحدات غير القطعة، والتوصيل بيفضل متاح في كل الأنواع
        val hasWeight = pos.data.BusinessTypes.unitsOf(s).size > 1
        CardBox(Modifier.fillMaxWidth()) {
            if (hasWeight) {
                // الملابس: فيه محلات بتبيع بالكيلو (قماش) وفيه محلات بالوحدة — الإعداد هو اللي يحكم
                val clothesShop = pos.data.BusinessTypes.effective(s) == "clothes"
                Text(if (clothesShop) "البيع بالكيلو أو بالوحدة" else "أصناف بالوزن أو اللتر والهالك", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text(if (clothesShop) "فيه محلات هدوم بتبيع بالكيلو (قماش وتريكو بالوزن) وفيه محلات بالوحدة. لما تخليها «كيلو»، الصنف بياخد وزن والسطر بيتحسب بالكيلو زي أي صنف موزون."
                     else "للبقالة ومحلات الألبان والجبن. لما تفتحها بيظهر نوع الوحدة (كيلو/لتر) في الصنف، وزرار «هالك». لو مقفولة، محدش بيشوف حاجة منها.",
                     color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                MethodRow(if (clothesShop) "البيع بالكيلو" else "الأصناف بالوزن واللتر", if (s.looseItems) "شغال" else "مقفول", s.looseItems) { store.updateSettings { it.copy(looseItems = !it.looseItems) } }
                Spacer(Modifier.height(dp(10)))
            }
            Text("التوصيل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            MethodRow("التوصيل", if (s.deliveryEnabled) "شغال" else "مقفول", s.deliveryEnabled) { store.updateSettings { it.copy(deliveryEnabled = !it.deliveryEnabled) } }
            if (s.deliveryEnabled) Text("لما يتفتح، بيظهر تاب «التوصيل» فيه طلبات التوصيل. رسوم التوصيل بند منفصل بيتكتب في كل طلب، وسعر المنطقة اقتراح بس.",
                color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            if (hasWeight && s.looseItems) {
                Spacer(Modifier.height(dp(12)))
                Text("شكل باركود الميزان (13 رقم): البادئة، ثم كود الصنف، ثم القيمة. كود الصنف هو «الباركود» المسجل على الصنف.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                var pre by remember { mutableStateOf(s.scalePrefix) }
                var cl by remember { mutableStateOf(s.scaleCodeLen.toString()) }
                var vl by remember { mutableStateOf(s.scaleValLen.toString()) }
                var sticker by remember { mutableStateOf("") }
                var stickerMsg by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(vl, { vl = it.filter { c -> c.isDigit() }.take(2); vl.toIntOrNull()?.let { n -> store.updateSettings { st -> st.copy(scaleValLen = n.coerceIn(1, 8)) } } }, "أرقام القيمة", Modifier.width(dp(150)), height = 54, keyboardNumbers = true)
                    BigField(cl, { cl = it.filter { c -> c.isDigit() }.take(2); cl.toIntOrNull()?.let { n -> store.updateSettings { st -> st.copy(scaleCodeLen = n.coerceIn(1, 8)) } } }, "أرقام الكود", Modifier.width(dp(150)), height = 54, keyboardNumbers = true)
                    BigField(pre, { pre = it.filter { c -> c.isDigit() }.take(3); store.updateSettings { st -> st.copy(scalePrefix = pre) } }, "البادئة", Modifier.width(dp(120)), height = 54, keyboardNumbers = true)
                    Chip("سعر بالقرش", s.scaleMode == "price", { store.updateSettings { it.copy(scaleMode = "price") } })
                    Chip("وزن بالجرام", s.scaleMode == "weight", { store.updateSettings { it.copy(scaleMode = "weight") } })
                }
                Spacer(Modifier.height(dp(12)))
                Text("مش عارف تقسيمة الملصق؟ امسح ملصق واحد من ميزانك هنا وهو يظبط البادئة والأرقام لوحده.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                val readSticker: () -> Unit = {
                    val g = store.scaleLabelGuess(sticker)
                    if (g == null) {
                        stickerMsg = "الملصق ده مش مطابق لأي صنف بالوزن. اكتب كود الصنف اللي على الميزان في خانة «باركود» بتاعته، وبعدين امسحه تاني."
                    } else {
                        store.updateSettings { it.copy(scalePrefix = g.prefix, scaleCodeLen = g.codeLen, scaleValLen = g.valLen) }
                        pre = g.prefix; cl = g.codeLen.toString(); vl = g.valLen.toString()
                        stickerMsg = "تمام: البادئة " + g.prefix + "، الكود " + g.codeLen + " أرقام، القيمة " + g.valLen + " أرقام. الملصق ده " + g.item.name + " " + fmtQty(g.milli, g.item.scale, g.item.unitWord)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(sticker, { sticker = it.filter { c -> c.isDigit() }.take(13); stickerMsg = "" }, "امسح الملصق هنا (13 رقم)", Modifier.width(dp(360)), height = 54, keyboardNumbers = true, onEnter = { readSticker() })
                    PrimaryBtn("اقرأ الملصق", { readSticker() }, Modifier.width(dp(180)), height = 54)
                }
                if (stickerMsg.isNotBlank()) {
                    Spacer(Modifier.height(dp(8)))
                    Text(stickerMsg, color = if (stickerMsg.startsWith("تمام")) Pal.tealDeep else Pal.accent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        Row(Modifier.fillMaxWidth()) {
            CardBox(Modifier.weight(1f)) {
                Text("طرق الدفع", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text(
                    "الطرق اللي شغالة بتظهر في شاشة الدفع. كل فاتورة بتتسجل بطريقتها، وآخر اليوم بيجمع كل طريقة لوحدها: الكاش اللي في الدرج مقابل التحويلات.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                Spacer(Modifier.height(dp(14)))
                MethodRow("كاش", "العميل بيدفع كاش، والبرنامج بيحسب الباقي", s.payCash) { toggle(Pay.CASH, !s.payCash) }
                HLine()
                MethodRow("فودافون كاش", "تحويل على محفظة المحل — من غير باقي", s.payVodafone) { toggle(Pay.VODAFONE, !s.payVodafone) }
                HLine()
                MethodRow("إنستاباي", "تحويل بنكي فوري على حساب المحل", s.payInstapay) { toggle(Pay.INSTAPAY, !s.payInstapay) }
                HLine()
                MethodRow("فيزا", "ماكينة الكارت — للمحلات اللي عندها ماكينة", s.payVisa) { toggle(Pay.VISA, !s.payVisa) }
                HLine()
                // الشيك للنشاطين اللي بيشتغلوا بيه بس — المفتاح مايظهرش في نشاط تاني
                if (store.chequesAllowed()) {
                    MethodRow(
                        "شيك",
                        "للنشاط الحالي بس (" + BusinessTypes.of(BusinessTypes.effective(s)).label + ") — الافتراضي مقفول، والمدير بيفتحه للنشاط اللي بيشتغل بالشيكات",
                        store.activityMethodOn(Pay.CHEQUE)
                    ) { toggleCheque(!store.activityMethodOn(Pay.CHEQUE)) }
                    HLine()
                }
                MethodRow("طباعة تلقائية بعد البيع", "الفاتورة بتتطبع على طابعة ويندوز الافتراضية بعد كل بيع ناجح", s.autoPrint) { store.updateSettings { it.copy(autoPrint = !it.autoPrint) } }
            }
            Spacer(Modifier.width(dp(16)))
            CardBox(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الحسابات والكودات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    GhostBtn("إضافة موظف +", { creating = true }, Modifier.width(dp(170)), height = 50)
                }
                Spacer(Modifier.height(dp(6)))
                Text(
                    "كل واحد بيدخل بكوده (4 أرقام). غيّر الكود لو حد عرفه، وغيّر الاسم لو حبيت.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                Spacer(Modifier.height(dp(8)))
                GhostBtn("كود احتياطي على ورق (اختياري)", { showRecovery = true }, Modifier.fillMaxWidth(), height = 46)
                Spacer(Modifier.height(dp(10)))
                ScrollCol(Modifier.heightIn(max = dp(230))) {
                    users.forEach { u ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(9)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(u.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(
                                    (if (u.role == "manager") "مدير — صلاحيات كاملة" else "موظف — بيع وإرجاع" + (if (u.canReceive) " + استلام" else "") + (if (u.canSupReturn) " + مرتجع مورد" else "") + (if (u.canExpense) " + مصروف" else "")) + " · اسم الدخول ${u.username} · الكود محفوظ مشفرًا",
                                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body
                                )
                            }
                            GhostBtn("تعديل", { edit = u }, Modifier.width(dp(100)), height = 46)
                        }
                        HLine()
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("الطباعة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            val defPrinter = remember { pos.print.Printers.defaultPrinterName() }
            Spacer(Modifier.height(dp(6)))
            Text("مخرج الطباعة: درايفر ويندوز زي الأول، أو شبكة على IP:9100، أو منفذ COM. الخام بيبعت نفس الصورة اللي في المعاينة، ومن غير أي حوار على الشاشة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                Chip("درايفر ويندوز", s.printMode == "driver", { store.updateSettings { it.copy(printMode = "driver") } })
                Chip("شبكة IP:9100", s.printMode == "net", { store.updateSettings { it.copy(printMode = "net") } })
                Chip("منفذ COM", s.printMode == "com", { store.updateSettings { it.copy(printMode = "com") } })
            }

            if (s.printMode == "driver") {
                Spacer(Modifier.height(dp(8)))
                Text(if (defPrinter.isBlank()) "مفيش طابعة افتراضية متسجلة في ويندوز." else "الطابعة الافتراضية في ويندوز: $defPrinter", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (pos.print.Printers.looksTextOnly(defPrinter)) {
                    Spacer(Modifier.height(dp(10)))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.amberSoft)
                        .border(BorderStroke(dp(1.6f), Pal.amber), RoundedCornerShape(dp(12))).padding(dp(14))) {
                        Column {
                            Text("الطابعة دي مش بتطبع صور", color = Pal.amber, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                            Spacer(Modifier.height(dp(6)))
                            Text("«$defPrinter» درايفر نص بس، فالبون بيطلع منه فاضي. حوّل على «شبكة IP:9100» وحط آي بي الطابعة، أو ثبّت درايفر الطابعة الحقيقي في ويندوز.", color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                        }
                    }
                }
            }
            val testPrint: () -> Unit = {
                val st = store.db.settings
                Thread {
                    val err = pos.print.Printers.print(pos.print.Printers.testImage(st.shopName, st.paperMm), st)
                    toast(err ?: "اتبعتت للطابعة")
                }.start()
            }
            if (s.printMode == "net") {
                Spacer(Modifier.height(dp(10)))
                var host by remember { mutableStateOf(s.printHost) }
                var port by remember { mutableStateOf(s.printPort.toString()) }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(host, { host = it.take(40); store.updateSettings { st -> st.copy(printHost = host.trim()) } }, "IP الطابعة (مثل 192.168.1.50)", Modifier.width(dp(320)), height = 54)
                    BigField(port, { port = it.filter { c -> c.isDigit() }.take(5); port.toIntOrNull()?.let { n -> store.updateSettings { st -> st.copy(printPort = n.coerceIn(1, 65535)) } } }, "المنفذ", Modifier.width(dp(160)), height = 54, keyboardNumbers = true)
                    PrimaryBtn("اطبع تجربة", testPrint, Modifier.width(dp(180)), height = 54)
                }
            }
            if (s.printMode == "com") {
                Spacer(Modifier.height(dp(10)))
                var com by remember { mutableStateOf(s.printCom) }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(com, { com = it.take(12); store.updateSettings { st -> st.copy(printCom = com.trim()) } }, "اسم المنفذ (مثل COM1)", Modifier.width(dp(240)), height = 54)
                    PrimaryBtn("اطبع تجربة", testPrint, Modifier.width(dp(180)), height = 54)
                }
                Spacer(Modifier.height(dp(6)))
                Text("المنفذ بيتفتح بإعداداته الافتراضية على ويندوز (غالبًا 9600 8N1).", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            if (s.printMode != "driver") {
                Spacer(Modifier.height(dp(10)))
                Chip("توافق أقدم (ESC *)", s.printLegacy, { store.updateSettings { it.copy(printLegacy = !it.printLegacy) } })
            }
        }
        // طابعة البوفيه للبلايستيشن بس — كانت بتظهر في الـ13 نشاط كلهم
        if (biz == "play") BuffetPrinterCard(store, toast)
        CardBox(Modifier.fillMaxWidth()) {
            Text("مقاس الورق وعناصر الفاتورة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            if (me.role != "manager") {
                Spacer(Modifier.height(dp(6)))
                Text("إعدادات الطباعة للمدير بس — اللي بتتطبع دلوقتي هي اللي المدير ظابطها.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                return@CardBox
            }
            Spacer(Modifier.height(dp(6)))
            Text("مقاس الورق بيحدد عرض البون: 80 مم (الافتراضي) أو 58 مم للطابعات الصغيرة. العناصر اللي تقفلها مش هتتطبع، والمعاينة على الشمال بتتغير على طول قبل أي طباعة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                Text("عرض الورق:", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Chip("80 مم", s.paperMm == 80, { store.updateSettings { it.copy(paperMm = 80) } })
                Chip("58 مم", s.paperMm == 58, { store.updateSettings { it.copy(paperMm = 58) } })
            }
            Spacer(Modifier.height(dp(10)))
            var shopPhone by remember { mutableStateOf(s.shopPhone) }
            BigField(shopPhone, { v -> shopPhone = v.take(24); store.updateSettings { st -> st.copy(shopPhone = shopPhone) } }, "تليفون المحل اللي بيطبع تحت الاسم في الفاتورة (اختياري) — مثل: 01000000000", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
            Spacer(Modifier.height(dp(10)))
            Text("عناصر الفاتورة:", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(6)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                Chip("الشعار", s.printLogo, { store.updateSettings { it.copy(printLogo = !it.printLogo) } })
                Chip("اسم المحل", s.printShopName, { store.updateSettings { it.copy(printShopName = !it.printShopName) } })
                Chip("العنوان والتليفون", s.printSub, { store.updateSettings { it.copy(printSub = !it.printSub) } })
                Chip("البائع", s.printSeller, { store.updateSettings { it.copy(printSeller = !it.printSeller) } })
            }
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                Chip("وقت الفاتورة", s.printTime, { store.updateSettings { it.copy(printTime = !it.printTime) } })
                Chip("طريقة الدفع", s.printPayMethod, { store.updateSettings { it.copy(printPayMethod = !it.printPayMethod) } })
                Chip("التذييل والباركود", s.printFooter, { store.updateSettings { it.copy(printFooter = !it.printFooter) } })
            }
            Spacer(Modifier.height(dp(10)))
            var foot by remember { mutableStateOf(s.printFooterText) }
            BigField(foot, { foot = it.take(70); store.updateSettings { st -> st.copy(printFooterText = foot) } }, "سطر زيادة تحت في البون (اختياري) — مثل: التوصيل 01000000000", Modifier.fillMaxWidth(), height = 54)
            // رسالة إيصال الصيانة للأنشطة اللي فيها صيانة بس
            if (biz == "mobile" || biz == "camera") {
                var slipMsg by remember { mutableStateOf(s.repairSlipMsg) }
                BigField(slipMsg, { slipMsg = it.take(120); store.updateSettings { st -> st.copy(repairSlipMsg = slipMsg) } }, "رسالة على إيصال الصيانة (اختياري) — مثل: الجهاز اللي ما بيتصلحش عليه كشف بس", Modifier.fillMaxWidth(), height = 54)
            }
            Spacer(Modifier.height(dp(6)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("مقاس ليبل الباركود:", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Chip("40 مم", s.labelMm == 40, { store.updateSettings { it.copy(labelMm = 40) } })
                Chip("50 مم", s.labelMm == 50, { store.updateSettings { it.copy(labelMm = 50) } })
                Chip("58 مم", s.labelMm == 58, { store.updateSettings { it.copy(labelMm = 58) } })
            }
            Spacer(Modifier.height(dp(12)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(16)), verticalAlignment = Alignment.Top) {
                val pvBytes = remember(s.paperMm, s.printLogo, s.printShopName, s.printSub, s.printSeller, s.printTime,
                    s.printPayMethod, s.printFooter, s.printFooterText, s.shopName, s.brandMode, s.logoPng) {
                    try {
                        pos.print.Receipt.toPngBytes(pos.print.SampleReceipt.preview(s.shopName, pos.ui.Logo.buffered(s.logoPng), s.brandMode, pos.print.PrintOpts.of(s)))
                    } catch (_: Throwable) { null }
                }
                Column(Modifier.width(dp(300))) {
                    Text("معاينة البون", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    if (pvBytes == null) Text("المعاينة مش متاحة دلوقتي", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    else {
                        val bmp = remember(pvBytes) { org.jetbrains.skia.Image.makeFromEncoded(pvBytes).toComposeImageBitmap() }
                        androidx.compose.foundation.Image(bmp, "معاينة البون", Modifier.fillMaxWidth().height(dp(500)).clip(RoundedCornerShape(dp(8))).border(BorderStroke(dp(1f), Pal.hair), RoundedCornerShape(dp(8))).background(Pal.white), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("اطبع ورقة تجربة على المقاس ده قبل ما تبيع أول فاتورة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    PrimaryBtn("اطبع تجربة", {
                        val st = store.db.settings
                        Thread { val err = pos.print.Printers.print(pos.print.Printers.testImage(st.shopName, st.paperMm), st); toast(err ?: "اتبعتت للطابعة") }.start()
                    }, Modifier.width(dp(220)), height = 56)
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("تحديث البرنامج", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("النسخة اللي عندك ${pos.update.Update.currentText()}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body,
                // في نسخة الاختبار الدخول متاح دايمًا (تبديل نوع النشاط)، وفي الإصدار بيظهر بس لما الجهاز يبقى مقفول بسبب الساعة
                modifier = Modifier.clickable { if (pos.BuildFlags.TEST || pos.licence.Licence.phase == pos.licence.LicPhase.CLOCK) { ownerTaps++; if (ownerTaps >= 5) { ownerTaps = 0; ownerOpen = true } } })
            if (ownerOpen) OwnerTypeSwitchDialog(store, toast) { ownerOpen = false }
            Spacer(Modifier.height(dp(8)))
            val tt = lastChecked?.let { String.format("%02d:%02d", it.hour, it.minute) }
            val newerPub = lastPublished?.takeIf { pos.update.Update.isNewer(it.versionText, pos.update.Update.currentText()) }
            when {
                updateChecking -> Text("بيدوّر على تحديث…", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                newerPub != null -> Text("في نسخة أحدث: ${newerPub.versionText}" + (if (tt != null) " · اتأكدنا الساعة $tt" else ""), color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                checkFailed -> Text("مقدرناش نتحقق من التحديث" + (if (tt != null) " (آخر محاولة $tt)" else "") + " — اتأكد من النت وجرّب تاني", color = Pal.red, fontSize = fs(16), fontFamily = Body)
                lastPublished != null -> Text("إنت على آخر إصدار ✓ — آخر نسخة منشورة ${lastPublished!!.versionText}" + (if (tt != null) " · اتأكدنا الساعة $tt" else ""), color = Pal.green, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                else -> Text("لسه ما اتأكدنا من التحديث", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                PrimaryBtn(if (updateChecking) "بيدوّر…" else "التحقق عن تحديث", { checkNow(true) }, Modifier.width(dp(220)), height = 56, enabled = !updateChecking)
                if (newerPub != null) PrimaryBtn("حدّث دلوقتي", { updateInfo = newerPub }, Modifier.width(dp(180)), height = 56)
            }
        }
        Spacer(Modifier.height(dp(14)))
        pos.licence.LicenceSettingsCard(store, toast)
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("عن البرنامج", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(10)))
            // الشعار على جنب والدعم على الجنب التاني — الكارت مابيفضلش نصه فاضي
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandMark(76)
                Spacer(Modifier.width(dp(14)))
                Column(Modifier.weight(1f)) {
                    Text(pos.AppInfo.NAME, color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text(pos.AppInfo.SUB, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Text("نسخة ${pos.update.Update.currentText()}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("الدعم والاستفسار", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    // الرقم بيتقري من الشمال لليمين، من غير عزل بيتقلب في النص العربي
                    Text(pos.ltr(pos.AppInfo.PHONE), color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(8)))
                    GhostBtn("واتساب", { openLink("https://wa.me/${pos.AppInfo.PHONE_WA}", toast) }, Modifier.width(dp(170)), height = 52)
                }
            }
            Spacer(Modifier.height(dp(10)))
            Text(pos.AppInfo.MADE_BY, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("تصدير واستيراد (Excel)", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("كل قسم ليه ملف لوحده. التصدير بينزّل اللي في البرنامج، والاستيراد بيرجّع اللي ناقص: بيضيف الجديد بس، ومابيعدّلش ومابيمسحش صفوف موجودة. الإعدادات لوحدها هي اللي بتتغيّر. بيتفتح على أي جهاز فيه Excel ومن غير نت.",
                color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            val sections = listOf(
                "items" to "الأصناف والمخزون",
                "customers" to "العملاء",
                "invoices" to "الفواتير (مع بنودها)",
                "purchases" to "المشتريات",
                "returns" to "المرتجعات",
                "expenses" to "المصروفات",
                "debts" to "سداد الآجل",
                "wastes" to "الهالك والتلف",
                "shifts" to "الورديات",
                "cashtakes" to "سحب الإيراد من الدرج",
                "suppliers" to "الموردين (الدفعات والأرصدة والمرتجعات)",
                "settings" to "الإعدادات (بتقول كل إعداد اتغيّر)"
            )
            var busy by remember { mutableStateOf("") }
            fun exportNow(section: String, pin: String) {
                if (busy.isNotBlank()) return
                busy = section
                Thread {
                    try {
                        val f = pos.data.ExcelExport.saveSection(store, section, pin, me)
                        if (f == null) toast("كود المدير غلط — مفيش ملف اتصدّر")
                        else {
                            toast("اتحفظ: " + f.name)
                            // ما نفتحش مجلد التقارير القديمة من حساب الموظف. نفتح الملف اللي لسه اتصدر بس.
                            try { java.awt.Desktop.getDesktop().open(if (me.maySeeManagerFigures) f.parentFile else f) } catch (_: Throwable) {}
                        }
                    } catch (t: Throwable) { toast("معرفش يصدّر الملف") }
                    busy = ""
                }.start()
            }
            // كل تصدير واستيراد بيعدّي على كود المدير الأول — مفيش ملف بيتكتب ولا بيتقرا قبل كده
            fun askExport(section: String, title: String) {
                if (busy.isNotBlank()) return
                gateAsk = "تصدير $title" to { pin -> exportNow(section, pin) }
            }
            fun importNow(section: String, title: String) {
                if (busy.isNotBlank()) return
                gateAsk = "استيراد $title" to { pin -> gatePin = pin; pickFor = section }
            }
            sections.forEach { (key, title) ->
                Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    if (busy == key) Text("شغال…", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    GhostBtn("تصدير", { askExport(key, title) }, Modifier.width(dp(110)), height = 46)
                    Spacer(Modifier.width(dp(8)))
                    GhostBtn("استيراد", { importNow(key, title) }, Modifier.width(dp(110)), height = 46)
                }
                HLine()
            }
            CsvItemsCard(store, toast)
            Spacer(Modifier.height(dp(10)))
            listOf(
                "stocktake" to "الجرد والتعديلات والتحويلات",
                "offers" to "العروض",
                "attendance" to "الحضور والانصراف",
                "orders" to "طلبات التوريد"
            ).forEach { (key, title) ->
                Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    if (busy == key) Text("شغال…", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    GhostBtn("تصدير", { askExport(key, title) }, Modifier.width(dp(110)), height = 46)
                    Spacer(Modifier.width(dp(110 + 8)))
                }
                HLine()
            }
            Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                Text("التقارير (تصدير بس — بتتحسب من البيانات)", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                GhostBtn("تصدير", { askExport("reports", "التقارير") }, Modifier.width(dp(110)), height = 46)
                Spacer(Modifier.width(dp(110 + 8)))
            }
            HLine()
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                GhostBtn("تصدير الكل في ملف واحد", { askExport("all", "الكل في ملف واحد") }, Modifier.width(dp(280)), height = 50)
                Text("للمحاسب أو للنقل لبرنامج تاني — مش للاستيراد", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(8)))
            Text("الملفات بتتحفظ في مجلد exports جوه مجلد بيانات البرنامج.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(14)))
        BackupCard(store, toast)
        Spacer(Modifier.height(dp(14)))
        LocalBackupsCard(store, toast)
        // إعادة ضبط المحل التجريبي: بيبان بس في محل عليه علامة نسخة التجربة (demo-shop.marker في مجلد المحل).
        // الشرط علامة المحل نفسها، مش متغير بيئة — محل صاحب محل حقيقي مفيش عنده علامة فالزرار مايبانش عنده خالص.
        if (store.isDemoShop()) {
            Spacer(Modifier.height(dp(14)))
            CardBox(Modifier.fillMaxWidth(), border = Pal.red) {
                Text("بيانات المحل التجريبي", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("ده محل تجريبي. الزرار ده بيمسح كل بياناته (أصناف، فواتير، ورديات، عملاء، خزنة) ويبدأ من الأول، وبعدها تختار نوع النشاط تاني فترجع أصناف النوع اللي تختاره. بنحتفظ بملف بالبيانات الحالية جنب المحل قبل المسح.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                GhostBtn("إعادة ضبط بيانات المحل التجريبي", { demoReset = true }, Modifier.width(dp(380)), height = 54)
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text(
                "ملاحظة: الخانات اللي في الصفحة دي بتاعة المحل كله (الشعار، الطباعة، الضريبة، طرق الدفع، الحسابات، النسخ الاحتياطي)، وخانات النشاط بتظهر لنشاطها بس. أي حد بيدخل بحساب مدير يقدر يغيرها، والفواتير القديمة محتفظة بطريقتها زي ما كانت.",
                color = Pal.ink2, fontSize = fs(15), fontFamily = Body
            )
        }
    }

    if (demoReset) WideAlertDialog(width = 620,
        onDismissRequest = { demoReset = false; toast("اتلغى — مفيش حاجة اتمسحت") },
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "إعادة الضبط", onClick = {
                demoReset = false
                val err = store.resetDemoShop()
                toast(err ?: "اتضبط — المحل بقى فاضي، اختار نوع النشاط تاني")
            }) { Text("إعادة الضبط", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = { demoReset = false; toast("اتلغى — مفيش حاجة اتمسحت") }) {
            Text("إلغاء", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink2) } },
        title = { Text("إعادة ضبط المحل التجريبي؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text("كل بيانات المحل التجريبي هتتمسح ويبدأ من الأول. بنحتفظ بملف بالحالي جنب المحل قبل المسح، ومفيش أي أثر على الترخيص.", fontSize = fs(18), fontFamily = Body) }
    )

    gateAsk?.let { (label, action) ->
        var pin by remember(label) { mutableStateOf("") }
        var err by remember(label) { mutableStateOf("") }
        WideAlertDialog(width = 560,
            onDismissRequest = { gateAsk = null; toast("اتلغى — مفيش حاجة اتعملت") },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "كمّل", onClick = {
                    val e = store.managerGate(pin)
                    if (e != null) err = e else { gateAsk = null; action(pin) }
                }) { Text("كمّل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { gateAsk = null; toast("اتلغى — مفيش حاجة اتعملت") }) {
                Text("إلغاء", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink2) } },
            title = { Text(label, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("التصدير والاستيراد بكود مدير.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Text("كود المدير", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.width(dp(220)), height = 58, keyboardNumbers = true, password = true)
                    if (err.isNotBlank()) Text(err + " — مفيش حاجة اتعملت", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            })
    }
    pickFor?.let { section ->
        ImportPickDialog(store, section, onClose = { pickFor = null }, onPicked = { file ->
            pickFor = null
            Thread {
                // لو الملف نسخة كاملة (فيه أكتر من قسم): استرجاع كامل — الإعدادات الأول، وكامل أو مرفوض.
                // ملف قسم واحد بيفضل زي ما هو بالحرف.
                val r = if (pos.data.ExcelImport.isFullBackup(file)) pos.data.ExcelImport.restoreAll(store, file, gatePin)
                        else pos.data.ExcelImport.run(store, section, file, gatePin)
                importResult = r
            }.start()
        })
    }
    importResult?.let { r ->
        ImportReportDialog(store, r, onClose = { importResult = null }, onNewBarcode = { it0 ->
            val nb = store.reissueBarcode(it0.id)
            if (nb != null) labelItem = it0.copy(barcode = nb) to nb else toast("معرفتش أعمل باركود جديد")
        })
    }
    labelItem?.let { (it0, code) ->
        LabelDialog(store, it0.name, it0.salePrice, code, onClose = { labelItem = null }, toast = toast)
    }
    if (showRecovery) NewRecoveryCodeDialog(store) { showRecovery = false }
    if (edit != null || creating) {
        UserDialog(
            canEditApproval = me.role == "manager",
            store = store,
            user = edit,
            onDismiss = { edit = null; creating = false },
            onSaved = { name ->
                edit = null; creating = false
                toast(store.lastWriteError() ?: ("الحساب «$name» اتحفظ"))
            }
        )
    }
    if (updateInfo != null) UpdateDialog(updateInfo!!) { updateInfo = null }
}

@Composable
private fun UserDialog(store: Store, user: User?, canEditApproval: Boolean, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    var name by remember { mutableStateOf(user?.name ?: "") }
    var username by remember { mutableStateOf(user?.username ?: "") }
    var pin by remember { mutableStateOf("") }   // فاضي في التعديل = الكود زي ما هو
    var role by remember { mutableStateOf(user?.role ?: "employee") }
    var pRecv by remember { mutableStateOf(user?.canReceive ?: false) }
    var pSup by remember { mutableStateOf(user?.canSupReturn ?: user?.canReceive ?: false) }
    var pCust by remember { mutableStateOf(user?.canCustReturn ?: true) }
    var pExp by remember { mutableStateOf(user?.canExpense ?: false) }
    var pStk by remember { mutableStateOf(user?.canStocktake ?: false) }
    var apPin by remember { mutableStateOf("") }
    var clearAp by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun save() {
        val n = name.trim()
        if (n.isBlank()) { error = "اكتب الاسم"; return }
        val un = username.trim()
        if (un.isBlank() || un.any { it.isWhitespace() }) { error = "اكتب اسم دخول من غير مسافات"; return }
        if (store.usernameTaken(un, user?.id ?: "")) { error = "اسم الدخول ده مستخدم مع حساب تاني"; return }
        val keepPin = user != null && pin.isBlank()
        if (!keepPin && (pin.length != 4 || pin.any { !it.isDigit() })) { error = if (user == null) "الكود لازم 4 أرقام" else "سيب الكود فاضي لو مش هتغيره، أو اكتب 4 أرقام"; return }
        if (!keepPin && store.pinTaken(pin, user?.id ?: "")) { error = "الكود ده مستخدم مع حساب تاني"; return }
        if (role == "manager" && apPin.isNotBlank()) {
            if (apPin.length != 4) { error = "كود الموافقة لازم 4 أرقام"; return }
            if (store.approvalPinTaken(apPin, user?.id ?: "")) { error = "كود الموافقة ده مستخدم مع حساب تاني"; return }
        }
        if (user != null && user.role == "manager" && role != "manager" && store.managersCount() <= 1) {
            error = "لازم يفضل مدير واحد على الأقل"; return
        }
        val id = user?.id ?: "u-" + UUID.randomUUID().toString().substring(0, 6)
        val apNew = when {
            role != "manager" -> ""
            clearAp -> ""
            apPin.isNotBlank() -> apPin
            else -> user?.approvalPin ?: ""
        }
        store.upsertUser(User(id = id, name = n, role = role, perms = user?.perms ?: if (role == "employee") listOf("invoices") else emptyList(), pin = if (keepPin) user!!.pin else pin, username = un, canReceive = role != "manager" && pRecv, canSupReturn = role != "manager" && pSup, canCustReturn = role == "manager" || pCust, canExpense = role != "manager" && pExp, canStocktake = role != "manager" && pStk, approvalPin = apNew))
        onSaved(n)
    }

    WideAlertDialog(width = 808, 
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = { save() }) {
                Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (user == null) "حساب جديد" else "تعديل الحساب", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(760))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                    Column(Modifier.weight(1f)) {
                        Text("الاسم", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        BigField(name, { name = it; error = "" }, "مثال: محمود", Modifier.fillMaxWidth(), height = 56)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("اسم الدخول (بدون مسافات)", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        BigField(username, { username = it.filter { c -> !c.isWhitespace() }; error = "" }, "مثال: mahmoud", Modifier.fillMaxWidth(), height = 56)
                    }
                }
                Spacer(Modifier.height(dp(14)))
                Text("الكود (4 أرقام)", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); error = "" }, if (user == null) "••••" else "سيبه فاضي لو مش هتغير الكود", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                if (role == "manager" && canEditApproval) {
                    Spacer(Modifier.height(dp(16)))
                    Text("كود موافقة المدير (4 أرقام)", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(apPin, { apPin = it.filter { c -> c.isDigit() }.take(4); clearAp = false; error = "" },
                        if (user?.approvalPin?.isNotBlank() == true && !clearAp) "متسجل — سيبه فاضي" else "فاضي = كود الدخول",
                        Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        Text("لو سيبته فاضي، كود الدخول هو اللي بيتكتب في الموافقات (دفع، مرتجع، استلام).", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                        if (user?.approvalPin?.isNotBlank() == true) Chip(if (clearAp) "✓ رجّع كود الدخول" else "امسح كود الموافقة", clearAp, { clearAp = !clearAp; apPin = ""; error = "" })
                    }
                }
                Spacer(Modifier.height(dp(22)))
                Text("الصلاحية", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    PermCard("مدير", "كل الصلاحيات والتقارير", role == "manager", { role = "manager"; error = "" }, Modifier.weight(1f))
                    PermCard("موظف", "بيع بس، والباقي اللي تفتحهوله", role == "employee", { role = "employee"; error = "" }, Modifier.weight(1f))
                }
                if (role == "employee") {
                    Spacer(Modifier.height(dp(20)))
                    Text("صلاحيات الموظف", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(10)))
                    val cashierOnly = !pRecv && !pSup && pCust && !pExp && !pStk
                    val withStock = pRecv && pSup && pCust && !pExp && !pStk
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        PermCard("كاشير فقط", "بيع ومرتجع عميل", cashierOnly, { pRecv = false; pSup = false; pCust = true; pExp = false; pStk = false }, Modifier.weight(1f))
                        PermCard("كاشير + مخزن", "استلام ومرتجع مورد كمان", withStock, { pRecv = true; pSup = true; pCust = true; pExp = false; pStk = false }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(16)))
                    Text("البيع متاح دايمًا. علّم على الباقي حسب الحاجة (الأسعار بتتاخد تلقائي من الصنف، وكله بيتسجل باسمه):", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        PermCard("استلام بضاعة", "", pRecv, { pRecv = !pRecv }, Modifier.weight(1f))
                        PermCard("مرتجع لمورد", "", pSup, { pSup = !pSup }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        PermCard("مرتجع عميل", "", pCust, { pCust = !pCust }, Modifier.weight(1f))
                        PermCard("مصروف", "", pExp, { pExp = !pExp }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(12)))
                    Text("باقي الصلاحيات (الأسعار، التقارير، الإلغاء، الإعدادات...) من شاشة «الصلاحيات».", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(dp(12)))
                    Text(error, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
        }
    )
}

/** كارت صلاحية كبير: بيتقرأ من بعيد، والمختار ليه حدود وتكة واضحة */
@Composable
private fun PermCard(label: String, hint: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(dp(14)))
            .background(if (selected) Pal.tealSoft else Pal.chipBg)
            .border(BorderStroke(dp(2f), if (selected) Pal.teal else Pal.hair), RoundedCornerShape(dp(14)))
            .clickable { onClick() }
            .padding(horizontal = dp(18), vertical = dp(16)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dp(10))
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (selected) Pal.tealDeep else Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
            if (hint.isNotBlank()) {
                Spacer(Modifier.height(dp(3)))
                Text(hint, color = if (selected) Pal.tealDeep else Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 2)
            }
        }
        if (selected) Text("✓", color = Pal.tealDeep, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}


@Composable
private fun MethodRow(name: String, hint: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = dp(12)).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
            Text(hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Box(
            Modifier.clip(RoundedCornerShape(dp(10)))
                .background(if (on) Pal.tealSoft else Pal.redSoft)
                .border(BorderStroke(dp(1.2f), if (on) Pal.teal else Pal.red), RoundedCornerShape(dp(10)))
                .padding(horizontal = dp(18), vertical = dp(9))
        ) {
            Text(
                if (on) "شغال" else "مقفول",
                color = if (on) Pal.tealDeep else Pal.red,
                fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
            )
        }
    }
}




/** تقرير الاستيراد: اتضاف كام، واتخطى كام، والصفوف اللي فيها مشكلة وليه */
@Composable
fun ImportReportDialog(store: Store, r: pos.data.ImportResult, onClose: () -> Unit, onNewBarcode: (pos.data.Item) -> Unit) {
    val titles = mapOf("items" to "الأصناف", "customers" to "العملاء", "invoices" to "الفواتير", "purchases" to "المشتريات", "returns" to "المرتجعات", "expenses" to "المصروفات", "debts" to "سداد الآجل", "wastes" to "الهالك والتلف", "shifts" to "الورديات", "cashtakes" to "سحب الإيراد", "suppliers" to "الموردين", "settings" to "الإعدادات")
    // جملة واحدة تقول للمحل قاعدة المخزون في القسم ده
    val note = when (r.section) {
        "items" -> "الكميات بتيجي زي ما هي في الملف — الاستيراد بيضيف الناقص بس، ومابيعدّلش ومابيمسحش أي حاجة موجودة."
        "invoices", "purchases", "returns" -> "الفاتورة/العملية بتتسجل برقمها وبندها بس ومابتحركش المخزون — المخزون جه مع ملف الأصناف."
        "customers" -> "العملاء بيتضافوا زي ما هما — الأرصدة بتتحسب من الفواتير اللي عليهم، ومفيش تحصيل بيتسجل هنا."
        "expenses" -> "المصروفات بتتسجل بتواريخها ومابتحركش المخزون — المخزون جه مع ملف الأصناف."
        "debts" -> "السداد بيتسجل بتاريخه وبيخصم من رصيد العميل زي الأصل، ومابيلمسش المخزون."
        "wastes" -> "الهالك بيتسجل بتاريخه وبسببه ومابيتخصمش من المخزون تاني — الخصم حصل وقت ما اتسجل في الأصل."
        "shifts" -> "الورديات بتتسجل بأرقامها وعدّها وفرقها زي الأصل — مابتعيدش حساب الدرج ومابتعملش وردية جديدة."
        "cashtakes" -> "سحب الإيراد بيتسجل بمين وامتى وكام، ومابيتحسبش تاني في الدرج."
        "suppliers" -> "الموردين ودفعاتهم وأرصدتهم ومرتجعاتهم بيتسجلوا زي الأصل — مابيتلمسش المخزون ومابيتحسبش درج."
        "settings" -> "الإعدادات بس اللي مختلفة بتتغيّر، وكل إعداد بيتغيّر مكتوب تحت بالكلام — ومفيش فاتورة ولا مخزون بيتمس."
        // الاسترجاع الكامل بيطبّق الإعدادات الأول، فالسطر القديم («مابيعدّلش») كان بيكذّب التقرير اللي فوقه
        else -> "الأقسام بتتضاف بس، مفيش صف بيتعدّل ومفيش صف بيتمسح. الإعدادات هي الحاجة الوحيدة اللي بتتغيّر، وهي مكتوبة فوق بالكان/بقى."
    }
    // ملف من قسم تاني أو مش مقروء: بنقولها مرفوض، مش تقرير
    val refused = r.added == 0 && r.skipped == 0 && r.issues.size == 1 && r.issues[0].row == 0
    WideAlertDialog(
        width = 720,
        onDismissRequest = onClose,
        containerColor = Pal.sand,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        title = { Text(if (refused) "الاستيراد اترفض" else "تقرير استيراد " + (titles[r.section] ?: r.section), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head, color = if (refused) Pal.red else Pal.ink) },
        text = {
            Column(Modifier.width(dp(672)).heightIn(max = dp(520))) {
                Text("الملف: " + r.file, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                if (refused) {
                    Text(r.issues[0].text, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.padding(vertical = dp(6)))
                    Spacer(Modifier.height(dp(6)))
                    Text("ماتغيرش أي حاجة في بياناتك.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                }
                if (!refused) Row(horizontalArrangement = Arrangement.spacedBy(dp(18))) {
                    Text("اتضاف: ${r.added}", color = Pal.tealDeep, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (r.updated > 0) Text("اتحدّث: ${r.updated}", color = Pal.tealDeep, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("اتخطى (موجود قبل كده): ${r.skipped}", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (r.issues.isNotEmpty()) Text("مشاكل: ${r.issues.size}", color = Pal.red, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                if (refused) { /* المشكلة نفسها اتكتبت فوق */ }
                Spacer(Modifier.height(dp(10)))
                if (r.added == 0 && r.skipped == 0 && r.issues.isEmpty()) {
                    Text("الملف فاضي — مفيش صفوف فيه.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
                if (r.notes.isNotEmpty() && !refused) {
                    Spacer(Modifier.height(dp(6)))
                    Text("إعدادات اتغيّرت:", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(220))) {
                        r.notes.forEach { n ->
                            Text("• $n", color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.padding(vertical = dp(3)))
                        }
                    }
                    Spacer(Modifier.height(dp(6)))
                }
                if (r.issues.isNotEmpty() && !refused) {
                    ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(380))) {
                        r.issues.forEach { iss ->
                            Column(Modifier.fillMaxWidth().padding(vertical = dp(6))) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (iss.row > 0) "صف ${iss.row}: " else "", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(iss.text, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                                    if (iss.itemId.isNotBlank()) {
                                        val it0 = store.db.items.firstOrNull { it.id == iss.itemId }
                                        if (it0 != null) GhostBtn("اطبع باركود جديد", { onNewBarcode(it0) }, Modifier.width(dp(200)), height = 44)
                                    }
                                }
                                HLine()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(dp(8)))
                Text(note, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}


/** اختيار ملف الاستيراد: بيوريك ملفات Excel اللي في مجلد التصدير والتنزيلات، وتقدر تختار من مكان تاني */
@Composable
private fun ImportPickDialog(store: Store, section: String, onClose: () -> Unit, onPicked: (java.io.File) -> Unit) {
    val titles = mapOf("items" to "الأصناف", "customers" to "العملاء", "invoices" to "الفواتير", "purchases" to "المشتريات", "returns" to "المرتجعات", "expenses" to "المصروفات", "debts" to "سداد الآجل", "wastes" to "الهالك والتلف", "shifts" to "الورديات", "cashtakes" to "سحب الإيراد", "suppliers" to "الموردين", "settings" to "الإعدادات")
    val files = remember(section) {
        val dirs = listOf(
            java.io.File(store.dir, "exports"),
            java.io.File(System.getProperty("user.home") ?: ".", "Downloads"),
            java.io.File(System.getProperty("user.home") ?: ".", "Desktop")
        )
        dirs.flatMap { d -> (d.listFiles() ?: emptyArray()).filter { it.isFile && it.name.lowercase().endsWith(".xlsx") } }
            .distinctBy { it.absolutePath }
            .map { f -> f to pos.data.ExcelImport.matchesSection(f, section) }
            // ملفات القسم الأول، وبعدين الباقي
            .sortedWith(compareByDescending<Pair<java.io.File, Boolean?>> { it.second != false }.thenByDescending { it.first.lastModified() })
            .take(40)
    }
    WideAlertDialog(
        width = 760,
        onDismissRequest = onClose,
        containerColor = Pal.sand,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink2) }
        },
        title = { Text("استيراد " + (titles[section] ?: section) + " — اختار الملف", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(712)).heightIn(max = dp(500))) {
                Text("ملفات ${titles[section] ?: section} الأول — والباقي متعَلّم إنه ملف قسم تاني.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                if (files.isEmpty()) {
                    Text("مفيش ملفات Excel في المجلدات دي — استخدم «ملف من مكان تاني».", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
                ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(360))) {
                    files.forEach { (f, ok) ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).clickable { onPicked(f) }.padding(vertical = dp(8), horizontal = dp(10))) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(f.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                if (ok == false) Text("ملف قسم تاني", color = Pal.red, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                            Text(f.parentFile?.absolutePath ?: "", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(8)))
                GhostBtn("ملف من مكان تاني…", {
                    val dlg = java.awt.FileDialog(null as java.awt.Frame?, "اختار ملف Excel", java.awt.FileDialog.LOAD)
                    dlg.filenameFilter = java.io.FilenameFilter { _, n -> n.lowercase().endsWith(".xlsx") }
                    dlg.isVisible = true
                    val d = dlg.directory; val n = dlg.file
                    if (d != null && n != null) onPicked(java.io.File(d, n))
                }, Modifier.width(dp(260)), height = 50)
            }
        }
    )
}

/** فتح رابط (اتصال/واتساب) من غير ما البرنامج يقع لو الجهاز ماعندهوش برنامج للروابط */
private fun openLink(url: String, toast: (String) -> Unit) {
    try {
        if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE))
            java.awt.Desktop.getDesktop().browse(java.net.URI(url))
        else toast("افتح الرابط من المتصفح: $url")
    } catch (_: Throwable) { toast("مقدرتش أفتح الرابط") }
}

/** طابعة البوفيه: بلايستيشن بس — طابعة تانية غير طابعة الكاشير، بمفتاح تشغيل لوحدها */
@Composable
private fun BuffetPrinterCard(store: Store, toast: (String) -> Unit) {
    val s = store.db.settings
    CardBox(Modifier.fillMaxWidth()) {
        Text("طابعة البوفيه (بلايستيشن)", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(4)))
        Text(
            "الأوردر بيتاخد على الكاشير، والورقة بتروح البوفيه فيها رقم الروم والأصناف والكميات — من غير أسعار ولا إجمالي. لو المفتاح مقفول، مفيش أي ورقة بتطلع ومفيش أي تغيير في الشغل.",
            color = Pal.ink2, fontSize = fs(15), fontFamily = Body
        )
        Spacer(Modifier.height(dp(8)))
        MethodRow("مفتاح طابعة البوفيه", if (s.buffetOn) "شغالة — الورق بيطلع على الطابعة دي" else "مقفولة — مفيش أي ورقة بوفيه", s.buffetOn) { store.updateSettings { it.copy(buffetOn = !it.buffetOn) } }
        if (s.buffetOn) {
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                Chip("درايفر ويندوز", s.buffetMode == "driver", { store.updateSettings { it.copy(buffetMode = "driver") } })
                Chip("شبكة IP:9100", s.buffetMode == "net", { store.updateSettings { it.copy(buffetMode = "net") } })
                Chip("منفذ COM", s.buffetMode == "com", { store.updateSettings { it.copy(buffetMode = "com") } })
            }
            Spacer(Modifier.height(dp(8)))
            if (s.buffetMode == "driver") {
                var bName by remember { mutableStateOf(s.buffetName) }
                BigField(bName, { bName = it.take(60); store.updateSettings { st -> st.copy(buffetName = bName.trim()) } }, "اسم طابعة البوفيه في ويندوز (فاضي = الافتراضية)", Modifier.width(dp(460)), height = 54)
                Spacer(Modifier.height(dp(6)))
                Text("سيبها فاضية لو طابعة البوفيه هي الافتراضية في ويندوز. الاسم لازم يطابق اللي في Devices and Printers بالحرف.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            if (s.buffetMode == "net") {
                var bHost by remember { mutableStateOf(s.buffetHost) }
                BigField(bHost, { bHost = it.take(40); store.updateSettings { st -> st.copy(buffetHost = bHost.trim()) } }, "IP طابعة البوفيه (مثل 192.168.1.51)", Modifier.width(dp(320)), height = 54)
            }
            if (s.buffetMode == "com") {
                var bCom by remember { mutableStateOf(s.buffetCom) }
                BigField(bCom, { bCom = it.take(12); store.updateSettings { st -> st.copy(buffetCom = bCom.trim()) } }, "منفذ طابعة البوفيه (مثل COM2)", Modifier.width(dp(260)), height = 54)
            }
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                GhostBtn("اطبع ورقة تجربة", {
                    Thread {
                        val err = pos.print.Buffet.print(
                            pos.print.Buffet.render(s.shopName, "3", "جهاز 1", listOf(pos.print.Buffet.Line("شاي", 2), pos.print.Buffet.Line("قهوة", 1)), "new", paperMm = s.buffetPaperMm), s
                        )
                        toast(err ?: "اتبعتت ورقة تجربة للطابعة")
                    }.start()
                }, Modifier.width(dp(220)), height = 50)
                Chip("ورق ٥٨ مم", s.buffetPaperMm == 58, { store.updateSettings { it.copy(buffetPaperMm = 58) } })
                Chip("ورق ٨٠ مم", s.buffetPaperMm == 80, { store.updateSettings { it.copy(buffetPaperMm = 80) } })
            }
        }
    }
}
