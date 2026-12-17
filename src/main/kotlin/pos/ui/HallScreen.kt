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
import androidx.compose.ui.text.style.TextOverflow
import pos.data.*

/**
 * الصالة والطاولات (restaurant-01): لوحة الطاولات قبل المنيو — مش شاشة بيع ومفيش باركود.
 * بتقرا من نفس بيانات البيع (tableOrders + tableBookings) ومابتغيّرش أي حاجة فيها،
 * ما عدا الأزرار اللي ليها دالة موجودة أصلاً: طاولة جديدة / حجز / نقل / دمج.
 */
object HallState {
    const val BUSY = "busy"
    const val RESERVED = "reserved"
    const val FREE = "free"
    const val IN_ACCOUNT = "inAccount"

    /** حالة الطاولة: حساب مطلوب > طلب مفتوح > حجز النهاردة > فاضية */
    fun of(hasOrder: Boolean, hasBooking: Boolean, hasBill: Boolean = false): String =
        if (hasOrder && hasBill) IN_ACCOUNT else if (hasOrder) BUSY else if (hasBooking) RESERVED else FREE

    fun label(k: String): String = when (k) {
        BUSY -> "مشغولة"; IN_ACCOUNT -> "في الحساب"; RESERVED -> "محجوزة"; else -> "فاضية"
    }
}

@Composable
fun HallScreen(store: Store, user: User, toast: (String) -> Unit, onOpenTable: (Int) -> Unit) {
    var bookOpen by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf("") }        // "" | move | merge
    var source by remember { mutableStateOf(0) }       // الطاولة اللي بتتنقل/بتتضم
    var cardBooking by remember { mutableStateOf<TableBooking?>(null) }  // كارت محجوز اتفتح: وصل ولا إلغاء
    if (bookOpen) { ReservationsScreen(store, user, toast) { bookOpen = false }; return }

    val n = store.tablesN()
    val orders = store.db.tableOrders.filter { it.table in 1..n }
    val bookings = store.tableBookingsOn().filter { it.status == "booked" && it.table in 1..n }
    val kitchen = store.kitchenTickets().filter { it.table in 1..n }
    val arrived = store.tableBookingsOn().count { it.status == "arrived" }
    val cancelled = store.tableBookingsOn().count { it.status == "cancelled" }
    val allBookings = store.tableBookingsOn()

    fun stateOf(t: Int): String = HallState.of(
        orders.any { it.table == t }, bookings.any { it.table == t },
        orders.firstOrNull { it.table == t }?.billAt?.isNotBlank() == true)

    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الصالة والطاولات", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text("موظف مطاعم وكافيهات · بند ٣.٧", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            Text("الطاولة قبل المنيو — مفيش باركود هنا", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(dp(6)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            HallChip(orders.size.toString() + " طاولات فيها شغل من " + n, Pal.tealDeep)
            HallChip("المطبخ: " + kitchen.size + " أوردرات", Pal.amber)
            HallChip("شاشة ١ من ٨ · مطاعم وكافيهات", Pal.ink2)
        }
        Spacer(Modifier.height(dp(8)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            PrimaryBtn("طاولة جديدة", { store.addTable(); toast("اتضافت طاولة — الإجمالي " + store.tablesN()) }, Modifier.width(dp(170)), height = 52)
            GhostBtn("حجز", { bookOpen = true }, Modifier.width(dp(120)), height = 52)
            GhostBtn("نقل طاولة", { pick = "move"; source = 0 }, Modifier.width(dp(140)), height = 52, enabled = orders.isNotEmpty())
            GhostBtn("دمج طاولات", { pick = "merge"; source = 0 }, Modifier.width(dp(150)), height = 52, enabled = orders.size > 1)
        }
        Spacer(Modifier.height(dp(10)))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= dp(1080)
            val cards: @Composable () -> Unit = {
                val cols = if (wide) 5 else 3
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    (1..n).toList().chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { t ->
                                val o = orders.firstOrNull { it.table == t }
                                val b = bookings.firstOrNull { it.table == t }
                                TableCard(t, store, o, b, Modifier.weight(1f), wide) {
                                    // مشغولة/في الحساب → فاتورتها · فاضية → شيك جديد · محجوزة → الحجز
                                    if (o != null || b == null) onOpenTable(t) else cardBooking = b
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            val legend: @Composable () -> Unit = {
                val busy = (1..n).count { stateOf(it) == HallState.BUSY }
                val acc = (1..n).count { stateOf(it) == HallState.IN_ACCOUNT }
                val res = (1..n).count { stateOf(it) == HallState.RESERVED }
                val free = n - busy - acc - res
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        HallDot(HallState.BUSY); HallDot(HallState.IN_ACCOUNT); HallDot(HallState.RESERVED); HallDot(HallState.FREE)
                    }
                    Spacer(Modifier.height(dp(4)))
                    Text(n.toString() + " طاولة = " + busy + " مشغولة + " + acc + " في الحساب + " + res + " محجوزة + " + free + " فاضية · دوس على الطاولة: المشغولة تفتح فاتورتها، والفاضية شيك جديد، والمحجوزة حجزها",
                        color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 2)
                }
            }
            if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                Column(Modifier.weight(2.4f).fillMaxHeight().verticalScroll(rememberScrollState())) { cards(); Spacer(Modifier.height(dp(10))); legend() }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    CardBox(Modifier.fillMaxWidth()) { KitchenPanel(kitchen, orders) }
                    CardBox(Modifier.fillMaxWidth()) { BookingsPanel(allBookings, arrived, cancelled) }
                }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                cards()
                legend()
                CardBox(Modifier.fillMaxWidth(), pad = 12) { KitchenPanel(kitchen, orders) }
                CardBox(Modifier.fillMaxWidth(), pad = 12) { BookingsPanel(allBookings, arrived, cancelled) }
            }
        }
    }

    if (pick.isNotEmpty()) HallMoveDialog(
        store = store, move = pick == "move", source = source, onSource = { source = it },
        onClose = { pick = ""; source = 0 },
        onDone = { msg -> pick = ""; source = 0; toast(msg) }
    )

    cardBooking?.let { b ->
        HallCardBookingDialog(store, b, user, toast,
            onClose = { cardBooking = null },
            onOpen = { t -> cardBooking = null; onOpenTable(t) })
    }
}

