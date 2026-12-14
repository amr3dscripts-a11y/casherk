package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import pos.data.*

/**
 * ملخص الكاميرات (مدير): قراءة بس — كل رقم من الشاشات اللي جنبه.
 * أوامر الشغل والعقود والسيريالات وآخر حركة النهاردة، ومفيش زرار تنفيذ هنا.
 */
@Composable
fun CameraSummaryScreen(store: Store, user: User, toast: (String) -> Unit) {
    val t = today()
    val orders = store.workOrdersLive()
    val openOrders = orders.filter { it.open }
    val todayOrders = orders.filter { it.dueAt.take(10) == t || it.createdAt.take(10) == t }
    val contracts = store.contractsLive()
    val dueContracts = contracts.filter { contractStatus(it) == "قرب ينتهي" }
    val liveContracts = contracts.filter { contractStatus(it) != "منتهي" }
    val revenue = liveContracts.sumOf { it.price }
    val quotes = store.quotesLive()
    val pendingQuotes = quotes.filter { quoteState(it) == "معلق" }
    val units = store.serialUnitsLive()
    val installedToday = units.filter { it.installedAt.take(10) == t }
    val outToday = units.filter { it.soldAt.take(10) == t && it.installedAt.isBlank() && !it.returned }
    val returnedToday = units.filter { it.returnedAt.take(10) == t }
    val invoices = store.db.invoices.filter { it.status == "sale" && it.ts.take(10) == t }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ملخص الكاميرات", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text("كاميرات مراقبة · بند ٣.٠", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.width(dp(10)))
            Text("اليوم · " + fmtDate(t), color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.weight(1f))
            Text("قراءة بس — مفيش تنفيذ من هنا", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(dp(8)))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= dp(1080)
            val kpis: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    KpiCard("أوامر شغل مفتوحة", openOrders.size.toString(),
                        openOrders.count { it.status == "new" }.toString() + " جديد · " +
                        openOrders.count { it.status == "scheduled" || it.status == "onway" }.toString() + " متعيّن · " +
                        openOrders.count { it.status == "working" }.toString() + " في التنفيذ",
                        Pal.tealDeep, Modifier.weight(1f), wide)
                    // السطر تحت الرقم بيعدّ التركيبات بس، زي الرقم — مش كل زيارات النهاردة.
                    val installsToday = todayOrders.filter { it.kind == "install" }
                    KpiCard("تركيبات النهاردة", installsToday.size.toString(),
                        installsToday.count { it.status == "done" }.toString() + " تم · " +
                        installsToday.count { it.status == "working" }.toString() + " في التنفيذ · " +
                        installsToday.count { it.status == "scheduled" || it.status == "onway" || it.status == "new" }.toString() + " متعيّن",
                        Pal.ink, Modifier.weight(1f), wide)
                    KpiCard("عقود قرب تنتهي", dueContracts.size.toString(),
                        if (dueContracts.isEmpty()) "مفيش عقد محتاج تجديد"
                        else dueContracts.minByOrNull { daysLeft(it) }!!.customerName + " خلال " + daysLeft(dueContracts.minByOrNull { daysLeft(it) }!!) + " يوم",
                        if (dueContracts.isEmpty()) Pal.ink else Pal.amber, Modifier.weight(1f), wide)
                    KpiCard("عروض أسعار معلقة", pendingQuotes.size.toString(),
                        if (pendingQuotes.isEmpty()) "مفيش عرض معلق"
                        else money(pendingQuotes.sumOf { it.net }) + " ج.م",
                        Pal.ink, Modifier.weight(1f), wide)
                }
            }
            if (wide) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                kpis()
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    CardBox(Modifier.weight(1f).fillMaxHeight()) { OrdersPanel(store, todayOrders, true) }
                    CardBox(Modifier.weight(1f).fillMaxHeight()) { ContractsPanel(contracts, liveContracts.size, dueContracts, revenue, true) }
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    CardBox(Modifier.weight(1f).fillMaxHeight()) { SerialsPanel(installedToday, outToday, returnedToday, true) }
                    CardBox(Modifier.weight(1f).fillMaxHeight()) { MovementPanel(store, orders, invoices, quotes, t, true) }
                }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                kpis()
                CardBox(Modifier.fillMaxWidth(), pad = 12) { OrdersPanel(store, todayOrders, false) }
                CardBox(Modifier.fillMaxWidth(), pad = 12) { ContractsPanel(contracts, liveContracts.size, dueContracts, revenue, false) }
                CardBox(Modifier.fillMaxWidth(), pad = 12) { SerialsPanel(installedToday, outToday, returnedToday, false) }
                CardBox(Modifier.fillMaxWidth(), pad = 12) { MovementPanel(store, orders, invoices, quotes, t, false) }
            }
        }
    }
}

