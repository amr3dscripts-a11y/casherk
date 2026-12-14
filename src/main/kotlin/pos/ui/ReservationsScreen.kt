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
 * شاشة ٤ — الحجوزات: حجوزات الليلة بالوقت والعدد وحالة الحجز، وبانل «حجز جديد» جنبها.
 * «وصل» بيفتح الطاولة، «إلغاء» بيسأل على سبب إلزامي، والملغي ينفع يتحجز تاني.
 */
@Composable
fun ReservationsScreen(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val scroll = rememberScrollState()
    var date by remember { mutableStateOf(today()) }
    val list = store.tableBookingsOn(date)
    val cancelled = list.count { it.status == "cancelled" }

    // بانل الحجز الجديد
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var guests by remember { mutableStateOf("2") }
    var time by remember { mutableStateOf("") }
    var table by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dep by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    // إلغاء بسبب إلزامي
    var cancelId by remember { mutableStateOf(0L) }
    var reason by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(14), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
        // ---------- الرأس ----------
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Text("الحجوزات", color = Pal.tealDeep, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("· ${list.size} حجز الليلة" + (if (cancelled > 0) " · $cancelled ملغي" else ""), color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("↑ فوق", { }, Modifier.width(dp(96)), height = 44)
            GhostBtn("الصالة", onClose, Modifier.width(dp(120)), height = 44)
        }
        Text("حجز الطاولة بالوقت والعدد — والحالة بتتحرك مع وصول العميل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.Top) {
            // ---------- القايمة ----------
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                Text("حجوزات الليلة · " + fmtDate(date), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (list.isEmpty()) Text("مفيش حجوزات في اليوم ده — اكتب حجز جديد من البانل على الشمال.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                list.forEach { b ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (b.status == "cancelled") Pal.sand else Pal.white)
                        .border(BorderStroke1(), RoundedCornerShape(dp(12))).padding(horizontal = dp(10), vertical = dp(7)),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text(b.time, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(62)))
                        Column(Modifier.weight(1f)) {
                            Text(b.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                            Text("${b.phone} · ${b.guests} ضيف" + (if (b.note.isNotBlank()) " · " + b.note else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
                        }
                        Pill("طاولة ${b.table}", Pal.ink, Pal.sand)
                        Pill(when (b.status) { "arrived" -> "وصل"; "cancelled" -> "ملغي"; else -> "مؤكد" },
                            if (b.status == "cancelled") Pal.red else if (b.status == "arrived") Pal.tealDeep else Pal.ink,
                            if (b.status == "cancelled") Pal.redSoft else if (b.status == "arrived") Pal.tealSoft else Pal.sand)
                        when (b.status) {
                            "booked" -> {
                                GhostBtn("وصل", {
                                    val t = store.arriveTableBooking(b.id)
                                    if (t > 0) toast("العميل وصل — طاولة $t") else toast("الحجز مش في حالة «محجوز»")
                                }, Modifier.width(dp(72)), height = 40)
                                GhostBtn("إلغاء", { cancelId = b.id; reason = "" }, Modifier.width(dp(72)), height = 40, tint = Pal.red)
                            }
                            "cancelled" -> GhostBtn("إعادة حجز", {
                                store.arriveTableBooking(b.id)   // ملغي → محجوز مش مسموح؛ بنقول للمستخدم يكتب حجز جديد
                                toast("الملغي مايتفتحش — اعمل حجز جديد بنفس الوقت")
                            }, Modifier.width(dp(110)), height = 40)
                            else -> GhostBtn("الحساب", { toast("الطاولة ${b.table} اتفتحت") }, Modifier.width(dp(84)), height = 40)
                        }
                    }
                }

                // إلغاء: سبب إلزامي
                if (cancelId > 0L) {
                    CardBox(Modifier.fillMaxWidth()) {
                        Text("سبب الإلغاء إلزامي — العربون الكاش بيرجع بمصروف مربوط بالسبب.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            BigField(reason, { v -> reason = v.take(60) }, "سبب الإلغاء", Modifier.weight(1f), height = 48)
                            GhostBtn("تأكيد الإلغاء", {
                                val e = store.cancelTableBooking(cancelId, reason, user)
                                if (e == null) { toast("الحجز اتلغى"); cancelId = 0L } else toast(e)
                            }, Modifier.width(dp(150)), height = 48, tint = Pal.red)
                            GhostBtn("رجوع", { cancelId = 0L }, Modifier.width(dp(90)), height = 48)
                        }
                    }
                }

                Text("${list.size} حجوزات = " + list.groupBy { it.status }.entries.joinToString(" + ") { (k, v) ->
                    v.size.toString() + " " + when (k) { "arrived" -> "وصل"; "cancelled" -> "ملغي"; else -> "مؤكد" }
                } + " · الطاولة بتتحجز مرة واحدة في الوقت ده.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }

            // ---------- حجز جديد ----------
            CardBox(Modifier.width(dp(330))) {
                Text("حجز جديد", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                BigField(name, { name = it.take(40) }, "الاسم", Modifier.fillMaxWidth(), height = 46)
                Spacer(Modifier.height(dp(4)))
                BigField(phone, { phone = it.take(15) }, "التليفون", Modifier.fillMaxWidth(), height = 46)
                Spacer(Modifier.height(dp(4)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    BigField(guests, { guests = it.filter { c -> c.isDigit() }.take(2) }, "العدد", Modifier.width(dp(90)), height = 46, keyboardNumbers = true)
                    BigField(time, { time = it.take(5) }, "الوقت", Modifier.width(dp(100)), height = 46)
                    BigField(table, { table = it.filter { c -> c.isDigit() }.take(2) }, "الطاولة", Modifier.width(dp(100)), height = 46, keyboardNumbers = true)
                }
                Spacer(Modifier.height(dp(4)))
                BigField(note, { note = it.take(40) }, "مناسبة (اختياري)", Modifier.fillMaxWidth(), height = 46)
                Spacer(Modifier.height(dp(4)))
                BigField(dep, { dep = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "عربون (اختياري)", Modifier.fillMaxWidth(), height = 46, keyboardNumbers = true)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                PrimaryBtn("احجز الطاولة", {
                    val e = store.bookTable(table.toIntOrNull() ?: 0, date, time, guests.toIntOrNull() ?: 0, name, phone, note,
                        dep.toDoubleOrNull() ?: 0.0, Pay.CASH, user)
                    if (e != null) err = e else { err = ""; name = ""; phone = ""; time = ""; table = ""; note = ""; dep = ""; toast("الحجز اتسجل") }
                }, Modifier.fillMaxWidth(), height = 50)
                Spacer(Modifier.height(dp(4)))
                Text("الحجز مايفتحش شيك ولا بيحجز مخزون؛ الطاولة بتتقفل لما العميل يوصل.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
        }
    }
}

/** حد رمادي رفيع للكارت (المساعد في الثيم بياخد BorderStroke) */
@Composable
private fun BorderStroke1() = androidx.compose.foundation.BorderStroke(dp(1.2f), Pal.hair)
