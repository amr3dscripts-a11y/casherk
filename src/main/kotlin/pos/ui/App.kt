package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
    var userId by remember { mutableStateOf<String?>(null) }
    var scale by remember { mutableStateOf(store.db.settings.uiScale.coerceIn(0.9f, 1.4f)) }
    remember { ThemeState.dark = store.db.settings.darkMode; 0 }
    val onScale: (Float) -> Unit = { scale = it; store.setScale(it) }
    val onDark: (Boolean) -> Unit = { ThemeState.dark = it; store.setDark(it) }
    val uid = userId
    if (store.needsSetup || uid == null) {
        CompositionLocalProvider(LocalScale provides scale, LocalLayoutDirection provides LayoutDirection.Rtl) {
            AppTheme(scale) {
                Box(Modifier.fillMaxSize().background(Pal.sand)) {
                    if (store.needsSetup) SetupScreen(store) else LoginScreen(store) { userId = it.id }
                    Box(Modifier.align(Alignment.TopEnd).padding(dp(14))) { DisplayControls(scale, onScale, onDark) }
                }
            }
        }
    } else {
        key(uid) {
            AppMain(store, uid, scale, onScale = onScale, onDark = onDark, onLogout = { userId = null })
        }
    }
}

/** حجم الخط والوضع الداكن: ظاهرين دايمًا فوق، مهما كبّر الخط */
@Composable
fun DisplayControls(scale: Float, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit) {
    @Composable fun btn(t: String, on: () -> Unit) {
        Box(
            Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.white)
                .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(10)))
                .clickable { on() }.padding(horizontal = dp(14), vertical = dp(8)),
            contentAlignment = Alignment.Center
        ) { Text(t, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
        btn("A−") { onScale((scale - 0.1f).coerceAtLeast(0.9f)) }
        btn("A+") { onScale((scale + 0.1f).coerceAtMost(1.4f)) }
        btn(if (ThemeState.dark) "الوضع الفاتح" else "الوضع الداكن") { onDark(!ThemeState.dark) }
    }
}

