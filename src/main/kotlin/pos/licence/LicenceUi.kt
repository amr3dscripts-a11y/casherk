package pos.licence

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pos.AppInfo
import pos.data.Store
import pos.ui.BigField
import pos.ui.Body
import pos.ui.Head
import pos.ui.KeyBtn
import pos.ui.Pal
import pos.ui.dp
import pos.ui.fs
import pos.ltr

/**
 * شاشة التفعيل وشريط الترخيص.
 * مفيش أي حالة بتخفي أو بتمسح بيانات: جهاز فيه بيانات ومفعلش ولا مرة بيفضل شغال بالكامل،
 * والقفل (قراءة فقط) بييجي من السيرفر أو من انتهاء مدة ترخيص اتفعّل فعلًا.
 */
object LicenceFlow {

    private fun errFor(field: String): String = when (field) {
        "bad_email" -> "الإيميل مش صح. اكتب إيميل حساب جوجل اللي المحل هيتفعّل بيه."
        "bad_name" -> "اسم المحل مش صح. اكتب اسم المحل."
        "bad_fingerprint" -> "بيانات الجهاز مش مقروءة. اقفل البرنامج وافتحه تاني."
        else -> "البيانات مش مظبوطة."
    }

    /** طلب تفعيل. بيرجع "" لو الطلب مشي، أو رسالة للمستخدم */
    suspend fun request(store: Store, name: String, email: String): String = withContext(Dispatchers.IO) {
        val n = name.trim(); val e = email.trim().lowercase()
        if (n.length < 2) return@withContext "اكتب اسم المحل الأول."
        if (!e.contains('@') || e.length < 5) return@withContext "اكتب إيميل صح (زي name@gmail.com)."
        Licence.setShop(n, e)
        when (val r = LicenceNet.activate(e, n, Licence.fingerprint(), AppInfo.VERSION)) {
            is LicenceNet.Activate.Pending -> { Licence.setPending(r.requestId); "" }
            is LicenceNet.Activate.AlreadyActive -> refresh(store)
            is LicenceNet.Activate.BadField -> errFor(r.field)
            LicenceNet.Activate.RateLimited -> "محاولات كتير في وقت قصير. استنى دقيقة وجرّب تاني."
            is LicenceNet.Activate.Failed -> "مفيش اتصال بالسيرفر (${r.why}). الترخيص اللي معاك زي ما هو، وجرّب تاني."
        }
    }

    /** قراءة/تجديد الترخيص. بيرجع "" لو الحالة اتحدّثت، أو رسالة */
    suspend fun refresh(store: Store): String = withContext(Dispatchers.IO) {
        val e = Licence.email(); val f = Licence.fingerprint()
        if (e.isBlank() || f.isBlank()) return@withContext "محتاج اسم المحل والإيميل الأول."
        val res = LicenceNet.fetch(e, f)
        Licence.noteCheck()
        when (res) {
            is LicenceNet.Fetch.Ok -> {
                val p = Licence.verifyToken(res.token)
                if (p == null) {
                    Licence.setServerPhase(LicPhase.INVALID)
                    "التوكن اللي وصل مش سليم أو مش بتاع الجهاز ده."
                } else {
                    Licence.acceptToken(res.token, p) { store.markLicenceActivated() }
                    Licence.clearError(); ""
                }
            }
            is LicenceNet.Fetch.Refused -> when (res.reason) {
                "pending" -> { Licence.setPending(Licence.state.requestId); "" }
                "revoked" -> { Licence.setServerPhase(LicPhase.REVOKED); "الترخيص موقوف من الإدارة." }
                "expired" -> { Licence.setServerPhase(LicPhase.EXPIRED); "انتهى الترخيص — محتاج تجديد." }
                else -> {
                    Licence.evaluate(hasData = !store.needsSetup)
                    "مفيش ترخيص على السيرفر للجهاز ده. ابعته للمدير."
                }
            }
            is LicenceNet.Fetch.BadField -> errFor(res.field)
            is LicenceNet.Fetch.Failed -> "مفيش اتصال بالسيرفر (${res.why})."
        }
    }
}

