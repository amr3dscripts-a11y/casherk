package pos.ui

import pos.data.allows
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pos.AppInfo
import androidx.compose.ui.graphics.drawscope.scale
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

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun winHeightDp(): Float = with(androidx.compose.ui.platform.LocalDensity.current) {
    androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp().value
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun App(store: Store) {
    // للتطوير فقط: -Ddev.user=<اسم المستخدم> بيفتح على الشاشة على طول من غير تسجيل دخول (بيتزال في الحزمة النهائية)
    var userId by remember { mutableStateOf<String?>(null) }
    // (تطوير) -Ddev.user: بيتظبط لما بيانات المحل تكون محمّلة، مش في أول فريم
    LaunchedEffect(store.db.users.size) {
        val want = System.getProperty("dev.user") ?: return@LaunchedEffect
        if (userId == null) store.db.users.firstOrNull { it.username == want || it.name == want }?.let { userId = it.id }
    }
    var scale by remember { mutableStateOf(store.db.settings.uiScale.coerceIn(0.9f, 1.4f)) }
    remember { ThemeState.dark = store.db.settings.darkMode; 0 }
    // سقف التكبير محسوب من عرض النافذة، مش رقم ثابت: التكبير بيضرب الـdp كلها، فاللي بيفضل من العرض
    // بيتقسم على التكبير. أقل عرض مقروء للفاتورة + الهيدر = 900 وحدة أساسية، فالسقف = العرض ÷ 900،
    // بينزل لتحت لأقرب عشر، ومش بيعدّي ١٫٤. على ٩٠٠ بكسل السقف ١٫٠، وعلى ١٠٢٤ السقف ١٫١.
    val winSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val winWdp = with(androidx.compose.ui.platform.LocalDensity.current) { winSize.width.toDp().value }
    val winHdp = with(androidx.compose.ui.platform.LocalDensity.current) { winSize.height.toDp().value }
    // السقف لازم يحترم الاتنين: العرض (الفاتورة + الشريط الجانبي) والطول (سطر الفاتورة + الهيدر).
    // ٩٠٠×٦٠٠ هو أصغر مقاس مقروء، فالسقف = أصغر نسبة من الاتنين، بينزل لأقرب عشر.
    val capScale = (Math.floor(Math.min(winWdp / 900.0, winHdp / 600.0) * 10.0) / 10.0).toFloat().coerceIn(0.9f, 1.4f)
    val effScale = Math.min(scale, capScale)
    val onScale: (Float) -> Unit = { v -> val c = v.coerceIn(0.9f, capScale); scale = c; store.setScale(c) }
    val onDark: (Boolean) -> Unit = { ThemeState.dark = it; store.setDark(it) }
    // تحديث البرنامج بيتظبط من شاشة الإعدادات (كارت «تحديث البرنامج»)، فمفيش فحص تاني هنا:
    // الفحص هنا كان بيفتح نافذة التحديث مع كل تسجيل دخول، حتى لو المستخدم داخل يبيع بس.
    LaunchedEffect(Unit) { pos.update.Update.cleanupTemp() }
    LaunchedEffect(Unit) { store.seedCafeDrinks() }
    LaunchedEffect(Unit) { store.backfillSerialFlags() }
    val uid = userId
    var toast by remember { mutableStateOf("") }
    // ---------- الترخيص ----------
    // الحالة بتتحسب من الملف المحلي أول حاجة (أوفلاين)، والفحص مع السيرفر في الخلفية بعد ما الشاشة تفتح.
    var showLic by remember { mutableStateOf(false) }
    val hasData = !store.needsSetup
    // أول ما المحل يتكريت (needsSetup بتقلب false) الحالة تتحدّث فورًا من SETUP لـ TRIAL من غير إعادة تشغيل
    // أنكور الترخيص من بيانات المحل قبل أي حساب: التفعيل وبداية السماح
    fun syncLicenceAnchor() {
        // بيانات فيها نشاط أقدم من بداية التجربة = جاية من تركيب قديم، فالتجربة بترجع لأقدم نشاط
        pos.licence.Licence.adoptEarliestActivity(store.earliestActivitySec())
        pos.licence.Licence.adoptShopActivation(
        store.db.settings.licenceActivated, store.db.settings.licenceGraceStart, store.db.settings.licenceSeen,
        { v -> if (v <= 0) store.clearLicenceGraceStart() else store.noteLicenceGraceStart(v) },
        { v -> store.noteLicenceSeen(v) },
        store.db.settings.licenceTrialStart,
        { v -> store.noteLicenceTrialStart(v) }
    )
    }
    LaunchedEffect(store.needsSetup) {
        syncLicenceAnchor()
        pos.licence.Licence.evaluate(hasData = !store.needsSetup)
    }
    LaunchedEffect(Unit) {
        syncLicenceAnchor()
        val p0 = pos.licence.Licence.evaluate(hasData = hasData)
        // أي محاولة تعديل والترخيص موقوف لازم تبان للكاشير بكلام مفهوم، مش تتجاهل بصمت
        pos.licence.Licence.onBlocked = { toast = "⚠ " + (store.writeBlockReason() ?: "الترخيص موقوف — مفيش أي تعديل بيتحفظ") }
        if (p0 != pos.licence.LicPhase.SETUP && pos.licence.Licence.email().isNotBlank()) {
            pos.licence.LicenceFlow.refresh(store)
        }
        // الترخيص بيتقاس كل ٥ دقايق في الجلسة الطويلة (مش كل ٦ ساعات)، والشبكة كل ١٢ تكة = ٦ ساعات
        var ticks = 0
        while (true) {
            kotlinx.coroutines.delay(5 * 60_000L)
            if (pos.licence.Licence.phase != pos.licence.LicPhase.SETUP) {
                syncLicenceAnchor()
                pos.licence.Licence.evaluate(hasData = !store.needsSetup)
            }
            ticks++
            if (ticks % 12 == 0 && pos.licence.Licence.phase != pos.licence.LicPhase.SETUP) pos.licence.LicenceFlow.refresh(store)
        }
    }
    if (store.loadFailed) {
        CompositionLocalProvider(LocalScale provides effScale, LocalLayoutDirection provides LayoutDirection.Rtl) {
            AppTheme(effScale) { RecoveryScreen(store) }
        }
        return
    }
    // الترتيب: جهاز جديد بيبدأ بمعالج التجهيز على طول. التفعيل مابيقفلش الطريق على عميل جديد —
    // زرار «تجديد / تفعيل» في الشريط فوق بيفتح شاشة التفعيل وقت ما يحب. أول ما المحل يتكريت،
    // البيانات تبقى موجودة والحالة تتحول TRIAL، فالنظام بيشتغل كامل بالشريط لحد ما يتفعّل.
    val licPhase = pos.licence.Licence.phase
    if (store.needsSetup || uid == null) {
        CompositionLocalProvider(LocalScale provides effScale, LocalLayoutDirection provides LayoutDirection.Rtl) {
            AppTheme(effScale) {
                Column(Modifier.fillMaxSize().background(Pal.sand)) {
                    pos.licence.LicenceBanner(licPhase, { showLic = true }, effScale)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (store.needsSetup) FirstRunSetup(store) else LoginScreen(store) { u -> store.attAutoIn(u); userId = u.id }
                        Box(Modifier.align(Alignment.TopEnd).padding(dp(14))) { DisplayControls(effScale, onScale, onDark, maxScale = capScale) }
                    }
                    DialogScrim()
                }
            }
        }
        if (showLic) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x99000000))) {
            pos.licence.LicenceSetupScreen(store) { showLic = false }
        }
    } else {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                pos.licence.LicenceBanner(pos.licence.Licence.phase, { showLic = true }, scale)
                Box(Modifier.weight(1f)) {
                    key(uid) {
                        AppMain(store, uid, effScale, onScale = onScale, onDark = onDark, onLogout = { store.db.users.firstOrNull { it.id == uid }?.let { u -> store.attAutoOut(u) }; userId = null })
                    }
                }
            }
            // ستارة واحدة تحت أي ديالوج: بترسم في النافذة الرئيسية فوق الشريط وكل الشاشة، والكارت فوقها
            DialogScrim()
            if (showLic) {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x99000000))) {
                    pos.licence.LicenceSetupScreen(store) { showLic = false }
                }
            }
        }
    }
    // كود الاسترجاع بيتعرض مرة واحدة بس: بعد إنشاء المحل، أو بعد ما يتبدّل من الإعدادات/الاسترجاع
    var recCode by remember { mutableStateOf("") }
    LaunchedEffect(store.needsSetup) {
        if (!store.needsSetup && pos.data.Recovery.pending.isNotBlank()) {
            recCode = pos.data.Recovery.pending; pos.data.Recovery.pending = ""
        }
    }
    if (recCode.isNotBlank()) RecoveryCodeDialog(store, recCode) { recCode = "" }
}

