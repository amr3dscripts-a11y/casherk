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
    var barSale by remember { mutableStateOf(false) }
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
            // «بيع» = بار الكافيه: بيفتح قايمة الأصناف على طول ويحصّل كاش، من غير ما يسأل على جهاز.
            // أي حاجة تتحسب على جلسة، مكانها كارت الجهاز نفسه («أضف مشروب»).
            PrimaryBtn("بيع", { barSale = true }, Modifier.width(dp(96)), color = Pal.tealBtn, height = 40)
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
                            onStart = { s -> val e = store.psStartNow(s.id); if (e != null) toast(e) else toast("بدأت الجلسة على " + s.deviceName) },
                            onDarts = { s -> dartsFor = s.id }
                        )
                    }
                }
            }
        }
    }

    closing?.let { sess ->
        PsSessionSheet(store, user, sess, toast) { closing = null }
    }

    // تجهيز الجلسة من كارت الجهاز. النافذة دي كانت موجودة واتشالت بالغلط في كوميت البار (ee579e4)،
    // فزرار «جهّز الجلسة» بقى بيظبط حالة `starting` ومفيش حاجة بتقراها — يعني دوسة ميتة من غير أي رسالة.
    starting?.let { dev ->
        var cName by remember(dev.id) { mutableStateOf("") }
        var cPhone by remember(dev.id) { mutableStateOf("") }
        var cErr by remember(dev.id) { mutableStateOf("") }
        // الشريحة واتفاق البداية: مفتوح، وقت محدد بالدقايق، أو مبلغ متفق عليه
        var tier by remember(dev.id) { mutableStateOf("single") }
        var startMode by remember(dev.id) { mutableStateOf("open") }
        var targetTxt by remember(dev.id) { mutableStateOf("") }
        fun prep() {
            val mins = if (startMode == "time") targetTxt.toIntOrNull() ?: 0 else 0
            val amt = if (startMode == "amount") targetTxt.toDoubleOrNull() ?: 0.0 else 0.0
            if (startMode == "time" && mins <= 0) { cErr = "اكتب المدة بالدقايق عشان الجلسة تتحسب"; return }
            if (startMode == "amount" && amt <= 0.0) { cErr = "اكتب المبلغ المتفق عليه"; return }
            val id = store.psStart(dev, tier == "multi", user.name, cName, cPhone,
                mode = if (tier == "film") "film" else "play", pending = true,
                tier = tier, targetMinutes = mins, targetAmount = amt)
            if (id <= 0L) {
                // نفس فئة «النجاح الكاذب»: مفيش نجاح من غير كتابة، والسبب بيظهر في نفس السطر
                cErr = store.writeBlockReason() ?: store.writeFailed() ?: "الجهاز مشغول — اقفل الجلسة اللي عليه الأول"
                return
            }
            starting = null
            toast("اتجهزت جلسة على " + dev.name + " · " + store.psTierLabel(tier) + " — دوس «بدء الجلسة» لما العميل يقعد")
        }
        WideAlertDialog(width = 520,
            onDismissRequest = { starting = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                // الزرار الأساسي في الفوتر المثبت: على ٩٠٠×٦٠٠ المحتوى بيسكرول وهو ثابت
                PrimaryBtn("جهّز الجلسة", { prep() }, Modifier.width(dp(230)), color = Pal.tealBtn, height = 58)
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { starting = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("تجهيز " + dev.name, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text(
                        "السعر بالساعة: فردي " + money(dev.singleRate) +
                            " · زوجي " + (if (dev.duoRate > 0) money(dev.duoRate) else "غير متسعّر") +
                            " · ملتي " + money(dev.multiRate) + " ج.م" +
                            (if (store.db.settings.filmSection && dev.filmRate > 0) " · فيلم " + money(dev.filmRate) else ""),
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                    )
                    Text("الشريحة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("single" to "فردي", "duo" to "زوجي", "multi" to "ملتي").forEach { (tid, lbl) ->
                            val price = store.psRateFor(dev, tid)
                            // النوع اللي مالوش سعر مايتختارش: مفيش جلسة بسعر نوع تاني
                            if (price > 0.0) Chip(lbl, tier == tid, { tier = tid; cErr = "" }, Modifier.weight(1f), stretch = true)
                            else Chip(lbl + " · حدد سعره", false, { cErr = "سعر " + lbl + " مش متحدد على " + dev.name + " — ظبطه من الأجهزة والأسعار" }, Modifier.weight(1f), stretch = true)
                        }
                        if (store.db.settings.filmSection && dev.filmRate > 0)
                            Chip("فيلم", tier == "film", { tier = "film"; cErr = "" }, Modifier.weight(1f), stretch = true)
                    }
                    Text("بداية الجلسة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("open" to "مفتوح", "time" to "وقت محدد", "amount" to "بمبلغ").forEach { (mid, lbl) ->
                            Chip(lbl, startMode == mid, { startMode = mid; targetTxt = ""; cErr = "" }, Modifier.weight(1f), stretch = true)
                        }
                    }
                    if (startMode == "time")
                        BigField(targetTxt, { targetTxt = it.filter { c -> c.isDigit() }.take(4); cErr = "" }, "المدة بالدقايق (مثلًا 90)", Modifier.fillMaxWidth(), 54, keyboardNumbers = true)
                    if (startMode == "amount")
                        BigField(targetTxt, { targetTxt = it.filter { c -> c.isDigit() || c == '.' }; cErr = "" }, "المبلغ المتفق عليه (ج.م)", Modifier.fillMaxWidth(), 54, keyboardNumbers = true)
                    BigField(cName, { cName = it; cErr = "" }, "اسم العميل (اختياري)", Modifier.fillMaxWidth(), height = 54)
                    BigField(cPhone, { cPhone = it.filter { c -> c.isDigit() }.take(15); cErr = "" }, "تليفونه (اختياري)", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                    if (cErr.isNotBlank()) Text(cErr, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            })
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
                    val e = store.lastWriteError()
                    if (e != null) toast(e) else { editing = false; toast("اتحفظت الأجهزة والأسعار") }
                }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إغلاق", onClick = { editing = false }) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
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
                    // سقف الإيقاف المؤقت: 0 = الإيقاف مقفول خالص
                    var capTxt by remember { mutableStateOf(store.db.settings.pauseCapMin.toString()) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(capTxt, { v ->
                            capTxt = v.filter { c -> c.isDigit() }.take(3)
                            store.updateSettings { st -> st.copy(pauseCapMin = capTxt.toIntOrNull() ?: 0) }
                        }, "سقف الإيقاف المؤقت (دقيقة)", Modifier.weight(1f), 52, keyboardNumbers = true)
                        Text("الوقت الموقوف مش بيتحسب على العميل · 0 = مفيش إيقاف", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                    // قواعد فلوس الجلسة: أقل مدة، مضاعف المساء، والتقريب. صفر = زي السلوك القديم
                    var minTxt by remember { mutableStateOf(store.db.settings.psMinMinutes.toString()) }
                    var vipTxt by remember { mutableStateOf(store.db.settings.psVipMinMinutes.toString()) }
                    var eveHourTxt by remember { mutableStateOf(if (store.db.settings.psEveningFromHour > 0) store.db.settings.psEveningFromHour.toString() else "") }
                    var eveFacTxt by remember { mutableStateOf(if (store.db.settings.psEveningFactor > 0) money(store.db.settings.psEveningFactor) else "") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(minTxt, { v -> minTxt = v.filter { c -> c.isDigit() }.take(3); store.updateSettings { st -> st.copy(psMinMinutes = minTxt.toIntOrNull() ?: 0) } }, "أقل مدة (دقيقة)", Modifier.weight(1f), 52, keyboardNumbers = true)
                        BigField(vipTxt, { v -> vipTxt = v.filter { c -> c.isDigit() }.take(3); store.updateSettings { st -> st.copy(psVipMinMinutes = vipTxt.toIntOrNull() ?: 0) } }, "أقل مدة VIP", Modifier.weight(1f), 52, keyboardNumbers = true)
                        Text("0 = من غير حد أدنى", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(eveHourTxt, { v -> eveHourTxt = v.filter { c -> c.isDigit() }.take(2); store.updateSettings { st -> st.copy(psEveningFromHour = eveHourTxt.toIntOrNull() ?: 0) } }, "المساء يبدأ الساعة", Modifier.weight(1f), 52, keyboardNumbers = true)
                        BigField(eveFacTxt, { v -> eveFacTxt = v.filter { c -> c.isDigit() || c == '.' }.take(4); store.updateSettings { st -> st.copy(psEveningFactor = eveFacTxt.toDoubleOrNull() ?: 0.0) } }, "مضاعف المساء (1.25)", Modifier.weight(1f), 52, keyboardNumbers = true)
                        Chip("تقريب لأقرب جنيه", store.db.settings.psRoundToPound, { store.updateSettings { st -> st.copy(psRoundToPound = !st.psRoundToPound) } }, Modifier.weight(1.2f), stretch = true)
                    }
                    // سقف الخصم على الجلسة بالنسبة المئوية: صفر = مفيش سقف، والكاشير مش هيقدر يعديه
                    var discCapTxt by remember { mutableStateOf(if (store.db.settings.psDiscountCapPct > 0) money(store.db.settings.psDiscountCapPct) else "") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(discCapTxt, { v ->
                            discCapTxt = v.filter { c -> c.isDigit() || c == '.' }.take(5)
                            store.updateSettings { st -> st.copy(psDiscountCapPct = (discCapTxt.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)) }
                        }, "سقف الخصم %", Modifier.weight(1f), 52, keyboardNumbers = true)
                        Text("أقصى خصم يسمح به الكاشير على الجلسة · فاضي = مفيش سقف", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(2f))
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
                                    LblField("رقم الروم", d.room, { v -> draft = draft.toMutableList().also { it[i] = d.copy(room = v) } }, Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(dp(6)))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    LblField("فردي / ساعة", money(d.singleRate), { v -> draft = draft.toMutableList().also { it[i] = d.copy(singleRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f), numbers = true)
                                    LblField("زوجي / ساعة (إجباري)", if (d.duoRate > 0) money(d.duoRate) else "", { v -> draft = draft.toMutableList().also { it[i] = d.copy(duoRate = v.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f), numbers = true)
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

    // الدراعات: النافذة كانت مكتوبة كاملة ومش متنادى عليها من أي مكان — المدخل بقى على كارت الجهاز
    if (dartsFor > 0L) {
        val ds = store.db.psSessions.firstOrNull { it.id == dartsFor }
        if (ds != null) DartsDialog(store, ds, user, toast) { dartsFor = 0L } else dartsFor = 0L
    }


    // بار: بيع صنف على طول من غير جهاز — كاش، والفايدة تتحسب على الفاتورة
    if (barSale) BarSaleDialog(store, user, toast) { barSale = false }
}

/**
 * ارتفاع محتوى دايلوج بيع البار بعد ما نحجز مكان العنوان والفوتر (الإجمالي + «تحصيل كاش»).
 * الفوتر مثبت بره منطقة السكرول، فالمحتوى بياخد اللي فاضل من ارتفاع النافذة:
 * 80 = هامش الدايلوج فوق وتحت (زي AutoDialog)، 152 = العنوان + الفوتر + الحشو.
 * على ٩٠٠×٦٠٠ بيرجع 368: البحث 58 + قايمة الأصناف اللي فاضل + السلة. مفيش تخمين — لو النافذة
 * قصيرة أوي بنرجع حد أدنى 240 بدل رقم سالب.
 */
internal fun barDialogBodyHeight(winHeight: Float): Int =
    (winHeight - 80f - 152f).coerceIn(240f, 520f).toInt()

/** بار الكافيه: تختار الأصناف وتحصّل كاش على طول، من غير جلسة ولا جهاز. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun BarSaleDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(emptyList<SaleLine>()) }
    val sub = Math.round(lines.sumOf { it.price * it.qty } * 100.0) / 100.0
    val total = Math.round((sub + store.taxOnAmountAdd(sub)) * 100.0) / 100.0
    val all = store.itemsForCurrentType().filter { it.salePrice > 0 }.sortedByDescending { it.soldCount }
    val list = if (q.isBlank()) all else all.filter { it.name.contains(q.trim(), true) || it.barcode.contains(q.trim(), true) }
    // المقاس جزء من السطر: شاي سنجل وشاي دبل سطرين مختلفين بسعرين
    fun add(it0: Item, sz: String = "", price: Double = it0.salePrice) {
        val cand = SaleLine(itemId = it0.id, name = it0.name, price = price, qty = 1, scale = it0.scale.coerceAtLeast(1), unitWord = it0.unitWord, cost = it0.buyPrice, size = sz)
        if (!it0.noStock) {
            val avail = it0.qty / it0.scale.coerceAtLeast(1)
            val cur = lines.filter { l -> l.itemId == it0.id }.sumOf { l -> l.qty }
            if (cur + 1 > avail) { toast("${it0.name}: اللي في المخزون $avail بس"); return }
        }
        val ex = lines.indexOfFirst { l -> l.lineKey == cand.lineKey }
        lines = if (ex >= 0) lines.mapIndexed { i, l -> if (i == ex) l.copy(qty = l.qty + 1) else l } else lines + cand
    }
    var variantFor by remember { mutableStateOf<Item?>(null) }
    var vSize by remember { mutableStateOf("") }
    // الإجمالي و«تحصيل كاش» مثبتين في فوتر الدايلوج بره منطقة السكرول — عمرهم ما يقعوا تحت الشاشة
    // على ٩٠٠×٦٠٠. القوايم (الأصناف والسلة) هي اللي بتسكرول جواها، وارتفاعها بيتحسب من ارتفاع النافذة.
    val winH = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp().value
    }
    val bodyMaxH = barDialogBodyHeight(winH)
    WideAlertDialog(
        width = 700, maxHeight = 820,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الإجمالي ${money(total)} ج.م", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                Spacer(Modifier.width(dp(10)))
                GhostBtn("امسح الكل", { lines = emptyList() }, Modifier.width(dp(120)), height = 48)
                Spacer(Modifier.width(dp(8)))
                PrimaryBtn("تحصيل كاش", {
                    if (lines.isEmpty()) { toast("مفيش أصناف على البار"); return@PrimaryBtn }
                    val id = store.sell(lines, seller = user, method = Pay.CASH, paid = total)
                    if (id <= 0) toast("مش قادر أسجل البيعة — اتأكد إن فيه وردية مفتوحة")
                    else { toast("اتحصّلت ${money(total)} ج.م — بار"); onClose() }
                }, Modifier.width(dp(200)), color = Pal.tealBtn, height = 56)
            }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("بيع من البار — من غير جهاز", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(650)).heightIn(max = dp(bodyMaxH)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                BigField(q, { q = it }, "ابحث بالاسم أو الباركود", Modifier.fillMaxWidth(), 58, textSize = 20)
                ScrollCol(Modifier.fillMaxWidth().weight(1f)) {
                    list.forEach { it0 ->
                        val avail = it0.qty / it0.scale.coerceAtLeast(1)
                        val inCart = lines.firstOrNull { l -> l.itemId == it0.id }?.qty ?: 0
                        Row(
                            Modifier.fillMaxWidth().height(dp(70))
                                .clip(RoundedCornerShape(dp(14))).background(if (inCart > 0) Pal.tealSoft else Pal.chipBg)
                                .border(BorderStroke(dp(1.5f), if (inCart > 0) Pal.tealBtn else Pal.hair), RoundedCornerShape(dp(14)))
                                .clickable {
                                    if (it0.matrix && it0.variants.map { it.size }.distinct().size > 1) { variantFor = it0; vSize = "" } else add(it0)
                                }.padding(horizontal = dp(12)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(it0.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                    Spacer(Modifier.width(dp(10)))
                                    Text("${money(it0.salePrice)} ج.م", color = Pal.accent, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                                }
                                Text(if (it0.barcode.isNotBlank()) ltr(it0.barcode) else "بلا باركود", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
                            }
                            if (inCart > 0) Text("×$inCart", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                            else Box(
                                Modifier.clip(RoundedCornerShape(dp(20)))
                                    .background(if (avail > 0 || it0.noStock) Pal.tealSoft else Pal.redSoft)
                                    .padding(horizontal = dp(10), vertical = dp(5))
                            ) { Text(if (it0.noStock) "معمول في المحل" else if (avail > 0) "متاح $avail" else "خلص", color = if (avail > 0 || it0.noStock) Pal.tealDeep else Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
                        }
                        Spacer(Modifier.height(dp(6)))
                    }
                }
                HLine()
                if (lines.isEmpty()) {
                    Text("دوس على أي صنف يتحسب على البار. الإجمالي: 0 ج.م", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                } else {
                    ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(110))) {
                        lines.forEach { l ->
                            Row(Modifier.fillMaxWidth().height(dp(44)), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (l.variantText.isBlank()) l.name else l.name + " · " + l.variantText, color = Pal.ink, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("${l.qty} × ${money(l.price)} = ${money(l.price * l.qty)}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Spacer(Modifier.width(dp(10)))
                                GhostBtn("−", {
                                    lines = if (l.qty <= 1) lines.filterNot { x -> x.lineKey == l.lineKey } else lines.map { x -> if (x.lineKey == l.lineKey) x.copy(qty = x.qty - 1) else x }
                                }, Modifier.width(dp(52)), height = 36)
                            }
                        }
                    }
                }
            }
        }
    )
    // اختيار المقاس على البار: نفس مصفوفة المقاسات، والسعر من سعر المقاس لو متسجل
    variantFor?.let { vi ->
        val sizes = vi.variants.map { it.size }.distinct()
        val color = vi.variants.map { it.color }.distinct().firstOrNull() ?: ""
        val cell = vi.variants.firstOrNull { it.size == vSize && it.color == color }
        val cellPrice = if (cell != null && cell.price > 0) cell.price else vi.salePrice
        WideAlertDialog(width = 560,
            onDismissRequest = { variantFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "إضافة للبار", onClick = {
                    if (vSize.isBlank() && sizes.any { it.isNotBlank() }) toast("اختار المقاس الأول")
                    else { add(vi, vSize, cellPrice); variantFor = null }
                }) { Text("إضافة", fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(onClick = { variantFor = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text(vi.name, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                    Text("اختار المقاس — السعر بيتحسب على المقاس", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        sizes.forEach { sz ->
                            val c = vi.variants.firstOrNull { it.size == sz && it.color == color }
                            val p = if (c != null && c.price > 0) c.price else vi.salePrice
                            Chip(text = sz.ifBlank { "بدون" } + " · " + money(p), selected = vSize == sz, onClick = { vSize = sz })
                        }
                    }
                    Text("المقاس المختار: " + (if (vSize.isBlank()) "لسه" else vSize) + " — ${money(cellPrice)} ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            })
    }
}

@Composable
internal fun DrinkPickerDialog(store: Store, session: PsSession, toast: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    // مين طلب الصنف: الجلسة كلها، أو لاعب معين (0 = الجلسة). بيحدد نصيبه لو حاسب لوحده
    var dPlayer by remember { mutableStateOf(0) }
    val playersNow = store.psPlayers(session)
    val all = store.itemsForCurrentType().filter { it.salePrice > 0 }.sortedByDescending { it.soldCount }
    val list = if (q.isBlank()) all else all.filter {
        it.name.contains(q.trim(), true) || it.barcode.contains(q.trim(), true)
    }
    WideAlertDialog(
        width = 608,
        maxHeight = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("أضف مشروب — ${session.deviceName}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                if (playersNow > 1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        Chip("الجلسة", dPlayer == 0, { dPlayer = 0 }, Modifier.weight(1f), stretch = true)
                        (1..playersNow).forEach { p ->
                            Chip("لاعب $p", dPlayer == p, { dPlayer = p }, Modifier.weight(1f), stretch = true)
                        }
                    }
                }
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
                                        val err = store.psAddItem(session.id, it0.id, dPlayer)
                                        if (err != null) toast(err) else {
                                            // ورقة البوفيه: طلب جديد لو الجلسة كانت فاضية، وزيادة لو فيها حاجة
                                            val had = session.lines.isNotEmpty()
                                            Thread {
                                                val warn = pos.print.Buffet.send(
                                                    store, session, listOf(pos.print.Buffet.Line(it0.name, 1)), if (had) "add" else "new"
                                                )
                                                if (warn != null) toast(warn)
                                            }.start()
                                            toast("اتضاف ${it0.name} على ${session.deviceName}"); onClose()
                                        }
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



@Composable
private fun DeviceCard(store: Store, dev: PsDevice, session: PsSession?, tick: Long, modifier: Modifier = Modifier, sideDp: Float, onFree: () -> Unit, onBusy: (PsSession) -> Unit, onStart: (PsSession) -> Unit, onDarts: (PsSession) -> Unit) {
    val busy = session != null && !session.pending
    val pending = session != null && session.pending
    val mins = if (busy) store.psMinutes(session!!) else 0
    val paused = busy && session!!.pausedAt.isNotBlank()
    val rawTotal = if (busy) store.psSessionTimeTotal(session!!, mins) + store.psLinesTotal(session) + store.psWifiTotal(session) else 0.0
    val total = Math.round((rawTotal + store.taxOnAmountAdd(rawTotal)) * 100.0) / 100.0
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
        pending -> "ready"; paused -> "paused"; over -> "over"; near -> "near"; busy -> "run"
        lateNow -> "late"; bk != null -> "book"; needsMaint -> "maint"; else -> "free"
    }
    val bg = when (state) { "ready" -> Pal.amberSoft; "paused" -> Pal.amberSoft; "over" -> Pal.redSoft; "near" -> Pal.amberSoft; "run" -> Pal.tealSoft; "late" -> Pal.redSoft; "book" -> Pal.amberSoft; "maint" -> Pal.redSoft; else -> Pal.white }
    val edge = when (state) { "over", "late", "maint" -> Pal.red; "near", "book", "ready", "paused" -> Pal.amber; "run" -> Pal.accent; else -> Pal.hair }
    val edgeW = if (state == "free") 1.4f else 3f
    val chipText = when (state) {
        "ready" -> "جاهز"; "paused" -> "موقوف"; "over" -> "عدّى الحد ${-left!!} د"; "near" -> "قرب الحد · $left د"; "run" -> "شغال"
        "late" -> "مجاش!"; "book" -> "محجوز"; "maint" -> "صيانة"; else -> "فاضي"
    }
    // شيب «فاضي» في الوضع الغامق كان رمادي غامق على كارت غامق — بقى أفتح بتباين واضح
    val freeChipBg = if (ThemeState.dark) androidx.compose.ui.graphics.Color(0xFF5D6673) else Pal.chipBg
    val chipBgC = when (state) { "over", "late", "maint" -> Pal.red; "near", "book", "ready", "paused" -> Pal.amber; "run" -> Pal.accent; else -> freeChipBg }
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
                        (if (session.mode == "film") "فيلم · " + session.platform else store.psTierLabel(store.psTierOf(session))) +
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
                    } else if (session.mode == "film") "فيلم · " + session.platform else store.psTierLabel(store.psTierOf(session))) +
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
                // مدخل الدراعات: زرار مكتوب عليه، والعدد من بيانات الجلسة الحقيقية (psDarts)
                val dartCount = session?.let { store.psDarts(it).size } ?: 0
                Box(
                    Modifier.height(dp(36))
                        .clip(RoundedCornerShape(dp(11)))
                        .background(if (dartCount > 0) Pal.tealSoft else Pal.chipBg)
                        .border(BorderStroke(dp(1.6f), if (dartCount > 0) Pal.tealBtn else Pal.hair), RoundedCornerShape(dp(11)))
                        .clickable { session?.let { s0 -> onDarts(s0) } }
                        .padding(horizontal = dp(12)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (dartCount > 0) "الدراعات · $dartCount" else "الدراعات",
                        color = if (dartCount > 0) Pal.tealDeep else Pal.ink2,
                        fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1
                    )
                }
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
 * ترتيب الأجهزة على الشاشة: ثابت برقم الجهاز (PS-001، PS-002…) ومش بيتغير لما الحالة تتغير.
 * الكارت اللي بيتحرك تحت إيد الكاشير بيخليه يدوس على جهاز تاني، فالترتيب ثابت حتى لو فيه شغال وفاضي.
 * الرقم بيتقري من اسم الجهاز، ولو مفيش رقم بيتقارن بالكود بعدين بالاسم.
 */
private fun rankDevices(store: Store, devices: List<PsDevice>): List<PsDevice> {
    fun num(d: PsDevice): Int = Regex("\\d+").find(d.name)?.value?.toIntOrNull() ?: Int.MAX_VALUE
    return devices.sortedWith(compareBy({ num(it) }, { it.name }, { it.id }))
}

/**
 * قايمة إضافة مشروب على جلسة: بحث بالاسم أو الباركود، وكل صنف في صف طويل واضح —
 * اسم وسعر بحجم كبير، شيب مخزون، والباركود سطر صغير أغمق من الباهت.
 */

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
        confirmButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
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
                    toast(store.lastWriteError() ?: ("اتسجلت صيانة ${asset.name} — العدّاد كان ${asset.hours.toInt()} س"))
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
    var newDart by remember { mutableStateOf(false) }
    var nName by remember { mutableStateOf("") }
    var nBarcode by remember { mutableStateOf("") }
    var nCount by remember { mutableStateOf("") }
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
                // تسجيل دراعات المحل أول مرة: الشاشة كانت بتقبل دراعات مسجلة بس، ومكانش فيه مسار يعملها
                if (swapFrom == null && breakOf == null && !newDart) {
                    GhostBtn("+ دراع جديد — تسجيل دراعات المحل", {
                        newDart = true; err = ""
                        nName = "دراع " + (store.db.assets.count { it.kind == "controller" } + 1)
                        nBarcode = ""; nCount = ""
                    }, Modifier.fillMaxWidth(), height = 44)
                }
                if (newDart) {
                    Text("دراع جديد للمحل", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(nName, { v -> nName = v.take(40); err = "" }, "الاسم", Modifier.weight(1f), 52)
                        BigField(nCount, { v -> nCount = v.filter { c -> c.isDigit() }.take(2); err = "" }, "العدد", Modifier.width(dp(96)), 52, keyboardNumbers = true)
                    }
                    BigField(nBarcode, { v -> nBarcode = v.filter { c -> c.isLetterOrDigit() || c == '-' }.take(20); err = "" }, "الباركود (اختياري — لو فاضي يتولّد DRT-001)", Modifier.fillMaxWidth(), 52)
                    Text("سيبه فاضي والعدد كذا = بيتعملوا بأسماء «دراع N» وباركودات DRT-001 وأول رقم بعده.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        PrimaryBtn("اعمل الدراعات", {
                            val cnt = nCount.toIntOrNull() ?: 1
                            val e = store.dartsCreate(nName, nBarcode, cnt)
                            if (e != null) err = e else {
                                toast(if (cnt == 1) "اتسجل دراع جديد في القاعة" else "اتسجل $cnt دراعات في القاعة")
                                newDart = false; nBarcode = ""; nCount = ""
                                nName = "دراع " + (store.db.assets.count { it.kind == "controller" } + 1)
                            }
                        }, Modifier.weight(1f), color = Pal.tealBtn, height = 54)
                        GhostBtn("إلغاء", { newDart = false; err = "" }, Modifier.weight(1f), height = 54)
                    }
                }
                if (swapFrom == null && breakOf == null && !newDart) {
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
        confirmButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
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
                toast(store.lastWriteError() ?: ("اتحفظت المنصات · حمل الشهر ${money(store.platformsMonthly())} ج.م"))
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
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
                                BigField(fmtDate(pl.subDate), { v -> draft = draft.toMutableList().also { it[i] = pl.copy(subDate = toIsoDate(v.take(10))) } }, "تاريخ الاشتراك", Modifier.weight(1f), 52)
                                BigField(fmtDate(pl.renewDate), { v -> draft = draft.toMutableList().also { it[i] = pl.copy(renewDate = toIsoDate(v.take(10))) } }, "التجديد القادم", Modifier.weight(1f), 52)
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
        confirmButton = {
            // «احجز الجهاز» في الفوتر المثبت — القايمة الطويلة (حجوزات النهاردة والجاي) بتسكرول تحته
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
            }, Modifier.width(dp(220)), color = Pal.tealBtn, height = 54)
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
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
                        BigField(fmtDate(date), { date = toIsoDate(it) }, fmtDate(today()), Modifier.fillMaxWidth(), 50, keyboardNumbers = true, textSize = 17)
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
