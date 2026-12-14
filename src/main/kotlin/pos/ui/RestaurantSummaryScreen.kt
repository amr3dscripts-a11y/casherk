package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * شاشة ٨ — ملخص المطعم: قراءة بس، كل رقم من الشاشة اللي جنبه.
 * الصالة (حالة الطاولات) · المطبخ (التكتات بحالتها) · الفلوس النهاردة (صالة/سفري/خدمة) · آخر ٥ فواتير.
 */
@Composable
fun RestaurantSummaryScreen(store: Store, user: User, onClose: () -> Unit) {
    val n = store.tablesN()
    val orders = store.db.tableOrders.filter { it.table in 1..n }
    val openBill = orders.count { it.billAt.isNotBlank() }
    val busy = orders.count { it.billAt.isBlank() }
    val today = today()
    val bookings = store.tableBookingsOn(today)
    val confirmed = bookings.count { it.status == "booked" }
    val arrived = bookings.count { it.status == "arrived" }
    val cancelled = bookings.count { it.status == "cancelled" }
    val reservedTables = bookings.filter { it.status == "booked" }.map { it.table }.distinct()
    val free = (n - orders.size - reservedTables.count { t -> orders.none { it.table == t } }).coerceAtLeast(0)

    val tickets = store.kitchenTickets()
    val fresh = tickets.count { it.startedAt.isBlank() && it.servedAt.isBlank() }
    val working = tickets.count { it.startedAt.isNotBlank() && it.readyAt.isBlank() && it.servedAt.isBlank() }
    val ready = tickets.count { it.readyAt.isNotBlank() && it.servedAt.isBlank() }
    val oldest = tickets.map { store.minutesSince(it.sentAt) }.maxOrNull() ?: 0

    val invToday = store.db.invoices.filter { it.ts.take(10) == today }
    val hallInv = invToday.filter { it.table in 1 until TableState.TAKE }
    val awayInv = invToday.filter { it.table !in 1 until TableState.TAKE }
    val hallSales = hallInv.sumOf { it.total }
    val awaySales = awayInv.sumOf { it.total }
    val serviceSum = invToday.sumOf { it.service }
    val avg = if (invToday.isEmpty()) 0.0 else (hallSales + awaySales) / invToday.size

    Column(Modifier.fillMaxSize().padding(horizontal = dp(14), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Text("ملخص المطعم", color = Pal.tealDeep, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("· الصالة والمطبخ والحجوزات — كل رقم من الشاشة اللي جنبه", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            Text(fmtDate(today), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            GhostBtn("↑ فوق", { }, Modifier.width(dp(96)), height = 44)
            GhostBtn("رجوع", onClose, Modifier.width(dp(110)), height = 44)
        }

        // ---------- الأربعة الكبار ----------
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            Big("طاولات مشغولة", "${orders.size} من $n", "$openBill في الحساب · ${reservedTables.size} محجوزة · $free فاضية", Pal.tealDeep, Modifier.weight(1f))
            Big("أوردرات المطبخ", tickets.size.toString(), "$fresh جديد + $working بيتعمل + $ready جاهز", Pal.amber, Modifier.weight(1f))
            Big("حجوزات الليلة", confirmed.toString(), "مؤكد · $arrived وصل · $cancelled ملغي", Pal.ink, Modifier.weight(1f))
            Big("متوسط الفاتورة", money(avg), "${money(hallSales + awaySales)} ÷ ${invToday.size} فاتورة", Pal.tealDeep, Modifier.weight(1f))
        }

        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.Top) {
                // ---------- الصالة ----------
                CardBox(Modifier.weight(1f)) {
                    Text("الصالة · $n طاولة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Line("شيك مفتوح", busy.toString())
                    Line("في الحساب", openBill.toString())
                    Line("محجوزة", reservedTables.size.toString())
                    Line("فاضية", free.toString())
                    Text("$busy + $openBill + ${reservedTables.size} + $free = $n طاولة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
                // ---------- المطبخ ----------
                CardBox(Modifier.weight(1f)) {
                    Text("المطبخ · ${tickets.size} أوردر", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Line("جديد", fresh.toString())
                    Line("بيتعمل", working.toString())
                    Line("جاهز", ready.toString())
                    Line("أطول تكت", "$oldest دقيقة")
                }
                // ---------- الفلوس ----------
                CardBox(Modifier.weight(1f)) {
                    Text("الفلوس النهاردة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Line("مبيعات الصالة (${hallInv.size} فاتورة)", money(hallSales))
                    Line("تيك أواي وتوصيل (${awayInv.size} فاتورة)", money(awaySales))
                    Line("نسبة خدمة محصلة", money(serviceSum))
                    Text("${money(hallSales)} + ${money(awaySales)} = ${money(hallSales + awaySales)} ÷ ${invToday.size} فاتورة = ${money(avg)}",
                        color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
            }

            // ---------- آخر ٥ فواتير ----------
            CardBox(Modifier.fillMaxWidth()) {
                Text("آخر ٥ فواتير · ${invToday.size} من ${store.db.invoices.size}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(4)))
                Row(Modifier.fillMaxWidth().padding(horizontal = dp(6))) {
                    Text("الوقت", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)))
                    Text("الطاولة", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)))
                    Text("البنود", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(60)))
                    Text("قبل الخدمة", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)))
                    Text("الخدمة", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(80)))
                    Text("الإجمالي", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)))
                }
                invToday.sortedByDescending { it.ts }.take(5).forEach { inv ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = dp(6), vertical = dp(3)), verticalAlignment = Alignment.CenterVertically) {
                        Text(fmtTime(inv.ts), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(70)))
                        Text(if (inv.table in 1 until TableState.TAKE) TableState.label(inv.table) else "تيك أواي", color = Pal.ink, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(110)))
                        Text(inv.lines.size.toString(), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(60)))
                        Text(money(inv.total - inv.service - inv.taxAdded), color = Pal.ink, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(90)))
                        Text(if (inv.service > 0.004) money(inv.service) else "مش بتتحسب", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(80)))
                        Text(money(inv.total), color = Pal.ink, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)))
                    }
                }
                if (invToday.isEmpty()) Text("مفيش فواتير النهاردة لسه", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    }
}

@Composable
private fun Big(title: String, value: String, sub: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(dp(12))).background(Pal.white).padding(dp(10))) {
        Text(title, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
        Text(value, color = color, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
        Text(sub, color = Pal.ink2, fontSize = fs(12), fontFamily = Body, maxLines = 1)
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
        Text(value, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}
