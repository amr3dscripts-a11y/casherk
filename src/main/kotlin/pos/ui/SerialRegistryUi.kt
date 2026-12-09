package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.SerialRegistry
import pos.data.fmtDate
import pos.data.toIsoDate
import pos.data.SerialReport
import pos.data.Store
import pos.data.User

/**
 * سجل السيريال المشترك: استعلام، بلاغ بإثبات، وبلاغات المحل.
 * الإثبات نوعين: «بلاغ بوليس» برقم، أو «المالك جه بالعلبة» باسم وتليفون.
 * الشك المحلي بيفضل عند المحل ومابيطلعش للسجل.
 */
@Composable
fun SerialRegistryScreen(store: Store, user: User, toast: (String) -> Unit) {
    var mode by remember { mutableStateOf("check") }
    val reports = store.serialReports()
    Column(Modifier.fillMaxSize().padding(dp(14))) {
        Text("سجل السيريال المشترك", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(4)))
        Text(
            "الاستعلام بيقولك الجهاز مبلَّغ عنه ولا لأ. البلاغ بيروح للسجل بإثبات: بلاغ بوليس برقم، أو إن المالك جه بالعلبة. الشك المحلي بيفضل عندك ومابيطلعش.",
            color = Pal.ink2, fontSize = fs(15), fontFamily = Body
        )
        Spacer(Modifier.height(dp(12)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Chip("استعلام", mode == "check", { mode = "check" })
            Chip("بلاغ جديد", mode == "report", { mode = "report" })
            Chip("بلاغات المحل (${reports.size})", mode == "mine", { mode = "mine" })
        }
        Spacer(Modifier.height(dp(12)))
        when (mode) {
            "check" -> SerialCheckPane(store, toast)
            "report" -> SerialReportPane(store, user, toast)
            else -> SerialMinePane(store, toast)
        }
    }
}