/** كارت طاولة محجوزة: «وصل» يفتح الفاتورة، «إلغاء الحجز» بيسأل على السبب (إلزامي زي شاشة الحجوزات) */
@Composable
private fun HallCardBookingDialog(store: Store, b: TableBooking, user: User, toast: (String) -> Unit,
                                  onClose: () -> Unit, onOpen: (Int) -> Unit) {
    var cancelAsk by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    val rest = Math.round((b.deposit - b.depositUsed).coerceAtLeast(0.0) * 100.0) / 100.0
    WideAlertDialog(width = 620,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            // الزرار الأساسي مثبت في الفوتر بره السكرول — على ٩٠٠×٦٠٠ مايقعش تحت الشاشة
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                if (!cancelAsk) {
                    PrimaryBtn("وصل — افتح الفاتورة", {
                        val t = store.arriveTableBooking(b.id)
                        if (t > 0) { toast("العميل وصل — طاولة $t"); onOpen(t) } else toast("الحجز مش في حالة «محجوز»")
                    }, Modifier.width(dp(300)), height = 54)
                    GhostBtn("إلغاء الحجز", { cancelAsk = true }, Modifier.width(dp(160)), height = 54)
                } else {
                    GhostBtn("تأكيد الإلغاء", {
                        val e = store.cancelTableBooking(b.id, reason, user)
                        if (e == null) { toast("الحجز اتلغى"); onClose() } else toast(e)
                    }, Modifier.width(dp(200)), height = 50, enabled = reason.isNotBlank())
                }
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("طاولة " + b.table + " · " + b.time + " · " + (if (b.name.isBlank()) "—" else b.name), fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text((if (b.guests > 0) b.guests.toString() + " ضيف" else "عدد الضيوف مش متسجل") +
                     (if (b.note.isNotBlank()) " · " + b.note else "") +
                     (if (rest > 0.004) " · عربون " + pos.data.money(rest) + " ج.م" else ""),
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body, maxLines = 2)
                if (!cancelAsk) {
                    Spacer(Modifier.height(dp(2)))
                } else {
                    BigField(reason, { v -> reason = v.take(60) }, "سبب الإلغاء (إلزامي)", Modifier.fillMaxWidth(), height = 54)
                    GhostBtn("رجوع", { cancelAsk = false }, Modifier.width(dp(120)), height = 50)
                }
            }
        })
}

