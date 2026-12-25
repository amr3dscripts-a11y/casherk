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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pos.data.Recovery
import pos.data.Store
import pos.data.SupportRecovery
import pos.print.RecoveryCard
import java.net.URLEncoder

/**
 * الكود الاحتياطي (اختياري) بيتعرض **مرة واحدة** وقت ما المدير يطلبه من الإعدادات.
 * مفيش نسخة نصية بتتحفظ على القرص — الهاش بس.
 */
@Composable
fun RecoveryCodeDialog(store: Store, code: String, onClose: () -> Unit) {
    var msg by remember { mutableStateOf("") }
    val pretty = remember(code) { Recovery.pretty(code) }
    val device = remember { pos.licence.Licence.fingerprint().take(8) }
    val img = remember(code) {
        RecoveryCard.card(pretty, store.db.settings.shopName, device, pos.data.nowStamp().take(16).replace('T', ' '))
    }
    WideAlertDialog(width = 660,
        onDismissRequest = {},
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظت الكود", onClick = onClose) {
                Text("حفظت الكود", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = {},
        title = { Text("كود احتياطي — بيشتغل من غير نت", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(600)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("ده كود احتياطي لو النت قطع. لو مامعاكش ورق، كلّم الدعم وهما يدوك كود على التليفون.",
                    color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(Pal.chipBg)
                        .border(dp(1.5f), Pal.hair, RoundedCornerShape(dp(14))).padding(vertical = dp(16)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(pretty, color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                Text("الكود ده بيشتغل على الجهاز ده بس، وبيتبدّل بعد أول استخدام. لو ضاع: كلّم الدعم.",
                    color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    GhostBtn("حفظ كصورة", {
                        val f = RecoveryCard.save(img, java.io.File(System.getProperty("user.home") ?: "."))
                        msg = if (f != null) "اتحفظت صورة: ${f.absolutePath}" else "مقدرتش أحفظ الصورة — اكتب الكود على ورق"
                    }, Modifier.weight(1f), height = 52)
                    GhostBtn("طباعة", {
                        val err = pos.print.Printers.print(img, store.db.settings)
                        msg = if (err == null) "اتبعتت للطابعة" else "الطباعة: $err"
                    }, Modifier.weight(1f), height = 52)
                }
                if (msg.isNotBlank()) Text(msg, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
        })
}

/**
 * «نسيت الرقم السري» — المسار الأساسي: رقم الجهاز يتبعت للدعم على واتساب، والدعم يدّي كود ٨ حروف
 * بيتحقق منه على السيرفر. وفيه مسار تاني اختياري لو المدير طلّع كود احتياطي على ورق.
 * كل محاولة فاشلة بتتسجل على القرص، و٥ غلط = قفل ١٥ دقيقة.
 */
@Composable
fun ForgotPinDialog(store: Store, onClose: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(1) }
    var paper by remember { mutableStateOf(false) }   // false = كود الدعم (السيرفر)، true = كود احتياطي على ورق
    var busy by remember { mutableStateOf(false) }
    // القفل محفوظ على القرص: ٥ محاولات غلط = ١٥ دقيقة، وبيتصفّر بمحاولة ناجحة
    var lockLeft by remember { mutableStateOf(store.recoveryLockLeftSec()) }
    val scope = rememberCoroutineScope()
    val fingerprint = remember { pos.licence.Licence.fingerprint() }
    val deviceNo = remember { Recovery.deviceNo(fingerprint) }
    LaunchedEffect(Unit) { while (true) { delay(1000); lockLeft = store.recoveryLockLeftSec() } }

    fun lockedMsg(left: Long) = "٥ محاولات غلط — الاسترجاع مقفول ١٥ دقيقة. جرّب بعد " + ((left + 59) / 60) + " دقيقة."

    fun ok() { store.resetRecoveryFails(); lockLeft = 0; step = 2; err = "" }

    fun fail(msg: String) {
        val fails = store.noteRecoveryFail()
        store.logRecovery("wrong code attempt #$fails" + if (paper) " (paper)" else " (support)")
        val left = store.recoveryLockLeftSec()
        lockLeft = left
        err = if (left > 0) lockedMsg(left) else msg
    }

    fun sendSupport() {
        if (lockLeft > 0) { err = lockedMsg(lockLeft); return }
        if (!SupportRecovery.looksRight(code)) { err = "الكود ٨ حروف — زي ABCD-EFGH"; return }
        err = ""; busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { SupportRecovery.redeem(fingerprint, code) }
            busy = false
            when (r) {
                SupportRecovery.Result.OK -> { store.logRecovery("support code accepted"); ok() }
                SupportRecovery.Result.INVALID -> fail("الكود مش صح أو انتهى.")
                SupportRecovery.Result.RATE_LIMITED -> { store.logRecovery("support rate_limited"); err = "استنى دقيقة وجرب تاني." }
                SupportRecovery.Result.OFFLINE -> { store.logRecovery("support offline"); err = "مفيش اتصال — اطلب من الدعم كود بديل." }
            }
        }
    }

    fun checkPaper() {
        if (lockLeft > 0) { err = lockedMsg(lockLeft); return }
        val stored = store.recHash()
        val dev = store.recDevice()
        when {
            stored.isBlank() -> { err = "مفيش كود احتياطي على الجهاز ده — اطلب من الدعم كود."; store.logRecovery("no paper code") }
            dev.isNotBlank() && dev != fingerprint -> { err = "الكود ده مش بتاع الجهاز ده."; store.logRecovery("paper wrong device") }
            !Recovery.verify(code, stored) -> fail("الكود مش صح أو انتهى.")
            else -> { store.logRecovery("paper code accepted"); ok() }
        }
    }

    fun savePin() {
        err = when {
            pin.length != 4 -> "كود الدخول لازم ٤ أرقام"
            pin != pin2 -> "الكودين مش زي بعض"
            else -> ""
        }
        if (err.isNotBlank()) return
        if (!store.setManagerPin(pin)) { err = "مفيش حساب مدير على الجهاز ده."; return }
        store.logRecovery("pin changed by " + if (paper) "paper code" else "support code")
        onClose()
    }

    WideAlertDialog(width = 620,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = if (step == 1) "تحقق" else "حفظ", onClick = {
                if (step == 1) { if (!busy) { if (paper) checkPaper() else sendSupport() } } else savePin()
            }) {
                Text(if (step == 1) (if (busy) "بيتحقق…" else "تحقق") else "احفظ الكود الجديد",
                    fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body,
                    color = if (lockLeft > 0 || busy) Pal.ink2 else Pal.tealDeep)
            }
        },
        dismissButton = {
            TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) }
        },
        title = { Text(if (step == 1) "نسيت الرقم السري" else "كود دخول جديد للمدير", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(7))) {
                if (step == 1 && !paper) {
                    Text("رقم جهازك", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Box(
                        Modifier.clip(RoundedCornerShape(dp(12))).background(Pal.chipBg)
                            .border(dp(1.5f), Pal.hair, RoundedCornerShape(dp(12))).padding(horizontal = dp(24), vertical = dp(6))
                    ) { Text(deviceNo, color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head) }
                    Text("الدعم هيعرف جهازك من الرقم ده.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    GhostBtn("ابعته للدعم على واتساب", {
                        val msg = "محتاج كود استرجاع — Odycash\nاسم المحل: " + store.db.settings.shopName + "\nرقم الجهاز: " + deviceNo
                        try {
                            java.awt.Desktop.getDesktop().browse(java.net.URI("https://wa.me/" + pos.AppInfo.PHONE_WA + "?text=" + URLEncoder.encode(msg, "UTF-8")))
                        } catch (_: Throwable) { err = "معرفتش أفتح واتساب — الرقم اللي فوق ابعته للدعم بنفسك" }
                    }, Modifier.fillMaxWidth(), height = 48)
                    Text("كود الدعم", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(9); err = "" },
                        "الكود اللي الدعم قاله لك — ABCD-EFGH", Modifier.fillMaxWidth(), height = 54)
                    if (lockLeft > 0) Text("الاسترجاع مقفول — فاضل " + ((lockLeft + 59) / 60) + " دقيقة.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    TextButton(tip = "عندي كود احتياطي", onClick = { paper = true; code = ""; err = "" }) {
                        Text("مش معايا نت — عندي كود احتياطي على ورق", color = Pal.tealDeep, fontSize = fs(15), fontFamily = Body)
                    }
                } else if (step == 1) {
                    Text("اكتب الكود الاحتياطي اللي طبعته من الإعدادات (١٢ حرف). الكود بيشتغل على الجهاز ده بس.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    BigField(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(15); err = "" },
                        "الكود اللي على الورقة — ABC-DEF-GHI-JKL", Modifier.fillMaxWidth(), height = 62)
                    if (lockLeft > 0) Text("الاسترجاع مقفول — فاضل " + ((lockLeft + 59) / 60) + " دقيقة.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    TextButton(tip = "كود الدعم", onClick = { paper = false; code = ""; err = "" }) {
                        Text("أرجع لرقم الجهاز وكود الدعم", color = Pal.tealDeep, fontSize = fs(15), fontFamily = Body)
                    }
                } else {
                    Text("اكتب كود الدخول الجديد (٤ أرقام) مرتين.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true, password = true)
                    BigField(pin2, { v -> pin2 = v.filter { it.isDigit() }.take(4); err = "" }, "نفس الكود تاني", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true, password = true)
                }
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}

/** إصدار كود احتياطي جديد من الإعدادات — بكود المدير الحالي. اختياري تمامًا. */
@Composable
fun NewRecoveryCodeDialog(store: Store, onClose: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var fresh by remember { mutableStateOf("") }
    if (fresh.isNotBlank()) {
        RecoveryCodeDialog(store, fresh) { fresh = ""; onClose() }
        return
    }
    WideAlertDialog(width = 560,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "كود جديد", onClick = {
                val e = store.managerGate(pin)
                if (e != null) { err = e; store.logRecovery("regen denied") }
                else { store.logRecovery("paper code regenerated"); fresh = store.issueRecoveryCode(pos.licence.Licence.fingerprint()) }
            }) { Text("كود جديد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("كود احتياطي على ورق", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("اختياري: لو حابب يبقى عندك مسار من غير نت. لو نسيته، كلّم الدعم وهما يدوك كود على التليفون.",
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Text("الكود الجديد بيتعرض مرة واحدة — احفظه أو اطبعه في الحال. الكود القديم هيتلغي.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Text("كود المدير الحالي", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.width(dp(220)), height = 58, keyboardNumbers = true, password = true)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
