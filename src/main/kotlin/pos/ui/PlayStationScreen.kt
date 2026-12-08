package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pos.data.*
import pos.ltr

/** التحذير بيبدأ قبل حد الجهاز بكام دقيقة */
private const val PS_WARN_MIN = 15

/** تحذير «الجهاز تعبان»: قبل حد الصيانة بكام ساعة تشغيل */
private const val PS_MAINT_WARN_H = 5.0

/**
 * قاعة البلايستيشن: كل جهاز كارت كبير، شغال أو فاضي، بعدّاد وقت حقيقي.
 * الفاضي: دوس عليه تفتح جلسة (فردي أو ملتي). الشغال: بيعرض الوقت والحساب لحد دلوقتي.
 */
@Composable
fun PlayStationScreen(store: Store, user: User, toast: (String) -> Unit) {
    // العدّاد بقى فيه ثواني، فالتحديث كل ثانية — الشاشة كانت بتبان ميتة في أول دقيقة
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            tick++
        }
    }
    LaunchedEffect(Unit) { store.psSeedDevices(); store.psSeedAssets() }
    var closing by remember { mutableStateOf<PsSession?>(null) }
    var starting by remember { mutableStateOf<PsDevice?>(null) }
    var editing by remember { mutableStateOf(false) }
    var assetsOpen by remember { mutableStateOf(false) }
    var dartsFor by remember { mutableStateOf(0L) }
    var drinkFor by remember { mutableStateOf(0L) }
    var platsOpen by remember { mutableStateOf(false) }
    var booksOpen by remember { mutableStateOf(false) }
    var sellPick by remember { mutableStateOf(false) }
    var cancelTarget by remember { mutableStateOf(0L) }

    // تعديل الأجهزة والأسعار والمنصات للمدير (أو اللي عنده صلاحية الأسعار) بس.
    // الكاشير بيفضل معاه: الحجز، ابدأ وقت، دوس للحساب، حساب الجهاز، الدراعات، بدء الجلسة.
    val canEdit = user.role == "manager" || user.allows("prices")
    // لو حد وصل للنافذتين بأي طريق من غير تصريح: تتقفل فورًا ورسالة واضحة بالعربي
    LaunchedEffect(editing, platsOpen, canEdit) {
        if (!canEdit && (editing || platsOpen)) {
            editing = false; platsOpen = false
            toast("الأجهزة والأسعار والمنصات للمدير بس — كلم المدير لو محتاج تعديل")
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        val open = store.psOpenSessions()
        val devices = store.psDevices()
        // أرقام القاعة النهاردة: بتتدمج في سطر العنوان نفسه (سطر واحد مضغوط)، عشان الشبكة تاخد باقي الشاشة
        val todayStr = today()
        val closedToday = store.db.psSessions.filter { !it.open && it.endTs.startsWith(todayStr) }
        val minsToday = closedToday.sumOf { it.minutes } + open.sumOf { store.psMinutes(it) }
        val timeMoney = closedToday.sumOf { it.timeTotal } + open.sumOf { store.psTimeTotal(it.ratePerHour, store.psMinutes(it)) }
        // سطر عنوان واحد: اسم الشاشة + أرقام النهاردة في نفس السطر — الشبكة تاخد باقي الطول
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            Text("البلايستيشن", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
            Text(
                "· ${open.count { !it.pending }} شغال من ${devices.size} · النهاردة ${closedToday.size} جلسة · لعب ${minsToday / 60} س ${minsToday % 60} د · ${money(timeMoney)} ج.م من غير المشروبات",
                color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1, modifier = Modifier.weight(1f)
            )
            // «بيع» بعيد عن الحجز والمنصات وبشكله المميز — بيع أصناف الكافيه على جهاز شغال
            PrimaryBtn("بيع", { sellPick = true }, Modifier.width(dp(96)), color = Pal.tealBtn, height = 40)
            Spacer(Modifier.width(dp(22)))
            val bookCount = store.psBookingsOn().size
            GhostBtn(if (bookCount > 0) "الحجز ($bookCount)" else "الحجز", { booksOpen = true }, Modifier.width(dp(120)), height = 40)
            if (canEdit) {
                if (store.db.settings.filmSection) GhostBtn("المنصات", { platsOpen = true }, Modifier.width(dp(105)), height = 40)
                GhostBtn("الأجهزة والأسعار", { editing = true }, Modifier.width(dp(175)), height = 40)
            }
        }
        Spacer(Modifier.height(dp(6)))
        // حجز فات وقته: المدير قدامه اختيارين بس — مهلة ١٠ دقايق كمان، أو إلغاء الحجز
        val lateBooks = store.psBookLate()
        if (lateBooks.isNotEmpty()) {
            Spacer(Modifier.height(dp(8)))
            CardBox(Modifier.fillMaxWidth(), color = Pal.redSoft, border = Pal.red, pad = 6) {
                lateBooks.take(2).forEach { b ->
                    val who = b.customerName.ifBlank { b.customerPhone }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text(
                            "حجز فات وقته — ${b.deviceName} · ${b.fromTime} · $who · عدّى ${store.psBookMinutesLate(b)} د" +
                                (if (b.graceMin > 0) " (خد مهلة ${b.graceMin} د)" else ""),
                            color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2, modifier = Modifier.weight(1f)
                        )
                        GhostBtn("مهلة ١٠ دقايق", {
                            val e = store.psBookGrace(b.id, user.name)
                            toast(e ?: "مهلة ١٠ دقايق للحجز — التنبيه هيرجع بعدها")
                        }, Modifier.width(dp(180)), height = 46)
                        GhostBtn("إلغاء الحجز", { cancelTarget = b.id; booksOpen = true }, Modifier.width(dp(150)), height = 46)
                    }
                    if (b != lateBooks.take(2).last()) Spacer(Modifier.height(dp(6)))
                }
            }
        }
        Spacer(Modifier.height(dp(6)))
        // تحذير المدة: بيظهر بس لما فيه جهاز قرب من حده أو عدّاه (مفيش شريط دايب)
        val warnRows = open.mapNotNull { s ->
            val d = devices.firstOrNull { it.id == s.deviceId } ?: return@mapNotNull null
            val left = store.psMinutesLeft(s, d) ?: return@mapNotNull null
            if (left > PS_WARN_MIN) null else {
                val m = store.psMinutes(s)
                val who = if (s.customerName.isNotBlank()) " · ${s.customerName}" else ""
                if (left <= 0) "${s.deviceName}: لعب ${m / 60} س ${m % 60} د — عدّى الحد$who"
                else "${s.deviceName}: لعب ${m / 60} س ${m % 60} د — فاضل $left د ويوصل الحد$who"
            }
        }
        // تحذير «الجهاز تعبان»: عدّاد ساعات التشغيل التراكمي مقابل حد الصيانة — حاجة تانية خالص عن طول الجلسة
        val tiredRows = devices.mapNotNull { d ->
            val a = store.assetOfPs(d.id) ?: return@mapNotNull null
            val left = store.assetHoursLeft(a) ?: return@mapNotNull null
            if (left > PS_MAINT_WARN_H) null else {
                val h = "${a.hours.toInt()} س"
                val bc = if (a.barcode.isNotBlank()) " (${a.barcode})" else ""
                if (left <= 0) "${d.name}$bc: عدّاد الصيانة $h — عدّى الحد بـ ${(-left).toInt()} س"
                else "${d.name}$bc: عدّاد الصيانة $h — فاضل ${left.toInt()} س ويحتاج صيانة"
            }
        }
        // التحذيرات: شيب واضح لكل نوع (وقت الجلسة / الجهاز تعبان) بخط كبير، سطر واحد
        if (warnRows.isNotEmpty() || tiredRows.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                if (warnRows.isNotEmpty()) WarnChip("وقت الجلسة", warnRows.joinToString("  ·  "), Pal.amber)
                if (tiredRows.isNotEmpty()) WarnChip("الجهاز تعبان", tiredRows.joinToString("  ·  "), Pal.amber)
            }
            Spacer(Modifier.height(dp(6)))
        }
        if (devices.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("مفيش أجهزة متسجلة.", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            return@Column
        }
        // ترتيب ديناميكي: الشغال فوق، بعده المحجوز، وآخر حاجة الفاضي — وجوه كل مجموعة بالرقم تصاعدي.
        // الترتيب بيتجمّد طول ما فيه نافذة مفتوحة، فالكارت مبيتحركش من تحت صباع الكاشير
        val anyDialog = starting != null || closing != null || editing || assetsOpen || booksOpen || platsOpen || dartsFor > 0
        val liveOrder = rankDevices(store, devices)
        var shownIds by remember { mutableStateOf<List<Long>>(emptyList()) }
        LaunchedEffect(anyDialog, liveOrder.map { it.id }) {
            if (!anyDialog) shownIds = liveOrder.map { it.id }
        }
        val byId = devices.associateBy { it.id }
        val shown = shownIds.mapNotNull { byId[it] }.ifEmpty { liveOrder }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            // مربعات ١:١ في شبكة: ٤ في الصف على العريض، ٣ على المتوسط، ٢ على الضيق
            val wDp = maxWidth.value
            val cols = when { wDp >= 1000f -> 4; wDp >= 700f -> 3; else -> 2 }
            val gap = 10
            val cellW = (wDp - gap * (cols - 1)) / cols
            val rowCount = (shown.size + cols - 1) / cols
            // مربع بالحرف: الضلع = العرض المتاح، أو المساحة اللي تخلّي صفين كاملين يبانوا من غير سكرول (الأصغر)
            val side = (if (rowCount >= 2) minOf(cellW, (maxHeight.value - gap) / 2f - 2f) else minOf(cellW, maxHeight.value - 2f)).coerceAtLeast(150f)
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(dp(gap)),
                verticalArrangement = Arrangement.spacedBy(dp(gap))
            ) {
                items(shown, key = { it.id }) { dev ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        DeviceCard(
                            store, dev, store.psOpenOf(dev.id), tick,
                            // الحركة ٢٠٠ مللي عشان الكاشير يلحق بعينه مكان الكارت
                            Modifier.fillMaxWidth().animateItem(placementSpec = tween(200)),
                            side,
                            onFree = { starting = dev },
                            onBusy = { s -> closing = s },
                            onStart = { s -> store.psStartNow(s.id)?.let { toast(it) }; toast("بدأت الجلسة على " + s.deviceName) }
                        )
                    }
                }
            }
        }
    }

    if (assetsOpen) {
        AssetsDialog(store, user, { assetsOpen = false }, toast)
    }

    if (editing && canEdit) {
        var draft by remember { mutableStateOf(store.psDevices()) }
        WideAlertDialog(
            width = 568,
            maxHeight = 700,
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
                // بلوكين كاملين بالظبط (كل بلوك ~194) عشان مايبانش بلوك مقطوع في النص
                val listH = (draft.size * 200 + 10).coerceAtMost(392)
                Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    // سعر ساعة الواي فاي: بيتحفظ على طول، والجلسة بتاخد السعر وقت التشغيل
                    var wifiTxt by remember { mutableStateOf(if (store.db.settings.wifiRate > 0) money(store.db.settings.wifiRate) else "") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(wifiTxt, { v ->
                            wifiTxt = v.filter { c -> c.isDigit() || c == '.' }
                            store.updateSettings { st -> st.copy(wifiRate = wifiTxt.toDoubleOrNull() ?: 0.0) }
                        }, "واي فاي / ساعة (ج.م)", Modifier.weight(1f), 52, keyboardNumbers = true)
                        Text("فاضي = الواي فاي مقفول", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                    // قسم الأفلام: مقفول = كل حاجة الأفلام مستخبية (منصات وأسعار)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        Chip("قسم الأفلام شغال", store.db.settings.filmSection, { store.updateSettings { st -> st.copy(filmSection = !st.filmSection) } }, Modifier.weight(1f), stretch = true)
                        Text(if (store.db.settings.filmSection) "المنصات وسعر ساعة الفيلم ظاهرين" else "مقفول — مفيش منصات ولا أوضاع أفلام", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        GhostBtn("الأصول والصيانة", { assetsOpen = true }, Modifier.width(dp(190)), height = 48)
                        GhostBtn("+ جهاز جديد", {
                            draft = draft + PsDevice(id = 0, name = "جهاز ${draft.size + 1}", kind = "PS5", singleRate = 20.0, multiRate = 30.0)
                        }, Modifier.width(dp(170)), height = 48)
                        Spacer(Modifier.weight(1f))
                    }
                    ScrollCol(Modifier.fillMaxWidth().height(dp(listH))) {
                        draft.forEachIndexed { i, d ->
                            val ast = store.assetOfPs(d.id)
                            // بلوك واضح لكل جهاز: إطار تقيل وخلفية مختلفة سنة، عنوان سطر واحد، وحقول بعنوان فوق كل واحد
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(dp(16)))
                                    .background(if (ThemeState.dark) androidx.compose.ui.graphics.Color(0xFF23262C) else androidx.compose.ui.graphics.Color(0xFFF1E9DF))
                                    .border(BorderStroke(dp(2.5f), if (ThemeState.dark) androidx.compose.ui.graphics.Color(0xFF6E7885) else androidx.compose.ui.graphics.Color(0xFFC9BDAD)), RoundedCornerShape(dp(16)))
                                    .padding(dp(8))
                            ) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(d.name.ifBlank { "جهاز جديد" }, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                                    Text(
                                        " · " + d.kind.ifBlank { "PS5" } + " · " + (ast?.barcode?.takeIf { it.isNotBlank() } ?: "بلا أصل"),
                                        color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1, modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(Modifier.height(dp(6)))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    LblField("اسم الجهاز", d.name, { v -> draft = draft.toMutableList().also { it[i] = d.copy(name = v) } }, Modifier.weight(1.2f))
                                    LblField("النوع", d.kind.ifBlank { "PS5" }, { v -> draft = draft.toMutableList().also { it[i] = d.copy(kind = v) } }, Modifier.weight(0.8f))
                                    LblField("حد الساعات", if (d.maxHours > 0) money(d.maxHours) else "بدون", { v -> draft = draft.toMutableList().also { it[i] = d.copy(maxHours = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f), numbers = true)
                                }
                                Spacer(Modifier.height(dp(6)))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    LblField("فردي / ساعة", money(d.singleRate), { v -> draft = draft.toMutableList().also { it[i] = d.copy(singleRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f), numbers = true)
                                    LblField("ملتي / ساعة", money(d.multiRate), { v -> draft = draft.toMutableList().also { it[i] = d.copy(multiRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f), numbers = true)
                                    if (store.db.settings.filmSection)
                                        LblField("فيلم / ساعة", if (d.filmRate > 0) money(d.filmRate) else "", { v -> draft = draft.toMutableList().also { it[i] = d.copy(filmRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f), numbers = true)
                                    else Column(Modifier.weight(1f)) {
                                        Text("عدّاد الصيانة", color = Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                        Spacer(Modifier.height(dp(3)))
                                        Box(Modifier.fillMaxWidth().height(dp(48)).clip(RoundedCornerShape(dp(12))).background(Pal.chipBg), contentAlignment = Alignment.Center) {
                                            Text(
                                                if (ast != null && ast.maintLimit > 0) "${ast.hours.toInt()} س من ${ast.maintLimit.toInt()}" else "بلا عدّاد",
                                                color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(dp(10)))
                        }
                    }
                }
            }
        )
    }

    if (platsOpen && canEdit) PlatformsDialog(store, toast, { platsOpen = false })
    if (booksOpen) BookingsDialog(store, user, toast, cancelTarget) { booksOpen = false; cancelTarget = 0L }

    if (drinkFor > 0L) {
        val ds = store.db.psSessions.firstOrNull { it.id == drinkFor }
        if (ds != null) DrinkPickerDialog(store, ds, toast) { drinkFor = 0L }
    }


    // بيع صنف: تختار الجهاز الأول، وبعدها تختار الصنف — الأصناف بتروح على حساب الجلسة
    if (sellPick) {
        val openS = store.psOpenSessions().filter { !it.pending }
        WideAlertDialog(
            width = 520,
            onDismissRequest = { sellPick = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {}, dismissButton = { TextButton(tip = "رجوع", onClick = { sellPick = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("بيع على جهاز", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(470)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (openS.isEmpty()) Text("مفيش جهاز شغال دلوقتي — ابدأ جلسة الأول وبعدها تبيع عليها.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    else {
                        Text("اختار الجهاز اللي هيتحسب عليه الصنف:", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        openS.forEach { ss ->
                            GhostBtn(ss.deviceName + (if (ss.customerName.isNotBlank()) " — " + ss.customerName else ""), {
                                sellPick = false; drinkFor = ss.id
                            }, Modifier.fillMaxWidth(), height = 56)
                        }
                    }
                }
            }
        )
    }

    starting?.let { dev ->
        WideAlertDialog(
            width = 548,
            onDismissRequest = { starting = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {},
            dismissButton = { TextButton(tip = "رجوع", onClick = { starting = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text(dev.name, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                var cName by remember(dev.id) { mutableStateOf("") }
                var cPhone by remember(dev.id) { mutableStateOf("") }
                var withWifi by remember(dev.id) { mutableStateOf(false) }
                var mode by remember(dev.id) { mutableStateOf("play") }
                var plat by remember(dev.id) { mutableStateOf("") }
                val wifiRate = store.db.settings.wifiRate
                val filmOn = store.db.settings.filmSection && dev.filmRate > 0
                val plats = store.platforms()
                Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("التجهيز مش بيشغّل العدّاد — العدّاد بيبدأ لما تدوس «بدء الجلسة» على الكارت.", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("السعر بالساعة: فردي ${money(dev.singleRate)} ج.م · ملتي ${money(dev.multiRate)} ج.م" +
                        (if (filmOn) " · فيلم ${money(dev.filmRate)} ج.م" else "") +
                        (if (dev.maxHours > 0) " · الحد ${money(dev.maxHours)} ساعة" else ""), color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    // وضع الجلسة: لعب أو فيلم — الفيلم بسعر ساعة مستقل وبمنصة من اشتراك المحل
                    if (filmOn) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Chip("لعب", mode == "play", { mode = "play" }, Modifier.weight(1f), stretch = true)
                            Chip("فيلم (${money(dev.filmRate)} ج.م / ساعة)", mode == "film", { mode = "film"; if (plat.isBlank()) plat = plats.firstOrNull()?.name ?: "" }, Modifier.weight(1f), stretch = true)
                        }
                    }
                    if (mode == "film") {
                        if (plats.isEmpty()) Text("مفيش منصات مسجلة — ضيفها من زر «المنصات» فوق الأول", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        else {
                            Text("المنصة", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                            plats.chunked(3).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    row.forEach { p -> Chip(p.name, plat == p.name, { plat = p.name }, Modifier.weight(1f), stretch = true) }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        BigField(cName, { cName = it.take(40) }, "اسم العميل (اختياري)", Modifier.weight(1.2f), 56)
                        BigField(cPhone, { cPhone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون (اختياري)", Modifier.weight(1f), 56, keyboardNumbers = true)
                    }
                    if (wifiRate > 0) {
                        Row(Modifier.fillMaxWidth().clickable { withWifi = !withWifi }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                            androidx.compose.material3.Checkbox(checked = withWifi, onCheckedChange = { withWifi = it }, modifier = Modifier.graphicsLayer(scaleX = 1.3f, scaleY = 1.3f))
                            Text("مع واي فاي (${money(wifiRate)} ج.م / ساعة) — الوقت بيمشي لحد ما الحساب يتقفل", fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
                        }
                    }
                    // باكدجات البلايستيشن (ساعات + صنف) من شاشة العروض: زرار لكل باكدج بسعره
                    val bundles = store.psBundles()
                    if (mode == "play" && bundles.isNotEmpty()) bundles.forEach { b ->
                        GhostBtn("جهّز باكدج: ${b.name} — ${money(b.psPrice)} ج.م", {
                            val sid = store.psStart(dev, false, user.name, cName, cPhone, "play", "", b.name, b.psHours, pending = true)
                            if (sid > 0) {
                                store.psBundleOn(sid, b)?.let { m -> toast(m) }
                                if (withWifi) store.psWifiOn(sid)
                            }
                            starting = null
                            toast("اتجهّز باكدج ${b.name} على ${dev.name} — اضغط «بدء الجلسة» على الكارت" + (if (withWifi) " + واي فاي" else ""))
                        }, Modifier.fillMaxWidth(), height = 56)
                    }
                    if (mode == "film") {
                        PrimaryBtn(if (plats.isEmpty()) "جهّز فيلم (سجّل منصة الأول)" else "جهّز فيلم" + (if (plat.isNotBlank()) " — $plat" else ""), {
                            if (plats.isEmpty()) toast("ضيف منصة من زر «المنصات» الأول")
                            else {
                                val p0 = if (plat.isNotBlank()) plat else plats.first().name
                                val sid = store.psStart(dev, false, user.name, cName, cPhone, "film", p0, pending = true)
                                if (withWifi && sid > 0) store.psWifiOn(sid)
                                starting = null
                                toast("اتجهّز فيلم على ${dev.name} — $p0 · اضغط «بدء الجلسة» على الكارت" + (if (withWifi) " + واي فاي" else ""))
                            }
                        }, Modifier.fillMaxWidth(), color = Pal.accent, height = 60)
                    } else Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        PrimaryBtn("جهّز فردي", {
                            val sid = store.psStart(dev, false, user.name, cName, cPhone, pending = true)
                            if (withWifi && sid > 0) store.psWifiOn(sid)
                            starting = null
                            toast("الجهاز اتجهّز — فردي. اضغط «بدء الجلسة» على الكارت لما تقعد الناس" + (if (withWifi) " + واي فاي" else ""))
                        }, Modifier.weight(1f), color = Pal.tealBtn, height = 60)
                        PrimaryBtn("جهّز ملتي", {
                            val sid = store.psStart(dev, true, user.name, cName, cPhone, pending = true)
                            if (withWifi && sid > 0) store.psWifiOn(sid)
                            starting = null
                            toast("الجهاز اتجهّز — ملتي. اضغط «بدء الجلسة» على الكارت لما تقعد الناس" + (if (withWifi) " + واي فاي" else ""))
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
        var cName by remember(live.id) { mutableStateOf(live.customerName) }
        var cPhone by remember(live.id) { mutableStateOf(live.customerPhone) }
        val devLimit = store.psDevices().firstOrNull { it.id == live.deviceId }
        val totalMin = (mins + adj).coerceAtLeast(0)
        val timeTotal = store.psSessionTimeTotal(live, totalMin)
        val drinks = store.psLinesTotal(live)
        val grand = timeTotal + drinks + store.psWifiTotal(live)
        WideAlertDialog(
            width = 528,
            maxHeight = 700,
            onDismissRequest = { closing = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "اقفل", onClick = {
                    store.psSetCustomer(live.id, cName, cPhone)
                    store.psClose(live.id, totalMin)
                    closing = null
                    toast("اتقفل حساب ${live.deviceName}: ${money(timeTotal + drinks + store.psWifiTotal(live))} ج.م")
                }) {
                    // الإجمالي على زرار القفل نفسه — المحتوى بيسكرول، والرقم لازم يفضل قدام الكاشير
                    Text("اقفل الحساب" + (if (grand > 0) " · ${money(grand)} ج.م" else ""), fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
                }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { closing = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("حساب ${live.deviceName}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                // الحساب بقى فيه بنود وباكدج — المحتوى بيسكرول جوه نفسه عشان زرار القفل يفضل ظاهر
                Column(Modifier.width(dp(480)).heightIn(max = dp(520)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (live.mode == "film") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("فيلم على منصة", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text(if (live.platform.isBlank()) "بدون منصة" else live.platform, color = Pal.accent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الوقت", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${totalMin / 60} س ${totalMin % 60} د", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    if (live.bundleHours > 0) run {
                        val incl = (live.bundleHours * 60).toInt()
                        val extra = (totalMin - incl).coerceAtLeast(0)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("الباكدج · ${live.bundleName}", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                            Text(
                                if (extra > 0) "خلّص + زيادة $extra د" else "فاضل ${incl - totalMin} د",
                                color = if (extra > 0) Pal.amber else Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        BigField(cName, { cName = it.take(40) }, "اسم العميل", Modifier.weight(1.2f), 52)
                        BigField(cPhone, { cPhone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.weight(1f), 52, keyboardNumbers = true)
                    }
                    if (devLimit != null && devLimit.maxHours > 0) {
                        val left = (devLimit.maxHours * 60).toInt() - totalMin
                        Text(
                            if (left > 0) "فاضل $left دقيقة ويوصل حد الجهاز (${money(devLimit.maxHours)} ساعة)" else "الجهاز عدّى حده بـ ${-left} دقيقة",
                            color = if (left > 0) Pal.ink2 else Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        GhostBtn("+١٥ دقيقة", { adj += 15 }, Modifier.weight(1f), height = 50)
                        GhostBtn("−١٥ دقيقة", { adj -= 15 }, Modifier.weight(1f), height = 50)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (live.bundleHours > 0) "وقت زيادة (${money(live.ratePerHour)} / ساعة)" else "قيمة الوقت (${money(live.ratePerHour)} / ساعة)",
                            color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f)
                        )
                        Text("${money(timeTotal)} ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    // الواي فاي: بيتشغّل ويقفل من هنا، والمدة بتتحسب بالسعر اللي اتثبت وقت التشغيل
                    run {
                        val wOn = live.wifiStart.isNotBlank()
                        val wMin = store.psWifiMinutes(live)
                        val wTot = store.psWifiTotal(live)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "واي فاي" + (if (live.wifiRate > 0) " (${money(live.wifiRate)} / ساعة)" else "") +
                                    (if (wMin > 0 || wOn) " · ${wMin / 60} س ${wMin % 60} د" else ""),
                                color = if (wOn) Pal.tealDeep else Pal.ink2, fontSize = fs(17), fontWeight = if (wOn) FontWeight.Bold else FontWeight.Normal, fontFamily = Body,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${money(wTot)} ج.م", color = if (wTot > 0) Pal.ink else Pal.ink2, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            if (wOn) GhostBtn("اقفل الواي فاي", { store.psWifiOff(live.id) }, Modifier.weight(1f), height = 48)
                            else GhostBtn(if (live.wifiRate > 0 || store.db.settings.wifiRate > 0) "شغّل واي فاي" else "واي فاي (حدد سعره الأول)", {
                                store.psWifiOn(live.id)?.let { msg -> toast(msg) }
                            }, Modifier.weight(1f), height = 48)
                        }
                    }
                    // الدراعات اللي على الجلسة: الأصل بالباركود، والتبديل والكسر من نافذة واحدة
                    run {
                        val ds = store.psDarts(live)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Text(
                                if (ds.isEmpty()) "الدراعات — مفيش دراع على الجلسة" else "الدراعات · " + ds.joinToString(" · ") { it.barcode },
                                color = if (ds.isEmpty()) Pal.ink2 else Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
                                modifier = Modifier.weight(1f), maxLines = 2
                            )
                            GhostBtn(if (ds.isEmpty()) "أضف دراع" else "إدارة الدراعات", { dartsFor = live.id }, Modifier.width(dp(180)), height = 48)
                        }
                    }
                    // بنود الجلسة + زرار «أضف مشروب» — الزرار ظاهر دايمًا حتى لو الجلسة لسه من غير بنود
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (live.lines.any { it.itemId.startsWith("dart:") } || live.bundleName.isNotBlank()) "بنود الجلسة" else "مشروبات", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        if (drinks > 0) Text("${money(drinks)} ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Spacer(Modifier.width(dp(10)))
                        GhostBtn("أضف مشروب", { drinkFor = live.id }, Modifier.width(dp(150)), height = 44)
                    }
                    // البنود: صفوف كاملة بس، ولو فيه أكتر من اللي بيبان بيقول للسفرة إن فيه تحت
                    if (live.lines.isNotEmpty()) ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(170))) {
                      live.lines.forEach { l ->
                        val removable = !l.itemId.startsWith("dart:") && !l.itemId.startsWith("bundle:")
                        Row(Modifier.fillMaxWidth().height(dp(34)), verticalAlignment = Alignment.CenterVertically) {
                            Text("${l.name} × ${l.qty}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                            Text("${money(l.price * l.qty)} ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                            if (removable) {
                                Spacer(Modifier.width(dp(8)))
                                Box(
                                    Modifier.size(dp(32)).clip(RoundedCornerShape(dp(8))).background(Pal.chipBg)
                                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(8)))
                                        .clickable { store.psRemoveLine(live.id, l.itemId) },
                                    contentAlignment = Alignment.Center
                                ) { Text("×", color = Pal.red, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body) }
                            }
                        }
                      }
                    }
                    if (live.lines.size > 5) Text("فيه ${live.lines.size - 5} سطر تحت — اسكرول في البنود", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                    HLine()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الإجمالي", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${money(grand)} ج.م", color = Pal.tealDeep, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
            }
        )
    }

    if (dartsFor > 0) {
        val ds = store.db.psSessions.firstOrNull { it.id == dartsFor }
        if (ds != null) DartsDialog(store, ds, user, toast, { dartsFor = 0L })
    }
}

@Composable
private fun DeviceCard(store: Store, dev: PsDevice, session: PsSession?, tick: Long, modifier: Modifier = Modifier, sideDp: Float, onFree: () -> Unit, onBusy: (PsSession) -> Unit, onStart: (PsSession) -> Unit) {
    val busy = session != null && !session.pending
    val pending = session != null && session.pending
    val mins = if (busy) store.psMinutes(session!!) else 0
    val total = if (busy) store.psSessionTimeTotal(session!!, mins) + store.psLinesTotal(session) + store.psWifiTotal(session) else 0.0
    val left = if (busy) store.psMinutesLeft(session!!, dev) else null
    val over = left != null && left <= 0
    val near = left != null && left > 0 && left <= PS_WARN_MIN
    val bk = if (busy) null else store.psBookingsOn().firstOrNull { it.deviceId == dev.id }
    val lateNow = bk != null && store.psBookIsLate(bk)
    val asset = store.assetOfPs(dev.id)
    val assetLeft = asset?.let { store.assetHoursLeft(it) }
    val needsMaint = asset != null && (asset.status == "maint" || (assetLeft != null && assetLeft <= 0))
    val tired = assetLeft != null && assetLeft <= PS_MAINT_WARN_H
    // الحالة: الشغال هو أوضح حاجة (لون مليان وحد تخين)، والفاضي هادي (أبيض وحد رفيع)
    val state = when {
        pending -> "ready"; over -> "over"; near -> "near"; busy -> "run"
        lateNow -> "late"; bk != null -> "book"; needsMaint -> "maint"; else -> "free"
    }
    val bg = when (state) { "ready" -> Pal.amberSoft; "over" -> Pal.redSoft; "near" -> Pal.amberSoft; "run" -> Pal.tealSoft; "late" -> Pal.redSoft; "book" -> Pal.amberSoft; "maint" -> Pal.redSoft; else -> Pal.white }
    val edge = when (state) { "over", "late", "maint" -> Pal.red; "near", "book", "ready" -> Pal.amber; "run" -> Pal.accent; else -> Pal.hair }
    val edgeW = if (state == "free") 1.4f else 3f
    val chipText = when (state) {
        "ready" -> "جاهز"; "over" -> "عدّى الحد ${-left!!} د"; "near" -> "قرب الحد · $left د"; "run" -> "شغال"
        "late" -> "مجاش!"; "book" -> "محجوز"; "maint" -> "صيانة"; else -> "فاضي"
    }
    // شيب «فاضي» في الوضع الغامق كان رمادي غامق على كارت غامق — بقى أفتح بتباين واضح
    val freeChipBg = if (ThemeState.dark) androidx.compose.ui.graphics.Color(0xFF5D6673) else Pal.chipBg
    val chipBgC = when (state) { "over", "late", "maint" -> Pal.red; "near", "book", "ready" -> Pal.amber; "run" -> Pal.accent; else -> freeChipBg }
    val chipFg = if (state == "free") (if (ThemeState.dark) androidx.compose.ui.graphics.Color(0xFFFFFFFF) else Pal.ink2)
        else if (ThemeState.dark) androidx.compose.ui.graphics.Color(0xFF1B1B1F) else androidx.compose.ui.graphics.Color.White
    val quiet = state == "free"
    Column(
        modifier.height(dp(sideDp))
            .then(if (quiet) Modifier else Modifier.shadow(dp(if (state == "run") 10 else 6), RoundedCornerShape(dp(20)), ambientColor = edge, spotColor = edge))
            .clip(RoundedCornerShape(dp(20)))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg, androidx.compose.ui.graphics.lerp(bg, edge, if (quiet) 0.03f else if (state == "run") 0.22f else 0.14f))))
            .border(BorderStroke(dp(edgeW), edge), RoundedCornerShape(dp(20)))
            .clickable { if (session != null) onBusy(session) else onFree() }
            .padding(horizontal = dp(14), vertical = dp(10)),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // فوق: الاسم والنوع + شيب الحالة
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dev.name, color = Pal.ink, fontSize = fs(if (quiet) 28 else 25), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, softWrap = false)
                Text(dev.kind.ifBlank { "PS5" } + (if (asset != null && asset.barcode.isNotBlank()) " · " + ltr(asset.barcode) else ""), color = Pal.ink2, fontSize = fs(if (quiet) 14 else 13), fontFamily = Body, maxLines = 1)
            }
            Box(Modifier.clip(RoundedCornerShape(dp(20))).background(chipBgC).padding(horizontal = dp(12), vertical = dp(5))) {
                Text(chipText, color = chipFg, fontSize = fs(if (quiet) 14 else 16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
            }
        }
        // العدّاد: ساعات:دقايق:ثواني — الكارت نفسه بيحدّث الثواني كل ثانية،
        // فمش بيعتمد على أي تحديث من برّه (كان بيقف على 00:00 أول دقيقة)
        val secs = if (busy && session != null) {
            val sess = session
            var live by remember(sess.id) { mutableStateOf(store.psSeconds(sess)) }
            LaunchedEffect(sess.id) {
                while (true) { kotlinx.coroutines.delay(1000); live = store.psSeconds(sess) }
            }
            live
        } else 0
        val timerText = if (secs >= 3600) "%d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60)
                        else "%02d:%02d".format(secs / 60, secs % 60)
        // النص: التايمر كبير للشغال، وميعاد الحجز للمحجوز، وتلميح هادي للفاضي
        if (pending) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dp(8))) {
                val who = listOf(session!!.customerName, session.customerPhone).filter { it.isNotBlank() }.joinToString(" · ")
                Text("جاهز للبدء", color = Pal.amber, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                Text(
                    (if (who.isNotBlank()) who + " · " else "") +
                        (if (session.mode == "film") "فيلم · " + session.platform else if (session.multi) "ملتي" else "فردي") +
                        " · ${money(session.ratePerHour)} ج.م/س",
                    color = Pal.ink, fontSize = fs(14), fontFamily = Body, maxLines = 2, textAlign = TextAlign.Center
                )
                Box(
                    Modifier.fillMaxWidth().height(dp(52)).clip(RoundedCornerShape(dp(14)))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.tealBtn, Pal.tealDeep)))
                        .clickable { onStart(session) },
                    contentAlignment = Alignment.Center
                ) { Text("بدء الجلسة", color = Pal.onPrimary, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) }
            }
        } else if (busy) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(timerText, color = if (over) Pal.red else Pal.tealDeep, fontSize = fs(if (timerText.length > 5) 42 else 50), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                Text(
                    (if (session.bundleHours > 0) {
                        val incl = (session.bundleHours * 60).toInt()
                        val extra = (mins - incl).coerceAtLeast(0)
                        "باكدج · " + session.bundleName + " · " + (if (extra > 0) "زيادة $extra د" else "فاضل ${incl - mins} د")
                    } else if (session.mode == "film") "فيلم · " + session.platform else if (session.multi) "ملتي" else "فردي") +
                        " · ${money(session.ratePerHour)} ج.م/س" + (if (session.wifiStart.isNotBlank()) " · واي فاي" else ""),
                    color = Pal.ink, fontSize = fs(13), fontFamily = Body, maxLines = 2, textAlign = TextAlign.Center
                )
                val who = listOf(session.customerName, session.customerPhone).filter { it.isNotBlank() }.joinToString(" · ")
                if (who.isNotBlank()) Text(who, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
            }
        } else if (bk != null) {
            val gLeft = store.psBookGraceLeft(bk)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(bk.fromTime, color = if (lateNow) Pal.red else Pal.amber, fontSize = fs(40), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                Text(
                    "محجوز · " + bk.customerName.ifBlank { bk.customerPhone } +
                        (if (lateNow) " · مجاش!" else if (gLeft > 0 && bk.graceMin > 0) " · مهلة فاضل $gLeft د" else ""),
                    color = if (lateNow) Pal.red else Pal.amber, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2, textAlign = TextAlign.Center
                )
                if (bk.customerName.isNotBlank() && bk.customerPhone.isNotBlank()) Text(bk.customerPhone, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
            }
        } else if (needsMaint) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dp(4))) {
                Text("في الصيانة", color = Pal.red, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                Text("مش متاح لحد ما تتسجل صيانة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
            }
        } else {
            // الفاضي: الزرار في نص الكارت والاسم والسعر بحجم كبير — المساحة كلها مستخدمة
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Box(
                    Modifier.fillMaxWidth().height(dp(58)).clip(RoundedCornerShape(dp(15)))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.accent, Pal.accentDeep)))
                        .clickable { onFree() },
                    contentAlignment = Alignment.Center
                ) { Text("جهّز الجلسة", color = Pal.onPrimary, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) }
                Text("فردي ${money(dev.singleRate)} · ملتي ${money(dev.multiRate)} ج.م/س", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
            }
        }
        // تحت: السعر (أو دوس للحساب) ثم العدّاد والباركود على سطر مفصول بخط
        Column(Modifier.fillMaxWidth()) {
            if (busy) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${money(total)} ج.م", color = Pal.tealDeep, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f))
                Text("دوس للحساب", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(4)))
            Box(Modifier.fillMaxWidth().height(dp(1.2f)).background(if (quiet) Pal.hair else edge.copy(alpha = 0.5f)))
            Spacer(Modifier.height(dp(4)))
            Text(
                when {
                    asset == null -> "من غير أصل مسجل"
                    assetLeft == null -> "العدّاد ${asset.hours.toInt()} س"
                    assetLeft <= 0 -> "العدّاد ${asset.hours.toInt()} س من ${asset.maintLimit.toInt()} · عدّى بـ ${(-assetLeft).toInt()} س"
                    else -> "العدّاد ${asset.hours.toInt()} س من ${asset.maintLimit.toInt()}" + (if (tired) " · فاضل ${assetLeft.toInt()} س" else "")
                },
                color = if (needsMaint) Pal.red else if (tired) Pal.amber else Pal.ink2,
                fontSize = fs(if (quiet) 14 else 13), fontWeight = if (tired || needsMaint) FontWeight.Bold else FontWeight.Normal, fontFamily = Body, maxLines = 1
            )
        }
    }
}

/**
 * ترتيب الأجهزة على الشاشة: الشغال الأول، بعده المحجوز، وآخر حاجة الفاضي/الصيانة.
 * وجوه كل مجموعة بالرقم تصاعدي (الرقم بيتقري من اسم الجهاز، ولو مفيش رقم بيتقارن بالاسم).
 */
private fun rankDevices(store: Store, devices: List<PsDevice>): List<PsDevice> {
    fun rank(d: PsDevice): Int = when {
        store.psOpenOf(d.id) != null -> 0
        store.psBookingsOn().any { it.deviceId == d.id } -> 1
        else -> 2
    }
    fun num(d: PsDevice): Int = Regex("\\d+").find(d.name)?.value?.toIntOrNull() ?: Int.MAX_VALUE
    return devices.sortedWith(compareBy({ rank(it) }, { num(it) }, { it.name }))
}

/**
 * قايمة إضافة مشروب على جلسة: بحث بالاسم أو الباركود، وكل صنف في صف طويل واضح —
 * اسم وسعر بحجم كبير، شيب مخزون، والباركود سطر صغير أغمق من الباهت.
 */
@Composable
private fun DrinkPickerDialog(store: Store, session: PsSession, toast: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val all = store.liveItems.filter { it.salePrice > 0 }.sortedByDescending { it.soldCount }
    val list = if (q.isBlank()) all else all.filter {
        it.name.contains(q.trim(), true) || it.barcode.contains(q.trim(), true)
    }
    WideAlertDialog(
        width = 608,
        maxHeight = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "قفل", onClick = onClose) { Text("قفل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("أضف مشروب — ${session.deviceName}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                BigField(q, { q = it }, "ابحث بالاسم أو الباركود", Modifier.fillMaxWidth(), 60, textSize = 20)
                if (list.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(dp(180)), contentAlignment = Alignment.Center) {
                        Text("مفيش صنف بالاسم أو الباركود ده", color = Pal.ink2, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                } else {
                    ScrollCol(Modifier.fillMaxWidth().height(dp(410))) {
                        list.forEach { it0 ->
                            val avail = it0.qty / it0.scale.coerceAtLeast(1)
                            Row(
                                Modifier.fillMaxWidth().height(dp(76))
                                    .clip(RoundedCornerShape(dp(14))).background(Pal.chipBg)
                                    .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
                                    .clickable {
                                        val err = store.psAddItem(session.id, it0.id)
                                        if (err != null) toast(err) else { toast("اتضاف ${it0.name} على ${session.deviceName}"); onClose() }
                                    }
                                    .padding(horizontal = dp(12)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(it0.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                                        Spacer(Modifier.width(dp(10)))
                                        Text("${money(it0.salePrice)} ج.م", color = Pal.accent, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                                    }
                                    Text(if (it0.barcode.isNotBlank()) ltr(it0.barcode) else "بلا باركود", color = Pal.ink, fontSize = fs(13), fontFamily = Body, maxLines = 1)
                                }
                                Box(
                                    Modifier.clip(RoundedCornerShape(dp(20)))
                                        .background(if (avail > 0) Pal.tealSoft else Pal.redSoft)
                                        .border(BorderStroke(dp(1.5f), if (avail > 0) Pal.tealBtn else Pal.red), RoundedCornerShape(dp(20)))
                                        .padding(horizontal = dp(12), vertical = dp(6))
                                ) {
                                    Text(if (avail > 0) "متاح $avail" else "خلص", color = if (avail > 0) Pal.tealDeep else Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                }
                            }
                            Spacer(Modifier.height(dp(6)))
                        }
                    }
                }
            }
        }
    )
}

/** حقل بعنوان فوقه — الحقول في البلوكات المتكررة بتبقى صفوف متساوية وواضحة */
@Composable
private fun LblField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, numbers: Boolean = false) {
    Column(modifier) {
        Text(label, color = Pal.ink2, fontSize = fs(12), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
        Spacer(Modifier.height(dp(2)))
        BigField(value, onChange, label, Modifier.fillMaxWidth(), 40, keyboardNumbers = numbers, textSize = 16)
    }
}

/** شيب تحذير واضح: عنوان نوع التحذير + التفاصيل، خط كبير وسطر واحد */
@Composable
private fun RowScope.WarnChip(label: String, body: String, tone: androidx.compose.ui.graphics.Color) {
    Row(
        Modifier.weight(1f, fill = false).clip(RoundedCornerShape(dp(12))).background(Pal.amberSoft)
            .border(BorderStroke(dp(2), tone), RoundedCornerShape(dp(12)))
            .padding(horizontal = dp(12), vertical = dp(4)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = tone, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(dp(8)))
        Text(body, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun PsStat(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = dp(6))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
            Text(value, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        }
        Text(hint, color = Pal.ink2, fontSize = fs(12), fontFamily = Body, maxLines = 1)
    }
}


/**
 * الأصول والصيانة: أي أصل ليه باركود وعدّاد ساعات (جهاز، دراع، طابعة، ميزان).
 * العدّاد بيمشي من الجلسات المقفولة، ومبيتصفرش غير بتسجيل صيانة (مين/امتى/العدّاد قبل).
 */
@Composable
private fun AssetsDialog(store: Store, user: User, onClose: () -> Unit, toast: (String) -> Unit) {
    var maintFor by remember { mutableStateOf<Asset?>(null) }
    val list = store.assets()
    WideAlertDialog(
        width = 568,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "قفل", onClick = onClose) { Text("قفل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("الأصول والصيانة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text(
                    "الأصل بيتعرف بالباركود مش بالاسم. العدّاد بيمشي بالساعات الفعلية من الجلسات، وبيتصفر بتسجيل صيانة بس. " +
                        "«حد الصيانة» = الساعات اللي بعدها الأصل محتاج صيانة (بدون = مفيش حد).",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                val listH = (list.size * 118 + 10).coerceAtMost(360)
                ScrollCol(Modifier.fillMaxWidth().height(dp(listH))) {
                    list.forEach { a ->
                        val left = store.assetHoursLeft(a)
                        val over = left != null && left <= 0
                        val near = left != null && left > 0 && left <= PS_MAINT_WARN_H
                        Column(Modifier.fillMaxWidth().padding(bottom = dp(10))) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            BigField(a.barcode, { v -> store.assetSave(a.copy(barcode = v.trim().take(24))) }, "الباركود", Modifier.weight(1f), 52)
                            BigField(a.name, { v -> store.assetSave(a.copy(name = v.take(40))) }, "الاسم", Modifier.weight(1.2f), 52)
                        }
                        Spacer(Modifier.height(dp(8)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            BigField(
                                if (a.maintLimit > 0) money(a.maintLimit) else "بدون",
                                { v -> store.assetSave(a.copy(maintLimit = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0)) },
                                "حد الصيانة (ساعة)", Modifier.weight(1f), 52, keyboardNumbers = true
                            )
                            Column(Modifier.weight(1.4f)) {
                                Text(
                                    "${a.hours.toInt()} س من ${if (a.maintLimit > 0) a.maintLimit.toInt().toString() else "بدون"}",
                                    color = if (over) Pal.red else if (near) Pal.amber else Pal.ink,
                                    fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1
                                )
                                Text(
                                    when {
                                        over -> "عدّى الحد — محتاج صيانة"
                                        near -> "قرب الحد · فاضل ${left!!.toInt()} س"
                                        else -> "العمر كله: ${a.totalHours.toInt()} س"
                                    },
                                    color = if (over) Pal.red else if (near) Pal.amber else Pal.ink2,
                                    fontSize = fs(13), fontFamily = Body, maxLines = 1
                                )
                            }
                            GhostBtn("صيانة", { maintFor = a }, Modifier.width(dp(110)), height = 48)
                        }
                        }
                    }
                }
                if (list.isEmpty()) Text("مفيش أصول متسجلة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            }
        }
    )

    maintFor?.let { asset ->
        var work by remember(asset.id) { mutableStateOf("صيانة دورية") }
        var cost by remember(asset.id) { mutableStateOf("") }
        var note by remember(asset.id) { mutableStateOf("") }
        var reset by remember(asset.id) { mutableStateOf(true) }
        WideAlertDialog(
            width = 548,
            onDismissRequest = { maintFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "سجل", onClick = {
                    store.maintSave(asset.id, work.trim().ifBlank { "صيانة" }, user.name,
                        cost.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0, reset, note.trim())
                    maintFor = null
                    toast("اتسجلت صيانة ${asset.name} — العدّاد كان ${asset.hours.toInt()} س")
                }) { Text("سجل الصيانة", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { maintFor = null }) { Text("رجوع", fontSize = fs(17), fontFamily = Body) } },
            title = { Text("صيانة ${asset.name}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("العدّاد قبل الصيانة", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("${asset.hours.toInt()} ساعة · ${asset.barcode}", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    BigField(work, { work = it.take(60) }, "نوع العمل (صيانة دورية / إصلاح / تغيير قطع)", Modifier.fillMaxWidth(), 54)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        BigField(cost, { cost = it.filter { c -> c.isDigit() || c == '.' } }, "التكلفة (اختياري)", Modifier.weight(1f), 52, keyboardNumbers = true)
                        BigField(note, { note = it.take(60) }, "ملاحظة", Modifier.weight(1.4f), 52)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        GhostBtn(if (reset) "✓ العدّاد يرجع صفر" else "العدّاد يرجع صفر", { reset = true }, Modifier.weight(1f), height = 48)
                        GhostBtn(if (!reset) "✓ بدون تصفير" else "بدون تصفير", { reset = false }, Modifier.weight(1f), height = 48)
                    }
                    Text("التسجيل بيحفظ مين عملها وامتى والعدّاد كان كام. مفيش تصفير للعدّاد من غير السجل ده.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    val hist = store.maintOf(asset.id)
                    if (hist.isNotEmpty()) {
                        HLine()
                        Text("آخر صيانات", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                        hist.take(3).forEach { r ->
                            Text("${r.ts.take(10)} · ${r.work} · ${r.who} · العدّاد كان ${r.hoursBefore.toInt()} س" + (if (r.cost > 0) " · ${money(r.cost)} ج.م" else ""),
                                color = Pal.ink, fontSize = fs(13), fontFamily = Body, maxLines = 1)
                        }
                    }
                }
            }
        )
    }
}


/**
 * دراعات الجهاز: إضافة بالباركود، تبديل، وتسجيل كسر (على العميل بند في الجلسة، أو على المحل).
 * الدراع أصل بيتتبع بالباركود، فاللي على جلسة مش متاح لغيره، والمكسور بيروح الصيانة.
 */
@Composable
private fun DartsDialog(store: Store, session: PsSession, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val live = store.db.psSessions.firstOrNull { it.id == session.id } ?: session
    val darts = store.psDarts(live)
    val free = store.dartsFree()
    var scan by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var swapFrom by remember { mutableStateOf<Asset?>(null) }
    var reason by remember { mutableStateOf("") }
    var showLog by remember { mutableStateOf(false) }
    var breakOf by remember { mutableStateOf<Asset?>(null) }
    var onCustomer by remember { mutableStateOf(true) }
    var price by remember { mutableStateOf("") }

    fun add() {
        val e = store.psAddDart(live.id, scan)
        if (e != null) err = e else { err = ""; toast("الدراع ${scan.trim()} على ${live.deviceName}"); scan = "" }
    }

    WideAlertDialog(
        width = 548,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onClose) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("دراعات ${live.deviceName}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${darts.size} دراع على الجلسة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    Text("${free.size} متاح في القاعة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Spacer(Modifier.width(dp(8)))
                    GhostBtn("سجل التبديل", { showLog = true }, Modifier.width(dp(130)), height = 40)
                }
                if (darts.isEmpty()) Text("مفيش دراع على الجلسة لسه. اقرا باركوده تحت أو دوس على واحد من المتاحين.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                else ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(190)), verticalArrangement = Arrangement.spacedBy(dp(6)), tail = dp(0)) {
                    darts.forEach { a ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Column(Modifier.weight(1f)) {
                                Text((if (a.name.isBlank()) "دراع" else a.name) + " · " + ltr(a.barcode), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                Text("العدّاد ${a.hours.toInt()} ساعة" + (if (a.maintLimit > 0) " من ${a.maintLimit.toInt()}" else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
                            }
                            GhostBtn("تبديل", { swapFrom = a; breakOf = null; scan = ""; err = "" }, Modifier.width(dp(96)), height = 46)
                            GhostBtn("اتكسر", { breakOf = a; swapFrom = null; onCustomer = true; price = if (a.breakPrice > 0) money(a.breakPrice) else ""; err = "" }, Modifier.width(dp(96)), height = 46)
                        }
                    }
                }
                // دراعات متاحة: باركودات بس، دوسة واحدة تنقلها للجلسة
                if (free.isNotEmpty() && swapFrom == null && breakOf == null) {
                    Text("متاح: " + free.take(8).joinToString(" · ") { ltr(it.barcode) }, color = Pal.tealDeep, fontSize = fs(14), fontFamily = Body, maxLines = 2)
                }
                if (swapFrom == null && breakOf == null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(scan, { v -> scan = v.filter { c -> c.isLetterOrDigit() || c == '-' }.take(20); err = "" }, "باركود الدراع", Modifier.weight(1f), 54, onEnter = { add() })
                        PrimaryBtn("أضف", { add() }, Modifier.width(dp(110)), color = Pal.tealBtn, height = 54)
                    }
                }
                swapFrom?.let { a ->
                    Text("تبديل ${ltr(a.barcode)} — اقرا باركود الدراع الجديد أو دوس على واحد من المتاحين", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    // الدراعات المتاحة أزرار: دوسة واحدة تبدّل من غير سكانر
                    if (free.isNotEmpty()) {
                        Text("متاح في القاعة — دوس على اللي هيشتغل:", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        free.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                pair.forEach { f ->
                                    Chip((if (f.name.isBlank()) "دراع" else f.name) + " · " + ltr(f.barcode), false, {
                                        val e = store.psSwapDart(live.id, a.barcode, f.barcode, user.name, reason)
                                        if (e != null) err = e else {
                                            toast("اتبدل الدراع: ${a.barcode} → ${f.barcode}")
                                            swapFrom = null; scan = ""; reason = ""
                                        }
                                    }, Modifier.weight(1f), stretch = true)
                                }
                                repeat(2 - pair.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(scan, { v -> scan = v.filter { c -> c.isLetterOrDigit() || c == '-' }.take(20); err = "" }, "باركود الدراع الجديد", Modifier.weight(1f), 54, onEnter = {
                            val e = store.psSwapDart(live.id, a.barcode, scan, user.name, reason)
                            if (e != null) err = e else { toast("اتبدل الدراع: ${a.barcode} → ${scan.trim()}"); swapFrom = null; scan = ""; reason = "" }
                        })
                        PrimaryBtn("بدّل", {
                            val e = store.psSwapDart(live.id, a.barcode, scan, user.name, reason)
                            if (e != null) err = e else { toast("اتبدل الدراع: ${a.barcode} → ${scan.trim()}"); swapFrom = null; scan = ""; reason = "" }
                        }, Modifier.width(dp(110)), color = Pal.tealBtn, height = 54)
                    }
                    BigField(reason, { reason = it.take(80) }, "السبب (اختياري) — ليه بندّل الدراع", Modifier.fillMaxWidth(), 48)
                    GhostBtn("إلغاء التبديل", { swapFrom = null; scan = ""; reason = ""; err = "" }, Modifier.fillMaxWidth(), height = 44)
                }
                breakOf?.let { a ->
                    Text("${ltr(a.barcode)} اتكسر — على مين؟", color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("على العميل (بند في الحساب)", onCustomer, { onCustomer = true }, Modifier.weight(1f), stretch = true)
                        Chip("على المحل", !onCustomer, { onCustomer = false }, Modifier.weight(1f), stretch = true)
                    }
                    if (onCustomer) BigField(price, { v -> price = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "المبلغ على العميل (ج.م)", Modifier.fillMaxWidth(), 54, keyboardNumbers = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        PrimaryBtn("سجّل الكسر", {
                            val e = store.psBreakDart(live.id, a.barcode, onCustomer, price.toDoubleOrNull() ?: 0.0, user.name)
                            if (e != null) err = e else {
                                toast("اتسجل كسر ${a.barcode} وراح الصيانة" + (if (onCustomer && (price.toDoubleOrNull() ?: 0.0) > 0) " · اتحسب على العميل" else ""))
                                breakOf = null
                            }
                        }, Modifier.weight(1f), color = Pal.red, height = 54)
                        GhostBtn("إلغاء", { breakOf = null; err = "" }, Modifier.weight(1f), height = 54)
                    }
                }
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
    if (showLog) DartSwapLogDialog(store, onClose = { showLog = false })
}

/** سجل تبديل الدراعات: مين بدّل، امتى، من إيه لإيه، والسبب — نفس معيار بلاغ الصيانة */
@Composable
private fun DartSwapLogDialog(store: Store, onClose: () -> Unit) {
    val log = store.dartSwapLog()
    WideAlertDialog(
        width = 668,
        maxHeight = 520,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "قفل", onClick = onClose) { Text("قفل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("سجل تبديل الدراعات", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(620)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("${log.size} تبديل متسجل — الأحدث الأول", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (log.isEmpty()) Text("مفيش تبديل دراعات اتسجل لسه. أي تبديل بيتسجل هنا باسم اللي عمله والوقت والسبب.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                else ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(410)), verticalArrangement = Arrangement.spacedBy(dp(6)), tail = dp(0)) {
                    log.forEach { s ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.chipBg)
                                .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(10))
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("من " + ltr(s.oldBarcode) + " إلى " + ltr(s.newBarcode), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                Text(s.ts.replace("T", " ").take(16), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text("على ${s.deviceName} · عمله ${if (s.who.isBlank()) "—" else s.who}", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            if (s.reason.isNotBlank()) Text("السبب: ${s.reason}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                    }
                }
            }
        }
    )
}


/**
 * منصات الأفلام: اشتراك المحل في كل منصة بتكلفتها وتاريخ اشتراكها وتجديدها.
 * التكلفة بتدخل حسابات المحل (الشهري كامل والسنوي على ١٢)، والمنصة بتتسجل على جلسة العميل.
 */
@Composable
private fun PlatformsDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var draft by remember { mutableStateOf(store.platforms()) }
    WideAlertDialog(
        width = 568,
        maxHeight = 700,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                draft.forEach { store.platformSave(it) }
                onClose()
                toast("اتحفظت المنصات · حمل الشهر ${money(store.platformsMonthly())} ج.م")
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "قفل", onClick = onClose) { Text("قفل", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("منصات الأفلام", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("حمل الشهر ${money(store.platformsMonthly())} ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    val due = store.platformsDueSoon()
                    if (due.isNotEmpty()) Text("${due.size} تجديد قريب", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Text("التكلفة بتدخل حسابات المحل: الشهري كامل والسنوي على ١٢ شهر. تاريخ التجديد بيفضل في السجل حتى لو المنصة اتقفلت.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    GhostBtn("+ منصة", { draft = draft + Platform(id = 0, name = "", cost = 0.0, period = "month") }, Modifier.weight(1f), height = 46)
                    GhostBtn("قسم الأفلام شغال", { store.updateSettings { st -> st.copy(filmSection = !st.filmSection) } }, Modifier.weight(1f), height = 46)
                }
                if (draft.isEmpty()) Text("مفيش منصات لسه. دوس «+ منصة» واكتب الاسم والتكلفة وتاريخ التجديد.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(380)), verticalArrangement = Arrangement.spacedBy(dp(8)), tail = dp(0)) {
                    draft.forEachIndexed { i, pl ->
                        Column(Modifier.fillMaxWidth().padding(bottom = dp(6))) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                BigField(pl.name, { v -> draft = draft.toMutableList().also { it[i] = pl.copy(name = v.take(24)) } }, "اسم المنصة", Modifier.weight(1.2f), 52)
                                BigField(if (pl.cost > 0) money(pl.cost) else "", { v -> draft = draft.toMutableList().also { it[i] = pl.copy(cost = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, "التكلفة (ج.م)", Modifier.weight(1f), 52, keyboardNumbers = true)
                            }
                            Spacer(Modifier.height(dp(6)))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                Chip("شهري", pl.period == "month", { draft = draft.toMutableList().also { it[i] = pl.copy(period = "month") } }, Modifier.weight(1f), stretch = true)
                                Chip("سنوي", pl.period == "year", { draft = draft.toMutableList().also { it[i] = pl.copy(period = "year") } }, Modifier.weight(1f), stretch = true)
                            }
                            Spacer(Modifier.height(dp(6)))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                BigField(pl.subDate, { v -> draft = draft.toMutableList().also { it[i] = pl.copy(subDate = v.take(10)) } }, "تاريخ الاشتراك", Modifier.weight(1f), 52)
                                BigField(pl.renewDate, { v -> draft = draft.toMutableList().also { it[i] = pl.copy(renewDate = v.take(10)) } }, "التجديد القادم", Modifier.weight(1f), 52)
                            }
                        }
                    }
                }
            }
        }
    )
}

/**
 * نافذة الحجز: حجز جهاز بيوم وساعة من غير عربون، وقايمة حجوزات النهاردة والجاي.
 * الكاشير/المدير يقدر يحوّل الحجز لجلسة، يسجّل إن العميل مجاش، أو يلغي بسبب مكتوب.
 */
@Composable
private fun BookingsDialog(store: Store, user: User, toast: (String) -> Unit, cancelId: Long, onClose: () -> Unit) {
    val devices = store.psDevices()
    var devId by remember { mutableStateOf(devices.firstOrNull()?.id ?: 0L) }
    var date by remember { mutableStateOf(today()) }
    var time by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("1") }
    var err by remember { mutableStateOf("") }
    var cancelFor by remember { mutableStateOf(cancelId) }
    var reason by remember { mutableStateOf("") }
    val todayList = store.psBookingsOn()
    val upcoming = store.psBookingsUpcoming()

    WideAlertDialog(
        width = 568,
        maxHeight = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "قفل", onClick = onClose) { Text("قفل", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("الحجز", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)).heightIn(max = dp(540)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("الحجز من غير عربون — بيمسك الجهاز في الميعاد. لو العميل مجاش بعد ١٠ دقايق بيطلع تنبيه للمدير.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

                Text("الجهاز", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                devices.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        row.forEach { d -> Chip(d.name, devId == d.id, { devId = d.id }, Modifier.weight(1f), stretch = true) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Column(Modifier.weight(1.4f)) {
                        Text("اليوم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(date, { date = it }, today(), Modifier.fillMaxWidth(), 50, keyboardNumbers = true, textSize = 17)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("الساعة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(time, { time = it.filter { c -> c.isDigit() || c == ':' }.take(5) }, "20:30", Modifier.fillMaxWidth(), 50, keyboardNumbers = true, textSize = 18)
                    }
                    Column(Modifier.weight(0.8f)) {
                        Text("ساعات", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(hours, { hours = it.filter { c -> c.isDigit() || c == '.' } }, "1", Modifier.fillMaxWidth(), 50, keyboardNumbers = true, textSize = 18)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Column(Modifier.weight(1f)) {
                        Text("اسم العميل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(name, { name = it.take(40) }, "مثال: عمرو", Modifier.fillMaxWidth(), 50)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("التليفون", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "01…", Modifier.fillMaxWidth(), 50, keyboardNumbers = true)
                    }
                }
                PrimaryBtn("احجز الجهاز", {
                    val d = devices.firstOrNull { it.id == devId }
                    val e = store.psBookSave(PsBooking(
                        deviceId = devId, deviceName = d?.name ?: "", date = date.trim(), fromTime = time.trim(),
                        hours = hours.toDoubleOrNull() ?: 1.0, customerName = name.trim(), customerPhone = phone.trim(),
                        byName = user.name
                    ))
                    if (e != null) err = e else {
                        err = ""
                        toast("الحجز اتسجل — ${d?.name} · ${date.trim()} ${time.trim()}")
                        time = ""; name = ""; phone = ""
                    }
                }, Modifier.fillMaxWidth(), color = Pal.tealBtn, height = 54)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)

                HLine()
                Text("حجوزات النهاردة (${todayList.size})", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (todayList.isEmpty()) Text("مفيش حجوزات النهاردة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                todayList.forEach { b ->
                    val late = store.psBookIsLate(b)
                    val gLeft = store.psBookGraceLeft(b)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                            .background(if (late) Pal.redSoft else Pal.sand)
                            .border(BorderStroke(dp(1.2f), if (late) Pal.red else Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(10), vertical = dp(8))
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${b.deviceName} · ${b.fromTime} · " + b.customerName.ifBlank { "بدون اسم" } + (if (b.customerPhone.isNotBlank()) " · ${b.customerPhone}" else ""),
                                color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f)
                            )
                            if (late) Pill("فات وقته ${store.psBookMinutesLate(b)} د", Pal.red, Pal.redSoft)
                            else if (gLeft > 0) Pill(if (b.graceMin > 0) "مهلة فاضل $gLeft د" else "فاضل $gLeft د", Pal.amber, Pal.amberSoft)
                        }
                        if (b.graceLog.isNotBlank()) Text("مهلة: ${b.graceLog}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        if (cancelFor == b.id) {
                            Spacer(Modifier.height(dp(6)))
                            BigField(reason, { reason = it.take(80) }, "سبب الإلغاء (إجباري)", Modifier.fillMaxWidth(), 48)
                            Spacer(Modifier.height(dp(6)))
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                GhostBtn("أكد الإلغاء", {
                                    val e = store.psBookCancel(b.id, reason, user.name)
                                    if (e != null) err = e else { toast("الحجز اتلغى"); cancelFor = 0; reason = "" }
                                }, Modifier.weight(1f), height = 46)
                                GhostBtn("رجوع", { cancelFor = 0; reason = "" }, Modifier.weight(1f), height = 46)
                            }
                        } else {
                            Spacer(Modifier.height(dp(6)))
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                                GhostBtn("قعد", {
                                    val e = store.psBookSeat(b.id, user.name)
                                    if (e != null) err = e else { toast("الحجز اتحول لجلسة على ${b.deviceName}"); onClose() }
                                }, Modifier.weight(1f), height = 46)
                                GhostBtn("مجاش", {
                                    val e = store.psBookNoShow(b.id, user.name)
                                    if (e != null) err = e else toast("اتسجل إن ${b.customerName.ifBlank { "العميل" }} مجاش")
                                }, Modifier.weight(1f), height = 46)
                                GhostBtn("إلغاء", { cancelFor = b.id; reason = "" }, Modifier.weight(1f), height = 46)
                            }
                        }
                    }
                }
                if (upcoming.isNotEmpty()) {
                    HLine()
                    Text("جاي بعد كده (${upcoming.size})", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    upcoming.take(10).forEach { b ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${b.date} · ${b.fromTime} · ${b.deviceName} · " + b.customerName.ifBlank { b.customerPhone },
                                color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f)
                            )
                            GhostBtn("إلغاء", { cancelFor = b.id; reason = "" }, Modifier.width(dp(90)), height = 42)
                        }
                    }
                }
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}