@Composable
private fun AppMain(store: Store, userId: String, scale: Float, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit, onLogout: () -> Unit) {
    var tab by remember { mutableStateOf("sale") }
    val user = store.db.users.firstOrNull { it.id == userId }
    if (user == null) { LaunchedEffect(Unit) { onLogout() }; return }
    val cart = remember { mutableStateListOf<SaleLine>() }
    var toast by remember { mutableStateOf("") }

    val isManager = user.role == "manager"
    val tabs = if (isManager)
        listOf("sale" to "البيع", "stock" to "المخزون", "suppliers" to "الموردين", "customers" to "العملاء", "stocktake" to "الجرد", "purchases" to "المشتريات", "expenses" to (store.unseenExpenses(user.id).let { if (it > 0) "المصروفات ($it)" else "المصروفات" }), "staff" to "ترتيب الموظفين", "offers" to "العروض", "raise" to "رفع الأسعار", "day" to "آخر اليوم", "summary" to "الملخص", "settings" to "الإعدادات")
    else
        listOf("sale" to "البيع")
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
                Sidebar(tab, tabs, user,
                    onTab = { tab = it },
                    onLogout = onLogout)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    RoleBar(user, scale, onScale, onDark)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        "sale" -> SaleScreen(store, cart, user) { toast = it }
                        "stock" -> if (isManager) StockScreen(store, user) { toast = it }
                        "suppliers" -> if (isManager) SuppliersScreen(store) { toast = it }
                        "customers" -> if (isManager) CustomersScreen(store, user) { toast = it }
                        "stocktake" -> if (isManager) StocktakeScreen(store, user) { toast = it }
                        "expenses" -> if (isManager) ExpensesScreen(store, user) { toast = it }
                        "purchases" -> if (isManager) PurchasesScreen(store) { toast = it }
                        "staff" -> if (isManager) StaffScreen(store, user) { toast = it }
                        "offers" -> if (isManager) OffersScreen(store) { toast = it }
                        "raise" -> if (isManager) PriceRaiseScreen(store) { toast = it }
                        "settings" -> if (isManager) SettingsScreen(store) { toast = it }
                        "summary" -> if (isManager) SummaryScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "day" -> if (isManager) DayScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        else -> SaleScreen(store, cart, user) { toast = it }
                    }
                    if (toast.isNotEmpty()) {
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = dp(14))
                                .clip(RoundedCornerShape(dp(12)))
                                .background(Pal.tealBtn)
                                .padding(horizontal = dp(20), vertical = dp(12))
                        ) {
                            Text(toast, color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun RoleBadge(user: User) {
    val mgr = user.role == "manager"
    Box(
        Modifier.clip(RoundedCornerShape(dp(50))).background(if (mgr) Pal.tealBtn else Pal.amberBtn)
            .padding(horizontal = dp(14), vertical = dp(4))
    ) { Text(if (mgr) "مدير" else "موظف", color = Pal.onAccent, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
}

@Composable
private fun RoleBar(user: User, scale: Float, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit) {
    val mgr = user.role == "manager"
    Row(
        Modifier.fillMaxWidth().background(if (mgr) Pal.tealSoft else Pal.amberSoft)
            .padding(horizontal = dp(24), vertical = dp(8)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("شغال بحساب:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.width(dp(8)))
        Text(user.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        Spacer(Modifier.width(dp(10)))
        RoleBadge(user)
        Spacer(Modifier.weight(1f))
        DisplayControls(scale, onScale, onDark)
    }
}

@Composable
private fun Sidebar(tab: String, tabs: List<Pair<String, String>>, user: User,
                    onTab: (String) -> Unit, onLogout: () -> Unit) {
    Column(
        Modifier.width(dp(250)).fillMaxHeight().background(Pal.sidebar).padding(horizontal = dp(18), vertical = dp(24))
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(AppInfo.NAME, color = Pal.onAccent, fontSize = fs(27), fontWeight = FontWeight.Bold, fontFamily = Head)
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
                        .padding(horizontal = dp(14), vertical = dp(11)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = if (on) Pal.onAccent else Pal.sidebarText, fontSize = fs(20),
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
                }
            }
        }
        Spacer(Modifier.height(dp(10)))
        Column(
            Modifier.fillMaxWidth().padding(bottom = dp(10))
                .clip(RoundedCornerShape(dp(12)))
                .background(Pal.sidebarSoft)
                .padding(horizontal = dp(14), vertical = dp(12))
        ) {
            Text(user.name, color = Pal.onAccent, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(6)))
            Row { RoleBadge(user) }
            Spacer(Modifier.height(dp(10)))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Color.White)
                    .clickable { onLogout() }.padding(vertical = dp(10)),
                contentAlignment = Alignment.Center
            ) { Text("تسجيل خروج", color = Color(0xFFD41F2D), fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
        }
        Text("نسخة ${AppInfo.VERSION}", color = Pal.sidebarText, fontSize = fs(13), fontFamily = Body)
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

@Composable
private fun LoginScreen(store: Store, onLogin: (User) -> Unit) {
    var username by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var fails by remember { mutableStateOf(0) }
    var lockedUntil by remember { mutableStateOf(0L) }
    var locked by remember { mutableStateOf(false) }
    LaunchedEffect(locked) {
        if (locked) {
            kotlinx.coroutines.delay((lockedUntil - System.currentTimeMillis()).coerceAtLeast(0))
            locked = false; fails = 0
        }
    }
    fun submit() {
        if (locked) return
        val u = store.login(username, pin)
        if (u != null) { onLogin(u); return }
        wrong = true; pin = ""; fails++
        if (fails >= 5) { lockedUntil = System.currentTimeMillis() + 30_000; locked = true }
    }
    Box(Modifier.fillMaxSize().background(Pal.sand), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(dp(480)).clip(RoundedCornerShape(dp(20))).background(Pal.white).padding(dp(32)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(AppInfo.NAME, color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text(AppInfo.SUB, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(22)))
            Text("تسجيل الدخول", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(16)))
            Text("اسم الدخول", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(dp(6)))
            BigField(username, { username = it.filter { c -> !c.isWhitespace() }; wrong = false }, "اسم الدخول", Modifier.fillMaxWidth(), height = 62)
            Spacer(Modifier.height(dp(12)))
            Text("الكود", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(dp(6)))
            BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); wrong = false }, "••••", Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
            if (locked) {
                Spacer(Modifier.height(dp(8)))
                Text("محاولات كتير غلط، استنى نص دقيقة وجرب تاني", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            } else if (wrong) {
                Spacer(Modifier.height(dp(8)))
                Text("البيانات غلط", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            Spacer(Modifier.height(dp(16)))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(if (locked) Pal.ink2 else Pal.tealBtn)
                    .clickable { submit() }.padding(vertical = dp(16)),
                contentAlignment = Alignment.Center
            ) { Text("دخول", color = Pal.onAccent, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body) }
        }
    }
}

@Composable
private fun SetupScreen(store: Store) {
    var shop by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    fun go() {
        error = when {
            shop.isBlank() -> "اكتب اسم المحل"
            name.isBlank() -> "اكتب اسمك"
            username.isBlank() -> "اكتب اسم الدخول"
            pin.length != 4 -> "الكود لازم 4 أرقام"
            pin != pin2 -> "الكودين مش زي بعض"
            else -> ""
        }
        if (error.isEmpty()) store.completeSetup(shop, name, username, pin)
    }
    Box(Modifier.fillMaxSize().background(Pal.sand), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(dp(520)).clip(RoundedCornerShape(dp(20))).background(Pal.white).padding(dp(32)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(AppInfo.NAME, color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("أول مرة؟ جهّز المحل في دقيقة", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(16)))
            @Composable fun lab(t: String) {
                Text(t, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(dp(5)))
            }
            lab("اسم المحل (بيظهر على الفاتورة)")
            BigField(shop, { shop = it; error = "" }, "مثال: محل النور للموبايلات", Modifier.fillMaxWidth(), height = 58)
            Spacer(Modifier.height(dp(10)))
            lab("اسمك (المدير)")
            BigField(name, { name = it; error = "" }, "الاسم", Modifier.fillMaxWidth(), height = 58)
            Spacer(Modifier.height(dp(10)))
            lab("اسم الدخول (بدون مسافات)")
            BigField(username, { username = it.filter { c -> !c.isWhitespace() }; error = "" }, "مثال: manager", Modifier.fillMaxWidth(), height = 58)
            Spacer(Modifier.height(dp(10)))
            lab("الكود (4 أرقام)")
            BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); error = "" }, "••••", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
            Spacer(Modifier.height(dp(10)))
            lab("أعد كتابة الكود")
            BigField(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(4); error = "" }, "••••", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
            if (error.isNotEmpty()) {
                Spacer(Modifier.height(dp(8)))
                Text(error, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            Spacer(Modifier.height(dp(16)))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(Pal.tealBtn)
                    .clickable { go() }.padding(vertical = dp(16)),
                contentAlignment = Alignment.Center
            ) { Text("ابدأ", color = Pal.onAccent, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body) }
            Spacer(Modifier.height(dp(14)))
            RestoreFromGoogle(store)
            Spacer(Modifier.height(dp(10)))
            Text("بعدها تضيف الأصناف من شاشة المخزون، والموظفين من الإعدادات.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
    }
}
