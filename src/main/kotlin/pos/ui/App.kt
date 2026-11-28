package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pos.AppInfo
import pos.data.SaleLine
import pos.data.Store
import pos.data.User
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
    var tab by remember { mutableStateOf("sale") }
    var scale by remember { mutableStateOf(store.db.settings.uiScale.coerceIn(0.9f, 1.4f)) }
    var user by remember { mutableStateOf(store.defaultUser()) }
    var showSwitch by remember { mutableStateOf(false) }
    val cart = remember { mutableStateListOf<SaleLine>() }
    var toast by remember { mutableStateOf("") }

    // لو الاسم أو الصلاحية اتغيروا من الإعدادات، نحدّث الحساب الحالي
    store.db.users.firstOrNull { it.id == user.id }?.let { fresh -> if (fresh != user) user = fresh }

    val isManager = user.role == "manager"
    val tabs = if (isManager)
        listOf("sale" to "البيع", "stock" to "المخزون", "offers" to "العروض", "raise" to "رفع الأسعار", "day" to "آخر اليوم", "summary" to "الملخص", "settings" to "الإعدادات")
    else
        listOf("sale" to "البيع", "day" to "آخر اليوم")
    if (tabs.none { it.first == tab }) tab = "sale"

    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            kotlinx.coroutines.delay(3200)
            toast = ""
        }
    }

    CompositionLocalProvider(LocalScale provides scale, LocalLayoutDirection provides LayoutDirection.Rtl) {
        AppTheme(scale) {
            Row(Modifier.fillMaxSize().background(Pal.sand)) {
                Sidebar(tab, tabs, user, scale,
                    onTab = { tab = it },
                    onScale = { scale = it; store.setScale(it) },
                    onSwitch = { showSwitch = true })
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (tab) {
                        "sale" -> SaleScreen(store, cart, user) { toast = it }
                        "stock" -> if (isManager) StockScreen(store) { toast = it }
                        "offers" -> if (isManager) OffersScreen(store) { toast = it }
                        "raise" -> if (isManager) PriceRaiseScreen(store) { toast = it }
                        "settings" -> if (isManager) SettingsScreen(store) { toast = it }
                        "summary" -> if (isManager) SummaryScreen(store, user) { toast = it } else DayScreen(store, user) { toast = it }
                        else -> DayScreen(store, user) { toast = it }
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

    if (showSwitch) {
        SwitchUserDialog(store, current = user, onDismiss = { showSwitch = false }, onPicked = { u ->
            user = u
            showSwitch = false
            toast = "أهلًا ${u.name} — ${if (u.role == "manager") "حساب مدير" else "حساب موظف"}"
        })
    }
}

@Composable
private fun SwitchUserDialog(store: Store, current: User, onDismiss: () -> Unit, onPicked: (User) -> Unit) {
    var picked by remember { mutableStateOf<User?>(null) }
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val u = picked ?: return@TextButton
                if (store.checkPin(u.id, pin)) onPicked(u) else { wrong = true; pin = "" }
            }) { Text("دخول", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("تبديل الحساب", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(420))) {
                store.db.users.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = dp(8))
                            .clip(RoundedCornerShape(dp(12)))
                            .background(if (picked?.id == u.id) Pal.tealSoft else Pal.sand)
                            .border(androidx.compose.foundation.BorderStroke(dp(1.2f), if (picked?.id == u.id) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(12)))
                            .clickable { picked = u; wrong = false }
                            .padding(horizontal = dp(16), vertical = dp(12)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name + if (u.id == current.id) " (الحالي)" else "", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text(if (u.role == "manager") "مدير — صلاحيات كاملة" else "موظف — بيع وإرجاع", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                    }
                }
                if (picked != null) {
                    Spacer(Modifier.height(dp(8)))
                    Text("كود الدخول (PIN)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); wrong = false }, "••••", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                    if (wrong) {
                        Spacer(Modifier.height(dp(6)))
                        Text("الكود غلط، جرب تاني", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    }
                }
            }
        }
    )
}

@Composable
private fun Sidebar(tab: String, tabs: List<Pair<String, String>>, user: User, scale: Float,
                    onTab: (String) -> Unit, onScale: (Float) -> Unit, onSwitch: () -> Unit) {
    Column(
        Modifier.width(dp(250)).fillMaxHeight().background(Pal.sidebar).padding(horizontal = dp(18), vertical = dp(24))
    ) {
        Text(AppInfo.NAME, color = Pal.white, fontSize = fs(27), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(4)))
        Text(AppInfo.SUB, color = Pal.sidebarText, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(24)))
        tabs.forEach { (key, label) ->
            val on = key == tab
            Row(
                Modifier.fillMaxWidth().padding(bottom = dp(8))
                    .clip(RoundedCornerShape(dp(12)))
                    .background(if (on) Pal.sidebarSoft else Color.Transparent)
                    .clickable { onTab(key) }
                    .padding(horizontal = dp(14), vertical = dp(15)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = if (on) Pal.white else Pal.sidebarText, fontSize = fs(20),
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
            }
        }
        Spacer(Modifier.weight(1f))
        // الحساب الحالي
        Row(
            Modifier.fillMaxWidth().padding(bottom = dp(14))
                .clip(RoundedCornerShape(dp(12)))
                .background(Pal.sidebarSoft)
                .clickable { onSwitch() }
                .padding(horizontal = dp(14), vertical = dp(12)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(user.name, color = Pal.white, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text(if (user.role == "manager") "مدير" else "موظف", color = Pal.sidebarText, fontSize = fs(13), fontFamily = Body)
            }
            Text("تبديل", color = Pal.sidebarText, fontSize = fs(14), fontFamily = Body)
        }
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
