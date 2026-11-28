package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pos.AppInfo
import pos.data.SaleLine
import pos.data.Store
import java.time.LocalDate

private val daysAr = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
private val monthsAr = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

fun dateAr(d: LocalDate = LocalDate.now()): String =
    "${daysAr[d.dayOfWeek.value % 7]} ${d.dayOfMonth} ${monthsAr[d.monthValue - 1]} ${d.year}"

@Composable
fun App(store: Store) {
    var tab by remember { mutableStateOf(0) }
    var scale by remember { mutableStateOf(store.db.settings.uiScale.coerceIn(0.9f, 1.4f)) }
    val cart = remember { mutableStateListOf<SaleLine>() }
    var toast by remember { mutableStateOf("") }

    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            kotlinx.coroutines.delay(3200)
            toast = ""
        }
    }

    CompositionLocalProvider(LocalScale provides scale, LocalLayoutDirection provides LayoutDirection.Rtl) {
        AppTheme(scale) {
            Row(Modifier.fillMaxSize().background(Pal.sand)) {
                Sidebar(tab, scale,
                    onTab = { tab = it },
                    onScale = { scale = it; store.setScale(it) })
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (tab) {
                        0 -> SaleScreen(store, cart) { toast = it }
                        1 -> StockScreen(store) { toast = it }
                        2 -> PriceRaiseScreen(store) { toast = it }
                        else -> DayScreen(store) { toast = it }
                    }
                    if (toast.isNotEmpty()) {
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = dp(14))
                                .clip(RoundedCornerShape(dp(12)))
                                .background(Pal.tealDeep)
                                .padding(horizontal = dp(20), vertical = dp(12))
                        ) {
                            Text(toast, color = Pal.white, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Sidebar(tab: Int, scale: Float, onTab: (Int) -> Unit, onScale: (Float) -> Unit) {
    val items = listOf("البيع", "المخزون", "رفع الأسعار", "آخر اليوم")
    Column(
        Modifier.width(dp(250)).fillMaxHeight().background(Pal.sidebar).padding(horizontal = dp(18), vertical = dp(24))
    ) {
        Text(AppInfo.NAME, color = Pal.white, fontSize = fs(27), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(4)))
        Text(AppInfo.SUB, color = Pal.sidebarText, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(28)))
        items.forEachIndexed { i, label ->
            val on = i == tab
            Row(
                Modifier.fillMaxWidth().padding(bottom = dp(8))
                    .clip(RoundedCornerShape(dp(12)))
                    .background(if (on) Pal.sidebarSoft else Color.Transparent)
                    .clickable { onTab(i) }
                    .padding(horizontal = dp(14), vertical = dp(15)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = if (on) Pal.white else Pal.sidebarText, fontSize = fs(20),
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
            }
        }
        Spacer(Modifier.weight(1f))
        Text("حجم الخط", color = Pal.sidebarText, fontSize = fs(14), fontFamily = Body)
        Spacer(Modifier.height(dp(8)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            Box(
                Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.sidebarSoft)
                    .clickable { onScale((scale - 0.1f).coerceAtLeast(0.9f)) }
                    .padding(horizontal = dp(14), vertical = dp(8))
            ) { Text("A−", color = Pal.white, fontSize = fs(17), fontWeight = FontWeight.Bold) }
            Box(
                Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.sidebarSoft)
                    .clickable { onScale((scale + 0.1f).coerceAtMost(1.4f)) }
                    .padding(horizontal = dp(14), vertical = dp(8))
            ) { Text("A+", color = Pal.white, fontSize = fs(17), fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(dp(18)))
        Text("نسخة تجريبية ${AppInfo.VERSION}", color = Pal.sidebarText, fontSize = fs(13), fontFamily = Body)
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(title, color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text(subtitle, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}