/** شاشة التفعيل الكاملة — بتظهر بس لجهاز جديد مفيش فيه بيانات */
@Composable
fun LicenceSetupScreen(store: Store, onDone: () -> Unit) {
    // الشاشة بتفتح = نعيد حساب الحالة، عشان الأرقام المعروضة ماتكونش قديمة
    LaunchedEffect(Unit) { Licence.evaluate(hasData = !store.needsSetup) }
    var name by remember { mutableStateOf(Licence.name().ifBlank { store.db.settings.shopName }) }
    var email by remember { mutableStateOf(Licence.email()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var formOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val phase = Licence.phase

    val escFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { try { escFocus.requestFocus() } catch (_: Throwable) {} }
    Box(
        Modifier.fillMaxSize().background(Pal.sand)
            .focusRequester(escFocus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Escape) { onDone(); true } else false
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.width(dp(620)).clip(RoundedCornerShape(dp(22))).background(Pal.white)
                .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(22)))
                .padding(dp(28))
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("تفعيل ${AppInfo.NAME}", color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(dp(10)))
                // مخرج واضح: ترجع للبيع من غير ما تقفل البرنامج — ومفيش أي تغيير في منطق الترخيص
                Box(
                    Modifier.clip(RoundedCornerShape(dp(12))).background(Pal.chipBg)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(12)))
                        .clickable { onDone() }.padding(horizontal = dp(14), vertical = dp(9))
                ) { Text("رجوع للبيع", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false) }
            }
            Spacer(Modifier.height(dp(6)))
            Text(
                if (phase == LicPhase.PENDING) "طلب التفعيل وصل، بانتظار الموافقة. مفيش حاجة بتضيع لو قفلت وفتحت تاني."
                else "اكتب اسم المحل وإيميل حساب جوجل اللي هيتفعّل بيه، وابعت الطلب. الموافقة بتوصل للمدير.",
                color = Pal.ink2, fontSize = fs(17), fontFamily = Body
            )
            Spacer(Modifier.height(dp(18)))

            if (phase == LicPhase.PENDING) {
                // رقم الطلب من رد السيرفر. لو مفيش رقم مش بنطبع شرطة — السطر بيتشال خالص.
                if (Licence.pendingId.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("رقم الطلب: ", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Text(pos.ltr(Licence.pendingId), color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                } else {
                    Text("مستني الموافقة. هيتأكد لوحده أول ما تدوس «تحقق مرة أخرى».", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
                Spacer(Modifier.height(dp(16)))
                LicencePrimaryBtn(if (busy) "بيتحقق..." else "تحقق مرة أخرى", !busy) {
                    busy = true; msg = ""
                    scope.launch { msg = LicenceFlow.refresh(store); busy = false; if (Licence.phase != LicPhase.PENDING && Licence.phase != LicPhase.SETUP) onDone() }
                }
            } else {
                Text("اسم المحل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(name, { name = it }, "اسم المحل زي ما هو على اللافتة", Modifier.fillMaxWidth(), height = 60)
                Spacer(Modifier.height(dp(14)))
                Text("إيميل حساب جوجل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(email, { email = it }, "name@gmail.com", Modifier.fillMaxWidth(), height = 60)
                Spacer(Modifier.height(dp(18)))
                LicencePrimaryBtn(if (busy) "بيبعت..." else "اطلب تفعيل", !busy) {
                    busy = true; msg = ""
                    scope.launch { msg = LicenceFlow.request(store, name, email); busy = false; if (Licence.phase != LicPhase.SETUP) onDone() }
                }
            }

            val line = msg.ifBlank { Licence.lastError }
            if (line.isNotBlank()) {
                Spacer(Modifier.height(dp(14)))
                Text(line, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            Spacer(Modifier.height(dp(12)))
            Text("الدعم: " + ltr(AppInfo.PHONE), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
    }
}

/** شريط فوق الشاشة: حالة الترخيص + زرار التفعيل/التجديد. مابيغطيش حاجة ومابيمنعش الشغل إلا في القراءة فقط */
@Composable
fun LicenceBanner(phase: LicPhase, onOpen: () -> Unit, scale: Float = 1f) {
    val text: String
    val fg: androidx.compose.ui.graphics.Color
    val bg: androidx.compose.ui.graphics.Color
    when (phase) {
        LicPhase.TRIAL -> {
            val st0 = Licence.state.trialStart
            val left = if (st0 > 0) ((st0 + Licence.TRIAL_DAYS * 86400L - System.currentTimeMillis() / 1000) / 86400L).coerceAtLeast(0) else Licence.TRIAL_DAYS.toLong()
            text = "نسخة غير مفعّلة — فاضل $left يوم في التجربة. فعّلها من شاشة الترخيص عشان تفضل شغالة بعد كده."
            fg = Pal.accentDeep; bg = Pal.chipBg
        }
        LicPhase.SETUP -> { text = "لسه متفعلتش — كمّل تجهيز المحل عادي، وتقدر تفعّلها في أي وقت."; fg = Pal.accentDeep; bg = Pal.chipBg }
        LicPhase.GRACE -> { text = "انتهى ترخيص ${AppInfo.NAME} — النظام شغال، جدّد خلال ${daysLeft()} يوم."; fg = Pal.accentDeep; bg = Pal.chipBg }
        LicPhase.PENDING -> { text = "طلب التفعيل وصل، بانتظار الموافقة."; fg = Pal.accentDeep; bg = Pal.chipBg }
        LicPhase.READ_ONLY -> { text = Licence.blockReason() + " التقارير والطباعة والتصدير شغالين."; fg = Pal.red; bg = Pal.redSoft }
        LicPhase.EXPIRED -> { text = "انتهى الترخيص — جدّد للرجوع للعمل. القراءة والتصدير شغالين."; fg = Pal.red; bg = Pal.redSoft }
        LicPhase.REVOKED -> { text = "الترخيص موقوف من الإدارة. للدعم: ${AppInfo.PHONE}"; fg = Pal.red; bg = Pal.redSoft }
        LicPhase.INVALID -> { text = "مشكلة في الترخيص — اضغط تجديد. بياناتك زي ما هي."; fg = Pal.red; bg = Pal.redSoft }
        else -> { text = ""; fg = Pal.ink2; bg = Pal.chipBg }
    }
    if (text.isBlank()) return
    // فوق ١٫١ الشريط سطر واحد بس — مفيش بلوك بياخد ١٠٠ بكسل من شاشة ضيقة
    val compactBanner = scale > 1.1f
    Row(
        Modifier.fillMaxWidth().background(bg).padding(horizontal = dp(if (compactBanner) 10 else 16), vertical = dp(if (compactBanner) 3 else 8)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = fg, fontSize = fs(if (compactBanner) 12 else 15), fontWeight = FontWeight.Bold, fontFamily = Body,
            maxLines = if (compactBanner) 1 else Int.MAX_VALUE, softWrap = !compactBanner,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(dp(10)))
        // الزرار بياخد عرض كلمته بدل عرض ثابت — «تجديد / تفعيل» كان بيتقص على التكبير العالي
        KeyBtn("تجديد / تفعيل", "", onOpen, Modifier.height(dp(if (compactBanner) 30 else 38)), height = if (compactBanner) 30 else 38)
    }
}

/** فاضل كام يوم في المهلة — للعرض بس */
fun daysLeft(): Int {
    val exp = Licence.expiresAt()
    val g = Licence.state.graceDays.coerceAtLeast(0)
    if (exp <= 0L) return g
    val end = exp + g * 86400L
    val left = ((end - System.currentTimeMillis() / 1000) / 86400L).toInt()
    return left.coerceAtLeast(0)
}

/** الزر الأساسي في شاشة التفعيل: برتقالي واضح زي زر الدخول */
@Composable
fun LicencePrimaryBtn(text: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(dp(13))
    Box(
        Modifier.fillMaxWidth().height(dp(60)).clip(shape)
            .background(if (enabled) Pal.accent else Pal.chipBg)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Pal.onPrimary else Pal.ink2, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

/** سطر بيانات للقراءة بس — الترخيص الشغال مابيعرضش خانة قابلة للتعديل */
@Composable
private fun ReadLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(3)))
        Text(value.ifBlank { "—" }, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
    Spacer(Modifier.height(dp(8)))
}

/** كارت الترخيص في الإعدادات: الحالة بالعربي، تاريخ الانتهاء، والفاضل، وزرار تجديد/تحقق */
@Composable
fun LicenceSettingsCard(store: Store, toast: (String) -> Unit) {
    var name by remember { mutableStateOf(Licence.name().ifBlank { store.db.settings.shopName }) }
    var email by remember { mutableStateOf(Licence.email()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var formOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val phase = Licence.phase
    val active = phase == LicPhase.ACTIVE
    val exp = Licence.expiresAt()
    val stateText = when (phase) {
        LicPhase.ACTIVE -> "مفعّل وساري"
        LicPhase.GRACE -> "مهلة تجديد — فاضل ${daysLeft()} يوم"
        LicPhase.TRIAL -> "غير مفعّل — النسخة شغالة بالكامل"
        LicPhase.PENDING -> "مستني موافقة الإدارة"
        LicPhase.CLOCK -> "ساعة الجهاز غلط — قراءة فقط لحد ما تتظبط"
        LicPhase.READ_ONLY -> "موقوف — قراءة فقط"
        LicPhase.EXPIRED -> "انتهى الترخيص — محتاج تجديد"
        LicPhase.REVOKED -> "موقوف من الإدارة"
        LicPhase.INVALID -> "مشكلة في الترخيص"
        LicPhase.SETUP -> "لسه ما اتفعّلش"
    }
    val stateColor = when (phase) {
        LicPhase.ACTIVE -> Pal.green
        LicPhase.TRIAL, LicPhase.GRACE, LicPhase.PENDING -> Pal.accentDeep
        else -> Pal.red
    }
    pos.ui.CardBox(Modifier.fillMaxWidth()) {
        Text("ترخيص البرنامج", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(8)))
        Text(stateText, color = stateColor, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
        if (exp > 0L) {
            val d = java.time.Instant.ofEpochSecond(exp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val left = ((exp - System.currentTimeMillis() / 1000) / 86400L).toInt()
            Text(
                "ساري لحد ${d.year}/${String.format("%02d", d.monthValue)}/${String.format("%02d", d.dayOfMonth)}" +
                    (if (left >= 0) " — فاضل $left يوم" else " — انتهى"),
                color = Pal.ink2, fontSize = fs(16), fontFamily = Body
            )
        }
        Spacer(Modifier.height(dp(10)))
        // الترخيص الشغال: بياناته للقراءة بس. مفيش خانة قابلة للتعديل وهي شغالة، والفورم بيظهر بس لما يطلب
        if (active && !formOpen) {
            ReadLine("اسم المحل", name)
            ReadLine("إيميل حساب جوجل", email)
        } else {
            Text("اسم المحل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(5)))
            BigField(name, { name = it }, "اسم المحل زي ما هو على اللافتة", Modifier.fillMaxWidth(), height = 54)
            Spacer(Modifier.height(dp(10)))
            Text("إيميل حساب جوجل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(5)))
            BigField(email, { email = it }, "name@gmail.com", Modifier.fillMaxWidth(), height = 54)
        }
        Spacer(Modifier.height(dp(12)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            if (active && !formOpen) {
                pos.ui.PrimaryBtn(if (busy) "بيتحقق…" else "تجديد / تحقق", {
                    if (!busy) { busy = true; msg = ""; scope.launch {
                        msg = LicenceFlow.refresh(store); busy = false; toast(msg.ifBlank { "اتأكدنا من الترخيص" })
                    } }
                }, Modifier.width(dp(220)), height = 54, enabled = !busy)
                pos.ui.GhostBtn("طلب تفعيل", { formOpen = true }, Modifier.width(dp(190)), height = 54)
            } else {
                pos.ui.PrimaryBtn(if (busy) "بيتحقق…" else "تجديد / تحقق", {
                    if (!busy) { busy = true; msg = ""; scope.launch {
                        msg = if (email.isBlank()) "اكتب الإيميل الأول." else LicenceFlow.refresh(store)
                        busy = false; toast(msg.ifBlank { "اتأكدنا من الترخيص" })
                    } }
                }, Modifier.width(dp(220)), height = 54, enabled = !busy)
                pos.ui.PrimaryBtn(if (busy) "بيبعت…" else "طلب تفعيل", {
                    if (!busy) { busy = true; msg = ""; scope.launch {
                        msg = LicenceFlow.request(store, name, email); busy = false
                        toast(msg.ifBlank { "طلب التفعيل اتبعت" })
                    } }
                }, Modifier.width(dp(190)), height = 54, enabled = !busy)
                if (active) pos.ui.GhostBtn("إغلاق", { formOpen = false }, Modifier.width(dp(130)), height = 54)
            }
        }
        if (msg.isNotBlank()) {
            Spacer(Modifier.height(dp(10)))
            Text(msg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
    }
}
