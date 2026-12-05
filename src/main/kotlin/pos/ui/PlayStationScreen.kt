package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pos.data.*

/**
 * قاعة البلايستيشن: كل جهاز كارت كبير، شغال أو فاضي، بعدّاد وقت حقيقي.
 * الفاضي: دوس عليه تفتح جلسة (فردي أو ملتي). الشغال: بيعرض الوقت والحساب لحد دلوقتي.
 */
@Composable
fun PlayStationScreen(store: Store, user: User, toast: (String) -> Unit) {
    // تحديث العدّاد كل ٣٠ ثانية عشان الأرقام تتحرك من غير ما الشاشة تتعب
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30000)
            tick++
        }
    }
    LaunchedEffect(Unit) { store.psSeedDevices() }
    var closing by remember { mutableStateOf<PsSession?>(null) }
    var starting by remember { mutableStateOf<PsDevice?>(null) }
    var editing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        val open = store.psOpenSessions()
        ScreenHeader("البلايستيشن", "أجهزة القاعة والوقت اللي شغال دلوقتي") {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                Text("${store.psDevices().size} جهاز · ${open.size} شغال", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                GhostBtn("الأجهزة والأسعار", { editing = true }, Modifier.width(dp(210)), height = 54)
            }
        }
        Spacer(Modifier.height(dp(10)))
        val devices = store.psDevices()
        if (devices.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("مفيش أجهزة متسجلة.", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val cols = if (devices.size <= 4) 2 else 3
            val gap = 10
            val rows = devices.chunked(cols)
            val avail = maxHeight.value
            val cardH = (((avail - gap * (rows.size - 1)) / rows.size.coerceAtLeast(1)).toInt()).coerceIn(120, 210)
            LazyCol(Modifier.fillMaxSize()) {
                item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(gap))) {
                        rows.forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(gap))) {
                                row.forEach { dev ->
                                    DeviceCard(
                                        store, dev, store.psOpenOf(dev.id), tick,
                                        Modifier.weight(1f), cardH,
                                        onFree = { starting = dev },
                                        onBusy = { s -> closing = s }
                                    )
                                }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        // شريط إجمالي القاعة النهاردة: أرقام حقيقية تحت بدل فراغ
        val todayStr = today()
        val closedToday = store.db.psSessions.filter { !it.open && it.endTs.startsWith(todayStr) }
        // الجلسات المفتوحة بتتحسب بالوقت الجاري كمان، عشان الشريط ما يقولش صفر وفيه جهاز شغال
        val openMins = open.sumOf { store.psMinutes(it) }
        val minsToday = closedToday.sumOf { it.minutes } + openMins
        val timeMoney = closedToday.sumOf { it.timeTotal } + open.sumOf { store.psTimeTotal(it.ratePerHour, store.psMinutes(it)) }
        Spacer(Modifier.height(dp(8)))
        CardBox(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PsStat("جلسات النهاردة", "${closedToday.size}", "مقفولة النهاردة", Modifier.weight(1f))
                PsStat("وقت اللعب", "${minsToday / 60} س ${minsToday % 60} د", "النهاردة + الجاري", Modifier.weight(1f))
                PsStat("إجمالي الوقت", "${money(timeMoney)} ج.م", "من غير المشروبات", Modifier.weight(1f))
                PsStat("شغال دلوقتي", "${open.size}", "أجهزة مفتوحة", Modifier.weight(1f))
            }
        }
    }

    if (editing) {
        var draft by remember { mutableStateOf(store.psDevices()) }
        WideAlertDialog(
            onDismissRequest = { editing = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "حفظ", onClick = {
                    draft.forEach { store.psSaveDevice(it) }
                    editing = false
                    toast("اتحفظت الأجهزة والأسعار")
                }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "قفل", onClick = { editing = false }) { Text("قفل", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("الأجهزة والأسعار", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                val listH = (draft.size * 60 + 10).coerceAtMost(330)
                Column(Modifier.width(dp(820)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("السعر بالساعة. «فردي» للاعب واحد و«ملتي» لأكتر من لاعب.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                        GhostBtn("+ جهاز جديد", {
                            draft = draft + PsDevice(id = 0, name = "جهاز ${draft.size + 1}", kind = "PS5", singleRate = 20.0, multiRate = 30.0)
                        }, Modifier.width(dp(170)), height = 48)
                    }
                    ScrollCol(Modifier.fillMaxWidth().height(dp(listH))) {
                        draft.forEachIndexed { i, d ->
                            Row(Modifier.fillMaxWidth().padding(bottom = dp(8)), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                BigField(d.name, { v -> draft = draft.toMutableList().also { it[i] = d.copy(name = v) } }, "اسم الجهاز", Modifier.weight(1.2f), 52)
                                BigField(if (d.kind.isBlank()) "PS5" else d.kind, { v -> draft = draft.toMutableList().also { it[i] = d.copy(kind = v) } }, "النوع", Modifier.weight(0.7f), 52)
                                BigField(money(d.singleRate), { v -> draft = draft.toMutableList().also { it[i] = d.copy(singleRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, "فردي / ساعة", Modifier.weight(1f), 52, keyboardNumbers = true)
                                BigField(money(d.multiRate), { v -> draft = draft.toMutableList().also { it[i] = d.copy(multiRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, "ملتي / ساعة", Modifier.weight(1f), 52, keyboardNumbers = true)
                            }
                        }
                    }
                }
            }
        )
    }

    starting?.let { dev ->
        WideAlertDialog(
            onDismissRequest = { starting = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {},
            dismissButton = { TextButton(tip = "رجوع", onClick = { starting = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text(dev.name, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("السعر بالساعة: فردي ${money(dev.singleRate)} ج.م · ملتي ${money(dev.multiRate)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        PrimaryBtn("ابدأ فردي", {
                            store.psStart(dev, false, user.name)
                            starting = null
                            toast("بدأ وقت على ${dev.name} — فردي")
                        }, Modifier.weight(1f), color = Pal.tealBtn, height = 60)
                        PrimaryBtn("ابدأ ملتي", {
                            store.psStart(dev, true, user.name)
                            starting = null
                            toast("بدأ وقت على ${dev.name} — ملتي")
                        }, Modifier.weight(1f), color = Pal.accent, height = 60)
                    }
                }
            }
        )
    }

    closing?.let { s ->
        val live = store.db.psSessions.firstOrNull { it.id == s.id } ?: s
        val mins = store.psMinutes(live)
        var adj by remember(live.id) { mutableStateOf(0) }
        val totalMin = (mins + adj).coerceAtLeast(0)
        val timeTotal = store.psTimeTotal(live.ratePerHour, totalMin)
        val drinks = store.psLinesTotal(live)
        WideAlertDialog(
            onDismissRequest = { closing = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "اقفل", onClick = {
                    store.psClose(live.id, totalMin)
                    closing = null
                    toast("اتقفل حساب ${live.deviceName}: ${money(timeTotal + drinks)} ج.م")
                }) { Text("اقفل الحساب", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { closing = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("حساب ${live.deviceName}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(480)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الوقت", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${totalMin / 60} س ${totalMin % 60} د", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        GhostBtn("+١٥ دقيقة", { adj += 15 }, Modifier.weight(1f), height = 50)
                        GhostBtn("−١٥ دقيقة", { adj -= 15 }, Modifier.weight(1f), height = 50)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("قيمة الوقت (${money(live.ratePerHour)} / ساعة)", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${money(timeTotal)} ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    if (live.lines.isNotEmpty()) {
                        live.lines.forEach { l ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${l.name} × ${l.qty}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                                Text("${money(l.price * l.qty)} ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                            }
                        }
                    }
                    if (drinks > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("مشروبات", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${money(drinks)} ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    if (store.liveItems.isNotEmpty()) {
                        Text("ضيف مشروب على الجلسة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            store.liveItems.sortedByDescending { it.soldCount }.take(8).forEach { it ->
                                Row(
                                    Modifier.clip(RoundedCornerShape(dp(12))).background(Pal.white)
                                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                                        .clickable { store.psAddLine(live.id, it) }
                                        .padding(horizontal = dp(12), vertical = dp(8)),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(it.name, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                                    Spacer(Modifier.width(dp(6)))
                                    Text(money(it.salePrice), color = Pal.accent, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Head)
                                }
                            }
                        }
                    }
                    HLine()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الإجمالي", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${money(timeTotal + drinks)} ج.م", color = Pal.tealDeep, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
            }
        )
    }
}

@Composable
private fun DeviceCard(store: Store, dev: PsDevice, session: PsSession?, tick: Long, modifier: Modifier = Modifier, heightDp: Int, onFree: () -> Unit, onBusy: (PsSession) -> Unit) {
    val busy = session != null
    val mins = if (session != null) store.psMinutes(session) else 0
    val total = if (session != null) store.psTimeTotal(session.ratePerHour, mins) + store.psLinesTotal(session) else 0.0
    Column(
        modifier.height(dp(heightDp)).clip(RoundedCornerShape(dp(16)))
            .background(if (busy) Pal.tealSoft else Pal.white)
            .border(BorderStroke(dp(1.8f), if (busy) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(16)))
            .clickable { if (session != null) onBusy(session) else onFree() }
            .padding(dp(14)),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(dev.name, color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f), maxLines = 1)
            Text(if (busy) "شغال" else "فاضي", color = if (busy) Pal.tealDeep else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        Text(dev.kind, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
        if (busy) {
            Text("${mins / 60}:${(mins % 60).toString().padStart(2, '0')}", color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text((if (session!!.multi) "ملتي · " else "فردي · ") + "${money(session.ratePerHour)} ج.م/ساعة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${money(total)} ج.م", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f))
                Text("دوس للحساب", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        } else {
            val devToday = store.db.psSessions.filter { it.deviceId == dev.id && !it.open }
            Text("دوس تبدأ وقت", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, textAlign = TextAlign.Start)
            Text("${money(dev.singleRate)} / ${money(dev.multiRate)} ج.م في الساعة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
            HLine()
            if (devToday.isEmpty()) {
                Text("لسه ما اشتغلش النهاردة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
            } else {
                val last = devToday.last()
                Text("آخر جلسة: ${last.minutes} دقيقة · ${money(last.timeTotal)} ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
                Text("النهاردة: ${devToday.size} جلسة · ${money(devToday.sumOf { it.timeTotal })} ج.م", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PsStat(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = dp(6))) {
        Text(label, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(4)))
        Text(value, color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
        Text(hint, color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
    }
}
