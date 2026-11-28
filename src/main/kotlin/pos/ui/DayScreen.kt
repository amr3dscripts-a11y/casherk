package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pos.data.*

@Composable
fun DayScreen(store: Store, user: User, toast: (String) -> Unit) {
    val isManager = user.role == "manager"
    val sales = if (isManager) store.salesOf() else store.salesOf().filter { it.sellerName == user.name }
    val returns = store.returnsOf()
    val revenue = store.revenueOf()
    val profit = store.profitOf()
    val soldLines = sales.flatMap { it.lines }.groupBy { it.name }
        .map { (name, lines) -> Triple(name, lines.sumOf { it.qty }, lines.sumOf { it.total }) }
        .sortedByDescending { it.second }
    val low = store.db.items.filter { it.low }

    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader(if (isManager) "آخر اليوم" else "مبيعاتي النهاردة", dateAr()) {
            GhostBtn("حفظ تقرير اليوم", {
                val f = store.closeDay()
                toast(if (f != null) "التقرير اتحفظ: ${f.name}" else "حصلت مشكلة في حفظ التقرير")
            }, Modifier.width(dp(210)), height = 56)
        }
        Spacer(Modifier.height(dp(18)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            StatCard(if (isManager) "مبيعات اليوم" else "مبيعاتي", "${money(sales.sumOf { it.total })} ج.م", "${sales.size} فاتورة", Modifier.weight(1f))
            if (isManager) StatCard("الربح التقديري", "${money(profit)} ج.م", "على أسعار الشراء المسجلة", Modifier.weight(1f), Pal.tealDeep)
            StatCard("مرتجعات", "${returns.size}", if (returns.isEmpty()) "مفيش النهاردة" else "اترجعت للمخزون", Modifier.weight(1f))
            StatCard("أصناف قربت تخلص", "${low.size}", "راجعها قبل بكرة", Modifier.weight(1f), if (low.isEmpty()) Pal.ink else Pal.red)
        }
        Spacer(Modifier.height(dp(18)))
        Row(Modifier.weight(1f)) {
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Text(if (isManager) "فواتير اليوم" else "فواتيري النهاردة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(10)))
                HLine()
                if (sales.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("مفيش مبيعات النهاردة لسه", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(sales.reversed(), key = { it.id }) { inv ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(11)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("فاتورة #${inv.id}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(
                                        fmtTime(inv.ts) + " — " + inv.lines.joinToString("، ") { "${it.name} ×${it.qty}" } +
                                            (if (inv.sellerName.isNotBlank()) " — ${inv.sellerName}" else "") +
                                            (if (inv.offerName.isNotBlank()) " — ${inv.offerName} (−${money(inv.discount)})" else ""),
                                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                Text("${money(inv.total)} ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold,
                                    fontFamily = Head, textAlign = TextAlign.End)
                            }
                            HLine()
                        }
                    }
                }
            }
            Spacer(Modifier.width(dp(18)))
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Text("الأصناف المباعة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(10)))
                HLine()
                if (soldLines.isEmpty()) {
                    Box(Modifier.height(dp(90)), contentAlignment = Alignment.Center) {
                        Text("—", color = Pal.ink2, fontSize = fs(18))
                    }
                } else {
                    soldLines.forEach { (name, q, t) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(9)), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                            Text("× $q", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(60)), textAlign = TextAlign.Center)
                            Text("${money(t)} ج.م", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold,
                                fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(16)))
                Text("أصناف محتاجة طلب", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(8)))
                if (low.isEmpty()) {
                    Text("كل حاجة متغطية", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                } else {
                    low.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.name, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                            Pill("باقي ${item.qty}", Pal.red, Pal.redSoft)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (store.db.settings.lastDayClose.isNotEmpty()) {
                    Text("آخر يوم اتحفظ: ${fmtDate(store.db.settings.lastDayClose)}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
            }
        }
    }
}