/** حجم الخط والوضع الداكن: ظاهرين دايمًا فوق، مهما كبّر الخط */
@Composable
fun DisplayControls(scale: Float, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit, compact: Boolean = false, maxScale: Float = 1.4f) {
    // زرار مش قادر يعمل حاجة = يتقفل ويبان مقفول، والسبب يبان جنبه في نفس المكان
    val minScale = 0.9f
    val atMax = scale >= maxScale - 0.001f
    val atMin = scale <= minScale + 0.001f
    @Composable fun btn(t: String, on: () -> Unit, enabled: Boolean = true) {
        Box(
            Modifier.clip(RoundedCornerShape(dp(10))).background(if (enabled) Pal.white else Pal.chipBg)
                .border(BorderStroke(dp(1.5f), if (enabled) Pal.hair else Pal.ink2.copy(alpha = 0.35f)), RoundedCornerShape(dp(10)))
                .then(if (enabled) Modifier.clickable { on() } else Modifier)
                .padding(horizontal = dp(if (compact) 7 else 11), vertical = dp(if (compact) 5 else 8)),
            contentAlignment = Alignment.Center
        ) { Text(t, color = if (enabled) Pal.ink else Pal.ink2.copy(alpha = 0.45f), fontSize = fs(if (compact) 13 else 17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(dp(if (compact) 6 else 8)), verticalAlignment = Alignment.CenterVertically) {
        btn("A−", { onScale((scale - 0.1f).coerceAtLeast(minScale)) }, enabled = !atMin)
        btn("A+", { onScale((scale + 0.1f).coerceAtMost(maxScale)) }, enabled = !atMax)
        // سبب القفل جنب A+ بالظبط، صغير وباهت — عشان يبان تابع للزرار مش لافتة سايبة في السطر
        if (atMax) Text("أقصى تكبير للنافذة دي", color = Pal.ink2.copy(alpha = 0.7f), fontSize = fs(if (compact) 11 else 12), fontFamily = Body, maxLines = 1)
        else if (atMin) Text("أصغر تكبير", color = Pal.ink2.copy(alpha = 0.7f), fontSize = fs(if (compact) 11 else 12), fontFamily = Body, maxLines = 1)
        // الوضع المضغوط (جوه القائمة): كلمة واحدة قصيرة — مفيش حرف بيتقسم على عمود
        btn(if (compact) (if (ThemeState.dark) "فاتح" else "داكن") else (if (ThemeState.dark) "الوضع الفاتح" else "الوضع الداكن"), on = { onDark(!ThemeState.dark) })
    }
}

/**
 * تابات مجموعة «الفلوس» في قايمة المدير.
 *
 * الدالة دي برة الـcomposable عن قصد: القايمة كانت مكتوبة جوه الشاشة، فتاب
 * «حساب الكافيه» كان موجود في الschema وفي الأقسام وعمره ما ظهر في القايمة،
 * ومفيش تست كان يقدر يمسكها. دلوقتي فيه تست بيقرا القايمة الحقيقية.
 */
fun moneyTabs(settings: pos.data.Settings, chequesOn: Boolean, expLabel: String, managerUser: pos.data.User): List<Pair<String, String>> = listOfNotNull(
    "expenses" to expLabel,
    "customers" to "العملاء",
    if (chequesOn) "cheques" to "الشيكات" else null,
    "day" to "آخر اليوم",
    "invoices" to "الفواتير",
    "shifts" to "الورديات",
    "summary" to "الملخص",
    if (pos.data.BusinessTypes.effective(settings) == "restaurant") "rsummary" to "ملخص المطعم" else null,
    "reports" to "التقارير",
    if (pos.data.BusinessTypes.owns(settings, "cafeacct")) "cafeacct" to "حساب تصنيع" else null,
    if (sizesTabOn(settings, managerUser)) "sizes" to "المقاسات والألوان" else null,
    "exceptions" to "الاستثناءات"
)

/**
 * تاب «المقاسات والألوان»: للملابس بس، ولما الأصناف مش سايبة، وللمستخدم اللي معاه تقارير.
 *
 * الغلطة اللي الدالة دي بتمنعها: قايمة المدير كانت متقيّدة بالنشاط، وقايمة الموظف
 * كانت متقيّدة بالصلاحية بس — فأي موظف معاه «تقارير» في سوبر ماركت كان بيشوف
 * تاب المقاسات، وهو تاب بتاع الملابس. تست `sizesTabOn` بيمسك ده.
 */
fun sizesTabOn(settings: pos.data.Settings, user: pos.data.User): Boolean =
    pos.data.BusinessTypes.effective(settings) == "clothes" && !settings.looseItems && user.allows("reports")

/**
 * مجموعات القايمة (المدير والموظف) — دالة برة الـcomposable عن قصد.
 *
 * القايمة كانت مكتوبة جوه الشاشة، فأي تاب بيتضاف أو يتشال مكانش أي تست يقدر
 * يقراه. `SupermarketMenuTest` بيقفل قايمة السوبر ماركت كاملة من هنا: أي تاب
 * جديد في أي نشاط بيفشّل التست لحد ما سطر السوبر ماركت يتحدّث بوعي.
 */
fun menuGroups(
    settings: pos.data.Settings,
    user: pos.data.User,
    isManager: Boolean,
    chequesOn: Boolean,
    expLabel: String
): List<Pair<String, List<Pair<String, String>>>> =
    if (isManager) listOf(
        "البيع" to listOfNotNull(if (pos.data.BusinessTypes.effective(settings) == "restaurant") "hall" to "الصالة" else null, if (pos.data.BusinessTypes.effective(settings) == "restaurant") "recipes" to "الوصفات" else null, if (pos.data.BusinessTypes.effective(settings) == "restaurant") "ritem" to "نموذج الصنف" else null, "sale" to "البيع", if (pos.data.BusinessTypes.effective(settings) == "clothes") "exchange" to "الاستبدال" else null, if (pos.data.BusinessTypes.effective(settings) == "mobile") "repairs" to "صيانة الموبايلات" else null, if (pos.data.BusinessTypes.effective(settings) in setOf("mobile", "camera")) "serialunits" to "سجل السيريال" else null, if (pos.data.BusinessTypes.effective(settings) in setOf("mobile", "camera")) "serial" to "السجل المشترك" else null, if (pos.data.BusinessTypes.effective(settings) == "sweets") "preorders" to "الطلبات المسبقة" else null, if (settings.deliveryEnabled) "delivery" to "التوصيل" else null, if (pos.data.BusinessTypes.effective(settings) == "vape") "coils" to "الكويلات" else null, if (pos.data.BusinessTypes.effective(settings) == "vape") "liquids" to "السوائل" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "workorders" to "أوامر الشغل" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "contracts" to "عقود الصيانة" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "quotes" to "عروض الأسعار" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "dayschedule" to "اليوم" else null),
        "القاعة" to listOf("ps" to "البلايستيشن"),
        "المخزون" to (listOf("stock" to "المخزون") + listOf("purchases" to "المشتريات", "stocktake" to "الجرد", "deadstock" to "أصناف راكدة") + (if (settings.deliveryEnabled) listOf("van" to "العربية") else emptyList())),
        "التوريد" to listOf("orders" to "طلبات التوريد", "suppliers" to "الموردين"),
        "الفلوس" to moneyTabs(settings, chequesOn, expLabel, user),
        "الفريق" to listOf("staff" to "ترتيب الموظفين", "attendance" to "الحضور", "offers" to "العروض", "raise" to "رفع الأسعار"),
        "الإعدادات" to listOf("settings" to "الإعدادات", "perms" to "الصلاحيات")
    ) else listOf("البيع" to listOfNotNull(if (pos.data.BusinessTypes.effective(settings) == "restaurant") "hall" to "الصالة" else null, if (pos.data.BusinessTypes.effective(settings) == "restaurant" && user.allows("stock")) "recipes" to "الوصفات" else null, if (pos.data.BusinessTypes.effective(settings) == "restaurant" && user.allows("stock")) "ritem" to "نموذج الصنف" else null, "sale" to "البيع", if (pos.data.BusinessTypes.effective(settings) == "clothes") "exchange" to "الاستبدال" else null, if (pos.data.BusinessTypes.effective(settings) == "mobile") "repairs" to "صيانة الموبايلات" else null, if (pos.data.BusinessTypes.effective(settings) in setOf("mobile", "camera")) "serialunits" to "سجل السيريال" else null, if (pos.data.BusinessTypes.effective(settings) in setOf("mobile", "camera")) "serial" to "السجل المشترك" else null, if (pos.data.BusinessTypes.effective(settings) == "sweets") "preorders" to "الطلبات المسبقة" else null, if (settings.deliveryEnabled) "delivery" to "التوصيل" else null, if (pos.data.BusinessTypes.effective(settings) == "vape") "coils" to "الكويلات" else null, if (pos.data.BusinessTypes.effective(settings) == "vape") "liquids" to "السوائل" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "workorders" to "أوامر الشغل" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "contracts" to "عقود الصيانة" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "quotes" to "عروض الأسعار" else null, if (pos.data.BusinessTypes.effective(settings) == "camera") "dayschedule" to "اليوم" else null)) + (if (pos.data.BusinessTypes.effective(settings) == "play") listOf("القاعة" to listOf("ps" to "البلايستيشن")) else emptyList()) + (if (user.canReceive || user.canSupReturn) listOf("استلام الموردين" to listOf("receive" to "استلام الموردين")) else emptyList()) +
        (if (user.canExpense) listOf("المصروفات" to listOf("expenses" to "المصروفات")) else emptyList()) +
        // صلاحيات إضافية من المدير
        listOf(
            "المخزون" to (listOfNotNull(if (user.allows("stock")) "stock" to "المخزون" else null, if (user.canStocktake) "stocktake" to "الجرد" else null, if (settings.deliveryEnabled && user.allows("stock")) "van" to "العربية" else null, if (user.allows("stock") || user.allows("reports")) "deadstock" to "أصناف راكدة" else null)),
            "التوريد" to (if (user.allows("suppliers")) listOf("orders" to "طلبات التوريد", "suppliers" to "الموردين", "purchases" to "المشتريات") else emptyList()),
            "الفلوس" to listOfNotNull(
                if (user.allows("customers") || user.allows("collect")) "customers" to "العملاء" else null,
                if ((user.allows("collect") || user.allows("cheque")) && chequesOn) "cheques" to "الشيكات" else null,
                if (user.allows("invoices")) "invoices" to "الفواتير" else null,
                if (user.allows("reports")) "day" to "آخر اليوم" else null, if (user.allows("reports")) "shifts" to "الورديات" else null,
                if (user.allows("reports")) "summary" to "الملخص" else null, if (user.allows("reports")) "reports" to "التقارير" else null,
                if (user.allows("reports")) "cafeacct" to "حساب تصنيع" else null,
                if (sizesTabOn(settings, user)) "sizes" to "المقاسات والألوان" else null,
                if (user.allows("reports")) "exceptions" to "الاستثناءات" else null),
            // الحضور للمدير بس — الموظف مابيشوفهوش خالص
            "الفريق" to listOfNotNull(
                if (user.allows("staff")) "staff" to "ترتيب الموظفين" else null, if (user.allows("offers")) "offers" to "العروض" else null,
                if (user.allows("prices")) "raise" to "رفع الأسعار" else null),
            "الإعدادات" to (if (user.allows("settings")) listOf("settings" to "الإعدادات", "perms" to "الصلاحيات") else emptyList())
        ).filter { it.second.isNotEmpty() }

@Composable
private fun AppMain(store: Store, userId: String, scale: Float, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit, onLogout: () -> Unit) {
    // محل بلايستيشن: القاعة هي الصفحة الرئيسية، مش البيع
    // الافتتاح على «البيع» لكل الأنواع — «الحضور» بيتفتح من القائمة بس
    // (قرار أمر ١٥/١٢: التطبيق مايفتحش على شاشة الحضور حتى لو فيه حركة النهاردة)
    var tab by remember { mutableStateOf(
        if (pos.data.BusinessTypes.effective(store.db.settings) == "play") "ps" else "sale"
    ) }
    val user = store.db.users.firstOrNull { it.id == userId }
    if (user == null) { LaunchedEffect(Unit) { onLogout() }; return }
    val cart = remember { mutableStateListOf<SaleLine>() }
    var toast by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var priceLookup by remember { mutableStateOf(false) }

    val isManager = user.role == "manager"
    var ending by remember { mutableStateOf(false) }
    // أرقام التنبيه فوق أزرار التنقل (للمدير بس): نواقص + جرد مستني + طلبات توريد مفتوحة
    val navBadges: Map<String, Int> = if (isManager) buildMap {
        val pendingCounts = store.db.mobileCounts.count { it.status == "submitted" }
        // التبويب الرئيسي "المخزون" = النواقص + الجرد المستني، عشان الجرد يبان من أي شاشة
        (store.liveItems.count { it.low } + pendingCounts).takeIf { it > 0 }?.let { put("المخزون", it) }
        pendingCounts.takeIf { it > 0 }?.let { put("stocktake", it) }
        store.openOrders().size.takeIf { it > 0 }?.let { put("التوريد", it) }
        store.deadStock(store.db.settings.deadStockWindow).size.takeIf { it > 0 }?.let { put("deadstock", it) }
    } else buildMap {
        // للموظف اللي ليه صلاحية استلام: رقم فوق تاب «استلام الموردين» بعدد الطلبات المستنية استلام
        if (user.canReceive) store.openOrders().filter { it.status != "draft" }.size.takeIf { it > 0 }?.let { put("استلام الموردين", it); put("receive", it) }
    }
    val expLabel = store.unseenExpenses(user.id).let { if (it > 0) "المصروفات ($it)" else "المصروفات" }
    val groups: List<Pair<String, List<Pair<String, String>>>> = menuGroups(store.db.settings, user, isManager, store.chequesTabOn(), expLabel)
    // ملكية نوع النشاط: القائمة كلها بتتفلتر من الأقسام اللي النوع بيملكها، فالقسم الغريب على النوع مايظهرش
    val ownedSections = pos.data.BusinessTypes.sectionsOf(store.db.settings)
    val ownedGroups = groups.map { (g, items) -> g to items.filter { it.first in ownedSections } }.filter { it.second.isNotEmpty() }
    val tabs = ownedGroups.flatMap { it.second }
    // تاب المستخدم مش عنده صلاحية عليه: رسالة واضحة، وبعدها شاشة البيع — مش سقوط صامت ومش شاشة فاضية.
    if (tabs.none { it.first == tab }) {
        val denied = tab
        tab = "sale"
        if (!pos.data.TabAccess.allows(user, denied, isManager)) toast = pos.data.TabAccess.deniedMessage(user, denied)
    }

    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            // رسالة الصلاحية تفضل 9 ثواني عشان تتقرا، وباقي الرسايل 5
            kotlinx.coroutines.delay(if (toast.startsWith("شاشة «")) 9000 else 5000)
            toast = ""
        }
    }

    CompositionLocalProvider(LocalScale provides scale, LocalLayoutDirection provides LayoutDirection.Rtl) {
        AppTheme(scale) {
            Box(Modifier.fillMaxSize()) {
            // شاشة الخطأ المشتركة: أي خطأ غير متوقع بيفتح نفس الديالوج، والتفاصيل بتتكتب في لوج على الجهاز
            ErrorHost()
            LaunchedEffect(store.saveError, store.saveFailureKeptPendingChange) {
                if (store.saveError.isNotBlank() && store.saveFailureKeptPendingChange) ErrorBus.show("مقدرتش أحفظ الفاتورة", "SAVE", store.saveErrorTech)
            }
            Column(Modifier.fillMaxSize()
                .onPreviewKeyEvent { e ->
                    when {
                        // F9 من أي شاشة: استعلام عن سعر صنف (قراءة بس). Shift+F9 يسيبها لشاشة البيع (استعلام حساب العميل)
                        e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.F9 && !e.isShiftPressed -> { priceLookup = true; true }
                        menuOpen && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Escape -> { menuOpen = false; true }
                        else -> false
                    }
                }
                .background(Pal.sand).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(if (ThemeState.dark) Color(0x553A2412) else Color(0x33F07B26), Color.Transparent), center = androidx.compose.ui.geometry.Offset(1100f, 0f), radius = 900f))) {
                TopNav(store, tab, groups, user, scale, navBadges, onScale, onDark, onTab = { tab = it }, onLogout = onLogout, onEndShift = { ending = true }, onMenu = { menuOpen = true }, compact = tab == "ps")
                if (pos.BuildFlags.PREVIEW) PreviewStrip(store) { toast = it }
                TrialBanner(store) { toast = it }
                if (isManager && store.db.settings.businessType.isBlank()) BusinessTypeFirstRun(store) { toast = it }
                // محل جديد خالص: ٣ خطوات لحد أول بيعة (رصيد أول المدة بجملة، الطباعة، أول فاتورة)
                // وبعد أول فاتورة: ملخص «شغلك جاهز» مرة واحدة — عشان يشوف إن الدورة كملت (مخزون ← بيع ← درج)
                val firstSaleThere = store.db.invoices.any { it.status == "sale" }
                val showReady = isManager && store.db.settings.businessType.isNotBlank() && !store.db.settings.firstSaleSeen && firstSaleThere
                if (isManager && !store.db.settings.setupDone && store.db.settings.businessType.isNotBlank())
                    FirstRunWizard(store, { toast = it }, onGoSale = { tab = "sale" })
                else if (showReady)
                    FirstRunWizard(store, { toast = it }, onGoSale = { tab = "sale" }, celebrate = true)
                // رسالة الترقية تقنية ومكانها محل حقيقي اترقّى — مش نسخة معاينة (وبتاخد مساحة فوق الشريط)
                if (!pos.BuildFlags.PREVIEW && store.migrationNote.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Pal.tealSoft).padding(dp(12))) {
                    Text(store.migrationNote, color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (store.migrationRefused.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Pal.red).padding(dp(12))) {
                    Text(store.migrationRefused, color = Pal.onAccent, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (store.recoveredFrom.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Pal.amber).padding(dp(12))) {
                    Text("رجّعنا بيانات المحل من آخر نسخة سليمة (${store.recoveredFrom}) — الملف الأساسي كان تالف. اتأكد من آخر فاتورة وحاسب الدرج مع الوردية.",
                        color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                // تحذير بائع مش مهندس: مفيش مسارات ولا رسائل نظام — التفاصيل التقنية جوه «تفاصيل» واللوج بس
                if (store.saveError.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().background(Pal.red).padding(dp(12)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(store.saveError, color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    if (store.saveFailureKeptPendingChange) Spacer(Modifier.width(dp(12)))
                    if (store.saveFailureKeptPendingChange) Box(
                        Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.white)
                            .clickable { store.retrySave() }.padding(horizontal = dp(16), vertical = dp(8))
                    ) { Text("حاول تاني", color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
                }
                // شريط أحمر واحد بس: لو شريط «الحفظ متوقف» ظاهر، مش بنكرر نفس المعنى في شريط تاني
                // مفيش مسار كتابة دائم: السطر الجديد بيترفض قبل ما يدخل السلة، والباقي ما يتغيرش
                if (store.writeStop.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Pal.red).padding(dp(12))) {
                    Text(store.writeStop, color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (store.writeBlocked && store.saveError.isEmpty()) Box(Modifier.fillMaxWidth().background(Pal.red).padding(dp(12))) {
                    Text(store.writeBlockReason() ?: "الكتابة متوقفة: مفيش أي تعديل بيتحفظ.",
                        color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                // ساعة الجهاز رجعت لورا: بانر أحمر ثابت بيقول السبب والعلاج
                if (pos.licence.Licence.phase == pos.licence.LicPhase.CLOCK) Box(Modifier.fillMaxWidth().background(Pal.red).padding(dp(12))) {
                    Text("ساعة الجهاز غلط — النظام للقراءة فقط. ظبط التاريخ والوقت من إعدادات ويندوز.",
                        color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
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
                    val dsCfg = store.db.settings
                    val dsRows = remember(store.db.invoices.size, store.db.items, dsCfg.deadStockWindow) { store.deadStock(dsCfg.deadStockWindow) }
                    val dsVal = dsRows.sumOf { it.value }
                    val dsOver = (dsCfg.deadStockCountAlert > 0 && dsRows.size >= dsCfg.deadStockCountAlert) ||
                        (dsCfg.deadStockValueAlert > 0 && dsVal >= dsCfg.deadStockValueAlert)
                    // الشاشة القصيرة: بندل واحد بس — تنبيه النسخة. الراكد مكانه «الملخص» مش شاشة البيع
                    if (dsOver && dsCfg.deadStockAlertDate != pos.data.today() && tab != "ps" && winHeightDp() >= 700.0) {
                        val dsBig = dsRows.maxByOrNull { it.value }
                        // فوق ١٫١: تنبيه الراكد سطر واحد — مش بلوك بياكل مساحة البلاطات
                        // سطر واحد كمان على الشاشة القصيرة: التنبيه ماياكلش مساحة الفاتورة
                        val hNow = winHeightDp()
                        val dsTiny = pos.ui.LocalScale.current > 1.1f || hNow < 700.0
                        Box(
                            Modifier.fillMaxWidth().padding(horizontal = dp(if (dsTiny) 6 else 10), vertical = dp(if (dsTiny) 2 else 6))
                                .clip(RoundedCornerShape(dp(12)))
                                .background(Pal.amberSoft)
                                .border(BorderStroke(dp(2), Pal.amber), RoundedCornerShape(dp(12)))
                                .padding(horizontal = dp(if (dsTiny) 8 else 14), vertical = dp(if (dsTiny) 3 else 8))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable { tab = "deadstock" }) {
                                    Text(
                                        "فيه ${dsRows.size} صنف راكد — ${pos.data.money(dsVal)} ج.م بضاعة واقفة ماباعتتش في آخر ${dsCfg.deadStockWindow} يوم" +
                                            (dsBig?.let { " · أكبر واحد: ${it.item.name} بـ ${pos.data.money(it.value)} ج.م" } ?: ""),
                                        color = Pal.ink, fontSize = fs(if (dsTiny) 13 else 16), fontWeight = FontWeight.Bold, fontFamily = Body,
                                        maxLines = if (dsTiny) 1 else Int.MAX_VALUE, softWrap = !dsTiny, overflow = TextOverflow.Ellipsis
                                    )
                                    if (!dsTiny) Text("دوس هنا تشوفهم كلهم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                TextButton(onClick = { store.updateSettings { st -> st.copy(deadStockAlertDate = pos.data.today()) } }) {
                                    Text(if (dsTiny) "✕" else "تمام، شفتها النهاردة", color = Pal.ink, fontSize = fs(if (dsTiny) 15 else 15), fontWeight = FontWeight.Bold, fontFamily = Body)
                                }
                            }
                        }
                    }
                }
                // نافذة أول الدخول للموظف من غير شيفت: زي ما هي بالحرف، من غير «رجوع» — الشيفت شرط قبل أي شغل
                if (!isManager && !ending && store.openShiftOf(user) == null) StartShiftDialog(store, user, toast = { toast = it })
                if (ending) EndShiftDialog(store, user, onCancel = { ending = false }, onDone = { ending = false; onLogout() }) { toast = it }
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    // شريط تحت الهيدر: بيظهر بس لما فيه حاجة تتقال — رسالة للمستخدم، أو مشكلة طباعة حقيقية.
                    // الطابعة الشغالة مالهاش شريط خالص، واسم الطابعة/الدرايفر مبيتعرضش هنا (مكانه الإعدادات).
                    var prnProblem by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(toast) {
                        while (true) {
                            prnProblem = pos.print.Printers.statusProblem(store.db.settings)
                            kotlinx.coroutines.delay(15000)
                        }
                    }
                    // مشكلة الطابعة مكانها الإعدادات أو شاشة الطباعة — مش فوق شبكة الأجهزة في القاعة
                    // الشاشة القصيرة: مشكلة الطابعة مكانها الإعدادات — الشريط بياخد ٤٠ بكسل من البلاطات
                    val stripText = if (toast.isNotEmpty()) toast else (if (tab == "ps" || winHeightDp() < 700.0) "" else (prnProblem ?: ""))
                    // في القاعة الشريط بياخد ٤٠ بكسل من الشبكة، فالرسالة بتطفو فوق الشاشة بدل الشريط
                    if (stripText.isNotEmpty() && tab != "ps") {
                        Row(
                            // ارتفاع الشريط بيطول مع الرسالة: الرسالة الطويلة كانت بتتقص عند ٤٠ بكسل
                            Modifier.fillMaxWidth().heightIn(min = dp(40)).clickable { if (toast.isNotEmpty()) toast = "" }
                                .background(if (toast.isNotEmpty()) (if (toast.startsWith("⚠️")) Color(0xFFD41F2D) else Pal.tealBtn) else Pal.sand)
                                .padding(horizontal = dp(16)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (toast.isNotEmpty()) "✕" else "●", color = if (toast.isNotEmpty()) Pal.onAccent else Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.width(dp(12)))
                            Text(stripText, color = if (toast.isNotEmpty()) Pal.onAccent else Pal.ink, fontSize = fs(16), fontWeight = if (toast.isNotEmpty()) FontWeight.Bold else FontWeight.Normal, fontFamily = Body, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.weight(1f))
                        }
                    }
                    // مسافة تحت شريط التابات: المحتوى مايلزقش في الشريط لما يتسكرول (شاشات الكروت بس؛
                    // البيع والقاعة مالهمش مسافة عشان مايخسروش ارتفاع)
                    val tabInset = if (tab == "sale" || tab == "ps") 0.dp else dp(14)
                    Box(Modifier.weight(1f).fillMaxWidth().padding(top = tabInset)) {
                    // رسالة القاعة: طايرة ٥ ثواني، مش شريط بيزحزح الكروت — و**تحت** مش فوق،
                    // لأن فوق بتغطي سطر أرقام القاعة على ٩٠٠×٦٠٠ (كان بيركب عليه).
                    if (tab == "ps" && toast.isNotEmpty()) Box(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = dp(10)).clip(RoundedCornerShape(dp(12)))
                            .background(if (toast.startsWith("⚠️")) Color(0xFFD41F2D) else Pal.tealBtn)
                            .clickable { toast = "" }.padding(horizontal = dp(16), vertical = dp(7))
                    ) { Text(toast, color = Pal.onAccent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1) }
                    when (tab) {
                        "sale" -> SaleEntry(store, cart, user) { toast = it }
                        "receive" -> if (pos.data.TabAccess.allows(user, "receive", isManager)) ReceiveHubScreen(store, user) { toast = it }
                        "ps" -> PlayStationScreen(store, user) { toast = it }
                        "repairs" -> RepairsScreen(store, user) { toast = it }
                        "serial" -> SerialRegistryScreen(store, user) { toast = it }
                        "serialunits" -> SerialUnitsScreen(store, user) { toast = it }
                        "preorders" -> PreordersScreen(store, user) { toast = it }
                        "delivery" -> DeliveryScreen(store, user) { toast = it }
                        "coils" -> CoilsScreen(store, user) { toast = it }
                        "liquids" -> LiquidsScreen(store, user) { toast = it }
                        "workorders" -> WorkOrdersScreen(store, user, onQuotes = { tab = "quotes" }) { toast = it }
                        "contracts" -> ContractsScreen(store, user) { toast = it }
                        "quotes" -> QuotesScreen(store, user) { toast = it }
                        "dayschedule" -> DayScheduleScreen(store, user) { toast = it }
                        "hall" -> if (pos.data.BusinessTypes.effective(store.db.settings) == "restaurant") HallScreen(store, user, { toast = it }) { t ->
                            // كارت الطاولة في الصالة بيفتح الشيك بنفس مسار شاشة الطاولات بالظبط
                            if (cart.isNotEmpty() && TableState.active != t) toast = "في فاتورة مفتوحة، خلصها أو امسحها الأول"
                            else {
                                val o = store.orderOf(t)
                                cart.clear(); if (o != null) cart.addAll(o.lines)
                                TableState.active = t; TableState.onTables = false
                                TableState.attachBookingDeposit(store, t)
                                if (TableState.bookingDeposit > 0.004) toast = "عربون حجز الطاولة " + pos.data.money(TableState.bookingDeposit) + " ج.م هيتخصم من الفاتورة"
                                tab = "sale"
                            }
                        } else SaleEntry(store, cart, user) { toast = it }
                        "shifts" -> if (pos.data.TabAccess.allows(user, "shifts", isManager)) ShiftsScreen(store, user)
                        "van" -> if (pos.data.TabAccess.allows(user, "van", isManager)) VanScreen(store, user) { toast = it }
                        "stock" -> if (pos.data.TabAccess.allows(user, "stock", isManager)) StockScreen(store, user) { toast = it }
                        "recipes" -> if (pos.data.TabAccess.allows(user, "recipes", isManager)) RecipesScreen(store, user, { toast = it }, {}) else SaleEntry(store, cart, user) { toast = it }
                        "ritem" -> if (pos.data.TabAccess.allows(user, "ritem", isManager)) RestaurantItemScreen(store, user, { toast = it }, {}) else SaleEntry(store, cart, user) { toast = it }
                        "servicepct" -> if (pos.data.TabAccess.allows(user, "servicepct", isManager)) ServicePctScreen(store, user, { toast = it }, {}) else SaleEntry(store, cart, user) { toast = it }
                        "suppliers" -> if (pos.data.TabAccess.allows(user, "suppliers", isManager)) SuppliersScreen(store, user, { toast = it }, "suppliers")
                        "orders" -> if (pos.data.TabAccess.allows(user, "orders", isManager)) SuppliersScreen(store, user, { toast = it }, "orders")
                        "customers" -> if (pos.data.TabAccess.allows(user, "customers", isManager)) CustomersScreen(store, user) { toast = it }
                        "cheques" -> if (pos.data.TabAccess.allows(user, "cheques", isManager)) ChequesScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "stocktake" -> if (pos.data.TabAccess.allows(user, "stocktake", isManager)) StocktakeScreen(store, user) { toast = it }
                        "deadstock" -> if (pos.data.TabAccess.allows(user, "deadstock", isManager)) DeadStockScreen(store, user) { toast = it }
                        "expenses" -> if (pos.data.TabAccess.allows(user, "expenses", isManager)) ExpensesScreen(store, user) { toast = it }
                        "purchases" -> if (pos.data.TabAccess.allows(user, "purchases", isManager)) PurchasesScreen(store, user) { toast = it }
                        "staff" -> if (pos.data.TabAccess.allows(user, "staff", isManager)) StaffScreen(store, user) { toast = it }
                        "attendance" -> if (pos.data.TabAccess.allows(user, "attendance", isManager)) AttendanceScreen(store, user) { toast = it }
                        "offers" -> if (pos.data.TabAccess.allows(user, "offers", isManager)) OffersScreen(store) { toast = it }
                        "raise" -> if (pos.data.TabAccess.allows(user, "raise", isManager)) PriceRaiseScreen(store) { toast = it }
                        "settings" -> if (pos.data.TabAccess.allows(user, "settings", isManager)) SettingsScreen(store, user) { toast = it }
                        "perms" -> if (pos.data.TabAccess.allows(user, "perms", isManager)) PermissionsScreen(store) { toast = it }
                        "rsummary" -> if (pos.data.TabAccess.allows(user, "rsummary", isManager)) RestaurantSummaryScreen(store, user) {} else SaleEntry(store, cart, user) { toast = it }
                        "summary" -> if (pos.data.TabAccess.allows(user, "summary", isManager)) (if (pos.data.BusinessTypes.effective(store.db.settings) == "camera") CameraSummaryScreen(store, user) { toast = it } else SummaryScreen(store, user) { toast = it }) else SaleScreen(store, cart, user) { toast = it }
                        "reports" -> if (pos.data.TabAccess.allows(user, "reports", isManager)) ReportsScreen(store, user, onDeadStock = { tab = "deadstock" }, onExceptions = { tab = "exceptions" }, onSizes = if (pos.data.BusinessTypes.effective(store.db.settings) == "clothes" && !store.db.settings.looseItems) ({ tab = "sizes" }) else null) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "cafeacct" -> if (pos.data.TabAccess.allows(user, "cafeacct", isManager)) CafeAccountScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "sizes" -> if (pos.data.TabAccess.allows(user, "sizes", isManager)) ClothesSizesReport(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "exceptions" -> if (pos.data.TabAccess.allows(user, "exceptions", isManager)) ExceptionsScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "day" -> if (pos.data.TabAccess.allows(user, "day", isManager)) DayScreen(store, user, onDeadStock = { tab = "deadstock" }) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "invoices" -> if (pos.data.TabAccess.allows(user, "invoices", isManager)) InvoicesScreen(store, user) { toast = it } else SaleScreen(store, cart, user) { toast = it }
                        "exchange" -> ExchangeScreen(store, user) { toast = it }
                        else -> SaleEntry(store, cart, user) { toast = it }
                    }
                }
                }
            }
                if (menuOpen) MenuOverlay(tab, ownedGroups, navBadges, onPick = { tab = it; menuOpen = false }, onClose = { menuOpen = false }, scale = scale, onScale = onScale, onDark = onDark, me = store.db.users.firstOrNull { it.id == userId })
                if (priceLookup) PriceLookupDialog(store) { priceLookup = false }
            }
        }
    }
}

@Composable
private fun RoleBadge(user: User, compact: Boolean = false) {
    val mgr = user.role == "manager"
    Box(
        Modifier.clip(RoundedCornerShape(dp(50))).background(if (mgr) Pal.tealBtn else Pal.amberBtn)
            .padding(horizontal = dp(10), vertical = dp(if (compact) 2 else 4))
    ) { Text(if (mgr) "مدير" else "موظف", color = Pal.onAccent, fontSize = fs(if (compact) 13 else 15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false) }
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

private val NavIcons = mapOf(
    "البيع" to "M2 3h3l2.5 12h11L21 7H6 M7.4 20a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0 M16.4 20a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0",
    "المخزون" to "M3 7l9-4 9 4v10l-9 4-9-4z M3 7l9 4 9-4 M12 11v10",
    "التوريد" to "M12 3v12 M6 10l6 6 6-6 M4 20h16",
    "استلام الموردين" to "M12 3v12 M6 10l6 6 6-6 M4 20h16",
    "الفلوس" to "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0 M12 7v10 M9 9.5c0-1.5 6-1.5 6 0s-6 3-6 4.5 6 1.5 6 0",
    "المصروفات" to "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0 M12 7v10 M9 9.5c0-1.5 6-1.5 6 0s-6 3-6 4.5 6 1.5 6 0",
    "الفريق" to "M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0 M2.5 20c0-4 3-6 6.5-6s6.5 2 6.5 6 M14.5 9a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0 M17 14c3 0 4.5 2 4.5 5",
    "الإعدادات" to "M4 6h10 M18 6h2 M4 12h4 M12 12h8 M4 18h12 M20 18h0 M14 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 M8 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 M16 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"
)

@Composable
fun NavIcon(label: String, color: Color, size: Int = 28) {
    val path = remember(label) {
        androidx.compose.ui.graphics.vector.PathParser().parsePathString(NavIcons[label] ?: NavIcons.getValue("المخزون")).toPath()
    }
    androidx.compose.foundation.Canvas(Modifier.size(dp(size))) {
        val k = this.size.width / 24f
        scale(k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

/** شريط التنقل العايم تحت: أيقونة فوق الاسم */
@Composable
private fun BottomDock(tab: String, groups: List<Pair<String, List<Pair<String, String>>>>, badges: Map<String, Int>, onTab: (String) -> Unit) {
    val cur = groups.firstOrNull { g -> g.second.any { it.first == tab } } ?: groups.first()
    Box(Modifier.fillMaxWidth().padding(horizontal = dp(16), vertical = dp(6)), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(dp(36))).background(Pal.header)
                .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(36)))
                .padding(dp(4)).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(dp(6))
        ) {
            groups.forEach { g ->
                val on = g === cur
                Tip(g.first, below = -90) { Box {
                    Column(
                        Modifier.clip(RoundedCornerShape(dp(30)))
                            .then(if (on) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.accent, Pal.accentDeep))) else Modifier)
                            .clickable { onTab(if (on) tab else g.second.first().first) }
                            .padding(horizontal = dp(22), vertical = dp(4)),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val col = if (on) (if (ThemeState.dark) Color(0xFFFFF3E8) else Color.White) else Pal.ink2
                        NavIcon(g.first, col, 24)
                        Text(g.first, color = col, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                    }
                    NumBadge(badges[g.first] ?: 0, Modifier.align(Alignment.TopStart).offset(x = dp(6), y = dp(-2)))
                } }
            }
        }
    }
}

@Composable
private fun TopNav(store: Store, tab: String, groups: List<Pair<String, List<Pair<String, String>>>>, user: User,
                   scale: Float, badges: Map<String, Int>, onScale: (Float) -> Unit, onDark: (Boolean) -> Unit,
                   onTab: (String) -> Unit, onLogout: () -> Unit, onEndShift: () -> Unit, onMenu: () -> Unit = {},
                   compact: Boolean = false) {
    val cur = groups.firstOrNull { g -> g.second.any { it.first == tab } } ?: groups.first()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(Pal.header).padding(horizontal = dp(if (compact) 12 else 18), vertical = dp(if (compact) 4 else 8)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pos.ui.LocalScale.current > 1.1f) {
                // فوق ١٫١: هيدر سطر واحد. اسم المحل بنقط لو طال، والوضع والتكبير والشارة جوه «القائمة»
                Box(
                    Modifier.clip(RoundedCornerShape(dp(13))).background(Pal.chipBg)
                        .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(13)))
                        .clickable { onMenu() }.padding(horizontal = dp(10), vertical = dp(6)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("☰", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.width(dp(6)))
                        Text("القائمة", color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                    }
                }
                Spacer(Modifier.width(dp(8)))
                Text(store.db.settings.shopName.ifBlank { AppInfo.NAME }, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(dp(8)))
                Box(
                    Modifier.clip(RoundedCornerShape(dp(12))).background(Pal.redSoft)
                        .border(BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(12)))
                        .clickable { if (store.openShiftOf(user) != null) onEndShift() else onLogout() }.padding(horizontal = dp(10), vertical = dp(6)),
                    contentAlignment = Alignment.Center
                ) { Text("خروج", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false) }
            } else {
            Box(
                Modifier.clip(RoundedCornerShape(dp(13))).background(Pal.chipBg)
                    .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(13)))
                    .clickable { onMenu() }.padding(horizontal = dp(if (compact) 10 else 14), vertical = dp(if (compact) 5 else 10)),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("☰", color = Pal.ink, fontSize = fs(if (compact) 17 else 22), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.width(dp(if (compact) 6 else 8)))
                    Text("القائمة", color = Pal.ink, fontSize = fs(if (compact) 15 else 18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
            Spacer(Modifier.width(dp(10)))
            val logoB64 = store.db.settings.logoPng
            val bm = store.db.settings.brandMode
            val showLogo = logoB64.isNotBlank() && bm != "name"
            val showName = !(showLogo && bm == "image")
            if (showLogo) LogoImage(logoB64, if (compact) 34 else if (showName) 52 else 64)
            else if (bm != "name") Box(
                Modifier.size(dp(if (compact) 34 else 44)).clip(RoundedCornerShape(dp(13)))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFF07B26), Color(0xFF8A3A0A)))),
                contentAlignment = Alignment.Center
            ) { Text(AppInfo.NAME.take(1), color = Color(0xFFFFF3E8), fontSize = fs(if (compact) 19 else 24), fontWeight = FontWeight.Bold, fontFamily = Head) }
            // VERSION_LABEL نفسها بتبدأ بـ«نسخة» في بناء التطوير، فكانت بتطلع «نسخة نسخة تطوير»
            val versionLine = if (AppInfo.VERSION_LABEL.startsWith("نسخة")) AppInfo.VERSION_LABEL else "نسخة " + AppInfo.VERSION_LABEL
            if (showName || !showLogo) {
                if (showLogo || bm != "name") Spacer(Modifier.width(dp(8)))
                // اسم المحل بياخد الوزن: أي اسم طويل بيتقص بنقط بدل ما يزق «خروج» لبرة الشاشة
                Column(Modifier.weight(1f)) {
                    Text(store.db.settings.shopName.ifBlank { AppInfo.NAME }, color = Pal.ink, fontSize = fs(if (compact) 19 else 24), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!compact) TrialVersionText(store, AppInfo.SUB + " · " + versionLine, Pal.ink2, fs(12))
                }
            } else TrialVersionText(store, versionLine, Pal.ink2, fs(12), Modifier.padding(start = dp(10)))
            DisplayControls(scale, onScale, onDark, compact)
            Spacer(Modifier.width(dp(8)))
            Text(user.name, color = Pal.ink, fontSize = fs(if (compact) 15 else 18), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
            Spacer(Modifier.width(dp(8)))
            RoleBadge(user, compact)
            Spacer(Modifier.width(dp(8)))
            if (user.role != "manager") {
                Box(
                    Modifier.clip(RoundedCornerShape(dp(12))).background(Pal.amberBtn)
                        .clickable { onEndShift() }.padding(horizontal = dp(if (compact) 10 else 14), vertical = dp(if (compact) 5 else 10)),
                    contentAlignment = Alignment.Center
                ) { Text("إنهاء الشيفت", color = Pal.onAccent, fontSize = fs(if (compact) 14 else 16), fontWeight = FontWeight.Bold, fontFamily = Body) }
                Spacer(Modifier.width(dp(8)))
            }
            // «خروج» بعرض مضمون: عمره ما يتقاس صفر مهما طال اسم المحل أو زادت عناصر الهيدر
            Box(
                Modifier.width(dp(if (compact) 74 else 92)).clip(RoundedCornerShape(dp(12))).background(Pal.redSoft)
                    .border(BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(12)))
                    .clickable { if (store.openShiftOf(user) != null) onEndShift() else onLogout() }.padding(vertical = dp(if (compact) 5 else 10)),
                contentAlignment = Alignment.Center
            ) { Text("خروج", color = Pal.red, fontSize = fs(if (compact) 14 else 16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false) }
            }
        }
        val tinyTabs = pos.ui.LocalScale.current > 1.1f
        // على ٩٠٠ شريط التابات بيفضل سطر واحد: المسافات بتضيق بدل ما آخر تاب يتقص نصه
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tight = maxWidth < dp(1000)
        if (cur.second.size > 1) Row(
            Modifier.fillMaxWidth().padding(horizontal = dp(if (tinyTabs) 8 else if (tight) 8 else 18), vertical = dp(if (tinyTabs) 3 else if (tight) 5 else 8)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tabScroll = rememberScrollState()
            val tabScope = androidx.compose.runtime.rememberCoroutineScope()
            Row(Modifier.weight(1f).horizontalScroll(tabScroll), horizontalArrangement = Arrangement.spacedBy(dp(if (tight) 5 else 8))) {
                cur.second.forEach { (key, label) ->
                    val on = key == tab
                    Tip(label.substringBefore(" (")) { Box {
                    Box(
                        Modifier.clip(RoundedCornerShape(dp(14)))
                            .then(if (on) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.accent, Pal.accentDeep))) else Modifier.background(Pal.chipBg))
                            .border(BorderStroke(dp(1.5f), if (on) Color.Transparent else Pal.hair), RoundedCornerShape(dp(14)))
                            .clickable { onTab(key) }.padding(horizontal = dp(if (tinyTabs) 12 else if (tight) 8 else 18), vertical = dp(if (tinyTabs) 5 else 10)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (on) Pal.onPrimary else Pal.ink, fontSize = fs(if (tinyTabs) 16 else 19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                    }
                    NumBadge(badges[key] ?: 0, Modifier.align(Alignment.TopStart).offset(x = dp(4), y = dp(-8)))
                    } }
                }
            }
            // سهمين على ٩٠٠×٦٠٠: التابات اللي برة الشاشة كانت بتتقص من غير أي مؤشر
            if (tight) {
                GhostBtn("‹", { tabScope.launch { tabScroll.animateScrollBy(if (tabScroll.canScrollBackward) -240f else 240f) } }, Modifier.width(dp(34)), height = 34)
                Spacer(Modifier.width(dp(4)))
                GhostBtn("›", { tabScope.launch { tabScroll.animateScrollBy(if (tabScroll.canScrollForward) 240f else -240f) } }, Modifier.width(dp(34)), height = 34)
            }
        }
        }
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String, subtitleFull: String = "", trailing: @Composable RowScope.() -> Unit = {}) {
    // العنوان الكبير بيتشال لو بيكرر اسم تاب ظاهر فوق (الزرار المنوّر يكفي)، والمعلومة اللي تحته بتفضل
    val redundant = title in navTitles
    // السطر اللي تحت: اللي بيتعرض لازم يقعد في المساحة، والنص الكامل بيتفتح بالدوس — عشان مفيش جملة تتقطع في نصها
    var fullSub by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // العنوان بياخد المساحة المتاحة بس ويلف بنقط — عشان مايتلاقاش مع الأزرار على اليمين عند التكبير
        Column(Modifier.weight(1f)) {
            if (!redundant) Text(title, color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = if (redundant) Pal.ink else Pal.ink2, fontSize = fs(if (redundant) 18 else 16), fontWeight = if (redundant) FontWeight.Bold else FontWeight.Normal, fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = if (subtitleFull.isNotBlank()) Modifier.clickable { fullSub = true } else Modifier)
        }
        Spacer(Modifier.width(dp(10)))
        trailing()
    }
    if (fullSub) WideAlertDialog(
        onDismissRequest = { fullSub = false }, width = 560,
        dismissButton = { TextButton(onClick = { fullSub = false }) { Text("تمام", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("التفاصيل كاملة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text(subtitleFull, fontSize = fs(19), fontFamily = Body, color = Pal.ink2) }
    )
}

private val navTitles = setOf("الحضور", "البيع", "المخزون", "المشتريات", "الجرد", "طلبات التوريد", "الموردين", "أصناف راكدة", "الفواتير", "الورديات", "العروض", "التقارير", "المقاسات والألوان", "الإعدادات", "الصلاحيات", "المصروفات", "آخر اليوم", "العملاء (الآجل)", "ترتيب الموظفين", "استلام الموردين")

@Composable
private fun LoginScreen(store: Store, onLogin: (User) -> Unit) {
    var username by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var forgot by remember { mutableStateOf(false) }
    // القفل نفسه جوه store.loginChecked (محفوظ على القرص) — الشاشة بتعرض الرسالة بس
    var errMsg by remember { mutableStateOf("") }
    fun submit() {
        val (u, msg) = store.loginChecked(username, pin)
        if (u != null) { onLogin(u); return }
        errMsg = msg.ifBlank { "البيانات غلط" }; pin = ""
    }
    Box(Modifier.fillMaxSize().background(Pal.sand), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        // نافذة صغيرة أو تكبير كبير: اللوجو والمسافات بتصغر عشان الفورم كله يبان.
        // خط المدخلات نفسه ما يتصغرش — والتمرير الرأسي ضمان إن زرار «دخول» يوصل في أي حال.
        val vt = maxHeight < dp(470)
        val tg = maxHeight < dp(620)
        val pad = if (vt) 14 else if (tg) 20 else 32
        val logo = if (vt) 30 else if (tg) 40 else 76
        val fh = if (vt) 46 else if (tg) 52 else 62
        val gS = if (vt) 2 else if (tg) 4 else 6
        val gM = if (vt) 6 else if (tg) 8 else 12
        val gL = if (vt) 6 else if (tg) 10 else 18
        val nameFs = if (vt) 22 else if (tg) 26 else 34
        val subFs = if (vt) 13 else 16
        Column(
            Modifier.align(Alignment.Center)
                .width(dp(if (vt) 440 else if (tg) 460 else 480))
                .heightIn(max = maxHeight - dp(8))
                .verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(dp(20))).background(Pal.white).padding(dp(pad)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandMark(logo)
            Spacer(Modifier.height(dp(gS)))
            Text(AppInfo.NAME, color = Pal.ink, fontSize = fs(nameFs), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text(AppInfo.SUB, color = Pal.ink2, fontSize = fs(subFs), fontFamily = Body)
            Spacer(Modifier.height(dp(gL)))
            Text("تسجيل الدخول", color = Pal.ink, fontSize = fs(if (vt) 20 else 22), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(gM)))
            Text("اسم الدخول", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(dp(gS)))
            BigField(username, { username = it.filter { c -> !c.isWhitespace() }; errMsg = "" }, "اسم الدخول", Modifier.fillMaxWidth(), height = fh)
            Spacer(Modifier.height(dp(gM)))
            Text("الكود", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(dp(gS)))
            BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); errMsg = "" }, "٤ أرقام", Modifier.fillMaxWidth(), height = fh, keyboardNumbers = true, password = true)
            if (errMsg.isNotBlank()) {
                Spacer(Modifier.height(dp(gS)))
                Text(errMsg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
            Spacer(Modifier.height(dp(gM)))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(Pal.tealBtn)
                    .clickable { submit() }.padding(vertical = dp(if (vt) 10 else if (tg) 12 else 16)),
                contentAlignment = Alignment.Center
            ) { Text("دخول", color = Pal.onAccent, fontSize = fs(if (vt) 20 else 22), fontWeight = FontWeight.Bold, fontFamily = Body) }
            Spacer(Modifier.height(dp(gS)))
            // مسار صاحب المحل: الكود اللي اتحفظ وقت الإعداد بيرجّعله كود الدخول
            TextButton(tip = "نسيت الرقم السري", onClick = { forgot = true }) {
                Text("نسيت الرقم السري؟", color = Pal.tealDeep, fontSize = fs(16), fontFamily = Body, fontWeight = FontWeight.Bold)
            }
        }
        }
    }
    if (forgot) ForgotPinDialog(store) { forgot = false }
}

