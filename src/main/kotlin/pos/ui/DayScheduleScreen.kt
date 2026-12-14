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
 * جدول اليوم (كاميرات): زيارات التركيب والصيانة على الفني — الموعد والعميل والأمر،
 * ومن هنا بيبدأ الشغل ويقفله بتحصيل. المتأخر بيظهر فوق لأنه اللي بيوجع.
 */
@Composable
fun DayScheduleScreen(store: Store, user: User, toast: (String) -> Unit) {
    var collectId by remember { mutableStateOf("") }
    val t = today()
    val open = store.workOrdersLive().filter { it.open }
    val late = open.filter { it.dueAt.isNotBlank() && it.dueAt.take(10) < t }
    val todays = open.filter { it.dueAt.take(10) == t }
    val visits = (late + todays).distinctBy { it.id }.sortedBy { it.dueAt.ifBlank { "9999" } }
    val installs = visits.count { it.kind == "install" }
    val services = visits.count { it.kind == "service" }
    val others = visits.count { it.kind != "install" && it.kind != "service" }
    val techs = visits.map { it.technician.trim() }.filter { it.isNotBlank() }.distinct()
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val headerW = maxWidth
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("جدول اليوم", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text("كاميرات مراقبة · بند ٣.١٢", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.width(dp(10)))
            Text(fmtDate(t) + " · " + installs + " تركيبات · " + services + " صيانة" + (if (others > 0) " · " + others + " معاينة" else "") + (if (late.isNotEmpty()) " · " + late.size + " متأخر" else ""),
                 color = if (late.isEmpty()) Pal.ink2 else Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold,
                 fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            // على ٩٠٠ سطر العنوان بيضيق: أول فني + عدد الباقي بدل قايمة أسماء بتزق العنوان
            val techLine = if (techs.isEmpty()) "مفيش فني متعيّن"
                           else if (headerW < dp(1080)) "الفنيين: " + techs.first() + (if (techs.size > 1) " +" + (techs.size - 1) else "")
                           else "الفنيين: " + techs.joinToString(" · ")
            Text(techLine, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
        Spacer(Modifier.height(dp(8)))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= dp(1080)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                CardBox(Modifier.weight(1f).fillMaxHeight(), pad = if (wide) 18 else 12) {
                    VisitsCard(store, user, visits, toast, wide) { collectId = it }
                }
                CardBox(Modifier.width(dp(if (wide) 360 else 300)).fillMaxHeight(), pad = if (wide) 18 else 12) {
                    SidePanels(visits, wide)
                }
            }
        }
    }
    if (collectId.isNotBlank()) CollectWorkOrderDialog(store, collectId, user, toast) { collectId = "" }
}

@Composable
private fun VisitsCard(store: Store, user: User, visits: List<WorkOrder>, toast: (String) -> Unit, wide: Boolean, onCollect: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("زيارات النهاردة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.width(dp(8)))
            Text(visits.size.toString() + " زيارة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(2)))
        Row(Modifier.fillMaxWidth().padding(horizontal = dp(6), vertical = dp(3)),
            horizontalArrangement = Arrangement.spacedBy(dp(6)), verticalAlignment = Alignment.CenterVertically) {
            Text("الموعد", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 76 else 64)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("العميل والشغل", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("الأمر", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 66 else 56)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("الحالة", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 84 else 72)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("إجراء", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 190 else 160)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            if (visits.isEmpty()) Text("مفيش زيارات النهاردة. المواعيد بتيجي من أوامر الشغل اللي عليها ميعاد النهاردة.",
                color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.padding(dp(10)))
            visits.forEach { o ->
                val lateVisit = o.dueAt.isNotBlank() && o.dueAt.take(10) < today()
                Row(Modifier.fillMaxWidth().height(dp(if (wide) 58 else 40)).padding(horizontal = dp(6)),
                    horizontalArrangement = Arrangement.spacedBy(dp(6)), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (o.dueAt.isNotBlank()) fmtTime(o.dueAt) else "—",
                         color = if (lateVisit) Pal.red else Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                         modifier = Modifier.width(dp(if (wide) 76 else 64)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Column(Modifier.weight(1f)) {
                        Text(o.customerName + (if (wide && o.address.area.isNotBlank()) " — " + o.address.area else ""),
                             color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (wide) Text(workOrderKindLabel(o.kind) + (if (o.works.isNotBlank()) " · " + o.works else "") + (if (o.technician.isNotBlank()) " · " + o.technician else ""),
                             color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("#" + o.no, color = Pal.ink2, fontSize = fs(14), fontFamily = Body,
                         modifier = Modifier.width(dp(if (wide) 66 else 56)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(workOrderShortLabel(o.status) + (if (lateVisit) " · متأخر" else ""),
                         color = if (lateVisit) Pal.red else Pal.tealDeep, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body,
                         modifier = Modifier.width(dp(if (wide) 84 else 72)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.width(dp(if (wide) 190 else 160)), horizontalArrangement = Arrangement.spacedBy(dp(5))) {
                        GhostBtn("بدء", {
                            val e = store.setWorkOrderStatus(o.id, "working", user, arrived = true)
                            toast(e ?: ("بدأ أمر " + o.no + " — الفني في الموقع"))
                        }, Modifier.weight(1f), height = 34, tint = Pal.tealDeep, enabled = o.status != "working")
                        GhostBtn("تم", { onCollect(o.id) }, Modifier.weight(1f), height = 34)
                    }
                }
                Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
            }
        }
    }
}

@Composable
private fun SidePanels(visits: List<WorkOrder>, wide: Boolean) {
    val parts = visits.flatMap { it.items }.groupBy { it.name.trim().ifBlank { "صنف" } }
        .map { (n, l) -> n to l.sumOf { it.qty } }.sortedByDescending { it.second }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(5))) {
        Text("اللي معاه", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        if (parts.isEmpty()) Text("مفيش أجهزة مسلّمة في زيارات النهاردة.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2)
        parts.take(6).forEach { (n, q) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(n, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (q % 1.0 == 0.0) q.toInt().toString() else q.toString(), color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        if (parts.isNotEmpty()) Text("القطع بتتحول من المخزن للفني، مش بتتباع من عربيته.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 2)
        HLine()
        Text("ملاحظات", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        val notes = visits.filter { it.report.isNotBlank() || it.works.isNotBlank() }
        if (notes.isEmpty()) Text("مفيش ملاحظات على زيارات النهاردة.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2)
        notes.take(5).forEach { o ->
            Text("• " + o.customerName + ": " + (if (o.report.isNotBlank()) o.report else o.works),
                 color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
