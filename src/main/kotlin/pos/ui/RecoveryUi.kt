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
import kotlinx.coroutines.delay
import pos.data.Recovery
import pos.data.Store
import pos.print.RecoveryCard

/**
 * كود الاسترجاع بيتعرض **مرة واحدة**: وقت إنشاء المحل، أو بعد ما المدير يبدّله من الإعدادات،
 * أو بعد ما الكود يتحقق ويتبدّل. مفيش نسخة نصية بتتحفظ على القرص — الهاش بس.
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
        title = { Text("كود الاسترجاع — يظهر مرة واحدة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(600)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("احفظ الكود ده — ده اللي هيرجّعلك كود الدخول لو نسيته.",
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
 * «نسيت الرقم السري» لصاحب المحل: كود الاسترجاع → كود دخول جديد → كود استرجاع جديد يتعرض مرة واحدة.
 * كل محاولة فاشلة بتتسجل على القرص، وبعد ٣ محاولات فيه انتظار ٨ ثواني (مفيش قفل دائم — ده صاحب المحل).
 */
@Composable
fun ForgotPinDialog(store: Store, onClose: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(1) }
    var fresh by remember { mutableStateOf("") }
    // القفل محفوظ على القرص: ٥ محاولات غلط = ١٥ دقيقة، وبيتصفّر بمحاولة ناجحة
    var lockLeft by remember { mutableStateOf(store.recoveryLockLeftSec()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); lockLeft = store.recoveryLockLeftSec() } }

    if (fresh.isNotBlank()) {
        RecoveryCodeDialog(store, fresh) { fresh = ""; onClose() }
        return
    }

    fun checkCode() {
        val stored = store.recHash()
        val dev = store.recDevice()
        when {
            stored.isBlank() -> { err = "مفيش كود استرجاع مسجّل على الجهاز ده — استخدم مسار السيرفر."; store.logRecovery("no code registered") }
            dev.isNotBlank() && dev != pos.licence.Licence.fingerprint() -> {
                err = "الكود ده مش بتاع الجهاز ده."; store.logRecovery("wrong device")
            }
            !Recovery.verify(code, stored) -> {
                val fails = store.noteRecoveryFail()
                store.logRecovery("wrong code attempt #$fails")
                val left = store.recoveryLockLeftSec()
                lockLeft = left
                err = if (left > 0) "٥ محاولات غلط — الاسترجاع مقفول ١٥ دقيقة. جرّب بعد " + ((left + 59) / 60) + " دقيقة."
                      else "الكود غلط — جرّب تاني (محاولة $fails من ٥)."
            }
            else -> { store.resetRecoveryFails(); lockLeft = 0; step = 2; err = "" }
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
        store.logRecovery("pin changed by recovery code")
        fresh = store.issueRecoveryCode(pos.licence.Licence.fingerprint())
    }

    WideAlertDialog(width = 600,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = if (step == 1) "تحقق" else "حفظ", onClick = { if (step == 1) { if (lockLeft <= 0) checkCode() } else savePin() }) {
                Text(if (step == 1) "تحقق" else "احفظ الكود الجديد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body,
                    color = if (lockLeft > 0) Pal.ink2 else Pal.tealDeep)
            }
        },
        dismissButton = {
            TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) }
        },
        title = { Text(if (step == 1) "نسيت الرقم السري" else "كود دخول جديد للمدير", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(540)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                if (step == 1) {
                    Text("اكتب الكود اللي على الورقة (١٢ حرف) اللي حفظته وقت الإعداد. الكود بيشتغل على الجهاز ده بس.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    BigField(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(15); err = "" },
                        "الكود اللي على الورقة — ABC-DEF-GHI-JKL", Modifier.fillMaxWidth(), height = 60)
                    if (lockLeft > 0 && err.isBlank()) Text("الاسترجاع مقفول — فاضل " + ((lockLeft + 59) / 60) + " دقيقة.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else {
                    Text("اكتب كود الدخول الجديد (٤ أرقام) مرتين.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true, password = true)
                    BigField(pin2, { v -> pin2 = v.filter { it.isDigit() }.take(4); err = "" }, "نفس الكود تاني", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true, password = true)
                }
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}

/** إصدار كود استرجاع جديد من الإعدادات — بكود المدير الحالي */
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
                else { store.logRecovery("recovery code regenerated"); fresh = store.issueRecoveryCode(pos.licence.Licence.fingerprint()) }
            }) { Text("كود جديد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("كود استرجاع جديد", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("الكود القديم هيتلغي. الكود الجديد بيتعرض مرة واحدة — احفظه أو اطبعه في الحال.",
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Text("كود المدير الحالي", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.width(dp(220)), height = 58, keyboardNumbers = true, password = true)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