@Composable
private fun SetupScreen(store: Store) {
    var shop by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var bizType by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    fun go() {
        error = when {
            bizType.isBlank() -> "اختار نوع المحل الأول"
            shop.isBlank() -> "اكتب اسم المحل"
            name.isBlank() -> "اكتب اسمك"
            username.isBlank() -> "اكتب اسم الدخول"
            pin.length != 4 -> "الكود لازم 4 أرقام"
            pin != pin2 -> "الكودين مش زي بعض"
            else -> ""
        }
        if (error.isEmpty()) {
            store.completeSetup(shop, name, username, pin)
            // نوع النشاط بيتحدد مرة واحدة هنا، وبيفتح الشاشات اللي تخص النشاط
            store.setBusinessType(bizType, true)
        }
    }
    Box(Modifier.fillMaxSize().background(Pal.sand), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(dp(520)).clip(RoundedCornerShape(dp(20))).background(Pal.white).verticalScroll(rememberScrollState()).padding(dp(22)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandMark(64)
            Spacer(Modifier.height(dp(4)))
            Text(AppInfo.NAME, color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("أول مرة؟ جهّز المحل في دقيقة", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Text("البيانات بتتحفظ على الجهاز وحساب ويندوز ده بس. لو اتفرمت أو دخلت بحساب تاني هتبدأ فاضي، واسترجع نسختك من جوجل بالزرار اللي تحت.",
                color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, textAlign = TextAlign.Center)
            Spacer(Modifier.height(dp(12)))
            Text("نوع المحل", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(dp(2)))
            Text("بيفتح لك الشاشات اللي تخص نشاطك، والبيانات كلها بتفضل في مكانها.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(dp(8)))
            pos.data.BusinessTypes.all.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    row.forEach { t ->
                        val on = bizType == t.id
                        Column(
                            Modifier.weight(1f).height(dp(98)).clip(RoundedCornerShape(dp(12)))
                                .background(if (on) Pal.tealSoft else Pal.white)
                                .border(BorderStroke(dp(if (on) 2.4f else 1.2f), if (on) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(12)))
                                .clickable { bizType = t.id; error = "" }
                                .padding(horizontal = dp(10), vertical = dp(7)),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(t.label, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.hint, color = Pal.ink2, fontSize = fs(12), fontFamily = Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(dp(8)))
            }
            Spacer(Modifier.height(dp(6)))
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
            BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); error = "" }, "••••", Modifier.fillMaxWidth(), height = 48, keyboardNumbers = true, password = true)
            Spacer(Modifier.height(dp(6)))
            lab("أعد كتابة الكود")
            BigField(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(4); error = "" }, "••••", Modifier.fillMaxWidth(), height = 48, keyboardNumbers = true, password = true)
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

/** حوار التحديث: نسخة أحدث منشورة — الحجم قبل التنزيل، تنزيل بيكمّل من حيث وقف، وتثبيت بضغطة */
@Composable
fun UpdateDialog(latest: pos.update.Update.Latest, onDismiss: () -> Unit) {
    var progress by remember { mutableStateOf(-1) }   // -1 لسه، 0..99 بينزّل، 100 بيثبّت
    var error by remember { mutableStateOf("") }
    var doneB by remember { mutableStateOf(0L) }
    var totalB by remember { mutableStateOf(if (latest.size > 0) latest.size else 0L) }
    var resuming by remember { mutableStateOf(false) }
    var cancelFlag by remember { mutableStateOf(false) }
    var pauseFlag by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var already by remember { mutableStateOf(pos.update.Update.partialBytes(latest)) }
    fun startDownload() {
        progress = 0; error = ""; cancelFlag = false; pauseFlag = false; paused = false
        already = pos.update.Update.partialBytes(latest)
        Thread {
            val (f, err) = pos.update.Update.download(latest, pos.update.Update.tempDir(), { pr ->
                doneB = pr.done; totalB = pr.total; resuming = pr.resuming
                progress = if (pr.total > 0) ((pr.done * 100) / pr.total).toInt().coerceIn(0, 99) else 0
            }, cancelled = { cancelFlag }, paused = { pauseFlag })
            if (err == "PAUSED") { paused = true; progress = -1 }
            else if (err != null || f == null) { progress = -1; error = err ?: "التنزيل فشل" }
            else { progress = 100; pos.update.Update.installAndExit(f) }
        }.start()
    }
    val sizeMb = pos.update.Update.mb(if (latest.size > 0) latest.size else 0)
    WideAlertDialog(width = 568,
        onDismissRequest = { if (progress < 0) onDismiss() },
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            when {
                progress in 0..99 -> TextButton(onClick = { pauseFlag = true }) { Text("إيقاف مؤقت", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.amberBtn) }
                paused -> TextButton(onClick = { startDownload() }) { Text("استئناف", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
                progress < 0 -> TextButton(onClick = { startDownload() }) { Text("حدّث دلوقتي", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.amberBtn) }
            }
        },
        dismissButton = {
            if (progress in 0..99 || paused) TextButton(tip = "إلغاء التنزيل", onClick = { cancelFlag = true; pauseFlag = false; paused = false; pos.update.Update.discardPartial(latest); doneB = 0L; already = 0L }) { Text("إلغاء التنزيل", fontSize = fs(18), fontFamily = Body, color = Pal.red) }
            else if (progress < 0) TextButton(tip = "لاحقًا (بيكمّل بعدين)", onClick = onDismiss) { Text("لاحقًا", fontSize = fs(18), fontFamily = Body) }
        },
        title = { Text("تحديث جديد: نسخة ${latest.versionText}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520))) {
                if (latest.notes.isNotBlank()) {
                    Text(latest.notes, color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                }
                Text("حجم التحديث: $sizeMb م.ب", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                if (already > 0 && progress < 0) {
                    Text("فيه تنزيل ناقص ${pos.update.Update.mb(already)} م.ب — هنكمّل من عنده، مش من الأول.", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                }
                Text(
                    when {
                        paused -> "التنزيل متوقف مؤقتًا — نزّل ${pos.update.Update.mb(doneB)} من ${pos.update.Update.mb(totalB)} م.ب، وهيكمّل من نفس المكان لما تدوس استئناف."
                        progress in 0..99 -> "بيتحمّل ${pos.update.Update.mb(doneB)} من ${pos.update.Update.mb(totalB)} م.ب — $progress%" + (if (resuming) " (بيكمّل من حيث وقف)" else "")
                        progress >= 100 -> "التثبيت بيبدأ دلوقتي والبرنامج هيفتح تاني لوحده"
                        else -> "التحديث بينزّل النسخة الجديدة ويثبّتها مكان القديمة من غير أي خطوات، والبرنامج هيفتح تاني لوحده. بياناتك وفواتيرك مابتتأثرش. لو النت فصل، التنزيل بيكمّل من حيث وقف مش من الأول."
                    },
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                )
                if (progress in 0..99) {
                    Spacer(Modifier.height(dp(10)))
                    Box(Modifier.fillMaxWidth().height(dp(14)).clip(RoundedCornerShape(dp(8))).background(Pal.chipBg)) {
                        Box(Modifier.fillMaxWidth(progress / 100f).fillMaxHeight().clip(RoundedCornerShape(dp(8))).background(Pal.tealBtn))
                    }
                }
                if (error.isNotBlank()) { Spacer(Modifier.height(dp(8))); Text(error, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
            }
        }
    )
}

/** القائمة الجانبية: كل الأقسام في مكان واحد، بتفتح من زرار «القائمة» فوق */
@Composable
private fun MenuOverlay(
    tab: String,
    groups: List<Pair<String, List<Pair<String, String>>>>,
    badges: Map<String, Int>,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    scale: Float = 1f,
    onScale: (Float) -> Unit = {},
    onDark: (Boolean) -> Unit = {},
    me: User? = null
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { try { focus.requestFocus() } catch (_: Throwable) {} }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Color(0x66000000))
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onClose() }
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Escape) { onClose(); true } else false
            }
    ) {
        val panelShape = cutShape(dp(34), dp(18), CutAt.BottomLeft)
        // عرض القائمة: ٢٨٠ بكسل منطقي كحد أقصى، وأيضاً ما يزيدش عن ٤٠٪ من عرض النافذة المنطقي (الأصغر).
        // ثابت بالبكسل المنطقي فمابيكبرش مع التكبير — النص جواها هو اللي بيكبر.
        val scMenu = pos.ui.LocalScale.current
        val menuW = minOf(280f, (maxWidth.value / scMenu) * 0.4f)
        Column(
            Modifier.align(Alignment.CenterStart).fillMaxHeight().width(menuW.dp)
                .clip(panelShape).background(Pal.white)
                .border(BorderStroke(dp(1.5f), Pal.hair), panelShape)
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { }
                .padding(horizontal = dp(18), vertical = dp(16))
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("القائمة", color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.chipBg).clickable { onClose() }.padding(horizontal = dp(12), vertical = dp(8))
                ) { Text("✕", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body) }
            }
            Spacer(Modifier.height(dp(8)))
            // الوضع والتكبير والشارة جوه القائمة فوق ١٫١، عشان الهيدر يبقى سطر واحد
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (me != null) RoleBadge(me, compact = true)
                Spacer(Modifier.width(dp(8)))
                DisplayControls(scale, onScale, onDark, compact = true)
            }
            Spacer(Modifier.height(dp(10)))
            HLine()
            ScrollCol(Modifier.weight(1f).fillMaxWidth()) {
                groups.forEach { (groupName, tabs) ->
                    Spacer(Modifier.height(dp(10)))
                    Text(groupName, color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    tabs.forEach { (key, label) ->
                        val on = key == tab
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = dp(3))
                                .clip(RoundedCornerShape(dp(12)))
                                .background(if (on) Pal.tealSoft else Color.Transparent)
                                .clickable { onPick(key) }
                                .padding(horizontal = dp(12), vertical = dp(11)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NavIcon(groupName, if (on) Pal.tealDeep else Pal.ink2, 24)
                            Spacer(Modifier.width(dp(12)))
                            Text(label.substringBefore(" ("), color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            if ((badges[key] ?: 0) > 0) Pill("${badges[key]}", Pal.red, Pal.redSoft)
                            if (on) Text("✓", color = Pal.tealDeep, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
        }
    }
}

/** شريط نسخة المعاينة: بيقول صريح إنها معاينة ومش للاستخدام في المحل، وفيه «امسح البيانات وابدأ من الأول» */
@Composable
private fun PreviewStrip(store: Store, toast: (String) -> Unit) {
    var ask by remember { mutableStateOf(false) }
    // شريط رفيع عن قصد: ٩٠٠×٦٠٠ مساحة المحل، وشريط سميك بياكل الشاشة (شكوى أمر ١٥/١٢).
    // سطر واحد: النص + الزرار في نفس الارتفاع، وحشو رأسي ٣ بس.
    Row(
        Modifier.fillMaxWidth().background(Pal.amber).padding(horizontal = dp(12), vertical = dp(3)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "نسخة معاينة — البيانات تجربة، مش للاستخدام في المحل. مدير ${pos.Preview.USER} / ${pos.Preview.PIN} · كاشير ${pos.Preview.CASHIER_USER} / ${pos.Preview.CASHIER_PIN}",
            color = Pal.ink, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body,
            maxLines = 1, modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(dp(8)))
        // نص قصير: «امسح البيانات وابدأ من الأول» كان بيتقص على ٩٠٠ — والتفصيل جوه دايلوج التأكيد
        GhostBtn("امسح البيانات", { ask = true }, Modifier.width(dp(150)), height = 32)
    }
    if (ask) WideAlertDialog(
        onDismissRequest = { ask = false },
        confirmButton = {
            TextButton(onClick = {
                ask = false
                if (pos.Preview.reset(store)) toast("اتمسحت البيانات — رجعنا لأول يوم ببيانات تجربة") else toast("مقدرناش نمسح البيانات")
            }) { Text("امسح وابدأ من الأول", color = Pal.red, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("مسح البيانات", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Text("هتمسح كل الفواتير والأصناف والعملاء والورديات اللي في نسخة المعاينة، والبرنامج هيبدأ من الأول ببيانات تجربة جديدة. مفيش رجوع بعد المسح.",
                color = Pal.ink, fontSize = fs(17), fontFamily = Body)
        }
    )
}

/** ستارة التعتيم الوحيدة تحت أي ديالوج. الكارت نفسه بيرسم في نافذته فوقها، والشريط تحتها. */
@Composable
private fun DialogScrim() {
    if (DialogLayer.depth <= 0) return
    Box(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x7A000000))
            .pointerInput(Unit) { detectTapGestures { } }
    )
}
