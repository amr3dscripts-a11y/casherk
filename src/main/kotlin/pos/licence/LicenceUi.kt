package pos.licence

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
    var name by remember { mutableStateOf(Licence.name().ifBlank { store.db.settings.shopName }) }
    var email by remember { mutableStateOf(Licence.email()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val phase = Licence.phase

    Box(Modifier.fillMaxSize().background(Pal.sand), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(dp(620)).clip(RoundedCornerShape(dp(22))).background(Pal.white)
                .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(22)))
                .padding(dp(28))
        ) {
            Text("تفعيل ${AppInfo.NAME}", color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text(
                if (phase == LicPhase.PENDING) "طلب التفعيل وصل، بانتظار الموافقة. مفيش حاجة بتضيع لو قفلت وفتحت تاني."
                else "اكتب اسم المحل وإيميل حساب جوجل اللي هيتفعّل بيه، وابعت الطلب. الموافقة بتوصل للمدير.",
                color = Pal.ink2, fontSize = fs(17), fontFamily = Body
            )
            Spacer(Modifier.height(dp(18)))

            if (phase == LicPhase.PENDING) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("رقم الطلب: ", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Text(Licence.pendingId.ifBlank { "—" }, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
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
fun LicenceBanner(phase: LicPhase, onOpen: () -> Unit) {
    val text: String
    val fg: androidx.compose.ui.graphics.Color
    val bg: androidx.compose.ui.graphics.Color
    when (phase) {
        LicPhase.TRIAL -> { text = "نسخة غير مفعّلة — شغالة بالكامل. فعّلها عشان تفضل معاك على طول."; fg = Pal.accentDeep; bg = Pal.chipBg }
        LicPhase.GRACE -> { text = "انتهى ترخيص ${AppInfo.NAME} — النظام شغال، جدّد خلال ${daysLeft()} يوم."; fg = Pal.accentDeep; bg = Pal.chipBg }
        LicPhase.PENDING -> { text = "طلب التفعيل وصل، بانتظار الموافقة."; fg = Pal.accentDeep; bg = Pal.chipBg }
        LicPhase.READ_ONLY -> { text = "الترخيص موقوف — النظام للقراءة فقط. التقارير والطباعة والتصدير شغالين."; fg = Pal.red; bg = Pal.redSoft }
        LicPhase.EXPIRED -> { text = "انتهى الترخيص — جدّد للرجوع للعمل. القراءة والتصدير شغالين."; fg = Pal.red; bg = Pal.redSoft }
        LicPhase.REVOKED -> { text = "الترخيص موقوف من الإدارة. للدعم: ${AppInfo.PHONE}"; fg = Pal.red; bg = Pal.redSoft }
        LicPhase.INVALID -> { text = "مشكلة في الترخيص — اضغط تجديد. بياناتك زي ما هي."; fg = Pal.red; bg = Pal.redSoft }
        else -> { text = ""; fg = Pal.ink2; bg = Pal.chipBg }
    }
    if (text.isBlank()) return
    Row(
        Modifier.fillMaxWidth().background(bg).padding(horizontal = dp(16), vertical = dp(8)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = fg, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(dp(10)))
        KeyBtn("تجديد / تفعيل", "", onOpen, Modifier.width(dp(170)), height = 38)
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