/** استعلام عن سيريال: الشريط بيقول الحالة، ونوع الإثبات اللي السجل راجعه */
@Composable
private fun SerialCheckPane(store: Store, toast: (String) -> Unit) {
    var imei by remember { mutableStateOf("") }
    var st by remember { mutableStateOf<SerialRegistry.State?>(null) }
    var busy by remember { mutableStateOf(false) }
    CardBox(Modifier.fillMaxWidth()) {
        Text("استعلام", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(8)))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            BigField(imei, { v -> imei = v.filter { it.isDigit() }.take(17) }, "سيريال الجهاز (IMEI)", Modifier.width(dp(360)), 58, keyboardNumbers = true)
            GhostBtn(if (busy) "بيستعلم…" else "استعلم", {
                if (!SerialRegistry.valid(imei)) { toast("رقم السيريال لازم ١٤–١٦ رقم") }
                else {
                    busy = true; st = null
                    val n = imei
                    Thread { st = SerialRegistry.check(n); busy = false }.start()
                }
            }, Modifier.width(dp(150)), height = 58)
        }
        Spacer(Modifier.height(dp(12)))
        val s = st
        if (s != null) {
            val (title, col, bg) = when {
                s.stolen -> Triple("الجهاز مبلَّغ عنه مسروق", Pal.red, Pal.redSoft)
                s.recovered -> Triple("كان مبلَّغ عنه واتسترجع", Pal.amber, Pal.chipBg)
                s.clean -> Triple("السجل مش عليه بلاغ", Pal.tealDeep, Pal.tealSoft)
                else -> Triple("مش معروف دلوقتي", Pal.ink2, Pal.chipBg)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(bg).padding(dp(14))) {
                Text(title, color = col, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (s.proof.isNotBlank()) {
                    Spacer(Modifier.height(dp(4)))
                    Text("الإثبات: " + proofLabel(s.proof), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (s.reportNo.isNotBlank()) Text("بلاغ بوليس رقم " + s.reportNo + (if (s.reportDate.isNotBlank()) " بتاريخ " + s.reportDate else ""), color = Pal.ink, fontSize = fs(16), fontFamily = Body)
                if (s.why.isNotBlank()) Text(s.why, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(10)))
            val mine = store.serialOf(imei)
            if (mine != null) {
                Text("عندك بلاغ مسجل على السيريال ده من ${mine.ts.take(16).replace("T", " ")} — " + stateLabel(mine.state) + (if (mine.uploaded) " (مرفوع للسجل)" else " (محلي — مش مرفوع)"), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
        }
    }
}

private fun proofLabel(p: String): String = when (p) {
    "police" -> "بلاغ بوليس"
    "owner_box", "owner" -> "المالك جه بالعلبة"
    "local" -> "شك محلي (عند المحل بس)"
    else -> p
}

private fun stateLabel(s: String): String = when (s) {
    "stolen" -> "مبلَّغ عنه مسروق"
    "recovered" -> "اتسترجع"
    "withdrawn" -> "البلاغ اتسحب"
    "local" -> "شك محلي"
    else -> s
}

/** بلاغ جديد: نوع الإثبات الأول، وبعدين الحقول اللي النوع بيطلبها */
@Composable
private fun SerialReportPane(store: Store, user: User, toast: (String) -> Unit) {
    var imei by remember { mutableStateOf("") }
    var proof by remember { mutableStateOf("police") }
    var reportNo by remember { mutableStateOf("") }
    var reportDate by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf("") }
    var ownerPhone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var localOnly by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("") }

    CardBox(Modifier.fillMaxWidth()) {
        Text("بلاغ جديد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(10)))
        Text("السيريال", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        BigField(imei, { v -> imei = v.filter { it.isDigit() }.take(17) }, "IMEI", Modifier.width(dp(360)), 58, keyboardNumbers = true)
        Spacer(Modifier.height(dp(10)))
        Text("الإثبات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        Spacer(Modifier.height(dp(6)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Chip("بلاغ بوليس برقم", proof == "police", { proof = "police" })
            Chip("المالك جه بالعلبة", proof == "owner_box", { proof = "owner_box" })
        }
        Spacer(Modifier.height(dp(10)))
        if (proof == "police") {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                Column(Modifier.width(dp(300))) {
                    Text("رقم البلاغ/المحضر", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(reportNo, { reportNo = it.take(30) }, "رقم البلاغ", Modifier.fillMaxWidth(), 58)
                }
                Column(Modifier.width(dp(220))) {
                    Text("تاريخ البلاغ (سنة-شهر-يوم)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(fmtDate(reportDate), { reportDate = toIsoDate(it.take(10)) }, "08-12-2026", Modifier.fillMaxWidth(), 58)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                Column(Modifier.width(dp(300))) {
                    Text("اسم المالك", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(ownerName, { ownerName = it.take(40) }, "اسم صاحب الجهاز", Modifier.fillMaxWidth(), 58)
                }
                Column(Modifier.width(dp(220))) {
                    Text("تليفون المالك", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(ownerPhone, { ownerPhone = it.take(15) }, "01xxxxxxxxx", Modifier.fillMaxWidth(), 58, keyboardNumbers = true)
                }
            }
            Spacer(Modifier.height(dp(6)))
            Text("مفيش رقم بلاغ — الإثبات إن المالك نفسه جه بالعلبة. اكتب اسمه وتليفونه عشان أي محل يستعلم يعرف إيه نوع الإثبات.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(10)))
        Text("ملاحظة (اختياري)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        BigField(note, { note = it.take(120) }, "ملاحظة", Modifier.fillMaxWidth(), 54)
        Spacer(Modifier.height(dp(12)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
            Chip("شك محلي — ميبعتش للسجل", localOnly, { localOnly = !localOnly })
            GhostBtn(if (busy) "بيبعت…" else "سجّل البلاغ", {
                if (!SerialRegistry.valid(imei)) toast("رقم السيريال لازم ١٤–١٦ رقم")
                else if (localOnly) {
                    val sid = store.serialSave(imei, "local", "", "", "", "", note, "local", false, user.name)
                    if (sid <= 0L) toast(store.writeBlockReason() ?: store.writeFailed() ?: "الشك ماتسجلش — حاول تاني")
                    else {
                        toast("الشك اتسجل عندك — مابيطلعش للسجل")
                        imei = ""; note = ""; reportNo = ""; ownerName = ""; ownerPhone = ""
                    }
                } else if (proof == "police" && reportNo.isBlank()) toast("اكتب رقم البلاغ/المحضر")
                else if (proof == "owner_box" && ownerName.isBlank()) toast("اكتب اسم المالك")
                else if (proof == "owner_box" && ownerPhone.isBlank()) toast("اكتب تليفون المالك")
                else {
                    busy = true
                    val i0 = imei; val p0 = proof; val rn0 = reportNo; val rd0 = reportDate
                    val on0 = ownerName; val op0 = ownerPhone; val nt0 = note
                    Thread {
                        val res = SerialRegistry.report(i0, p0, rn0, rd0, on0, op0, nt0)
                        val ok = res.kind == "stolen"
                        store.serialSave(i0, p0, rn0, rd0, on0, op0, nt0, "stolen", ok, user.name, res.why)
                        last = if (ok) "البلاغ اترفع للسجل المشترك — أي محل يستعلم هيعرف."
                        else "مش اترفع للسجل: " + res.why.ifBlank { "مفيش اتصال" } + " — البلاغ متسجل عندك محليًا."
                        busy = false
                    }.start()
                    toast("بيبعت للسجل…")
                }
            }, Modifier.width(dp(200)), height = 58)
        }
        if (last.isNotBlank()) {
            Spacer(Modifier.height(dp(10)))
            Text(last, color = if (last.startsWith("البلاغ اترفع")) Pal.tealDeep else Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
    }
}

/** بلاغات المحل: مرفوع ولا محلي، مع تغيير الحالة (اتسترجع / اسحب البلاغ) */
@Composable
private fun SerialMinePane(store: Store, toast: (String) -> Unit) {
    val reports = store.serialReports()
    if (reports.isEmpty()) {
        CardBox(Modifier.fillMaxWidth()) { Text("مفيش بلاغات مسجلة عندك لسه.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body) }
        return
    }
    ScrollCol(Modifier.fillMaxWidth()) {
        reports.forEach { r ->
            CardBox(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.imei, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text(proofLabel(r.proof) + " · " + stateLabel(r.state) + " · " + r.ts.take(16).replace("T", " "), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        if ((r.proof == "owner_box" || r.proof == "owner") && r.ownerName.isNotBlank()) Text("المالك: ${r.ownerName} — ${r.ownerPhone}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        if (r.reportNo.isNotBlank()) Text("بلاغ بوليس رقم ${r.reportNo} ${r.reportDate}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        if (r.serverWhy.isNotBlank()) Text(r.serverWhy, color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    }
                    Text(if (r.uploaded) "مرفوع للسجل" else "محلي (مش مرفوع)", color = if (r.uploaded) Pal.tealDeep else Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (r.state == "stolen") {
                        GhostBtn("اتسترجع", { store.serialSetState(r.id, "recovered"); toast(store.lastWriteError() ?: ("اتسجل إن الجهاز اتسترجع")) }, Modifier.width(dp(150)), height = 46)
                        GhostBtn("اسحب البلاغ", { store.serialSetState(r.id, "withdrawn"); toast("البلاغ اتسحب من عندك") }, Modifier.width(dp(160)), height = 46)
                    }
                    if (!r.uploaded && r.proof != "local") {
                        GhostBtn("حاول ترفعه تاني", {
                            Thread {
                                val res = SerialRegistry.report(r.imei, r.proof, r.reportNo, r.reportDate, r.ownerName, r.ownerPhone, r.note)
                                if (res.kind == "stolen") { store.serialMarkUploaded(r.id, true, ""); toast("اترفع للسجل المشترك") }
                                else { store.serialMarkUploaded(r.id, false, res.why.ifBlank { "مفيش اتصال بالسجل" }); toast("لسه مش اترفع: " + res.why.ifBlank { "مفيش اتصال" }) }
                            }.start()
                        }, Modifier.width(dp(200)), height = 46)
                    }
                }
            }
            Spacer(Modifier.height(dp(10)))
        }
    }
}
