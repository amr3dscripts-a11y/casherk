package pos.ui

import androidx.compose.foundation.horizontalScroll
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
import kotlinx.serialization.json.*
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
    ThemeState.type = pos.data.BusinessTypes.effective(store.db.settings)
    val onScale: (Float) -> Unit = { scale = it; store.setScale(it) }
    val onDark: (Boolean) -> Unit = { ThemeState.dark = it; store.setDark(it) }
    val uid = userId
    if (store.loadFailed) {
        CompositionLocalProvider(LocalScale provides scale, LocalLayoutDirection provides LayoutDirection.Rtl) {
            AppTheme(scale) { RecoveryScreen(store) }
        }
        return
    }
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
    var ending by remember { mutableStateOf(false) }
    // أرقام التنبيه فوق أزرار التنقل (للمدير بس): نواقص + جرد مستني + طلبات توريد مفتوحة
    val navBadges: Map<String, Int> = if (isManager) buildMap {
        val pendingCounts = store.db.mobileCounts.count { it.status == "submitted" }
        // التبويب الرئيسي "المخزون" = النواقص + الجرد المستني، عشان الجرد يبان من أي شاشة
        (store.liveItems.count { it.low } + pendingCounts).takeIf { it > 0 }?.let { put("المخزون", it) }
        pendingCounts.takeIf { it > 0 }?.let { put("stocktake", it) }
        store.openOrders().size.takeIf { it > 0 }?.let { put("التوريد", it) }
    } else emptyMap()
    val expLabel = store.unseenExpenses(user.id).let { if (it > 0) "المصروفات ($it)" else "المصروفات" }
    val groups: List<Pair<String, List<Pair<String, String>>>> = if (isManager) listOf(
        "البيع" to listOf("sale" to "البيع"),
        "المخزون" to listOf("stock" to "المخزون", "purchases" to "المشتريات", "stocktake" to "الجرد"),
        "التوريد" to listOf("orders" to "طلبات التوريد", "suppliers" to "الموردين"),
        "الفلوس" to listOf("expenses" to expLabel, "customers" to "العملاء", "day" to "آخر اليوم", "invoices" to "الفواتير", "shifts" to "الورديات", "summary" to "الملخص", "reports" to "التقارير"),
        "الفريق" to listOf("staff" to "ترتيب الموظفين", "offers" to "العروض", "raise" to "رفع الأسعار"),
        "الإعدادات" to listOf("settings" to "الإعدادات")
    ) else listOf("البيع" to listOf("sale" to "البيع")) + (if (user.canReceive || user.canSupReturn) listOf("استلام الموردين" to listOf("receive" to "استلام الموردين")) else emptyList()) +
        (if (user.canExpense) listOf("المصروفات" to listOf("expenses" to "المصروفات")) else emptyList())
    val tabs = groups.flatMap { it.second }
    if (tabs.none { it.first == tab }) tab = "sale"

    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            kotlinx.coroutines.delay(3200)
            toast = ""
        }
    }

    CompositionLocalProvider(LocalScale provides scale, LocalLayoutDirection provides LayoutDirection.Rtl) {
        AppTheme(scale) {
            Column(Modifier.fillMaxSize().background(Pal.sand)) {
                TopNav(tab, groups, user, scale, navBadges, onScale, onDark, onTab = { tab = it }, onLogout = onLogout, onEndShift = { ending = true })
                if (isManager && store.db.settings.businessType.isBlank()) BusinessTypeFirstRun(store) { toast = it }
                if (store.saveError.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Pal.red).padding(dp(12))) {
                    Text(store.saveError, color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                // حالة النسخ الاحتياطي على الشاشة الرئيسية: لو واقف أو قديم يبان فورًا
                val bk = store.backup
                if (bk.signedIn) {
                    val lastOkAgeH: Long? = try { java.time.Duration.between(java.time.LocalDateTime.parse(bk.cfg.lastOk), java.time.LocalDateTime.now()).toHours() } catch (_: Throwable) { null }
                    val bkMsg = when {
                        bk.cfg.lastError.isNotBlank() -> "النسخ الاحتياطي على جوجل واقف: ${bk.cfg.lastError} — راجع الإعدادات"
                        bk.cfg.lastOk.isBlank() -> "النسخ الاحتياطي على جوجل لسه ما رفعش أول نسخة"
                        lastOkAgeH == null || lastOkAgeH >= 25 -> "آخر نسخة احتياطية ناجحة " + (if (lastOkAgeH != null && lastOkAgeH >= 48) "من ${lastOkAgeH / 24} يوم" else "من ${lastOkAgeH ?: "؟"} ساعة") + " — راجع النت والربط من الإعدادات"
                        else -> ""
                    }
                    if (bkMsg.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Pal.amber).padding(dp(10))) {
                        Text(bkMsg, color = Pal.white, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
                // جرد وصل من الموبايل: إشعار للمدير بس، والتطبيق بعد مراجعته
                if (isManager) {
                    val pendCount = store.db.mobileCounts.count { it.status == "submitted" }
                    if (pendCount > 0) Box(Modifier.fillMaxWidth().background(Pal.tealBtn).clickable { tab = "stocktake" }.padding(dp(10))) {
                        Text("وصل $pendCount جرد من الموبايل مستني مراجعتك — اضغط هنا للمراجعة", color = Pal.onAccent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    val pendNew = store.db.newItemDrafts.count { it.status == "pending" }
                    if (pendNew > 0) Box(Modifier.fillMaxWidth().background(Pal.tealBtn).clickable { tab = "stock" }.padding(dp(10))) {
                        Text("وصل $pendNew طلب صنف جديد من الموبايل مستني اعتمادك — اضغط هنا للمراجعة", color = Pal.onAccent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
                if (!isManager && !ending && store.openShiftOf(user) == null) StartShiftDialog(store, user) { toast = it }
                if (ending) EndShiftDialog(store, user, onCancel = { ending = false }, onDone = { ending = false; onLogout() }) { toast = it }
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        "sale" -> SaleScreen(store, cart, user) { toast = it }
                        "receive" -> if ((user.canReceive || user.canSupReturn) && !isManager) ReceiveHubScreen(store, user) { toast = it }
                        "shifts" -> if (isManager) ShiftsScreen(store, user)
                        "stock" -> if (isManager) StockScreen(store, user) { toast = it }
                        "suppliers" -> if (isManager) SuppliersScreen(store, user, { toast = it }, "suppliers")
                        "orders" -> if (isManager) SuppliersScreen(store, user, { toast = it }, "orders")
                        "customers" -> if (isManager) CustomersScreen(store, user) { toast = it }
                        "stocktake" -> if (isManager) StocktakeScreen(store, user) { toast = it }
                        "expenses" -> if (isManager || user.canExpense) ExpensesScreen(store, user) { toast = it }
                        "purchases" -> if (isManager) PurchasesScreen(store, user) { toast = it }
                        "staff" -> if (isManager) StaffScreen(store, user) { toast = it }
                        "offers" -> if (isManager) OffersScreen(store) { toast = it }
                        "raise" -> if (isManager) PriceRaiseScreen(store) { toast = it }
                        "settings" -> if (isManager) SettingsScreen(store) { toast = it }
                        "summary" -> if (isManager) SummaryScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "reports" -> if (isManager) ReportsScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "day" -> if (isManager) DayScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "invoices" -> if (isManager) InvoicesScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        else -> SaleScreen(store, cart, user) { toast = it }
                    }
                    if (toast.isNotEmpty()) {
                        val alert = toast.startsWith("⚠️")
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = dp(14))
                                .clip(RoundedCornerShape(dp(12)))
                                .background(if (alert) Color(0xFFD41F2D) else Pal.tealBtn)
                                .border(BorderStroke(dp(2), if (alert) Color(0xFF9F1220) else Color.Transparent), RoundedCornerShape(dp(12)))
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
private fun TopNav(tab: String, groups: List<Pair<String, List<Pair<String, String>>>>, user: User,
                   scale: Float, badges: Map<String, Int>, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit,
                   onTab: (String) -> Unit, onLogout: () -> Unit, onEndShift: () -> Unit) {
    val cur = groups.firstOrNull { g -> g.second.any { it.first == tab } } ?: groups.first()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(Pal.sidebar).padding(horizontal = dp(18), vertical = dp(10)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(AppInfo.NAME, color = Pal.onAccent, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text(AppInfo.SUB, color = Pal.sidebarText, fontSize = fs(12), fontFamily = Body)
            }
            Spacer(Modifier.width(dp(22)))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                groups.forEach { g ->
                    val on = g === cur
                    Tip(g.first, below = 92) {
                    Box {
                    Box(
                        Modifier.clip(RoundedCornerShape(dp(12)))
                            .background(if (on) Pal.sidebarSoft else Color.Transparent)
                            .clickable { onTab(if (on) tab else g.second.first().first) }
                            .padding(horizontal = dp(18), vertical = dp(12)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(g.first, color = if (on) Pal.onAccent else Pal.sidebarText, fontSize = fs(21),
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
                    }
                    NumBadge(badges[g.first] ?: 0, Modifier.align(Alignment.TopStart).offset(x = dp(4), y = dp(-6)))
                    }
                    }
                }
            }
            Spacer(Modifier.width(dp(12)))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(user.name, color = Pal.onAccent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(3)))
                RoleBadge(user)
            }
            Spacer(Modifier.width(dp(12)))
            if (user.role != "manager") {
                Box(
                    Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.amberBtn)
                        .clickable { onEndShift() }.padding(horizontal = dp(14), vertical = dp(12)),
                    contentAlignment = Alignment.Center
                ) { Text("إنهاء الشيفت", color = Pal.onAccent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
                Spacer(Modifier.width(dp(8)))
            }
            Box(
                Modifier.clip(RoundedCornerShape(dp(10))).background(Color.White)
                    .clickable { onLogout() }.padding(horizontal = dp(14), vertical = dp(12)),
                contentAlignment = Alignment.Center
            ) { Text("تسجيل خروج", color = Color(0xFFD41F2D), fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
        }
        val mgr = user.role == "manager"
        Row(
            Modifier.fillMaxWidth().background(if (mgr) Pal.tealSoft else Pal.amberSoft).padding(horizontal = dp(18), vertical = dp(8)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                if (cur.second.size > 1) cur.second.forEach { (key, label) ->
                    val on = key == tab
                    Tip(label.substringBefore(" (")) { Box {
                    Box(
                        Modifier.clip(RoundedCornerShape(dp(10)))
                            .background(if (on) Pal.ink else Pal.white)
                            .border(BorderStroke(dp(1.5f), if (on) Pal.ink else Pal.hair), RoundedCornerShape(dp(10)))
                            .clickable { onTab(key) }.padding(horizontal = dp(18), vertical = dp(10)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (on) Pal.white else Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    NumBadge(badges[key] ?: 0, Modifier.align(Alignment.TopStart).offset(x = dp(4), y = dp(-8)))
                    } }
                } else Text("نسخة ${AppInfo.VERSION}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
            DisplayControls(scale, onScale, onDark)
        }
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
            Modifier.width(dp(520)).clip(RoundedCornerShape(dp(20))).background(Pal.white).verticalScroll(rememberScrollState()).padding(dp(22)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(AppInfo.NAME, color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("أول مرة؟ جهّز المحل في دقيقة", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Text("البيانات بتتحفظ على الجهاز وحساب ويندوز ده بس. لو اتفرمت أو دخلت بحساب تاني هتبدأ فاضي، واسترجع نسختك من جوجل بالزرار اللي تحت.",
                color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, textAlign = TextAlign.Center)
            Spacer(Modifier.height(dp(10)))
            @Composable fun lab(t: String) {
                Text(t, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(dp(5)))
            }
            lab("اسم المحل (بيظهر على الفاتورة)")
            BigField(shop, { shop = it; error = "" }, "مثال: محل النور للموبايلات", Modifier.fillMaxWidth(), height = 48)
            Spacer(Modifier.height(dp(6)))
            lab("اسمك (المدير)")
            BigField(name, { name = it; error = "" }, "الاسم", Modifier.fillMaxWidth(), height = 48)
            Spacer(Modifier.height(dp(6)))
            lab("اسم الدخول (بدون مسافات)")
            BigField(username, { username = it.filter { c -> !c.isWhitespace() }; error = "" }, "مثال: manager", Modifier.fillMaxWidth(), height = 48)
            Spacer(Modifier.height(dp(6)))
            lab("الكود (4 أرقام)")
            BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); error = "" }, "••••", Modifier.fillMaxWidth(), height = 48, keyboardNumbers = true)
            Spacer(Modifier.height(dp(6)))
            lab("أعد كتابة الكود")
            BigField(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(4); error = "" }, "••••", Modifier.fillMaxWidth(), height = 48, keyboardNumbers = true)
            if (error.isNotEmpty()) {
                Spacer(Modifier.height(dp(8)))
                Text(error, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            Spacer(Modifier.height(dp(16)))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(Pal.tealBtn)
                    .clickable { go() }.padding(vertical = dp(13)),
                contentAlignment = Alignment.Center
            ) { Text("ابدأ", color = Pal.onAccent, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body) }
            Spacer(Modifier.height(dp(14)))
            RestoreFromGoogle(store)
            Spacer(Modifier.height(dp(10)))
            Text("بعدها تضيف الأصناف من شاشة المخزون، والموظفين من الإعدادات.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
    }
}

/** بيظهر لو shop.json موجود وماقدرناش نقراه: مفيش حفظ لحد ما المستخدم يختار */
@Composable
private fun RecoveryScreen(store: Store) {
    var msg by remember { mutableStateOf("") }
    var sure by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Pal.sand), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(dp(580)).clip(RoundedCornerShape(dp(20))).background(Pal.white).padding(dp(32)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dp(12))
        ) {
            Text("مش قادر يفتح بيانات المحل", color = Pal.red, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("ملف البيانات موجود بس ماتقراش (ممكن مقفول مؤقتًا أو تالف). مفيش حاجة اتمسحت ولا اتكتب فوقها.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, textAlign = TextAlign.Center)
            // معلومات آخر نسخة محلية قبل الاسترجاع
            val latestBk = store.localBackups().maxByOrNull { it.lastModified() }
            if (latestBk != null) {
                val bkInfo = try {
                    val t = latestBk.readText()
                    val o = kotlinx.serialization.json.Json.parseToJsonElement(t).jsonObject
                    val invs = o["invoices"]?.jsonArray
                    "${latestBk.name} · ${invs?.size ?: 0} فاتورة"
                } catch (_: Throwable) { latestBk.name }
                Text("آخر نسخة محلية: $bkInfo", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
            PrimaryBtn("حاول تاني", { store.retryLoad(); msg = if (store.loadFailed) "لسه مش بيفتح" else "" }, Modifier.fillMaxWidth(), height = 60)
            GhostBtn("استرجع من آخر نسخة على الجهاز", { msg = store.restoreLatestLocal() ?: "" }, Modifier.fillMaxWidth(), height = 56)
            GhostBtn(if (sure) "متأكد؟ دوس تاني (الملف القديم بيتحفظ جنبه)" else "ابدأ محل جديد", { if (sure) store.startFresh() else sure = true }, Modifier.fillMaxWidth(), height = 56)
            if (msg.isNotEmpty()) Text(msg, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
    }
}
