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

    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        val open = store.psOpenSessions()
        ScreenHeader("البلايستيشن", "أجهزة القاعة والوقت اللي شغال دلوقتي") {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                Text("${store.psDevices().size} جهاز · ${open.size} شغال", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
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