@Composable
private fun HallChip(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.sand).padding(horizontal = dp(10), vertical = dp(4))) {
        Text(text, color = color, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
    }
}

@Composable
private fun HallDot(k: String) {
    val c = when (k) { HallState.BUSY -> Pal.tealDeep; HallState.IN_ACCOUNT -> Pal.amberBtn; HallState.RESERVED -> Pal.amber; else -> Pal.ink2 }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dp(9)).clip(RoundedCornerShape(dp(5))).background(c))
        Spacer(Modifier.width(dp(5)))
        Text(HallState.label(k), color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
    }
}

@Composable
private fun TableCard(t: Int, store: Store, o: TableOrder?, b: TableBooking?, modifier: Modifier, wide: Boolean, onClick: () -> Unit) {
    val state = HallState.of(o != null, b != null, o?.billAt?.isNotBlank() == true)
    val onAccent = state == HallState.BUSY || state == HallState.IN_ACCOUNT
    val bg = when (state) { HallState.BUSY -> Pal.tealBtn; HallState.IN_ACCOUNT -> Pal.amberBtn; HallState.RESERVED -> Pal.amberSoft; else -> Pal.white }
    val fg = if (onAccent) Pal.onAccent else Pal.ink
    val sub = when (state) {
        HallState.BUSY -> "شيك مفتوح · " + (o?.lines?.sumOf { it.qty } ?: 0) + " بنود"
        HallState.IN_ACCOUNT -> "الحساب مطلوب · " + (o?.lines?.sumOf { it.qty } ?: 0) + " بنود"
        HallState.RESERVED -> "محجوزة · " + (b?.time ?: "") + (if (b?.name.isNullOrBlank()) "" else " · " + b.name)
        else -> "فاضية"
    }
    val amount = when (state) { HallState.BUSY, HallState.IN_ACCOUNT -> money(o?.total ?: 0.0) + " ج.م"; else -> "—" }
    Column(modifier.height(dp(if (wide) 96 else 88)).clip(RoundedCornerShape(dp(14))).background(bg)
        .clickable(onClick = onClick)
        .border(BorderStroke(dp(1.4f), Pal.hair), RoundedCornerShape(dp(14))).padding(horizontal = dp(10), vertical = dp(6)),
        verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("طاولة " + t, color = fg, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(amount, color = if (onAccent) Pal.onAccent else Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(dp(2)))
        Text(sub, color = if (onAccent) Pal.onAccent else Pal.ink2, fontSize = fs(12), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun KitchenPanel(kitchen: List<TableOrder>, orders: List<TableOrder>) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("المطبخ", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.width(dp(8)))
            Text(kitchen.size.toString() + " أوردرات", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(4)))
        HallStatRow("عند المطبخ", if (kitchen.isEmpty()) "—" else kitchen.joinToString(" · ") { "طاولة " + it.table }, kitchen.size.toString(), Pal.amber)
        HallStatRow("على الطاولات", if (orders.isEmpty()) "—" else orders.joinToString(" · ") { "طاولة " + it.table }, orders.size.toString(), Pal.ink)
        Text("الطلب بيتبعت للمطبخ من شاشة الطاولة (زر «للمطبخ»)، وشاشة المطبخ بتعرض اللي راح.",
            color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 2, modifier = Modifier.padding(top = dp(2)))
    }
}

@Composable
private fun BookingsPanel(all: List<TableBooking>, arrived: Int, cancelled: Int) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("حجوزات الليلة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.width(dp(8)))
            Text(all.size.toString() + " حجوزات", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(4)))
        if (all.isEmpty()) Text("مفيش حجوزات النهاردة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        all.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), verticalAlignment = Alignment.CenterVertically) {
                Text(b.time, color = Pal.ink, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(64)))
                Text("طاولة " + b.table, color = Pal.ink, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(70)))
                Text((if (b.name.isBlank()) "—" else b.name) + " · " + b.guests + " أفراد", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(HallBookingLabel(b.status), color = if (b.status == "cancelled") Pal.red else Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
        }
        Text((all.size - arrived - cancelled).toString() + " محجوزة لسه · " + arrived + " وصل · " + cancelled + " ملغي = " + all.size + " حجوزات",
            color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1, modifier = Modifier.padding(top = dp(2)))
    }
}