// الوضع الواسع شبكة ٢×٢: ارتفاع كل صف = قد أطول كارت فيه (IntrinsicSize.Min)،
// فالكارتين في الصف بيبقوا نفس الطول ومفيش صف بيتقطع من تحت ولا سكرول جوّه پانل.
@Composable
private fun panelCol(wide: Boolean): Modifier =
    if (wide) Modifier.fillMaxSize() else Modifier.fillMaxWidth()

@Composable
private fun KpiCard(label: String, value: String, sub: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier, wide: Boolean) {
    CardBox(modifier, pad = if (wide) 12 else 10) {
        Text(label, color = Pal.ink2, fontSize = fs(if (wide) 15 else 13), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = color, fontSize = fs(if (wide) 28 else 24), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
        Text(sub, color = Pal.ink2, fontSize = fs(if (wide) 13 else 11), fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PanelTitle(title: String, badge: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        Spacer(Modifier.width(dp(8)))
        Text(badge, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.height(dp(2)))
}

@Composable
private fun StatRow(label: String, detail: String, count: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(96)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(count, color = color, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
    Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
}

@Composable
private fun OrdersPanel(store: Store, todayOrders: List<WorkOrder>, wide: Boolean) {
    Column(panelCol(wide)) {
        // خمس حالات دايمًا، حتى لو الصف فاضي: نفس شكل التصميم، ومفيش صف بيختفي بالسكوت.
        val rows = listOf(
            "new" to todayOrders.filter { it.status == "new" },
            "scheduled" to todayOrders.filter { it.status == "scheduled" || it.status == "onway" },
            "working" to todayOrders.filter { it.status == "working" },
            "done" to todayOrders.filter { it.status == "done" },
            "canceled" to todayOrders.filter { it.status == "canceled" }
        )
        // العنوان بيحمل الإجمالي بس — التفصيل في الصفوف نفسها، ومفيش سطر مجموع بيتقطع تحت.
        PanelTitle("أوامر الشغل", todayOrders.size.toString() + " النهاردة")
        rows.forEach { (s, list) ->
            val who = list.map { if (it.technician.isNotBlank()) it.technician else it.customerName }.distinct().take(2).joinToString(" · ")
            val color = when (s) { "done" -> Pal.tealDeep; "canceled" -> Pal.red; else -> Pal.ink }
            StatRow(workOrderShortLabel(s), if (list.isEmpty()) "—" else who.ifBlank { "مش متعيّن فني" }, list.size.toString(), color)
        }

    }
}

@Composable
private fun ContractsPanel(contracts: List<MaintenanceContract>, activeCount: Int, due: List<MaintenanceContract>, revenue: Double, wide: Boolean) {
    Column(panelCol(wide)) {
        PanelTitle("العقود", contracts.size.toString())
        StatRow("ساري", "مش محتاج تجديد", (contracts.size - due.size - contracts.count { contractStatus(it) == "منتهي" }).toString(), Pal.tealDeep)
        StatRow("قرب ينتهي", if (due.isEmpty()) "—" else due.joinToString(" · ") { it.customerName }.take(40), due.size.toString(), Pal.amber)
        StatRow("منتهي", "محتاج تجديد", contracts.count { contractStatus(it) == "منتهي" }.toString(), Pal.red)
        val ended = contracts.count { contractStatus(it) == "منتهي" }
        Text((contracts.size - due.size - ended).toString() + " + " + due.size + " + " + ended + " = " + contracts.size + " · إيراد السنة " + money(revenue) + " ج.م",
             color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = dp(4)))
    }
}

@Composable
private fun SerialsPanel(installed: List<SerialUnit>, out: List<SerialUnit>, returned: List<SerialUnit>, wide: Boolean) {
    Column(panelCol(wide)) {
        PanelTitle("سيريالات النهاردة", (installed.size + out.size + returned.size).toString() + " سيريال")
        StatRow("اتسجل تركيب", installed.joinToString(" · ") { it.itemName.ifBlank { it.serial } }.take(40).ifBlank { "—" }, installed.size.toString(), Pal.tealDeep)
        StatRow("خرج للتركيب", out.joinToString(" · ") { it.customerName.ifBlank { it.serial } }.take(40).ifBlank { "—" }, out.size.toString(), Pal.ink)
        StatRow("مرتجع", returned.joinToString(" · ") { it.customerName.ifBlank { it.serial } }.take(40).ifBlank { "—" }, returned.size.toString(), Pal.red)
        Text(installed.size.toString() + " + " + out.size + " + " + returned.size + " = " + (installed.size + out.size + returned.size) + " سيريال · التركيب بيتسجل عند التركيب مش عند البيع",
             color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 2, modifier = Modifier.padding(top = dp(2)))
    }
}

@Composable
private fun MovementPanel(store: Store, orders: List<WorkOrder>, invoices: List<Invoice>, quotes: List<ProjectQuote>, t: String, wide: Boolean) {
    data class Move(val at: String, val doc: String, val who: String, val kind: String, val value: Double, val state: String)
    val moves = ArrayList<Move>()
    orders.filter { it.createdAt.take(10) == t || it.dueAt.take(10) == t }.forEach {
        moves += Move(it.dueAt.ifBlank { it.createdAt }, "W-" + it.no, it.customerName, workOrderKindLabel(it.kind), it.value, workOrderShortLabel(it.status))
    }
    invoices.forEach { moves += Move(it.ts, "فاتورة " + it.id, it.customerName.ifBlank { "عميل نقدي" }, "بيع", it.total, "محصلة") }
    quotes.filter { it.createdAt.take(10) == t }.forEach {
        moves += Move(it.createdAt, "Q-" + it.no, it.customerName, "عرض سعر", it.net, quoteState(it))
    }
    val shown = moves.sortedByDescending { it.at }.take(3)   // ٣ صفوف في الوضعين — العدد الكلي في العنوان
    val workToday = moves.filter { it.kind != "عرض سعر" }.sumOf { it.value }
    Column(panelCol(wide)) {
        PanelTitle("آخر الحركة النهاردة", moves.size.toString() + " حركة")
        Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), horizontalArrangement = Arrangement.spacedBy(dp(5))) {
            Text("الوقت", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(58)), maxLines = 1)
            Text("المستند", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(78)), maxLines = 1)
            Text("العميل", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
            Text("النوع", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(60)), maxLines = 1)
            Text("القيمة", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(64)), maxLines = 1)
            Text("الحالة", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(64)), maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
        if (shown.isEmpty()) Text("مفيش حركة النهاردة لسه.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.padding(dp(6)))
        shown.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), horizontalArrangement = Arrangement.spacedBy(dp(5)), verticalAlignment = Alignment.CenterVertically) {
                Text(if (m.at.length >= 16) fmtTime(m.at) else "—", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(58)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.doc, color = Pal.ink, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.who, color = Pal.ink, fontSize = fs(13), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.kind, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(60)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (m.value > 0) money(m.value) else "—", color = Pal.ink, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(64)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.state, color = Pal.tealDeep, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(64)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
        }
        Text("شغل النهاردة " + money(workToday) + " ج.م · عرض السعر مش داخل المبيعات",
             color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = dp(2)))
    }
}
