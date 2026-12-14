package pos.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import pos.data.*

/**
 * سجل السيريال (كاميرات وأجهزة): كل جهاز بسيرياله — مين اشتراه، ضمانه لحد امتى، وآخر حركة عليه،
 * والحركة الكاملة لما تختار سيريال. الشاشة دي سجل المحل نفسه؛ السجل المشترك (البلاغات) شاشة تانية.
 */
@Composable
fun SerialUnitsScreen(store: Store, user: User, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf("") }
    val all = store.serialUnitsLive()
    val today = today()
    val shown = if (q.isBlank()) all else all.filter {
        it.serial.contains(q.trim(), true) || it.itemName.contains(q.trim(), true) || it.customerName.contains(q.trim(), true)
    }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("سجل السيريال", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text(all.size.toString() + " سيريال مسجل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            BigField(q, { v -> q = v.take(30) }, "ابحث بالسيريال أو الموديل", Modifier.width(dp(330)), height = 52)
        }
        Spacer(Modifier.height(dp(10)))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize()) {
                    SerialHeaderRow()
                    Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                    if (shown.isEmpty()) {
                        Text(if (all.isEmpty()) "مفيش أجهزة مسجلة بالسيريال لسه. السيريال بيتسجل مع البيع أو من أمر التركيب."
                             else "مفيش سيريال بالبحث ده.",
                            color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(14)))
                    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        shown.forEach { u ->
                            SerialRow(u, today, pick == u.serial) { pick = u.serial }
                            Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                        }
                    }
                }
            }
            if (pick.isNotBlank()) {
                val u = all.firstOrNull { it.serial == pick }
                if (u != null) CardBox(Modifier.width(dp(320)).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text(u.serial, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(u.itemName.ifBlank { "من غير موديل" }, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        Text("العميل: " + u.customerName.ifBlank { "—" } + (if (u.phone.isNotBlank()) " · " + u.phone else ""),
                             color = Pal.ink, fontSize = fs(16), fontFamily = Body)
                        Text("الضمان: " + if (u.warrantyUntil.isBlank()) "من غير ضمان" else u.warrantyUntil + (if (u.warrantyActive(today)) " (ساري)" else " (خلص)"),
                             color = if (u.warrantyActive(today)) Pal.tealDeep else Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        Text("حركة السيريال", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        serialMoves(u).forEach { (whenTxt, what) ->
                            Text("· " + what + " — " + whenTxt, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        Spacer(Modifier.height(dp(6)))
                        GhostBtn("بطاقة ضمان", {
                            if (u.warrantyMonths <= 0) {
                                val e0 = store.setSerialWarranty(u.serial, store.db.settings.warrantyMonths)
                                if (e0 != null) toast(e0) else {
                                    val live = store.serialUnit(u.serial) ?: u
                                    val st = store.db.settings
                                    val err = pos.print.Printers.print(pos.print.WarrantyPrint.card(live, st.shopName, "", pos.data.nowStamp()), st)
                                    toast(err ?: ("اتطبع ضمان " + live.warrantyMonths + " شهر لحد " + live.warrantyUntil))
                                }
                            } else {
                                val live = store.serialUnit(u.serial) ?: u
                                val st = store.db.settings
                                val err = pos.print.Printers.print(pos.print.WarrantyPrint.card(live, st.shopName, "", pos.data.nowStamp()), st)
                                toast(err ?: ("اتطبع ضمان " + live.warrantyMonths + " شهر لحد " + live.warrantyUntil))
                            }
                        }, Modifier.fillMaxWidth(), height = 48)
                    }
                }
            }
        }
    }
}

/** حركة السيريال: بيع ← تركيب ← رجوع، بالتواريخ اللي متسجلة فعلًا */
fun serialMoves(u: SerialUnit): List<Pair<String, String>> {
    val out = mutableListOf<Pair<String, String>>()
    if (u.soldAt.isNotBlank()) out.add(fmtDate(u.soldAt.take(10)) to "اتسجل واتسلّم للعميل")
    if (u.installedAt.isNotBlank()) out.add(fmtDate(u.installedAt.take(10)) to ("تركيب" + (if (u.installedWhere.isNotBlank()) " في " + u.installedWhere else "") + (if (u.workOrderNo > 0) " · أمر " + u.workOrderNo else "")))
    if (u.returnedAt.isNotBlank()) out.add(fmtDate(u.returnedAt.take(10)) to "رجع للمخزن")
    if (out.isEmpty()) out.add("—" to "مفيش حركة مسجلة")
    return out
}

/**
 * اسم الموديل في الجدول بس: كلمة النوع اللي في أوله مش محتاجة — الصف أصلاً جهاز،
 * والقص بيوكل الجزء المميّز في الآخر («2 ميجا»). الاسم الكامل بيفضل في التفاصيل والطباعة.
 */
fun serialModelShort(name: String): String {
    val first = name.trim().substringBefore(' ')
    val typeWords = setOf("كاميرا", "كاميرات", "جهاز", "أجهزة", "كابل", "كابلات", "انتركم", "إنتركم", "تركيب", "صيانة", "dvr", "nvr")
    return if (first.lowercase() in typeWords && name.trim().contains(' ')) name.trim().substringAfter(' ') else name.trim()
}

/** تاريخ مختصر للعمود: 14/12 · أو «اليوم» */
fun serialMoveDay(iso: String): String {
    val d = runCatching { java.time.LocalDate.parse(iso.take(10)) }.getOrNull() ?: return ""
    return if (d == java.time.LocalDate.now()) "اليوم" else d.dayOfMonth.toString() + "/" + d.monthValue
}

/** آخر حركة بكلمة قصيرة تبان كاملة في العمود */
fun serialLastMoveShort(u: SerialUnit): String {
    val (what, whenIso) = when {
        u.returnedAt.isNotBlank() -> "رجع المخزن" to u.returnedAt
        u.installedAt.isNotBlank() -> "تركيب" to u.installedAt
        u.soldAt.isNotBlank() -> "اتسجّل" to u.soldAt
        else -> return "—"
    }
    val day = serialMoveDay(whenIso)
    return if (day.isBlank()) what else what + " · " + day
}

fun serialStatusLabel(u: SerialUnit): String = when {
    u.returned -> "رجع المخزن"
    u.installed -> "مركّب"
    u.inStock -> "في المخزن"
    else -> "مباع"
}

@Composable
private fun SerialHeaderRow() {
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(12), vertical = dp(7)),
        horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
        Text("السيريال", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1.7f))
        Text("الموديل", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1.8f))
        Text("الحالة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(78)))
        Text("العميل", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1.4f))
        Text("الضمان لحد", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)))
        Text("آخر حركة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1.5f))
    }
}

@Composable
private fun SerialRow(u: SerialUnit, today: String, picked: Boolean, onPick: () -> Unit) {
    val last = serialMoves(u).last()
    Row(Modifier.fillMaxWidth().background(if (picked) Pal.tealSoft else Pal.white).padding(horizontal = dp(12), vertical = dp(6)),
        horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
        Text(u.serial, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.weight(1.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(serialModelShort(u.itemName).ifBlank { "—" }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.weight(1.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(dp(78)).clip(RoundedCornerShape(dp(8)))
            .background(if (u.returned) Pal.red.copy(alpha = 0.12f) else if (u.installed) Pal.tealSoft else Pal.hair)
            .padding(horizontal = dp(6), vertical = dp(3))) {
            Text(serialStatusLabel(u), color = Pal.ink, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body,
                 maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(u.customerName.ifBlank { "—" }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.weight(1.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (u.warrantyUntil.isBlank()) "—" else u.warrantyUntil,
             color = if (u.warrantyActive(today)) Pal.tealDeep else Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(100)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(serialLastMoveShort(u), color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.weight(1.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        GhostBtn("تفاصيل", onPick, Modifier.width(dp(84)), height = 34)
    }
}