fun HallBookingLabel(status: String): String = when (status) {
    "arrived" -> "وصل"; "cancelled" -> "ملغي"; else -> "محجوز"
}

@Composable
private fun HallStatRow(label: String, detail: String, count: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)), maxLines = 1)
        Text(detail, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(count, color = color, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
    Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
}

/** نقل/دمج من لوحة الصالة: اختار الطاولة المصدر، وبعدين الهدف. نفس دوال البيع بالظبط. */
@Composable
private fun HallMoveDialog(store: Store, move: Boolean, source: Int, onSource: (Int) -> Unit, onClose: () -> Unit, onDone: (String) -> Unit) {
    val n = store.tablesN()
    val busy = store.db.tableOrders.filter { it.table in 1..n }
    val sourceChoices = busy.map { it.table }
    val targetChoices = if (move) (1..n).filter { t -> busy.none { it.table == t } } else busy.map { it.table }.filter { it != source }
    WideAlertDialog(width = 620,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {}, dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text(if (move) "نقل طاولة" else "دمج طاولات", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text(if (move) "١) الطاولة اللي هتتنقل" else "١) الطاولة اللي هتتضم", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (sourceChoices.isEmpty()) Text("مفيش طاولة عليها شيك مفتوح.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    sourceChoices.take(6).forEach { t -> Chip("طاولة $t", source == t, { onSource(t) }) }
                }
                Text(if (move) "٢) الطاولة الفاضية" else "٢) الطاولة اللي هتستقبل الطلب", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (source == 0) Text("اختار الطاولة الأولى الأول.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    else if (targetChoices.isEmpty()) Text("مفيش طاولة متاحة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    targetChoices.take(6).forEach { t ->
                        GhostBtn("طاولة $t", {
                            if (move) {
                                if (store.moveTable(source, t)) onDone("اتنقلت لطاولة $t") else onDone("طاولة $t مشغولة")
                            } else {
                                val merged = store.mergeTables(t, source, store.orderOf(t)?.lines ?: emptyList())
                                store.saveTableOrder(t, merged)
                                onDone("طلب طاولة $source اتضم على طاولة $t — فاتورة واحدة")
                            }
                        }, Modifier.width(dp(110)), height = 46)
                    }
                }
                Text(if (move) "النقل بيكون على طاولة فاضية بس — لو عايز تجمع طلبين استخدم «دمج طاولات»."
                     else "الدمج بيسيب فاتورة واحدة على الطاولة الهدف، والطاولة التانية بتتقفل من غير إيراد.",
                    color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 2)
            }
        })
}
