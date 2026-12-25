@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import pos.data.*
import pos.ltr
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SaleScreen(store: Store, cart: MutableList<SaleLine>, user: User, toast: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var modsFor by remember { mutableStateOf<Item?>(null) }
    var sizeFor by remember { mutableStateOf<Item?>(null) }   // مقاسات المشروب: اختيار المقاس قبل ما السطر يدخل
    var modsUnit by remember { mutableStateOf(1) }
    var modsPick by remember { mutableStateOf(setOf<String>()) }
    var zeroPriceFor by remember { mutableStateOf<Item?>(null) }
    var zeroPriceTxt by remember { mutableStateOf("") }
    var variantFor by remember { mutableStateOf<Item?>(null) }
    var vSize by remember { mutableStateOf("") }
    var vColor by remember { mutableStateOf("") }
    // كاميرات وأجهزة: السيريال بيتطلب وقت البيع، وبيتطبع على الفاتورة، وبيتسجل في سجل السيريال
    var serialFor by remember { mutableStateOf<Item?>(null) }
    var serialTxt by remember { mutableStateOf("") }
    var serialWarr by remember { mutableStateOf("") }
    var serialPin by remember { mutableStateOf("") }
    var serialTried by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(false) }
    // الوردية إجبارية (سوبر ماركت افتراضيًا): الكاشير بيشوف رسالة وزرار يفتح الوردية من نفس المكان
    var shiftAsk by remember { mutableStateOf(false) }
    // فاتورة اتقال إنها بيعت بس الحفظ فشل: السلة مابتتفضّاش غير لما الحفظ ينجح فعلاً (زر «حاول تاني»)
    var pendingSaleId by remember { mutableStateOf(0L) }
    var clothesTicketFor by remember { mutableStateOf(0L) }
    // بعد بيع بشيك: (العميل، المبلغ، رقم الفاتورة) — بنسجل الشيك على طول بعد الفاتورة
    var chequeFor by remember { mutableStateOf<Triple<String, Double, Long>?>(null) }
    var ageAsk by remember { mutableStateOf(false) }   // فيب: حوار تأكيد السن قبل الدفع
    var ageOk by remember { mutableStateOf(false) }    // العميل ١٨ سنة أو أكتر اتأكد في الفاتورة دي
    var stockAsk by remember { mutableStateOf(false) } // مخزون مش كفاية: حوار كود مدير + سبب
    var stockOk by remember { mutableStateOf(false) }  // استثناء المخزون اتوافق عليه في الفاتورة دي
    var stockBy by remember { mutableStateOf("") }     // اسم المدير اللي وافق
    var stockReason by remember { mutableStateOf("") } // سبب البيع بمخزون ناقص
    // التأكيد بيتشال أول ما السلة تفضى: كل فاتورة ليها تأكيدها
    androidx.compose.runtime.LaunchedEffect(cart.isEmpty()) { if (cart.isEmpty()) { ageOk = false; stockOk = false; stockBy = ""; stockReason = "" } }
    var showReturn by remember { mutableStateOf(false) }
    var showInquiry by remember { mutableStateOf(false) }
    var showHeld by remember { mutableStateOf(false) }
    var holdOpen by remember { mutableStateOf(false) }
    var holdName by remember { mutableStateOf("") }
    var looseFor by remember { mutableStateOf<Item?>(null) }
    // شريحة سعر العميل: زبون / فني / مقاول — بتغيّر سعر الصنف وقت الإضافة (كهرباء وجملة وقطع غيار)
    var tier by remember { mutableStateOf("customer") }
    // كاميرات (cameras-01): تاب البحث — بالسيريال / بالموديل / باقة مشروع، وجدول اليوم وأمر الشغل من شاشة البيع
    val cameraShop = BusinessTypes.hasField(store.db.settings, "device")
    var camTab by remember { mutableStateOf("serial") }
    var camDayOpen by remember { mutableStateOf(false) }
    var camWoOpen by remember { mutableStateOf(false) }
    var camMore by remember { mutableStateOf(false) }
    var woName by remember { mutableStateOf("") }
    var woPhone by remember { mutableStateOf("") }
    var woWorks by remember { mutableStateOf("") }
    var woTech by remember { mutableStateOf("") }
    var altFor by remember { mutableStateOf<Item?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDropId by remember { mutableStateOf(0L) }
    var receiving by remember { mutableStateOf(false) }
    var showLow by remember { mutableStateOf(false) }
    var showShortcuts by remember { mutableStateOf(false) }
    var showDiscount by remember { mutableStateOf(false) }
    var mixOpen by remember { mutableStateOf(false) }
    var discountOff by remember { mutableStateOf(false) }   // المدير شال الخصم من الفاتورة دي
    // الإضافة السريعة: باركود مجهول → مربع تلات خانات تحت السلة (وحوار فوق شريط الدفع لو اللوحة مضغوطة)
    var qaOpen by remember { mutableStateOf(false) }
    var qaName by remember { mutableStateOf("") }
    var qaBarcode by remember { mutableStateOf("") }
    var qaPrice by remember { mutableStateOf("") }
    var discLineKey by remember { mutableStateOf<String?>(null) }   // السطر اللي بنعدّل خصمه دلوقتي
    var discAsk by remember { mutableStateOf<Pair<Int, Double>?>(null) }   // خصم فوق حد المستخدم: مستني موافقة شخص تاني
    var discAskNote by remember { mutableStateOf("") }
    var selKey by remember { mutableStateOf<String?>(null) }  // السطر المختار للاختصارات
    var searchFocused by remember { mutableStateOf(false) }
    var showPrinter by remember { mutableStateOf(false) }
    var undoLine by remember { mutableStateOf<SaleLine?>(null) }
    var undoIdx by remember { mutableStateOf(0) }
    // سطور كان سعرها اتغير والسلة محفوظة: بتتعرض فوق السلة قبل الدفع
    var priceNotes by remember { mutableStateOf<List<Store.PriceChange>>(emptyList()) }
    // مسودة الفاتورة: بترجع لو البرنامج اتقفل (كهربا مثلًا) وبتتحفظ مع كل تغيير، وبتتمسح أول ما الفاتورة تتقفل أو تتفرغ
    LaunchedEffect(Unit) {
        if (cart.isEmpty() && TableState.active == 0) {
            val d = store.cartDraftOf(user.id)
            if (d != null && d.lines.isNotEmpty()) {
                // السلة بترجع بسعر النهاردة: سعر الجرام/الأسعار بتتغير والسلة مفتوحة
                val (fixed, changes) = store.repriceDraft(d.lines) { store.priceFor(it, tier) }
                cart.addAll(fixed)
                if (changes.isNotEmpty()) {
                    priceNotes = changes
                    toast("السعر اتغير على " + changes.size + " سطر — راجع السلة قبل الدفع")
                } else toast("رجّعنا الفاتورة اللي كانت مفتوحة قبل ما البرنامج يتقفل")
            }
        }
        snapshotFlow { cart.toList() }.collect { lines -> if (TableState.active > 0) store.saveTableOrder(TableState.active, lines) else store.saveCartDraft(user.id, user.name, lines) }
    }
    LaunchedEffect(undoLine) { if (undoLine != null) { delay(8000); undoLine = null } }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // تنقّل الكيبورد بين البلاطات: البحث شايل الفوكس، وDown بتنزل على البلاطات، Escape ترجع للبحث
    val tilesFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var kbIdx by remember { mutableStateOf(-1) }
    var kbGrid by remember { mutableStateOf<List<Item>>(emptyList()) }
    var kbCols by remember { mutableStateOf(2) }
    // خانة الباركود/البحث تفضل متركّزة طول ما مفيش نافذة مفتوحة، فالسكانر يكتب فيها على طول بعد أي زرار
    val dialogOpen = showPay || showReturn || showInquiry || showHeld || looseFor != null || confirmClear || receiving ||
        showShortcuts || showDiscount || mixOpen || modsFor != null || zeroPriceFor != null || variantFor != null || showLow || qaOpen || discAsk != null || discLineKey != null
    LaunchedEffect(dialogOpen) {
        while (!dialogOpen) {
            // ماينفعش نسحب التركيز لو فيه خانة كتابة تانية شايلة الفوكس (نافذة فيها حقل، أو أي حقل في الشاشة)
            if (!FieldFocus.any) try { searchFocus.requestFocus() } catch (_: Throwable) {}
            kotlinx.coroutines.delay(400)
        }
    }
    var tab by remember { mutableStateOf("") }

    // تاب «باقة مشروع» بيفلتر فعلاً: أصناف الباقة اللي ليها سعر مشروع بس
    val allItems = store.itemsForCurrentType()
    val items = if (BusinessTypes.hasField(store.db.settings, "device") && camTab == "project")
        allItems.filter { it.projectPrice > 0 } else allItems
    // السوبر ماركت: الباركود والوزن قبل شبكة الأصناف
    val superMode = pos.data.BusinessTypes.effective(store.db.settings) == "super"
    val results = remember(query, items) { searchItems(items, query, 10) }
    val quickAll = remember(items) { items.sortedByDescending { it.soldCount } }
    val quick = remember(items) { items.sortedByDescending { it.soldCount }.take(8) }
    val held = store.heldInvoices()
    val total = cart.sumOf { it.total }
    // رسوم الخدمة: للأكل في المطعم (طاولة) بس، مش للسفري ولا البيع العادي — والمفتاح والنسبة من الإعدادات
    val svcPct = store.servicePctNow()
    val svc = store.serviceFor(total, TableState.active in 1 until TableState.TAKE)
    // الخصم اللي بيتطبق على الفاتورة (أكبر عرض منطبق)، وبيظهر فوق زرار الدفع
    val matchedOffers = store.matchingOffers(cart.toList())
    val autoOffer = if (discountOff) null else matchedOffers.firstOrNull()
    val discountNow = store.discountFor(autoOffer, cart.toList())
    // نصيب كل سطر من خصم العرض — بالتناسب، ومجموع الأنصبة = الخصم بالظبط (قبل/بعد على السطر)
    val offerShares = remember(autoOffer, cart.toList()) { store.offerShares(autoOffer, cart.toList()) }
    val taxNow = store.taxOf(cart.toList(), discountNow, svc)          // الضريبة (اختيارية، والفيب معفى)
    val taxAddNow = store.taxAdd(cart.toList(), discountNow, svc)      // اللي بيتزاد على الإجمالي (صفر لو شاملة)

    fun stockOf(id: String): Int = store.available(id)
    fun inCart(id: String): Int = cart.filter { it.itemId == id }.sumOf { it.pieces }
    fun itemOf(id: String): Item? = store.db.items.firstOrNull { it.id == id }
    fun unitName(item: Item?, unit: Int) = if (item != null && item.hasPack && unit > 1) "علبة" else "قطعة"

    /** بيرجع true لو القطع المطلوبة متاحة (الفاتورة كلها لنفس الصنف، علب وقطع)، وغير كده بيقول المتاح كام */
    fun canTake(id: String, name: String, wantPieces: Int): Boolean {
        val it0 = itemOf(id)
        // صنف معمول في المحل (مطعم/كافيه) مابيتتبعش مخزون: يتاع بالكمية اللي عنده وبس
        // صنف اتعمل من الكاشير: بيتباع من غير فحص رصيد (نفس قاعدة البيع)
        if (it0?.noStock == true || it0?.tillCreated == true) return true
        val have = stockOf(id)
        if (wantPieces <= have) return true
        val it = itemOf(id)
        val res = store.reserved(id)
        val tail = if (res > 0) " (فيه ${it?.stockText(res) ?: res} محجوز في فواتير معلقة)" else ""
        toast((if (have <= 0) "⚠️ «$name» خلص من المخزون" else "⚠️ المتاح من «$name» ${it?.stockText(have) ?: have} بس") + tail)
        if (have <= 0 && it != null) altFor = it
        return false
    }

    /** بترجع true لو اتضاف فعلًا للفاتورة، عشان السكانر مايقولش «اتضاف» وهو مضافش */
    /** سعر الصنف حسب شريحة العميل المختارة (فني/مقاول ليهم سعرهم لو متسجل) */
    fun priceOf(it: Item): Double = store.priceFor(it, tier)
    /** سعر القايمة قبل العرض/سعر الفئة — بيتكتب على السطر بس لو اتحاسب بأقل منه (K11: قبل/بعد) */
    fun beforeOf(it: Item, charged: Double): Double = if (charged < it.salePrice - 0.004) it.salePrice else 0.0

    /** بتحفظ السلة على القرص دلوقتي (مسودة أو طاولة) وبترجع سبب الفشل أو null */
    fun persistCartNow(): String? {
        if (TableState.active > 0) store.saveTableOrder(TableState.active, cart.toList())
        else store.saveCartDraft(user.id, user.name, cart.toList())
        return store.lastWriteError()
    }

    /** أي تعديل على السلة: يا يتسجل دائم، يا السلة ترجع بالحرف زي ما كانت قبل التعديل */
    fun commitCart(change: () -> Unit): Boolean {
        // الشريط الأحمر فوق هو اللي بيقول السبب — مفيش توست تاني بنفس الكلام
        if (store.durableWriteProblem() != null) return false
        val before = cart.toList()
        change()
        val err = persistCartNow()
        if (err != null) { cart.clear(); cart.addAll(before); return false }
        return true
    }

    fun addMilli(item: Item, q: Int): Boolean {
        if (q <= 0) return false
        // حد القص: السلك بالمتر ماينفعش أقل من متر
        if (item.unitType == "m" && q < store.minCutCm()) { toast("أقل قص في «${item.name}» متر واحد"); return false }
        if (!canTake(item.id, item.name, inCart(item.id) + q)) return false
        return commitCart {
            val i = cart.indexOfFirst { it.itemId == item.id && it.unit == 1 }
            if (i >= 0) cart[i] = cart[i].copy(qty = cart[i].qty + q)
            else cart.add(SaleLine(item.id, item.name, priceOf(item), q, 1, item.scale, item.unitWord, priceBefore = beforeOf(item, priceOf(item))))
        }
    }
    /** هل الصنف جهاز بيتطلب له سيريال؟ الخانة على الصنف هي المصدر الوحيد — مش اسم القسم ولا نوع النشاط */
    fun needsSerial(it: Item): Boolean = it.serialOnSale

    /** جسم الإضافة نفسه: بيرجع true لو السلة اتغيرت فعلًا */
    fun addLine(item: Item, unit: Int = 1): Boolean {
        // صنف مش من نشاط المحل مايتباعش، والسبب بيظهر للكاشير مش بيسكت
        pos.data.BizSchema.checkItem(store.db.settings, item)?.let { why -> toast("مايتباعش: " + why); return false }
        if (item.salePrice <= 0 && !item.loose) {
            if (user.allows("prices")) { zeroPriceTxt = ""; zeroPriceFor = item } else toast("الصنف ده لسه من غير سعر، اطلب من المدير يحدده")
            return false
        }
        if (item.isGold) {
            if (store.db.settings.goldPrice24 <= 0) { toast("حدّد سعر جرام الذهب النهاردة من الإعدادات الأول"); return false }
            val price = store.goldPriceOf(item)
            val line = SaleLine(item.id, item.name, price, 1, 1, karat = item.karat, weightG = item.weightG)
            val ex = cart.indexOfFirst { it.lineKey == line.lineKey }
            if (ex >= 0) cart[ex] = cart[ex].copy(qty = cart[ex].qty + 1) else cart.add(line)
            return true
        }
        if (item.loose) {
            if (!store.db.settings.looseItems) { toast("النوع ده مش فيه بيع بالوزن"); return false }
            looseFor = item; return false
        }
        val u = if (item.hasPack && unit > 1) item.perPack else 1
        if (!canTake(item.id, item.name, inCart(item.id) + u)) return false
        // مقاسات المشروب (مطاعم وكافيهات): السعر من المقاس، والرصيد بيفضل على الصنف
        if (pos.data.BusinessTypes.effective(store.db.settings) == "restaurant" && item.sizes.isNotEmpty()) { sizeFor = item; return false }
        // جهاز بكاميرات: مفيش بيع من غير سيريال — الرقم بيدخل الفاتورة والسجل
        if (needsSerial(item)) { serialFor = item; serialTxt = ""; serialPin = ""; serialTried = false; serialWarr = (item.warrantyMonths.takeIf { it > 0 } ?: store.db.settings.warrantyMonths.takeIf { it > 0 } ?: 0).toString(); return false }
        if (item.matrix && (item.variants.map { it.size }.distinct().size > 1 || item.variants.map { it.color }.distinct().size > 1)) {
            // لون واحد بس (زي مشروبات الكافيه): بنختاره تلقائي عشان الكاشير يختار المقاس بس
            val cols = item.variants.map { it.color }.distinct()
            val szs = item.variants.map { it.size }.distinct()
            variantFor = item
            vSize = if (szs.size == 1) szs[0] else ""
            vColor = if (cols.size == 1) cols[0] else ""
            return false
        }
        if (item.mods.isNotEmpty()) { modsFor = item; modsUnit = u; modsPick = emptySet(); return false }
        val i = cart.indexOfFirst { it.itemId == item.id && it.unit == u && it.mods.isEmpty() }
        if (i >= 0) cart[i] = cart[i].copy(qty = cart[i].qty + 1)
        else cart.add(SaleLine(item.id, item.name, if (u > 1) item.packSale else priceOf(item), 1, u, priceBefore = beforeOf(item, if (u > 1) item.packSale else priceOf(item))))
        return true
    }

    /** سطر بمقاس مشروب: الاسم «الصنف — المقاس» والسعر من المقاس، وبيدخل الفاتورة والمطبخ بالاسم ده */
    fun addSized(item: Item, size: SizePrice): Boolean {
        if (store.durableWriteProblem() != null) return false
        val before = cart.toList()
        val i = cart.indexOfFirst { it.itemId == item.id && it.size == size.name && it.mods.isEmpty() }
        if (i >= 0) cart[i] = cart[i].copy(qty = cart[i].qty + 1)
        else cart.add(SaleLine(item.id, item.name + " — " + size.name, size.price, 1, 1, size = size.name, priceBefore = size.price))
        val err = persistCartNow()
        if (err != null) { cart.clear(); cart.addAll(before); return false }
        return true
    }

    fun add(item: Item, unit: Int = 1): Boolean {
        // قبل أي سطر جديد: لازم فيه مسار كتابة دائم شغال، وإلا السطر مايدخلش السلة أصلاً
        // (الشريط الأحمر فوق هو اللي بيقول السبب — مفيش توست تاني بنفس الكلام)
        if (store.durableWriteProblem() != null) return false
        val before = cart.toList()
        if (!addLine(item, unit)) return false
        // السطر مايفضلش في السلة غير لما يتسجل على القرص فعلًا، وإلا السلة ترجع زي ما كانت
        val err = persistCartNow()
        if (err != null) { cart.clear(); cart.addAll(before); return false }
        return true
    }

    fun toPacks(itemId: String) {
        val item = itemOf(itemId) ?: return
        val pi = cart.indexOfFirst { it.itemId == itemId && it.unit == 1 }
        if (pi < 0) return
        val packs = cart[pi].qty / item.perPack
        if (packs <= 0) return
        val left = cart[pi].qty - packs * item.perPack
        if (left == 0) cart.removeAt(pi) else cart[pi] = cart[pi].copy(qty = left)
        val ki = cart.indexOfFirst { it.itemId == itemId && it.unit == item.perPack }
        if (ki >= 0) cart[ki] = cart[ki].copy(qty = cart[ki].qty + packs)
        else cart.add(SaleLine(item.id, item.name, item.packSale, packs, item.perPack, priceBefore = beforeOf(item, item.packSale)))
    }

    /** الإضافة السريعة: صنف جديد من الكاشير — الاسم والباركود والسعر، وبيدخل السلة على طول */
    fun quickAddSubmit() {
        if (!store.canTillAdd(user)) { toast("الإضافة السريعة مقفولة — المدير يقفلها أو يفتحها من الصلاحيات"); return }
        val nm = qaName.trim()
        val pr = qaPrice.trim().replace(",", ".").toDoubleOrNull()
        if (nm.isBlank()) { toast("اكتب اسم الصنف"); return }
        if (pr == null || pr <= 0) { toast("اكتب سعر صحيح"); return }
        // القسم من آخر صنف، الوحدة قطعة، والتكلفة والصلاحية فاضيين — نص المواصفة C6
        val grp = items.lastOrNull()?.group?.takeIf { it.isNotBlank() } ?: "أخرى"
        val made = runCatching { store.addItem(nm, grp, pr, 0.0, java.time.LocalDate.now().toString(), 0, 0, qaBarcode.trim(), tillCreated = true) }
            .getOrElse { toast(it.message ?: "باركود مكرر"); return }
        val ok = add(made)
        if (ok) {
            toast("اتسجل واتضاف: " + made.name)
            qaOpen = false; qaName = ""; qaBarcode = ""; qaPrice = ""; query = ""
        }
    }

    /** باركود أو رقم ميزان أو اسم: اللي في الخانة يتنفذ على طول (Enter أو ضغطة السكانر) */
    fun scanEnter() {
        val q0 = query
        if (q0.isBlank()) return
        val scaleHit = store.parseScale(q0)
        if (scaleHit != null) { val ok = addMilli(scaleHit.first, scaleHit.second); query = ""; if (ok) toast("اتضاف: ${scaleHit.first.name} ${fmtQty(scaleHit.second, scaleHit.first.scale, scaleHit.first.unitWord)} (من الميزان)"); return }
        val sc = store.scan(q0)
        if (sc != null) { val hit = sc.first; val isPack = sc.second && hit.hasPack; val ok = add(hit, if (isPack) 2 else 1); query = ""; if (ok) toast("اتضاف: ${hit.name}" + (if (isPack) " (علبة)" else if (hit.hasPack) " (قطعة)" else "")) }
        else {
            // مش باركود: نجرب الاسم — أول نتيجة في البحث
            val hit = searchItems(items, q0, 1).firstOrNull()
            if (hit != null) { val ok = add(hit); query = ""; if (ok) toast("اتضاف: ${hit.name}") }
            else if (q0.trim().all { it.isDigit() } && q0.trim().length >= 6) {
                // باركود مجهول: نفتح الإضافة السريعة والباركود متعبّي، بدل رسالة توقف الكاشير
                qaBarcode = q0.trim(); qaName = ""; qaPrice = ""; qaOpen = true; query = ""
                toast("الباركود مش مسجل — اكتب الاسم والسعر واضغط Enter")
            }
        }
    }

    /** اختصارات الكيبورد: شغالة في شاشة البيع بس، ومابتاكلش الحروف وقت الكتابة في خانة البحث */
    fun saleKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val k = e.key
        if (!dialogOpen) {
            when (k) {
                // F1 بيفتح شاشة الاختصارات زي ما مكتوب تحت الزراير، وCtrl+F بينقل الفوكس لخانة البحث
                Key.F1 -> { showShortcuts = true; return true }
                Key.F -> { if (e.isCtrlPressed) { searchFocus.requestFocus(); return true } }
                Key.F2 -> {
                    if (pendingSaleId > 0L) { toast("فيه فاتورة مش محفوظة — دوس «حاول تاني» في الشريط الأحمر الأول"); return true }
                    if (cart.isNotEmpty()) {
                        when {
                            store.ageGateRequired() && !ageOk -> ageAsk = true
                            store.stockSaleProblem(cart.toList()) != null && !stockOk -> stockAsk = true
                            else -> showPay = true
                        }
                    }
                    return true
                }
                Key.F3 -> {
                    if (cart.isNotEmpty()) { holdName = ""; holdOpen = true }
                    return true
                }
                Key.F7 -> { mixOpen = true; return true }
                Key.F4 -> {
                    // الخصم للمدير بس — أي مسار كيبورد بيطلّع نفس الرسالة
                    if (cart.isNotEmpty()) { if (store.canDiscount(user)) showDiscount = true else toast("الخصم للمدير بس") }
                    return true
                }
                Key.F8 -> { if (cart.isNotEmpty()) confirmClear = true; return true }
                Key.F9 -> { if (e.isShiftPressed) showInquiry = true; return true }
                Key.Escape -> {
                    if (query.isNotEmpty()) { query = ""; return true }
                    if (selKey != null) { selKey = null; return true }
                    return false
                }
            }
        }
        if (dialogOpen) return false
        // البحث شايل الفوكس: Down بتنزل على أول بلاطة
        if (searchFocused && k == Key.DirectionDown && kbGrid.isNotEmpty()) {
            kbIdx = 0
            try { tilesFocus.requestFocus() } catch (_: Throwable) {}
            return true
        }
        // جوّه البلاطات: أسهم بيتنقلوا، Enter بتضيف، Escape بترجع للبحث
        if (!searchFocused && kbIdx >= 0 && kbGrid.isNotEmpty()) {
            when (k) {
                Key.DirectionRight -> { kbIdx = (kbIdx + 1).coerceAtMost(kbGrid.size - 1); return true }
                Key.DirectionLeft -> { kbIdx = (kbIdx - 1).coerceAtLeast(0); return true }
                Key.DirectionDown -> { kbIdx = (kbIdx + kbCols).coerceAtMost(kbGrid.size - 1); return true }
                Key.DirectionUp -> {
                    if (kbIdx - kbCols >= 0) { kbIdx -= kbCols; return true }
                    kbIdx = -1; try { searchFocus.requestFocus() } catch (_: Throwable) {}; return true
                }
                Key.Enter, Key.NumPadEnter -> { add(kbGrid[kbIdx], 1); return true }
                Key.Escape -> { kbIdx = -1; try { searchFocus.requestFocus() } catch (_: Throwable) {}; return true }
            }
        }
        // لو بيكتب في خانة البحث، الحروف والأسهم بتروح للكتابة
        if (searchFocused) return false
        val idx = cart.indexOfFirst { it.lineKey == selKey }
        val stp = if (idx >= 0 && cart[idx].scale > 1) 250 else 1
        when (k) {
            Key.DirectionDown -> {
                if (cart.isNotEmpty()) { val n = if (idx < 0) 0 else (idx + 1).coerceAtMost(cart.size - 1); selKey = cart[n].lineKey; return true }
            }
            Key.DirectionUp -> {
                if (cart.isNotEmpty()) { val n = if (idx < 0) cart.size - 1 else (idx - 1).coerceAtLeast(0); selKey = cart[n].lineKey; return true }
            }
            Key.Delete -> {
                if (idx >= 0) { undoLine = cart[idx]; undoIdx = idx; cart.removeAt(idx); selKey = null; return true }
            }
            Key.Plus, Key.NumPadAdd, Key.Equals -> {
                if (idx >= 0) {
                    val ln = cart[idx]
                    if (canTake(ln.itemId, ln.name, inCart(ln.itemId) + ln.unit * stp)) cart[idx] = ln.copy(qty = ln.qty + stp)
                    return true
                }
            }
            Key.Minus, Key.NumPadSubtract -> {
                if (idx >= 0) {
                    val ln = cart[idx]
                    if (ln.qty <= stp) { undoLine = ln; undoIdx = idx; cart.removeAt(idx); selKey = null } else cart[idx] = ln.copy(qty = ln.qty - stp)
                    return true
                }
            }
        }
        return false
    }

    modsFor?.let { mi ->
        val chosen = mi.mods.filter { it.name in modsPick }
        val unitPrice = (if (modsUnit > 1) mi.packSale else mi.salePrice) + chosen.sumOf { it.price }
        WideAlertDialog(width = 568, 
            onDismissRequest = { modsFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "إضافة للفاتورة", onClick = {
                    val line = SaleLine(mi.id, mi.name, if (modsUnit > 1) mi.packSale else mi.salePrice, 1, modsUnit, mods = chosen, priceBefore = beforeOf(mi, if (modsUnit > 1) mi.packSale else mi.salePrice))
                    if (commitCart {
                            val ex = cart.indexOfFirst { it.lineKey == line.lineKey }
                            if (ex >= 0) cart[ex] = cart[ex].copy(qty = cart[ex].qty + 1) else cart.add(line)
                        }) modsFor = null
                }) { Text("إضافة", fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(onClick = { modsFor = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text(mi.name, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("اختار الإضافات (تقدر تختار أكتر من واحدة)", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    mi.mods.forEach { m ->
                        val on = m.name in modsPick
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14)))
                                .background(if (on) Pal.tealSoft else Pal.white)
                                .border(androidx.compose.foundation.BorderStroke(dp(if (on) 2f else 1.5f), if (on) Pal.teal else Pal.hair), RoundedCornerShape(dp(14)))
                                .clickable { modsPick = if (on) modsPick - m.name else modsPick + m.name }
                                .padding(horizontal = dp(16), vertical = dp(14)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (on) "✓ " + m.name else m.name, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text(if (m.price > 0) "+" + money(m.price) + " ج.م" else "مجانًا", color = if (on) Pal.tealDeep else Pal.ink2, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                    Text("سطر الفاتورة: ${money(unitPrice)} ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
            }
        )
    }

    // تيكيت الملابس: بيطلع مع أي بيع بمقاس/لون، وسعر التيكيت هو الحاكم، والفرق بيتنبّه عليه
    if (clothesTicketFor > 0L) {
        val ticks = store.clothesTicketOf(clothesTicketFor)
        val diffs = ticks.filter { it.hasDiff }
        WideAlertDialog(width = 760,
            onDismissRequest = { clothesTicketFor = 0L }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                PrimaryBtn("طباعة التيكيت", {
                    val inv = clothesTicketFor
                    Thread {
                        ticks.forEach { t ->
                            val img = pos.print.ClothesSlip.slip(t, store.db.settings.shopName, inv, store.returnDays())
                            pos.print.Printers.print(img, store.db.settings, label = true, silent = false)
                        }
                    }.start()
                    toast("بيتطبع " + ticks.size + " تيكيت")
                    clothesTicketFor = 0L
                }, Modifier.width(dp(240)), height = 52)
            },
            dismissButton = { TextButton(onClick = { clothesTicketFor = 0L }) { Text("إغلاق", fontSize = fs(19), fontFamily = Body) } },
            title = { Text("تيكيت الملابس — فاتورة " + ltr("#" + clothesTicketFor), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(700)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    ticks.forEach { t ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(t.no, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(90)))
                            Text(t.itemName, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(230)), maxLines = 1)
                            Text(t.label, color = Pal.ink, fontSize = fs(17), fontFamily = Body, modifier = Modifier.width(dp(150)))
                            Text("×" + t.qty, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(60)))
                            Text(money(t.price * t.qty) + " ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        }
                    }
                    if (diffs.isNotEmpty()) {
                        Spacer(Modifier.height(dp(6)))
                        Text("⚠ فرق بين سعر التيكيت وسعر النظام: " + money(diffs.sumOf { it.diff * it.qty }) + " ج.م — التيكيت هو الحاكم، والفرق اتسجل في تقفيل اليوم",
                            color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(4)))
                    Text("التيكيت لازم للعميل — المرتجع خلال " + store.returnDays() + " يوم بالتيكيت، استبدال أو رصيد على العميل، مفيش كاش.",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
            }
        )
    }

    variantFor?.let { vi ->
        val sizes = vi.variants.map { it.size }.distinct()
        val colors = vi.variants.map { it.color }.distinct()
        val cell = vi.variants.firstOrNull { it.size == vSize && it.color == vColor }
        val cellPrice = if (cell != null && cell.price > 0) cell.price else vi.salePrice
        // الفاضل في الخانة = كمية الخانة ناقص اللي في السلة لنفس (مقاس + لون).
        // من غيره الكاشير بيقدر يزوّد نفس الخانة في السلة لحد ما تعدي الرصيد الحقيقي.
        fun cartIn(size: String, color: String): Int =
            cart.filter { it.itemId == vi.id && it.size == size && it.color == color }.sumOf { it.pieces }
        fun cellLeft(size: String, color: String): Int {
            val v = vi.variants.firstOrNull { it.size == size && it.color == color } ?: return 0
            return (v.qty - cartIn(size, color)).coerceAtLeast(0)
        }
        fun sizeLeft(sz: String): Int = colors.sumOf { c -> cellLeft(sz, c) }
        fun colorLeft(cl: String): Int = sizes.sumOf { s -> cellLeft(s, cl) }
        WideAlertDialog(width = 620,
            onDismissRequest = { variantFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "إضافة للفاتورة", onClick = {
                    val c = cell
                    val left = if (c == null) 0 else cellLeft(c.size, c.color)
                    if (c == null) toast("اختار المقاس واللون الأول")
                    else if (!vi.noStock && c.qty <= 0) toast("⚠️ «" + vi.name + " " + c.size + "/" + c.color + "» خلص من المخزون")
                    else if (!vi.noStock && left <= 0) toast("⚠️ مقاس " + c.size + " / " + c.color + " فاضل " + left + " بس — كله في السلة")
                    else {
                        val line = SaleLine(vi.id, vi.name, cellPrice, 1, 1, size = c.size, color = c.color, priceBefore = beforeOf(vi, cellPrice))
                        if (commitCart {
                                val ex = cart.indexOfFirst { it.lineKey == line.lineKey }
                                if (ex >= 0) cart[ex] = cart[ex].copy(qty = cart[ex].qty + 1) else cart.add(line)
                            }) variantFor = null
                    }
                }) { Text("إضافة", fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(onClick = { variantFor = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text(vi.name, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                    Text("اختار المقاس", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        sizes.forEach { sz ->
                            val left = sizeLeft(sz)
                            VCellChip(sz.ifBlank { "بدون" }, left, vSize == sz) { vSize = sz }
                        }
                    }
                    if (colors.size > 1) {
                        Text("اختار اللون", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            colors.forEach { cl ->
                                val left = colorLeft(cl)
                                VCellChip(cl.ifBlank { "بدون" }, left, vColor == cl) { vColor = cl }
                            }
                        }
                    }
                    val leftNow = if (cell == null) 0 else cellLeft(cell.size, cell.color)
                    val tail = when {
                        cell == null -> "اختار مقاس ولون عشان تشوف المتاح"
                        cell.qty <= 0 -> "⚠️ «" + cell.size + " / " + cell.color + "» خلص"
                        leftNow <= 0 -> "⚠️ «" + cell.size + " / " + cell.color + "» كله في السلة — مفيش فاضل"
                        else -> "فاضل من «" + cell.size + " / " + cell.color + "»: " + leftNow
                    }
                    Text(tail, color = if (cell != null && cell.qty <= 0) Pal.red else Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("سعر السطر: " + money(cellPrice) + " ج.م", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                }
            }
        )
    }

    serialFor?.let { si ->
        val mgr = if (serialPin.length >= 4) store.tryManagerPin(serialPin) else null
        fun addWithSerial(sn: String) {
            val line = SaleLine(si.id, si.name, priceOf(si), 1, 1, serials = if (sn.isBlank()) emptyList() else listOf(sn), serialOverride = sn.isBlank(), priceBefore = beforeOf(si, priceOf(si)))
            if (commitCart { cart.add(line) }) {
                if (sn.isNotBlank()) {
                    store.addSerialUnit(sn, si.id, si.name, "", "")?.let { toast(it) }
                    serialWarr.toIntOrNull()?.let { m -> if (m > 0) store.setSerialWarranty(sn, m)?.let { toast(it) } }
                }
                // قرار أمر ١: سعر التركيب سطر لوحده في الفاتورة، مش مدموج في سعر الجهاز.
                // السطر بياخد itemId فاضي عشان المخزون مايتخصمش مرتين (الخصم بيتجمع على itemId).
                if (si.installPrice > 0) cart.add(SaleLine("", "تركيب — " + si.name, si.installPrice, 1, 1, cost = 0.0))
                serialFor = null
            }
        }
        WideAlertDialog(width = 620,
            onDismissRequest = { serialFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "إضافة للفاتورة", onClick = {
                    val sn = serialTxt.trim()
                    if (sn.isBlank()) { serialTried = true; toast("السيريال مطلوب — البيع مقفول من غيره") }
                    else addWithSerial(sn)
                }) { Text("إضافة", fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(onClick = { serialFor = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("سيريال الجهاز", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                    Text(si.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("اقرا السيريال بالسكانر أو اكتبه — بيطبع على الفاتورة وبيتسجل في سجل السيريال.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    BigField(serialTxt, { v -> serialTxt = v.filter { c -> !c.isWhitespace() }; if (v.isNotBlank()) serialTried = false }, "سيريال الجهاز", Modifier.fillMaxWidth(), height = 58)
                    // الضمان: بيتحفظ على سجل السيريال فورًا (نفس شهور شاشة السيريالات)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        Text("ضمان (شهور)", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        BigField(serialWarr, { v -> serialWarr = v.filter { c -> c.isDigit() }.take(3) }, "0", Modifier.width(dp(150)), height = 54, keyboardNumbers = true)
                        Text(if ((serialWarr.toIntOrNull() ?: 0) <= 0) "من غير ضمان" else "بيتحسب من تاريخ البيع", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    if (serialTried) {
                        Spacer(Modifier.height(dp(4)))
                        Text("السيريال مطلوب. البيع مقفول من غيره — التعدية بكود موافقة المدير بس، وبتتسجل على الفاتورة.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(serialPin, { v -> serialPin = v.filter { c -> c.isDigit() }.take(4) }, "كود موافقة المدير (4 أرقام)", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                        if (mgr != null) {
                            Text("تمام، المدير ${mgr.name} وافق", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.height(dp(4)))
                            TextButton(tip = "عدّي بكود المدير", onClick = {
                                store.logException("سيريال ناقص", user.name, mgr.name, 0.0, priceOf(si), "بيع بدون سيريال: " + si.name, si.name)
                                addWithSerial("")
                            }) { Text("عدّي بكود المدير وأضف للفاتورة", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
                        } else if (serialPin.length >= 4) Text("الكود مش صح", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    }
                }
            }
        )
    }

    zeroPriceFor?.let { zi ->
        WideAlertDialog(
            width = 218,
            onDismissRequest = { zeroPriceFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "حفظ السعر وإضافة", onClick = {
                    val p = zeroPriceTxt.replace(",", "").toDoubleOrNull()
                    if (p == null || p <= 0) { toast("اكتب سعر البيع"); return@TextButton }
                    val fresh = store.db.items.firstOrNull { it.id == zi.id } ?: zi
                    val upd = fresh.copy(salePrice = p, needsCompletion = false)
                    store.upsertItem(upd); zeroPriceFor = null; add(upd)
                }) { Text("حفظ السعر وإضافة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { zeroPriceFor = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
            title = { Text(zi.name, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column {
                    Text("الصنف ده اتضاف من الموبايل ومالوش سعر لسه. اكتب سعر البيع هيتحفظ على الصنف.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    BigField(zeroPriceTxt, { zeroPriceTxt = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر البيع", Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
                }
            }
        )
    }
    looseFor?.let { li ->
        LooseWeightDialog(li, stockOf(li.id), onAdd = { q -> addMilli(li, q); looseFor = null }, onDismiss = { looseFor = null }, toast = toast)
    }
    sizeFor?.let { item -> SizePickDialog(item, onPick = { sz -> sizeFor = null; addSized(item, sz) }, onDismiss = { sizeFor = null }) }
    altFor?.let { base ->
        AlternativesDialog(base, store.alternativesInStock(base.id), onAdd = { alt ->
            altFor = null
            if (alt.loose) looseFor = alt else addMilli(alt, 1)
        }, onDismiss = { altFor = null })
    }
    if (showLow) {
        val lowItems = items.filter { it.low }
        WideAlertDialog(
            width = 218,
            onDismissRequest = { showLow = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "تمام", onClick = { showLow = false }) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text("أصناف قربت تخلص", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column {
                    lowItems.forEach { i ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                            Text("باقي ${i.stockText(stockOf(i.id))}", color = Pal.red, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text(i.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
        )
    }
    if (receiving) ReceiveGoodsDialog(store, user, onClose = { receiving = false }, toast = toast)
    Column(Modifier.fillMaxSize().padding(start = dp(16), end = dp(16), top = dp(8), bottom = dp(6)).onPreviewKeyEvent { e -> saleKey(e) }) {
        val lowCnt = items.count { it.low }
        if (user.role != "manager" || held.isNotEmpty() || lowCnt > 0) {
            ScreenHeader("البيع", "") {
                if (user.role != "manager") {
                    GhostBtn("استلام بضاعة", { receiving = true }, Modifier.width(dp(170)), height = 42)
                    Spacer(Modifier.width(dp(10)))
                }
                if (held.isNotEmpty()) {
                    Box(
                        Modifier.padding(end = dp(10)).clip(RoundedCornerShape(dp(12))).background(Pal.amberSoft)
                            .clickable { showHeld = true }.padding(horizontal = dp(16), vertical = dp(11))
                    ) {
                        Text("فواتير معلقة (${held.size})", color = Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
                if (lowCnt > 0) Pill("$lowCnt صنف قرب يخلص", Pal.red, Pal.redSoft, Modifier.clickable { showLow = true })
            }
            Spacer(Modifier.height(dp(6)))
        }

        // فوق ١٫١ الشاشة بترتب نفسها عمود واحد: البلاطات فوق والفاتورة تحت، وكل واحد بيتمرّر جوه نفسه
        val stacked = LocalScale.current > 1.1f
        val invoicePane: @Composable () -> Unit = {
            val panelShape = RoundedCornerShape(dp(18))
            androidx.compose.foundation.layout.BoxWithConstraints(
                Modifier.then(if (stacked) Modifier.fillMaxWidth() else Modifier.width(dp(470))).fillMaxHeight().clip(panelShape).background(Pal.white)
                    .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), panelShape).padding(dp(14))
            ) {
            // على الشاشات القصيرة الكتلة الثابتة تحت هي اللي تصغر، مش قايمة السطور
            val tight = maxHeight < dp(620)
            // ضيق جدًا (شاشة قصيرة + تكبير): الكتلة الثابتة تصغر أكتر عشان السلة ونص «الفاتورة فاضية» يفضل لهم مساحة
            val veryTight = maxHeight < dp(540)
            // سطر الإجماليات المضغوط بيتحط بس لو فيه مساحة فعلاً: على ٦٠٠×٩٠٠ الپانل بيبقى
            // قد محتواه بالظبط، والسطر الزيادة كان بيزق صف F3/F4/F8 بره الشاشة.
            val totalsLineFits = maxHeight >= dp(400)
            Column(Modifier.fillMaxSize()) {
                // كاميرات (cameras-01): أوامر النهاردة — شيب صغير في الهيدر، مش سطر جديد (قرار: ميكلفش بكسل عمودي)
                val dayOrders0 = if (cameraShop) {
                    val t0 = today()
                    store.workOrdersLive().filter { it.dueAt.take(10) == t0 || it.createdAt.take(10) == t0 }
                } else emptyList()
                // سطر واحد: العنوان والعدد والزرارين مع بعض، كل زرار على قد كلامه + تلميحه — مفيش قص ومفيش سطر زيادة
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الفاتورة", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.width(dp(6)))
                    Text("${cart.size} سطر", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, maxLines = 1)
                    if (dayOrders0.isNotEmpty()) {
                        Spacer(Modifier.width(dp(6)))
                        Box(
                            Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.amberSoft)
                                .clickable { camDayOpen = true }.padding(horizontal = dp(8), vertical = dp(3))
                        ) {
                            Text("· جدول اليوم ${dayOrders0.size}", color = Pal.amber, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (user.role == "manager" || user.canCustReturn) {
                        KeyBtn("إرجاع", "", { showReturn = true }, Modifier.widthIn(min = dp(76)), height = if (veryTight) 34 else 40)
                        Spacer(Modifier.width(dp(6)))
                    }
                    KeyBtn("حساب عميل", "", { showInquiry = true }, Modifier.widthIn(min = dp(150)), height = if (veryTight) 34 else 40)
                }
                Spacer(Modifier.height(dp(4)))
                HLine()
                // شريحة السعر: بتظهر بس لما فيه أصناف ليها سعر فني/مقاول متسجل
                // الشريحة بتتغير بالصلاحية بس: الكاشير بيبيع بسعر الزبون
                val projectTier = BusinessTypes.hasField(store.db.settings, "project")
                val hasTiers = (store.liveItems.any { it.techPrice > 0 || it.contractorPrice > 0 } || (projectTier && store.liveItems.any { it.projectPrice > 0 })) &&
                    (user.role == "manager" || user.allows("price.tier") || tier != "customer")
                if (hasTiers) {
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                        Text("السعر", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        Spacer(Modifier.width(dp(8)))
                        if (veryTight) {
                            // ٦٠٠ بكسل: شرايط السعر بشكل مضغوط عشان القايمة تاخد مساحتها
                            SaleChip("زبون", tier == "customer", { tier = "customer" })
                            Spacer(Modifier.width(dp(6)))
                            SaleChip("فني", tier == "tech", { tier = "tech" })
                            Spacer(Modifier.width(dp(6)))
                            SaleChip("مقاول", tier == "contractor", { tier = "contractor" })
                            if (projectTier) {
                                Spacer(Modifier.width(dp(6)))
                                SaleChip("مشروع", tier == "project", { tier = "project" })
                            }
                        } else {
                            Chip("زبون", tier == "customer", { tier = "customer" })
                            Spacer(Modifier.width(dp(6)))
                            Chip("فني", tier == "tech", { tier = "tech" })
                            Spacer(Modifier.width(dp(6)))
                            Chip("مقاول", tier == "contractor", { tier = "contractor" })
                            if (projectTier) {
                                Spacer(Modifier.width(dp(6)))
                                Chip("مشروع", tier == "project", { tier = "project" })
                            }
                        }
                    }
                }
                if (cart.isEmpty()) {
                    // الفاتورة الفاضية: مساحة مستقلة فوق الإجمالي. لو الارتفاع ضيق، السطرين يتجمعوا في سطر واحد بدل ما يتداخلوا مع صف المجموع
                    Box(Modifier.weight(1f, fill = false).heightIn(min = dp(if (veryTight) 66 else 40)).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            if (maxHeight < dp(62)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Text("الفاتورة فاضية", color = Pal.ink, fontSize = fs(if (veryTight) 18 else 22), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, softWrap = false)
                                    Spacer(Modifier.width(dp(10)))
                                    Text("دوس على صنف يتحط هنا", color = Pal.ink2, fontSize = fs(if (veryTight) 14 else 17), fontFamily = Body, maxLines = 1, softWrap = false)
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("الفاتورة فاضية", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                                    Spacer(Modifier.height(dp(4)))
                                    Text("دوس على صنف يتحط هنا", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, maxLines = 1)
                                }
                            }
                        }
                    }
                } else {
                    // سطور الفاتورة بتقف على حد السطر: مفيش سطر مقطوع في نصه عند آخر اللوحة
                    val invState = rememberLazyListState()
                    // مساحة تحت آخر سطر = باقي قسمة ارتفاع اللوحة على ارتفاع السطر، فآخر القائمة بتبان بسطور كاملة
                    val invDens = androidx.compose.ui.platform.LocalDensity.current
                    var invPadB by remember { mutableStateOf(28.dp) }
                    // ارتفاع اللوحة بيتقفل على عدد سطور كاملة: مفيش سطر نصّه مقطوع عند الإجماليات
                    var invH by remember { mutableStateOf<androidx.compose.ui.unit.Dp?>(null) }
                    LaunchedEffect(invState) {
                        snapshotFlow {
                            val li = invState.layoutInfo
                            Triple(li.visibleItemsInfo.firstOrNull()?.size ?: 0, li.viewportSize.height, invState.isScrollInProgress)
                        }.collect { (rh, vh, moving) ->
                            if (rh > 0 && vh > 0) {
                                with(invDens) { invPadB = (vh % rh).toDp() }
                                val rows = vh / rh
                                if (rows >= 1) with(invDens) { invH = (rows * rh - 1).toDp() }
                            }
                            if (!moving) {
                                val v = invState.layoutInfo.visibleItemsInfo.firstOrNull()
                                if (v != null && v.size > 0 && v.offset != 0) {
                                    if (v.offset > v.size / 2) invState.animateScrollToItem(v.index + 1) else invState.animateScrollToItem(v.index)
                                }
                            }
                        }
                    }
                    // الارتفاع بيتقفل على عدد سطور كاملة بعد أول قياس (السطر اللي تحت بيتشال كله بدل ما يتقطع)
                    // قايمة السلة بتاخد كل المساحة الفاضلة (flex) وبتتسكرول، والإجمالي وزر الدفع مثبتين تحت.
                    // قبل كده كان الارتفاع بيتقفل على أول قياس، فأول ما الشاشة تبقى قصيرة القايمة بتتحبس على سطر واحد.
                    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                    LazyCol(
                        Modifier.fillMaxSize(),
                        state = invState, padBottom = invPadB
                    ) {
                        // المفتاح لازم يكون فريد: سطور الخدمة (تركيب/تصليح/عقد) كلها itemId فاضي،
                        // فسطرين خدمة في نفس الفاتورة كانوا بيكسروا القايمة (Key already used) ويقفلوا الشاشة.
                        if (priceNotes.isNotEmpty()) item(key = "price-notes") {
                            PriceChangeCard(priceNotes.map { it.name + ": " + money(it.from) + " ← " + money(it.to) + " ج.م" }, onDismiss = { priceNotes = emptyList() })
                        }
                        itemsIndexed(cart.toList(), key = { i, l -> l.lineKey + "#" + i }) { _, line ->
                            val stp = if (line.scale > 1) 250 else 1
                            // على ٦٠٠ بكسل: السطر بيصغر شوية عشان يبانوا ٣ سطور كاملة قبل السكرول
                            val k = cartScale(cart.size) * (if (veryTight) 0.70f else 1f)
                            val qp = qtyParts(line.qty, line.scale, line.unitWord)
                            SaleLineRow(
                                line = line, scale = k, selected = selKey == line.lineKey,
                                onSelect = { selKey = if (selKey == line.lineKey) null else line.lineKey },
                                onPlus = {
                                    val i = cart.indexOfFirst { it.lineKey == line.lineKey }
                                    if (i >= 0 && canTake(cart[i].itemId, cart[i].name, inCart(line.itemId) + line.unit * stp)) cart[i] = cart[i].copy(qty = cart[i].qty + stp)
                                },
                                onMinus = {
                                    val i = cart.indexOfFirst { it.lineKey == line.lineKey }
                                    if (i >= 0) {
                                        if (cart[i].qty <= stp) { undoLine = cart[i]; undoIdx = i; cart.removeAt(i) }
                                        else cart[i] = cart[i].copy(qty = cart[i].qty - stp)
                                    }
                                },
                                onDelete = {
                                    val i = cart.indexOfFirst { it.lineKey == line.lineKey }
                                    if (i >= 0) { undoLine = cart[i]; undoIdx = i; cart.removeAt(i) }
                                },
                                nameSuffix = if (line.isPack) " (علبة)" else if (itemOf(line.itemId)?.hasPack == true) " (قطعة)" else "",
                                qtyText = qp.first + (if (qp.second.isNotEmpty()) " " + qp.second else ""),
                                unitWord = line.unitWord,
                                modsText = if (line.mods.isNotEmpty()) line.modsText else "",
                                offerShare = offerShares[line.lineKey] ?: 0.0,
                                onDiscount = if (store.canDiscount(user)) ({ discLineKey = line.lineKey }) else null
                            )
                            val it0 = itemOf(line.itemId)
                            if (!line.isPack && it0 != null && it0.hasPack && line.qty >= it0.perPack && it0.packSale * (line.qty / it0.perPack) < line.price * it0.perPack * (line.qty / it0.perPack) - 0.001) {
                                val packs = line.qty / it0.perPack
                                Box(
                                    Modifier.padding(start = dp(8), bottom = dp(8)).clip(RoundedCornerShape(dp(10))).background(Pal.amberSoft)
                                        .clickable { toPacks(line.itemId) }.padding(horizontal = dp(14), vertical = dp(9))
                                ) { Text("اعتبرها علبة؟ ${money(it0.packSale * packs)} (وفّر ${money(line.price * it0.perPack * packs - it0.packSale * packs)})", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
                            }
                            HLine()
                        }
                    }
                    }
                }
                undoLine?.let { ul ->
                    Row(
                        Modifier.fillMaxWidth().padding(top = dp(8)).clip(RoundedCornerShape(dp(14))).background(Pal.tealSoft)
                            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.teal), RoundedCornerShape(dp(14)))
                            .clickable {
                                val ex = cart.indexOfFirst { it.lineKey == ul.lineKey }
                                if (ex >= 0) cart[ex] = cart[ex].copy(qty = cart[ex].qty + ul.qty) else cart.add(undoIdx.coerceIn(0, cart.size), ul)
                                undoLine = null
                            }.padding(horizontal = dp(16), vertical = dp(12)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("اتشال: ${ul.name}", color = Pal.tealDeep, fontSize = fs(18), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("تراجع ↩", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
                // الإضافة السريعة جوه اللوحة — تحت السلة وفوق الإجمالي، بعيد عن البلاطات وشرايط الأقسام
                if (qaOpen) {
                    QuickAddBox(
                        name = qaName, barcode = qaBarcode, price = qaPrice,
                        onName = { qaName = it }, onBarcode = { qaBarcode = it }, onPrice = { qaPrice = it },
                        onSubmit = { quickAddSubmit() },
                        onCancel = { qaOpen = false }
                    )
                    Spacer(Modifier.height(dp(6)))
                }
                // فوق ١٫١: الإجمالي على زرار الدفع، والاختصارات (تعليق/خصم/مسح) في شاشة F1 —
                // عشان شريط الدفع يفضل ملزوق في القاع وثابت من غير ما يتقطع
                val payTiny = LocalScale.current > 1.1f
                if (!payTiny) {
                Spacer(Modifier.height(dp(if (tight) 2 else 4)))
                if (veryTight) {
                    // ٦٠٠ بكسل: السطور الكاملة بتتشال، وبيفضل سطر إجماليات مضغوط واحد لو فيه مساحة —
                    // الشاشة الواسعة كانت بتفضل فاضية والتفصيل كله متكدس على زرار الدفع.
                    if (totalsLineFits) CompactTotals(subtotal = total, discount = discountNow, service = svc, servicePct = svcPct,
                        tax = taxNow, total = total - discountNow + svc + taxAddNow)
                } else {
                    TotalsBlock(subtotal = total, discount = discountNow, total = total - discountNow + svc + taxAddNow, tax = taxNow, compact = tight, taxPct = store.db.settings.taxPct, service = svc, servicePct = svcPct)
                }
                Spacer(Modifier.height(dp(if (tight) 3 else 6)))
                }
                PayTotalBtn(total - discountNow + svc + taxAddNow, cart.isNotEmpty(), tight, veryTight,
                    taxNote = (if (taxNow > 0.004) "شامل ضريبة" + (if (store.db.settings.taxPct > 0.004) " " + pos.data.plainNum(store.db.settings.taxPct) + "%" else "") + " · ${money(taxNow)} ج.م" else "") +
                        // رسوم الخدمة ظاهرة على زرار الدفع كمان: في الشاشات القصيرة سطور الإجماليات بتتشال،
                        // والرقم لو ظهر بالخدمة من غير ما حد يشوفها = مبلغ مخفي على العميل
                        (if (svc > 0.004) (if (taxNow > 0.004) " · " else "") + "خدمة " + pos.data.plainNum(svcPct) + "% · ${money(svc)} ج.م" else "")) {
                    if (pendingSaleId > 0L) toast("فيه فاتورة مش محفوظة — دوس «حاول تاني» في الشريط الأحمر الأول")
                    else if (cart.isNotEmpty()) {
                        when {
                            store.ageGateRequired() && !ageOk -> ageAsk = true
                            store.stockSaleProblem(cart.toList()) != null && !stockOk -> stockAsk = true
                            else -> showPay = true
                        }
                    }
                }
                Spacer(Modifier.height(dp(if (tight) 4 else 8)))
                if (!payTiny) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    KeyBtn("تعليق", "F3", {
                        if (cart.isNotEmpty()) { holdName = ""; holdOpen = true }
                    }, Modifier.weight(1f), enabled = cart.isNotEmpty(), height = if (veryTight) 32 else if (tight) 38 else 46)
                    if (store.canDiscount(user)) KeyBtn("خصم", "F4", { if (cart.isNotEmpty()) showDiscount = true }, Modifier.weight(1f), enabled = cart.isNotEmpty(), height = if (veryTight) 32 else if (tight) 38 else 46)
                    KeyBtn("مسح", "F8", { confirmClear = true }, Modifier.weight(1f), enabled = cart.isNotEmpty(), height = if (veryTight) 34 else if (tight) 40 else 50, danger = true)
                    KeyBtn("خلطة", "", { mixOpen = true }, Modifier.weight(1f), height = if (veryTight) 32 else if (tight) 38 else 46)
                }
                Spacer(Modifier.height(dp(6)))
                if (!veryTight) Box(Modifier.fillMaxWidth().clickable { showShortcuts = true }, contentAlignment = Alignment.Center) {
                    if (!veryTight) Text(if (LocalScale.current > 1.1f) "F1" else "اختصارات الكيبورد (F1)", color = Pal.ink2, fontSize = fs(if (tight) 12 else 14), fontFamily = Body, maxLines = 1, softWrap = false)
                }
            }
            }
        }
        val tilesPane: @Composable () -> Unit = {
            Column(Modifier.fillMaxSize().padding(bottom = dp(8))) {
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val narrowField = maxWidth < dp(560)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        BigField(
                            query, { query = it },
                            // الخانة ضاقت (عرض سعر جنب الطابعة): النص بيقصر بدل ما يتقص بنقط
                            if (!cameraShop) (if (narrowField) "ابحث أو اقرأ الباركود" else "ابحث أو اقرأ الباركود")
                            else if (camTab == "serial") (if (narrowField) "امسح السيريال" else "امسح سيريال الكاميرا أو اكتب الموديل")
                            else if (camTab == "model") (if (narrowField) "بالموديل" else "ابحث بالموديل أو الاسم")
                            else (if (narrowField) "أصناف الباقة" else "ابحث في أصناف الباقة"),
                            Modifier.weight(1f), height = if (LocalScale.current > 1.1f) 64 else if (narrowField) 72 else 90, onEnter = { scanEnter() }, focusRequester = searchFocus, textSize = 23,
                            leading = if (superMode && !narrowField) { { BarcodeGlyph(Pal.accent, 38) } } else null,
                            shape = cutShape(dp(26), dp(14), CutAt.BottomLeft),
                            onFocus = { f -> searchFocused = f; if (f) kbIdx = -1 },
                            phSize = if (narrowField) 15 else 0
                        )
                        Spacer(Modifier.width(dp(10)))
                        // قرار الوالد: شريط أدوات رأسي ضيق على الشمال — «عرض سعر» فوق «الطباعة»،
                        // والبحث بياخد باقي عرض العمود. الاتنين مخرجات ورق فمكانهم مع بعض.
                        val toolH = if (narrowField) dp(33) else dp(42)
                        Column(Modifier.width(dp(86)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                            PaperBtn("عرض سعر", toolH, cart.isNotEmpty()) {
                                if (cart.isNotEmpty()) {
                                    val st0 = store.db.settings
                                    val q = store.quoteFromCart(cart.toList(), by = user)
                                    if (q == null) toast("السلة فاضية") else {
                                        val img = pos.print.QuotePrint.sheet(q, st0.shopName, pos.data.nowStamp(), camTab == "project")
                                        val err = pos.print.Printers.print(img, st0)
                                        toast(if (err == null) "عرض سعر رقم ${q.no} — اتعمل واتطبع (الفاتورة زي ما هي)" else "عرض سعر رقم ${q.no} اتعمل — الطباعة: $err")
                                    }
                                }
                            }
                            PaperBtn("الطباعة", toolH, true) { showPrinter = true }
                        }
                    }
                    }
                    Spacer(Modifier.height(dp(12)))
                    if (query.isBlank() && items.isEmpty()) {
                        // قرار الوالد: الشاشة الفاضية تعرض **نفس الهيكل** — شريط الأقسام موجود،
                        // والرسالة بتاخد مكان البلاطات مش مكان الشاشة. قبل كده كانت الشاشة كلها
                        // بتتبدّل برسالة، والمستخدم كان بيقراها «الخانات ناقصة» بدل «مفيش أصناف».
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            SaleChip("الأكثر مبيعًا", true, {}, wide = false, nav = false)
                            SaleChip("الكل", false, {}, wide = false, nav = false)
                        }
                        Spacer(Modifier.height(dp(10)))
                        Box(
                            Modifier.weight(1f).fillMaxWidth()
                                .clip(RoundedCornerShape(dp(14)))
                                .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14))),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("لسه مفيش أصناف", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                                Spacer(Modifier.height(dp(6)))
                                Text(if (user.role == "manager") "روح على المخزون واضغط «+ صنف جديد» وابدأ سجّل أصنافك." else "المدير هيضيف الأصناف من شاشة المخزون.",
                                    color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                                val other = store.itemsOfOtherTypes()
                                if (other > 0) {
                                    Spacer(Modifier.height(dp(10)))
                                    Text("فيه $other صنف تبع نوع نشاط تاني، مش بيظهروا في البيع هنا. موجودين في المخزون.",
                                        color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                }
                            }
                        }
                    } else if (query.isBlank()) {
                        val groupsShown = store.allGroups.filter { g -> items.any { it.group == g } }
                        val loose = items.filter { it.loose }.sortedBy { it.name }
                        // الشرايط بتتزحلق: تلاشي عند الطرف عشان يبان إن فيه باقي، مش كلمة مقطوعة
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val allOn = tab == "__all"
                            // قرار الـpeer: «الكل» شيب مثبّت، وباقي الشرايط بأسمائها الكاملة (من غير اختصار)
                            val groupScroller: List<Triple<String, Boolean, () -> Unit>> = buildList {
                                if ((superMode || store.db.settings.looseItems) && loose.isNotEmpty())
                                    add(Triple("بالوزن", tab == "__loose", { tab = if (tab == "__loose") "" else "__loose" }))
                                add(Triple("الأكثر مبيعًا", tab == "", { tab = "" }))
                                groupsShown.forEach { g -> add(Triple(g, tab == g, { tab = g })) }
                            }
                            // نشاط الكاميرات: التابات التلاتة بتحل مكان شرايط المجموعات في نفس السطر — مفيش سطر زيادة،
                            // فالقايمة بتفضل شايفة ٣ صفوف كاملة على ٩٠٠×٦٠٠. وباقي الأزرار جوه «المزيد ›».
                            // (الاتنين: الشبكة بتقرا chips، والصف اللي بيتزحلق بيقرا scroller — فالتابات لازم تحل مكانهم هما الاتنين)
                            val camChips: List<Triple<String, Boolean, () -> Unit>> = listOf(
                                Triple("بالسيريال", camTab == "serial", { camTab = "serial"; tier = "customer" }),
                                Triple("بالموديل", camTab == "model", { camTab = "model"; tier = "customer" }),
                                Triple("باقة مشروع", camTab == "project", { camTab = "project"; tier = "project" }),
                                Triple("المزيد ›", false, { camMore = true })
                            )
                            val scroller: List<Triple<String, Boolean, () -> Unit>> = if (cameraShop) camChips else groupScroller
                            val chips: List<Triple<String, Boolean, () -> Unit>> =
                                if (cameraShop) camChips
                                else groupScroller + Triple("كل المجموعات", allOn, { tab = "__all" })
                            // قرار الوالد النهائي: شبكة ٢×٤ = ٨ خانات بالظبط، وعرض ثابت وقسمة متساوية.
                            // أكتر من ٨: الخانة التامنة «المزيد ›» تنقل لصفحة تانية، وأول خانة فيها «‹ السابق».
                            // الزرار جزء من الشبكة بشكل ولون مختلفين عن شريحة القسم. مفيش قطع نص ومفيش أسهم عايمة.
                            var chipPage by rememberSaveable(chips.size) { mutableStateOf(0) }
                            val pageCount = if (chips.size <= 8) 1 else ((chips.size - 7) + 6) / 7 + 1
                            val cur = chipPage.coerceIn(0, pageCount - 1)
                            // زرار التنقل في نفس الخانة في الصفحتين (الخانة التامنة) — الإيد تروح لنفس النقطة
                            val content = when {
                                pageCount == 1 -> chips
                                cur == 0 -> chips.take(7)
                                else -> chips.drop(7 + (cur - 1) * 7).take(7)
                            }
                            val slots = ArrayList<Pair<Triple<String, Boolean, () -> Unit>, Boolean>?>(8)
                            content.forEach { slots.add(it to false) }
                            if (pageCount > 1) {
                                while (slots.size < 7) slots.add(null)
                                slots.add(
                                    Triple(if (cur == 0) "المزيد ›" else "‹ السابق", false, { chipPage = if (cur == 0) cur + 1 else cur - 1 }) to true
                                )
                            }
                            // الشبكة ٢×٤ لحد ما أربع أعمدة تشيل اسم القسم. فوق كده: صف واحد بيتزحلق بعرض طبيعي،
                            // فمفيش كلمة تتقسم، والجزء الباين من الشريحة اللي بعدها بيقول إن فيه باقي
                            val sc = LocalScale.current
                            val longestChip = chips.maxOfOrNull { it.first.length } ?: 0
                            val gridFits = (maxWidth.value / 4f) >= (longestChip * 15f * sc * 0.55f + 18f * sc)
                            // الكاميرات: التابات بعرضها الطبيعي في سطر واحد بيتزحلق — مش شبكة ٤ خانات
                            // (اللي كانت بتكسر «باقة مشروع» على سطرين) ومش نافذة الأقسام (اللي بتثبّت «الكل»).
                            if (cameraShop) {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                    chips.forEach { c -> SaleChip(c.first, c.second, c.third, wide = false, nav = false) }
                                }
                            } else if (!gridFits) {
                                // قرار الـpeer: «الكل» شيب مثبّت بعرضه الطبيعي (مش نسبة من العمود) واسمه الكامل
                                // في التلميح، وباقي الشرايط بأسمائها الكاملة. النافذة بتتحرك **شرايح كاملة بس**
                                // والسهم المستقل بيبان لما يبقى فيه باقي في الاتجاه ده — فمفيش شريحة ولا كلمة
                                // بتتقطع عند الحافة (مفيش تلاشي بيعتمد على العرض).
                                val den = androidx.compose.ui.platform.LocalDensity.current
                                val meas = androidx.compose.ui.text.rememberTextMeasurer()
                                val chipStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = fs(17), lineHeight = fs(17)
                                )
                                val padPx = with(den) { dp(18).toPx() }
                                fun chipPx(t: String): Float = meas.measure(
                                    androidx.compose.ui.text.AnnotatedString(t), style = chipStyle, maxLines = 1, softWrap = false
                                ).size.width + padPx * 2f
                                val gapPx = with(den) { dp(8).toPx() }
                                val arrowPx = with(den) { dp(34).toPx() }
                                val availPx = with(den) { maxWidth.toPx() } - chipPx("الكل") - with(den) { dp(21.5f).toPx() }
                                var start by remember { mutableStateOf(0) }
                                val selIdx = scroller.indexOfFirst { it.second }
                                fun fit(avail: Float, from: Int): Int {
                                    var used = 0f; var k = 0
                                    for (i in from until scroller.size) {
                                        val w = chipPx(scroller[i].first)
                                        val need = if (k == 0) w else used + gapPx + w
                                        if (k > 0 && need > avail) break
                                        used = need; k++
                                    }
                                    return k
                                }
                                val st = start.coerceIn(0, (scroller.size - 1).coerceAtLeast(0))
                                // نافذة من شرايح كاملة: الشريحة الأعرض من النافذة بتاخد عرض النافذة وبتلف
                                // على سطرين بكامل اسمها — مفيش قص كلمة ومفيش تصغير خط.
                                fun buildWin(avail: Float, from: Int): Pair<MutableList<Pair<Triple<String, Boolean, () -> Unit>, Float>>, Float> {
                                    val out = ArrayList<Pair<Triple<String, Boolean, () -> Unit>, Float>>()
                                    var used = 0f; var i = from
                                    while (i < scroller.size) {
                                        val w = chipPx(scroller[i].first)
                                        val eff = if (w > avail) avail else w
                                        val need = if (out.isEmpty()) eff else used + gapPx + eff
                                        if (out.isNotEmpty() && need > avail) break
                                        out.add(scroller[i] to eff); used = need; i++
                                    }
                                    return out to used
                                }
                                var reserve = if (st > 0) arrowPx + gapPx else 0f
                                var win = buildWin(availPx - reserve, st)
                                if (st + win.first.size < scroller.size) { reserve += arrowPx + gapPx; win = buildWin(availPx - reserve, st) }
                                val k = win.first.size.coerceAtLeast(1)
                                // الشريحة المختارة تتدخل مجال الرؤية أوتوماتيك لو كانت بره النافذة
                                LaunchedEffect(selIdx) {
                                    if (selIdx >= 0 && (selIdx < st || selIdx >= st + k)) start = selIdx
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Tip("كل المجموعات") { SaleChip("الكل", allOn, { tab = "__all" }, wide = false, nav = false) }
                                    Spacer(Modifier.width(dp(10)))
                                    Box(Modifier.width(dp(1.5f)).height(dp(30)).background(Pal.hair))
                                    Spacer(Modifier.width(dp(10)))
                                    if (st > 0) ChipArrow(true, Modifier.padding(end = dp(8))) { start = (st - k).coerceAtLeast(0) }
                                    Box(Modifier.width(with(den) { (win.second + 1f).toDp() }).clipToBounds()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                            win.first.forEach { (c, w) ->
                                                if (w < chipPx(c.first) - 0.5f) {
                                                    Box(Modifier.width(with(den) { w.toDp() })) {
                                                        SaleChip(c.first, c.second, c.third, wide = true, nav = false)
                                                    }
                                                } else SaleChip(c.first, c.second, c.third, wide = false, nav = false)
                                            }
                                        }
                                    }
                                    if (st + k < scroller.size) ChipArrow(false, Modifier.padding(start = dp(8))) { start = (st + k).coerceAtMost(scroller.size - 1) }
                                    Spacer(Modifier.weight(1f))
                                }
                            } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                                slots.chunked(4).forEach { r ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                        r.forEach { s ->
                                            Box(Modifier.weight(1f)) {
                                                if (s != null) SaleChip(s.first.first, s.first.second, s.first.third, wide = true, nav = s.second)
                                            }
                                        }
                                        repeat(4 - r.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(dp(12)))
                        val todayStr = today()
                        val todayInvs = store.db.invoices.filter { it.status == "sale" && it.ts.startsWith(todayStr) }
                        val todayInvoices = todayInvs.size
                        val todayTotal = todayInvs.sumOf { it.total }
                        val recentSold: List<Item> = remember(todayInvs.size, items) {
                            todayInvs.asReversed().flatMap { inv -> inv.lines.map { it.itemId } }.distinct()
                                .mapNotNull { id -> items.firstOrNull { it.id == id } }.take(8)
                        }
                        val gridRaw: List<Item> = when {
                            tab == "__loose" -> loose
                            tab == "__all" -> items.sortedBy { it.name }
                            tab.isEmpty() -> quick
                            else -> items.filter { it.group == tab }.sortedByDescending { it.soldCount }
                        }
                        // ترتيب الكروت بيتجمّد طول الوردية: الكارت مايتنطش من تحت صباع الكاشير بعد كل فاتورة.
                        // الترتيب بيتحدّث بس لما الكاشير يغيّر المجموعة (أو يفتح البرنامج من جديد) — مش بعد كل بيع.
                        val frozenOrder = remember(tab, query) { gridRaw.map { it.id } }
                        val grid: List<Item> = if (frozenOrder.isEmpty()) gridRaw else {
                            val pos = frozenOrder.withIndex().associate { it.value to it.index }
                            gridRaw.sortedBy { pos[it.id] ?: Int.MAX_VALUE }
                        }
                        // كثافة الشبكة: أصناف قليلة = عمودين وكروت أعرض (هدف أسهل للكاشير) بحد أقصى 200dp عشان تفضل كثيفة،
                        // وأصناف كتير = ٣ أعمدة بارتفاع 138. الفراغ اللي يفضل تحت بيتحول لشريط «آخر ما اتباع النهاردة» مش لفراغ.
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            // عدد الأعمدة من عرض الشبكة الحقيقي وأقل عرض بلاطة مقبول (مش رقم ثابت)
                            val minTile = 170.dp
                            val fitCols = (maxWidth / minTile).toInt().coerceAtLeast(1)
                            // سقف الأعمدة ٦: على ١٩٢٠ الشبكة بتاخد ٦ أعمدة بمربعات أكبر
                            // بدل ٤ بلاطات عريضة. على ٩٠٠ العرض بيدي عمودين، فالرقم ده مابيغيّرش حاجة هناك.
                            val cols = if (grid.size <= 6) minOf(fitCols, 2) else fitCols.coerceIn(1, 6)
                            val gap = 10
                            val avail = maxHeight.value
                            // عدد الصفوف الكاملة اللي بتدخل في الإطار بارتفاع كثيف (138)، وبعدها بنحسب ارتفاع الكارت
                            // بحيث الصفوف تملأ الإطار بالظبط: مفيش صف مقطوع تحت ومفيش فراغ زيادة.
                            val minH = 138
                            // الهامش تحت = المسافة بين الصفوف بالظبط: الصف اللي بعده بيبدأ عند حرف الشاشة، فمافيش كارت مقطوع
                            val reserve = 10f
                            // مفيش حد أدنى بيزق الشبكة تحت الشاشة: الارتفاع المتاح هو اللي يحكم
                            // على الشاشة الكبيرة بنسيب ~١٨ بكسل تحت آخر صف: قبل كده الصف الرابع كان
                            // بيلزق في حرف الشاشة ويبان مقصوص. على ٩٠٠ المساحة صغيرة فمفيش زيادة.
                            val bottomGap = if (avail > 500f) 18f else 0f
                            val usable = (avail - reserve - bottomGap).coerceAtLeast(60f)
                            val fitCount = (((usable + gap) / (minH + gap)).toInt()).coerceAtLeast(1)
                            // تاب «الأكثر مبيعًا» كان بيقف عند ٨ أصناف، فعلى شاشة عريضة كان بيسيب باقي
                            // الشبكة فاضية. لما الأعمدة تبقى ٦ أو أكتر بناخد اللي يملأ الشاشة (وأكتر شوية للسكرول).
                            val shown: List<Item> = if (tab.isEmpty() && cols >= 5)
                                quickAll.take((cols * fitCount * 2).coerceAtLeast(8)) else grid
                            val rows = shown.chunked(cols)
                            val cardH: Int
                            val leftH: Int
                            if (rows.size <= fitCount) {
                                cardH = ((usable - gap * (rows.size - 1)) / rows.size.coerceAtLeast(1)).toInt().coerceIn(64, 190)
                                leftH = (usable - (rows.size * cardH + gap * (rows.size - 1).coerceAtLeast(0)) - gap).toInt()
                            } else {
                                cardH = ((usable - gap * (fitCount - 1)) / fitCount).toInt().coerceIn(64, 190)
                                leftH = 0
                            }
                            // ارتفاع الشبكة = صفوف كاملة بس، عشان مايبانش كارت مقطوع عند حرف الشاشة
                            val rowStep = cardH + gap
                            val gridH = minOf(avail.toInt(), rows.size.coerceAtMost(fitCount.coerceAtLeast(1)) * rowStep)
                            val gridState = rememberLazyListState()
                            // شبكة الكيبورد: نفس البلاطات اللي على الشاشة بالظبط
                            LaunchedEffect(shown, cols) { kbGrid = shown; kbCols = cols; if (kbIdx > shown.size - 1) kbIdx = -1 }
                            LaunchedEffect(kbIdx) { if (kbIdx >= 0 && cols > 0) gridState.animateScrollToItem((kbIdx / cols).coerceAtLeast(0)) }
                            // ممنوع الشبكة تتحرك لوحدها (قرار أمر ١٨/١٢): شالنا سناب الصفوف اللي كان
                            // بيعمل animateScrollToItem بعد كل سكرول — كان بيتنازع مع نفسه فبيفضل يزحف
                            // ثواني بعد ما إيد المستخدم بتشيل. الارتفاع محسوب صفوف كاملة، فمفيش نص بلاطة.
                            // الرجوع لأول الشبكة عند تغيير التاب أو بداية بحث جديد بس (فعل من المستخدم).
                            var prevQ by remember { mutableStateOf("") }
                            LaunchedEffect(tab, query) {
                                if (tab != "" || (prevQ.isEmpty() && query.isNotEmpty())) gridState.scrollToItem(0)
                                prevQ = query
                            }
                            LazyCol(Modifier.fillMaxWidth().height(dp(gridH)).focusRequester(tilesFocus).focusable(), state = gridState) {
                                rows.forEachIndexed { ri, row ->
                                    item(key = "row$ri") {
                                        Row(
                                            // ارتفاع الصف = أطول بلاطة فيه، فالصف بيفضل مستوي مهما اختلف طول الاسم/المواصفات
                                            Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max).padding(bottom = dp(gap)),
                                            horizontalArrangement = Arrangement.spacedBy(dp(10))
                                        ) {
                                            row.forEachIndexed { ci, it0 ->
                                                ProductCard(it0, Modifier.weight(1f).fillMaxHeight(), selected = ri * cols + ci == kbIdx, heightDp = cardH, spread = cols >= 5) { u -> add(it0, u) }
                                            }
                                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                                item {
                                    Column(Modifier.fillMaxWidth()) {
                                        if (shown.isEmpty()) Text("مفيش أصناف في المجموعة دي", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                                        if (leftH >= 110 && recentSold.isNotEmpty()) {
                                            LastSoldStrip(recentSold, todayInvoices, todayTotal, Modifier.fillMaxWidth().height(dp(leftH))) { it -> add(it, 1) }
                                        }
                                        Spacer(Modifier.height(dp(6)))
                                    }
                                }
                            }
                        }
                    } else {
                        // التابات تفضل ظاهرة في حالة البحث كمان — الكاشير لازم يرجع لتاب تاني من غير ما يمسح الخانة
                        if (cameraShop) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                listOf(
                                    Triple("بالسيريال", camTab == "serial", { camTab = "serial"; tier = "customer" }),
                                    Triple("بالموديل", camTab == "model", { camTab = "model"; tier = "customer" }),
                                    Triple("باقة مشروع", camTab == "project", { camTab = "project"; tier = "project" })
                                ).forEach { s0 -> Box(Modifier.weight(1f)) { SaleChip(s0.first, s0.second, s0.third, wide = true, nav = false) } }
                            }
                            Spacer(Modifier.height(dp(10)))
                        }
                        Text("نتايج البحث", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(10)))
                        if (results.isEmpty()) {
                            // مفيش نتيجة بحث: مابنسبش العمود فاضي — بنحط اللي بيتباع فعلًا (آخر ما اتباع + الأكثر مبيعًا)
                            val todayStr2 = today()
                            val recent = remember(todayStr2, items) {
                                store.db.invoices.filter { it.status == "sale" && it.ts.startsWith(todayStr2) }.asReversed()
                                    .flatMap { inv -> inv.lines.map { it.itemId } }.distinct()
                                    .mapNotNull { id -> items.firstOrNull { it.id == id } }.take(9)
                            }
                            val movers = remember(items) { items.sortedByDescending { it.soldCount }.take(9) }
                            QuickPickPanel(
                                if (items.isEmpty()) "لسه مفيش أصناف. المدير يضيفها من شاشة المخزون." else "مفيش صنف بالاسم ده. تقدر تضيفه من شاشة المخزون.",
                                recent, movers, Modifier.weight(1f).fillMaxWidth()
                            ) { it -> add(it, 1) }
                        } else {
                            val invState = rememberLazyListState()
                        // نفس القاعدة: قايمة نتايج البحث مابتتحركش لوحدها، مفيش سناب تلقائي
                        LazyCol(Modifier.weight(1f).fillMaxWidth(), state = invState) {
                                items(results, key = { it.id }) { item ->
                                    ResultRow(item) { u -> add(item, u) }
                                }
                            }
                        }
                    }
                }
        }
        if (stacked) Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
            Box(Modifier.weight(0.62f).fillMaxWidth()) { tilesPane() }
            Box(Modifier.weight(0.38f).fillMaxWidth()) { invoicePane() }
        } else Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
            invoicePane()
            Spacer(Modifier.width(dp(2)))
            tilesPane()
        }
    }
    if (showShortcuts) ShortcutsDialog(onDismiss = { showShortcuts = false })

    if (showPrinter) PrinterDialog(store) { showPrinter = false }

    if (mixOpen) MixDialog(store, onClose = { mixOpen = false }, onAdd = { line ->
        cart.add(line)
        mixOpen = false
        toast("اتضافت الخلطة — " + line.name)
    })

    if (showDiscount) {
        val linesNow = cart.toList()
        val matched = store.matchingOffers(linesNow)
        WideAlertDialog(
            width = 628,
            onDismissRequest = { showDiscount = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "تمام", onClick = { showDiscount = false }) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text("الخصم على الفاتورة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(580))) {
                    if (matched.isEmpty()) {
                        Text("مفيش عرض منطبق على الفاتورة دي. الخصومات بتيجي من العروض اللي في شاشة «العروض»، وبتتطبق لوحدها.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    } else {
                        matched.forEach { o ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                                Text(o.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                Text("− ${money(store.discountFor(o, linesNow))} ج.م", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                            }
                            HLine()
                        }
                        Spacer(Modifier.height(dp(10)))
                        Text(
                            if (discountOff) "الخصم متشال من الفاتورة دي."
                            else "أكبر خصم بيتطبق لوحده: − ${money(discountNow)} ج.م على الفاتورة.",
                            color = if (discountOff) Pal.red else Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body
                        )
                        if (user.role == "manager") {
                            Spacer(Modifier.height(dp(12)))
                            KeyBtn(if (discountOff) "رجّع الخصم" else "شيل الخصم من الفاتورة دي", "", { discountOff = !discountOff }, Modifier.fillMaxWidth(), height = 54)
                        } else {
                            Spacer(Modifier.height(dp(10)))
                            Text("شيل الخصم أو رجّعه للمدير بس.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        }
                    }
                }
            }
        )
    }

    if (confirmClear) {
        WideAlertDialog(
            width = 508,
            onDismissRequest = { confirmClear = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "امسح", onClick = { cart.clear(); confirmClear = false }) { Text("امسح الفاتورة", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { confirmClear = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح الفاتورة؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("الفاتورة فيها ${cart.sumOf { if (it.scale > 1) 1 else it.qty }} صنف بإجمالي ${money(total)} ج.م. المسح بيشيلهم كلهم.", fontSize = fs(17), fontFamily = Body) }
        )
    }

    if (stockAsk) {
        var pin by remember { mutableStateOf("") }
        var why by remember { mutableStateOf("") }
        WideAlertDialog(
            width = 560,
            onDismissRequest = { stockAsk = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "الموافقة والبيع", onClick = {
                    val e = store.managerGate(pin)
                    val mgr = store.userByCode(pin)
                    when {
                        e != null -> toast(e)
                        why.trim().length < 4 -> toast("اكتب سبب البيع بمخزون ناقص (٤ حروف على الأقل)")
                        else -> {
                            stockOk = true; stockBy = mgr?.name ?: ""; stockReason = why.trim()
                            stockAsk = false; showPay = true
                        }
                    }
                }) { Text("الموافقة والبيع", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { stockAsk = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("المخزون مش كفاية", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column {
                    Text(store.minCutProblem(cart.toList()) ?: store.stockSaleProblem(cart.toList()) ?: "", color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    Text("البيع بمخزون ناقص محتاج كود مدير وسبب مكتوب، والاتنين بيتسجلوا على الفاتورة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(8) }, "كود المدير", Modifier.fillMaxWidth(), height = 50, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(8)))
                    BigField(why, { v -> why = v.take(120) }, "سبب البيع بمخزون ناقص", Modifier.fillMaxWidth(), height = 50)
                }
            }
        )
    }

    if (ageAsk) {
        WideAlertDialog(
            width = 508,
            onDismissRequest = { ageAsk = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "العميل ١٨ سنة أو أكتر", onClick = { ageOk = true; ageAsk = false; showPay = true }) { Text("العميل ١٨ سنة أو أكتر", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { ageAsk = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("تأكيد السن مطلوب", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("البيع في الفيب ١٨ سنة وطالع. أكّد إن العميل ١٨ سنة أو أكتر قبل ما تكمّل الفاتورة. مفيش بيع من غير التأكيد ده.", fontSize = fs(17), fontFamily = Body) }
        )
    }

    // الحفظ نجح بعد ما فشل: دلوقتي بس نفضّي السلة ونطبع — البيعة بقت على القرص فعلًا
    LaunchedEffect(store.saveError, pendingSaleId) {
        val id = pendingSaleId
        if (id > 0L && store.saveError.isEmpty() && store.db.invoices.any { it.id == id && it.status == "sale" }) {
            pendingSaleId = 0L
            TableState.finishSale(store)
            cart.clear()
            autoPrintReceipt(store, id, toast)
            toast("تمت الفاتورة ${ltr("#$id")} — اتحفظت على الجهاز")
        }
    }
    if (shiftAsk) {
        // «رجوع» بيقفل النافذة ويرجع للسلة زي ما هي — العملية اتلغت، والشرط لسه شغال
        if (store.openShiftOf(user) == null) StartShiftDialog(store, user, toast = { toast(it) }, onBack = { shiftAsk = false })
        else LaunchedEffect(Unit) { shiftAsk = false }
    }
    if (showPay) {
        PayDialog(store, total, cart.toList(), user.role == "manager", svc, svcPct, discountOff = discountOff,
            chequeOk = (user.role == "manager" || user.allows("cheque")) && store.isMethodOn(Pay.CHEQUE), onDismiss = { showPay = false }, onConfirm = { received, offer, method, commission, customerId, overrideBy, dv, owed, keep, keepKind ->
            // الوردية إجبارية: مفيش بيعة على درج مقفول — بنقفل الدفع وبنفتحله نافذة الوردية
            if (store.saleShiftProblem() != null) {
                showPay = false
                shiftAsk = true
                return@PayDialog
            }
            // رصيد على العميل محتاج عميل معروف، وإلا الفكة تتسجل معلّقة — مفيش مبلغ يضيع
            if (keep > 0.004 && keepKind == "credit" && customerId.isBlank()) {
                toast("اختار العميل اللي هيتسجل باسمه الرصيد، أو خلّي الباقي معلّق على المحل.")
                return@PayDialog
            }
            // سطر الخلطة معرّفه mix:… ومفيش له صنف/رصيد — التحقق من رصيد المكوّنات بيحصل جوه store.sell
            val over = cart.firstOrNull { it.mix == null && stockOf(it.itemId) < inCart(it.itemId) }
            if (over != null) {
                showPay = false
                toast("⚠️ المتاح من «${over.name}» ${(itemOf(over.itemId)?.stockText(stockOf(over.itemId).coerceAtLeast(0))) ?: ""} بس، عدّل الكمية")
                return@PayDialog
            }
            val linesNow = cart.toList()
            val discount = store.discountFor(offer, linesNow)
            val finalTotal = total - discount + svc + store.taxAdd(linesNow, discount, svc)
            // الشيك: الفاتورة بتبقى آجل على العميل (الرصيد ماينقصش غير عند التحصيل)، وبعدها بنسجل الشيك
            val chequeSale = method == "cheque"
            val sellMethod = if (chequeSale) Pay.CREDIT else method
            val sellOwed = if (chequeSale) finalTotal else owed
            val id = store.sell(cart.toList(), seller = user, offer = offer, method = sellMethod, paid = if (chequeSale) 0.0 else received, commission = commission, customerId = customerId, overrideBy = overrideBy, ageCheckedBy = if (ageOk) user.name else "", stockOverrideBy = if (stockOk) stockBy else "", stockOverrideReason = if (stockOk) stockReason else "",
                delivery = dv.on, deliveryFee = dv.fee, deliveryPhone = dv.phone, deliveryName = dv.name, owed = sellOwed, balanceUsed = dv.bal, service = svc, table = TableState.active, source = if (pos.data.BusinessTypes.hasTables(store.db.settings)) OrderSource.forTable(TableState.active) else "", prepaid = if (TableState.active > 0) TableState.bookingDeposit else 0.0, changeGiven = if (keep > 0.004) 0.0 else -1.0)
            if (id == 0L) {
                showPay = false
                toast(store.writeBlockReason() ?: store.writeFailed() ?: store.sellNumProblem(cart.toList()) ?: store.minCutProblem(cart.toList()) ?: store.stockSaleProblem(cart.toList()) ?: store.ageGateProblem(if (ageOk) user.name else "") ?: "البيع ما اتسجلش: المبالغ مش مظبوطة. الفاتورة لسه في السلة.")
                return@PayDialog
            }
            // حفظ فشل = مفيش «تمت الفاتورة»: الكاشير لازم يعرف إنها في الذاكرة بس
            // حفظ فشل = مفيش «تمت الفاتورة»: السلة تفضل زي ما هي، والديالوج يظهر فوقها، ومفيش طباعة
            // ومفيش تفريغ للسلة إلا بعد ما الحفظ ينجح من زر «حاول تاني»
            val notSaved = store.writeFailed()
            if (notSaved != null) {
                pendingSaleId = id
                showPay = false
                toast("⚠ الفاتورة ${ltr("#$id")} في الذاكرة ومش محفوظة — السلة زي ما هي. دوس «حاول تاني» في الشريط الأحمر.")
                return@PayDialog
            }
            if (keep > 0.004) store.carryChange(id, keep, if (keepKind == "credit") "credit" else "pending", customerId, user)?.let { toast(it) }
            autoPrintReceipt(store, id, toast, notSaved)
            if (store.clothesTicketOf(id).isNotEmpty()) clothesTicketFor = id
            if (chequeSale && customerId.isNotBlank()) chequeFor = Triple(customerId, finalTotal, id)
            if (!Pay.isCash(method) && commission > 0) store.setCommDefault(method, commission)
            if (TableState.bookingId > 0L && TableState.bookingDeposit > 0.004) {
                // اللي اتخصم فعلًا من الفاتورة بس — لو العربون أكبر من الحساب، الباقي بيفضل مستحق للعميل
                val appliedDep = store.db.invoices.firstOrNull { it.id == id }?.prepaid ?: 0.0
                val bId = TableState.bookingId
                store.markBookingDepositUsed(bId, id, appliedDep)
                val restDep = store.bookingDepositRest(bId)
                if (restDep > 0.004) toast("باقي عربون الحجز " + money(restDep) + " ج.م مستحق للعميل — اردده من شاشة الحجوزات")
            }
            TableState.finishSale(store)
            cart.clear()
            showPay = false
            val change = received - (finalTotal - owed) - (if (dv.on) dv.fee else 0.0)
            toast(
                if (notSaved != null) "⚠ الفاتورة ${ltr("#$id")} اتسجلت في الذاكرة بس ومش محفوظة على القرص: $notSaved"
                else when {
                    keep > 0.004 && keepKind == "credit" -> "تمت الفاتورة ${ltr("#$id")} — الفكة ${money(keep)} ج.م اتضافت لرصيد ${store.customerById(customerId)?.name ?: ""}، رصيده دلوقتي ${money(store.custCredit(customerId))} ج.م"
                    keep > 0.004 -> "تمت الفاتورة ${ltr("#$id")} — الفكة ${money(keep)} ج.م معلّقة على المحل لحد ما العميل يجي ياخدها"
                    dv.bal > 0 && owed - dv.bal < 0.005 -> "تمت الفاتورة ${ltr("#$id")} — اتخصم ${money(dv.bal)} ج.م من رصيد ${store.customerById(customerId)?.name ?: ""}"
                    owed > 0 -> "تمت الفاتورة ${ltr("#$id")} — دخل الدرج ${money(finalTotal - owed)} والباقي ${money(owed)} ج.م آجل على ${store.customerById(customerId)?.name ?: ""}"
                    Pay.isCash(method) && change > 0 -> "تمت الفاتورة ${ltr("#$id")} — الباقي ${money(change)} ج.م"
                    method == Pay.CREDIT -> "تمت الفاتورة ${ltr("#$id")} — آجل على ${store.customerById(customerId)?.name ?: ""}"
                    method == "cheque" -> "تمت الفاتورة ${ltr("#$id")} — آجل بشيك على ${store.customerById(customerId)?.name ?: ""}. اكتب رقم الشيك وتاريخه"
                    dv.on -> "تمت فاتورة التوصيل ${ltr("#$id")} — توصيل ${money(dv.fee)} ج.م للمندوب"
                    commission > 0 -> "تمت الفاتورة ${ltr("#$id")} — ${Pay.label(method)} + عمولة ${money(commission)} ج.م"
                    else -> "تمت الفاتورة ${ltr("#$id")} — ${Pay.label(method)}"
                }
            )
        }, onSplit = { parts, owedS, offer, customerId, overrideBy, dv ->
            // سطر الخلطة معرّفه mix:… ومفيش له صنف/رصيد — التحقق من رصيد المكوّنات بيحصل جوه store.sell
            val over = cart.firstOrNull { it.mix == null && stockOf(it.itemId) < inCart(it.itemId) }
            if (over != null) {
                showPay = false
                toast("⚠️ المتاح من «${over.name}» ${(itemOf(over.itemId)?.stockText(stockOf(over.itemId).coerceAtLeast(0))) ?: ""} بس، عدّل الكمية")
                return@PayDialog
            }
            val id = store.sell(cart.toList(), seller = user, offer = offer, method = Pay.CASH, customerId = customerId, overrideBy = overrideBy, ageCheckedBy = if (ageOk) user.name else "", stockOverrideBy = if (stockOk) stockBy else "", stockOverrideReason = if (stockOk) stockReason else "",
                delivery = dv.on, deliveryFee = dv.fee, deliveryPhone = dv.phone, deliveryName = dv.name, owed = owedS, splits = parts, balanceUsed = dv.bal, service = svc, table = TableState.active, source = if (pos.data.BusinessTypes.hasTables(store.db.settings)) OrderSource.forTable(TableState.active) else "", prepaid = if (TableState.active > 0) TableState.bookingDeposit else 0.0)
            if (id == 0L) {
                showPay = false
                toast(store.writeBlockReason() ?: store.writeFailed() ?: store.sellNumProblem(cart.toList()) ?: store.minCutProblem(cart.toList()) ?: store.stockSaleProblem(cart.toList()) ?: store.ageGateProblem(if (ageOk) user.name else "") ?: "البيع ما اتسجلش: مجموع الأسطر مش بالظبط الفاتورة. الفاتورة لسه في السلة.")
                return@PayDialog
            }
            val notSaved = store.writeFailed()
            if (notSaved != null) {
                pendingSaleId = id
                toast("⚠ الفاتورة ${ltr("#$id")} في الذاكرة ومش محفوظة — السلة زي ما هي. دوس «حاول تاني» في الشريط الأحمر.")
                return@PayDialog
            }
            autoPrintReceipt(store, id, toast, notSaved)
            if (store.clothesTicketOf(id).isNotEmpty()) clothesTicketFor = id
            parts.forEach { if (!Pay.isCash(it.method) && it.commission > 0) store.setCommDefault(it.method, it.commission) }
            if (TableState.bookingId > 0L && TableState.bookingDeposit > 0.004) {
                val appliedDep = store.db.invoices.firstOrNull { it.id == id }?.prepaid ?: 0.0
                val bId = TableState.bookingId
                store.markBookingDepositUsed(bId, id, appliedDep)
                val restDep = store.bookingDepositRest(bId)
                if (restDep > 0.004) toast("باقي عربون الحجز " + money(restDep) + " ج.م مستحق للعميل — ارده من شاشة الحجوزات")
            }
            TableState.finishSale(store)
            cart.clear()
            showPay = false
            val okMsg = "تمت الفاتورة ${ltr("#$id")} — " + parts.joinToString(" + ") { Pay.label(it.method) + " " + money(it.amount) } +
                (if (owedS > 0) " + آجل ${money(owedS)} على ${store.customerById(customerId)?.name ?: ""}" else "") +
                (if (dv.on) " · توصيل ${money(dv.fee)} للمندوب كاش" else "")
            toast(if (notSaved != null) "⚠ الفاتورة ${ltr("#$id")} اتسجلت في الذاكرة بس ومش محفوظة على القرص: $notSaved" else okMsg)
        })
    }

    chequeFor?.let { cf ->
        ChequeReceiveDialog(store, user, toast, onClose = { chequeFor = null },
            presetCustomer = cf.first, presetAmount = cf.second, presetInvoice = cf.third)
    }
    if (showInquiry) AccountInquiryDialog(store, onDismiss = { showInquiry = false }, toast = toast)
    // خصم على سطر واحد: بيتشال قبل خصم العرض، ومابيزيدش عن قيمة السطر
    discLineKey?.let { key ->
        val idx = cart.indexOfFirst { it.lineKey == key }
        if (!store.canDiscount(user)) {
            // حتى لو وصل هنا بأي طريقة: مفيش خصم لغير المدير
            discLineKey = null
            toast("الخصم للمدير بس")
        } else if (idx >= 0) {
            val lineNow = cart[idx]
            // سقف الخصم = قيمة السطر كاملة (السعر + الإضافات × الكمية / معامل الوحدة)
            val capNow = Math.round((lineNow.price + lineNow.mods.sumOf { it.price }) * lineNow.qty / lineNow.scale * 100.0) / 100.0
            var txt by remember(key) { mutableStateOf(if (lineNow.discount > 0.004) money(lineNow.discount) else "") }
            // رسالة رفض واضحة بدل ما الرقم يتقص بصمت
            var lineErr by remember(key) { mutableStateOf("") }
            WideAlertDialog(
                onDismissRequest = { discLineKey = null },
                title = { Text("خصم على السطر", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
                text = {
                    Text("${lineNow.name} — قيمته ${money(capNow)} ج.م. الخصم بيتشال قبل خصم العرض.", fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.height(dp(12)))
                    BigField(txt, { v -> txt = v.filter { c -> c.isDigit() || c == '.' }; lineErr = "" }, "مبلغ الخصم بالجنيه", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    if (lineErr.isNotEmpty()) {
                        Spacer(Modifier.height(dp(8)))
                        Text(lineErr, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                },
                confirmButton = {
                    TextButton(tip = "طبّق", onClick = {
                        val raw = txt.trim().toDoubleOrNull()
                        when {
                            raw == null -> lineErr = "اكتب مبلغ الخصم بالأرقام"
                            raw < 0.0 -> lineErr = "الخصم مابيكونش بالسالب"
                            raw > capNow + 0.004 -> lineErr = "الخصم أكبر من قيمة السطر (${money(capNow)} ج.م)"
                            !store.canDiscount(user) -> lineErr = "الخصم للمدير بس"
                            else -> {
                                val v = Math.round(raw * 100.0) / 100.0
                                if (store.discountNeedsApproval(user, v) && store.approvers(user.id).isNotEmpty()) {
                                    // فوق الحد: لازم موافقة شخص تاني عنده تيك approve.other
                                    discAsk = idx to v; discAskNote = ""
                                    discLineKey = null
                                } else {
                                    cart[idx] = lineNow.copy(discount = v)
                                    // كل خصم على سطر بيتسجل — مين، السطر، قبل/بعد، والسبب (مش بس اللي فوق الحد)
                                    store.logException(
                                        "discount", user.name, "", lineNow.discount, v,
                                        if (store.discountNeedsApproval(user, v))
                                            "فوق حد ${money(user.discountLimit)} ج.م ومفيش شخص عنده تيك الموافقة — نفّذ واتسجل"
                                        else "خصم على سطر",
                                        lineNow.fullLabel
                                    )
                                    discLineKey = null
                                }
                            }
                        }
                    }) { Text("طبّق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
                },
                dismissButton = { TextButton(tip = "إلغاء", onClick = { discLineKey = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } }
            )
        } else discLineKey = null
    }

    discAsk?.let { (idx, amount) ->
        val lineNow = cart.getOrNull(idx)
        if (lineNow == null) discAsk = null else {
            var pin by remember { mutableStateOf("") }
            WideAlertDialog(
                width = 560,
                onDismissRequest = { discAsk = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
                confirmButton = {
                    TextButton(tip = "الموافقة والخصم", onClick = {
                        val who = store.userByCode(pin)
                        when {
                            pin.isBlank() -> discAskNote = "اكتب كود الشخص اللي بيوافق"
                            who == null -> discAskNote = "الكود ده مش معروف"
                            // اللي طالب الخصم مابيوافقش على طلبه، حتى لو معاه التيك
                            who.id == user.id -> discAskNote = "مينفعش توافق على طلبك — لازم شخص تاني"
                            store.approvers(user.id).none { it.id == who.id } -> discAskNote = "الكود ده مش لشخص معاه تيك الموافقة"
                            else -> {
                                cart[idx] = lineNow.copy(discount = amount)
                                store.logException("discount", user.name, who.name, lineNow.discount, amount,
                                    "خصم فوق حد ${money(user.discountLimit)} ج.م — موافقة ${who.name}", "")
                                discAsk = null
                            }
                        }
                    }) { Text("الموافقة والخصم", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
                },
                dismissButton = { TextButton(tip = "إلغاء", onClick = { discAsk = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
                title = { Text("خصم فوق الحد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
                text = {
                    Column {
                        Text("حدك ${money(user.discountLimit)} ج.م، والخصم المطلوب ${money(amount)} ج.م.", color = Pal.red, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(8)))
                        Text("فوق الحد محتاج كود شخص تاني معاه تيك «الموافقة على استثناء شخص تاني»، والموافقة بتتسجل في سجل الاستثناءات.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        Spacer(Modifier.height(dp(10)))
                        BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(8); discAskNote = "" }, "كود اللي بيوافق", Modifier.fillMaxWidth(), height = 50, keyboardNumbers = true)
                        if (discAskNote.isNotEmpty()) { Spacer(Modifier.height(dp(6))); Text(discAskNote, color = Pal.red, fontSize = fs(16), fontFamily = Body) }
                    }
                }
            )
        }
    }

    if (showReturn) {
        ReturnDialog(store, user, onDismiss = { showReturn = false }) { msg -> showReturn = false; toast(msg) }
    }

    if (holdOpen) {
        var nm by remember { mutableStateOf("") }
        WideAlertDialog(width = 470,
            onDismissRequest = { holdOpen = false },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "علّق", onClick = {
                    if (store.hold(cart.toList(), nm, user)) {
                        cart.clear(); holdOpen = false
                        toast("اتعلقت السلة" + (if (nm.isBlank()) "" else " «${nm.trim()}»") + " — موجودة في «فواتير معلقة»")
                        nm = ""
                    } else toast(store.writeFailed() ?: "الفاتورة ماتعلقتش — حاول تاني")
                }) { Text("علّق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { holdOpen = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("تعليق السلة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(430)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("اسم السلة — اسم العميل أو وصف قصير. لو سيبه فاضي هيتسمى «سلة N» وتتعرف بيه عند أي كاشير.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(nm, { v -> nm = v.take(40) }, "اسم السلة (اختياري)", Modifier.fillMaxWidth(), 56)
                    Text("${cart.size} صنف · ${money(cart.sumOf { it.total })} ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            })
    }
    if (camMore) {
        WideAlertDialog(
            onDismissRequest = { camMore = false },
            width = 540,
            confirmButton = { TextButton(tip = "تمام", onClick = { camMore = false }) { Text("تمام", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text("أزرار الكاميرات", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    GhostBtn("قراءة السيريال", { camMore = false; searchFocus.requestFocus() }, Modifier.fillMaxWidth(), height = 54)
                    GhostBtn("بحث بالاسم", { camMore = false; searchFocus.requestFocus() }, Modifier.fillMaxWidth(), height = 54)
                    GhostBtn("جدول اليوم", { camMore = false; camDayOpen = true }, Modifier.fillMaxWidth(), height = 54)
                    GhostBtn("أمر شغل", { camMore = false; camWoOpen = true }, Modifier.fillMaxWidth(), height = 54)
                    GhostBtn("تعليق الفاتورة", { camMore = false; if (cart.isNotEmpty()) { holdName = ""; holdOpen = true } }, Modifier.fillMaxWidth(), height = 54, enabled = cart.isNotEmpty())
                }
            })
    }
    // كاميرات: جدول اليوم وأمر الشغل من شاشة البيع نفسها (cameras-01)
    if (camDayOpen) {
        val t = today()
        val rows = store.workOrdersLive().filter { it.dueAt.take(10) == t || it.createdAt.take(10) == t }
        WideAlertDialog(
            onDismissRequest = { camDayOpen = false },
            width = 640,
            confirmButton = { TextButton(tip = "تمام", onClick = { camDayOpen = false }) { Text("تمام", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text("جدول اليوم — " + fmtDate(t), fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    if (rows.isEmpty()) Text("مفيش أوامر شغل النهاردة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    rows.forEach { o ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("أمر " + o.no + " · " + (if (o.customerName.isBlank()) "من غير اسم" else o.customerName), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                val sub = listOf(o.works, o.technician).filter { it.isNotBlank() }.joinToString(" · ")
                                if (sub.isNotBlank()) Text(sub, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            }
                            Text(store.workOrderStatusLabel(o.status), color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            })
    }
    if (camWoOpen) {
        WideAlertDialog(
            onDismissRequest = { camWoOpen = false },
            width = 600,
            confirmButton = {
                TextButton(tip = "اعمل أمر شغل", onClick = {
                    if (woWorks.isBlank()) { toast("اكتب الأعمال المطلوبة في أمر الشغل"); return@TextButton }
                    val made = store.addWorkOrder(WorkOrder(kind = "install", customerName = woName.trim(), phone = woPhone.trim(),
                        works = woWorks.trim(), technician = woTech.trim(), dueAt = today(), items = cart.toList(), status = "new"), user)
                    val err = store.writeFailed()
                    if (err != null) toast(err) else { camWoOpen = false; toast("اتعمل أمر شغل رقم " + made.no) }
                }) { Text("اعمل أمر شغل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { camWoOpen = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("أمر شغل من الفاتورة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("بيتعمل أمر تركيب بالأصناف اللي في السلة، وبيظهر في «جدول اليوم».", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(woName, { woName = it }, "اسم العميل", Modifier.fillMaxWidth(), 56)
                    BigField(woPhone, { woPhone = it }, "التليفون", Modifier.fillMaxWidth(), 56)
                    BigField(woWorks, { woWorks = it }, "الأعمال المطلوبة (مثلًا: تركيب 4 كاميرات و DVR)", Modifier.fillMaxWidth(), 56)
                    BigField(woTech, { woTech = it }, "الفني (اختياري)", Modifier.fillMaxWidth(), 56)
                }
            })
    }
    if (showHeld) {
        WideAlertDialog(width = 508, 
            onDismissRequest = { showHeld = false },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "إغلاق", onClick = { showHeld = false }) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("فواتير معلقة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(460))) {
                    var heldQ by remember { mutableStateOf("") }
                    val heldShown = if (heldQ.isBlank()) held else held.filter { h -> searchRow(heldQ, h.total, h.id.toString(), h.customerName) }
                    if (held.size > 4) { PageSearchField(heldQ, { heldQ = it }, "دوّر برقم الفاتورة أو اسم العميل أو المبلغ", keyLabel = "بحث"); Spacer(Modifier.height(dp(8))) }
                    if (held.isEmpty()) Text("مفيش فواتير معلقة", fontSize = fs(18), fontFamily = Body)
                    else if (heldShown.isEmpty()) Text("مفيش فاتورة معلقة مطابقة لـ «$heldQ»", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    heldShown.forEach { inv ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text((if (inv.customerName.isBlank()) "فاتورة " + ltr("#${inv.id}") else inv.customerName) + " — ${money(inv.total)} ج.م", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("علّقها ${if (inv.sellerName.isBlank()) "—" else inv.sellerName} · ${fmtTime(inv.ts)} · ${inv.lines.size} صنف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            }
                            TextButton(tip = "استكمال", onClick = {
                                if (cart.isNotEmpty()) { toast("خلّص الفاتورة الحالية أو علّقها الأول"); return@TextButton }
                                val back = store.resumeHeld(inv.id, user)
                                if (back != null) { cart.addAll(back.lines); showHeld = false; toast("اتكملت السلة " + (if (back.customerName.isBlank()) "" else "«${back.customerName}»")) }
                                else toast(store.writeFailed() ?: "السلة ماتكملتش — حاول تاني")
                            }) { Text("استكمال", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
                            TextButton(tip = "إلغاء", onClick = {
                                if (confirmDropId == inv.id) { store.dropHeld(inv.id, user); confirmDropId = 0; toast(store.lastWriteError() ?: "اتلغت الفاتورة المعلقة والقطع رجعت متاحة") }
                                else confirmDropId = inv.id
                            }) {
                                Text(if (confirmDropId == inv.id) "متأكد؟ اضغط تاني للإلغاء" else "إلغاء", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                            }
                        }
                        HLine()
                    }
                }
            }
        )
    }
}

/** نصيب فرد في فاتورة مقسومة: رقمه وطريقته ومبلغه كنص (زي باقي خانات الدفع) */
private data class PersonShareRow(val person: Int, val method: String, val amount: String)

private fun scopeBadge(o: Offer): String = when (o.scope) {
    "items" -> "${o.itemIds.size} صنف"
    "groups" -> "مجموعات"
    else -> ""
}

/** زرار الدفع: المبلغ جواه بحجم كبير — الرقم اللي الكاشير بيقراه أكتر حاجة، من غير خانة زيادة فوقه */
@Composable
private fun PayTotalBtn(total: Double, enabled: Boolean, tight: Boolean = false, veryTight: Boolean = false, taxNote: String = "", onClick: () -> Unit) {
    val brush = if (enabled) androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.accent, Pal.accentDeep))
    else androidx.compose.ui.graphics.SolidColor(Pal.hair)
    val payShape = cutShape(dp(30), dp(16), CutAt.TopLeft)
    val btnH = if (veryTight) 42 else if (tight) 52 else 72
    Tip("دفع", Modifier.fillMaxWidth().height(dp(btnH))) { Box(
        Modifier.fillMaxSize().clip(payShape).background(brush).clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        // الرقم بيتقاس جوه الزرار: بيصغر لحد أدنى مقروء بدل ما يطلع بره الزرار ويغطي صف الاختصارات.
        // القياس على العرض والطول مع بعض، والحد الأدنى ٢٢ عشان الأرقام الكبيرة (١٢٣٬٤٥٦) تفضل تتقري.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = dp(10))) {
            val meas = androidx.compose.ui.text.rememberTextMeasurer()
            val dens2 = androidx.compose.ui.platform.LocalDensity.current
            val style = androidx.compose.ui.text.TextStyle(fontFamily = Head, fontWeight = FontWeight.Bold)
            val amount = money(total)
            val availW = with(dens2) { maxWidth.toPx() } - with(dens2) { dp(210).toPx() }
            val availH = with(dens2) { maxHeight.toPx() } - with(dens2) { dp(6).toPx() }
            var amountFs = 38f
            if (total > 0.004 && availW > 0) {
                while (amountFs > 22f) {
                    val r = meas.measure(amount, style.copy(fontSize = fs(amountFs.toInt())), maxLines = 1)
                    if (r.size.width <= availW && r.size.height <= availH) break
                    amountFs -= 1f
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("دفع", color = if (enabled) Pal.onPrimary else Pal.ink2, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.width(dp(8)))
                KeyHint("F2", onDark = enabled)
                // الضريبة على شمال الرقم في نفس السطر — صفر سطر زيادة
                if (taxNote.isNotBlank()) {
                    Spacer(Modifier.width(dp(10)))
                    Text(taxNote, color = if (enabled) Pal.onPrimary else Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, softWrap = false)
                }
                if (total > 0.004) {
                    Spacer(Modifier.width(dp(14)))
                    Text(amount, color = if (enabled) Pal.onPrimary else Pal.ink2, fontSize = fs(amountFs.toInt()), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                    Spacer(Modifier.width(dp(4)))
                    Text("ج.م", color = if (enabled) Pal.onPrimary else Pal.ink2, fontSize = fs(19), fontFamily = Body)
                }
            }
        }
    } }
}

/**
 * الإضافة السريعة للباركود المجهول: تلات خانات بس — الاسم، الباركود، السعر.
 * Enter أو الزرار بيعمل الصنف ويحطه في السلة. مفيش صور ولا خطوات زيادة.
 */
@Composable
private fun QuickAddBox(
    name: String, barcode: String, price: String,
    onName: (String) -> Unit, onBarcode: (String) -> Unit, onPrice: (String) -> Unit,
    onSubmit: () -> Unit, onCancel: () -> Unit,
    compact: Boolean = false
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14)))
            .background(Pal.amberSoft)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.amber), RoundedCornerShape(dp(14)))
            .padding(horizontal = dp(12), vertical = dp(10)),
        verticalArrangement = Arrangement.spacedBy(dp(8))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("صنف جديد — إضافة سريعة", color = Pal.amber, fontSize = fs(if (compact) 17 else 18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, softWrap = false)
            Box(Modifier.clip(RoundedCornerShape(dp(10))).clickable { onCancel() }.padding(horizontal = dp(8), vertical = dp(4))) {
                Text("إلغاء ✕", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            BigField(name, onName, "الاسم", Modifier.weight(1.5f), height = if (compact) 46 else 52, textSize = if (compact) 16 else 18, onEnter = onSubmit, kbIcon = false)
            BigField(barcode, onBarcode, "الباركود", Modifier.weight(1.1f), height = if (compact) 46 else 52, keyboardNumbers = true, textSize = if (compact) 16 else 18, onEnter = onSubmit, kbIcon = false)
            BigField(price, onPrice, "السعر", Modifier.weight(0.8f), height = if (compact) 46 else 52, keyboardNumbers = true, textSize = if (compact) 16 else 18, onEnter = onSubmit, kbIcon = false)
        }
        PrimaryBtn("أضف وبيع (Enter)", onSubmit, Modifier.fillMaxWidth(), height = if (compact) 46 else 52)
    }
}

@Composable
private fun StepBtn(label: String, size: Int = 46, fontSize: Int = 30, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = dp(3)).size(dp(size)).clip(RoundedCornerShape(dp(14))).background(Pal.chipBg).border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14))).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Pal.ink, fontSize = fs(fontSize), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

/**
 * مقاس سطور السلة على حسب عددهم: سطر واحد كبير، وبيصغر شوية مع كل سطر لحد عشرة،
 * وبعد عشرة بيقف عند مقاس العشرة (مش بيصغر أكتر) والفاتورة بتتزحلق بدل ما الخط يبقى مش مقروء.
 */
private fun cartScale(n: Int): Float = when {
    n <= 1 -> 1.30f
    n == 2 -> 1.18f
    n == 3 -> 1.09f
    n == 4 -> 1.00f
    n == 5 -> 0.94f
    n == 6 -> 0.90f
    n == 7 -> 0.87f
    n == 8 -> 0.84f
    n == 9 -> 0.82f
    else -> 0.80f
}

@Composable
private fun QuickTile(item: Item, modifier: Modifier = Modifier, onClick: (Int) -> Unit) {
    Column(
        modifier
            .height(dp(96))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .clickable(enabled = !item.hasPack) { onClick(1) }
            .padding(horizontal = dp(14), vertical = dp(12)),
        verticalArrangement = Arrangement.Center
    ) {
        Text(item.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
        Spacer(Modifier.height(dp(4)))
        if (item.hasPack) PackBtns(item, onClick)
        else Text("${money(item.salePrice)} ج.م", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
internal fun ResultRow(item: Item, onClick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = dp(8))
            .clip(RoundedCornerShape(dp(12)))
            .background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
            .clickable(enabled = !item.hasPack) { onClick(1) }
            .padding(horizontal = dp(16), vertical = dp(13)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
            Text((if (item.group == "أخرى") "" else "${item.group} · ") + item.code, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        if (item.low) {
            Pill("باقي ${item.stockText(item.qty)}", Pal.red, Pal.redSoft)
            Spacer(Modifier.width(dp(12)))
        }
        if (item.hasPack) PackBtns(item, onClick)
        else Text("${money(item.salePrice)} ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

class DeliveryInfo(val on: Boolean = false, val fee: Double = 0.0, val phone: String = "", val name: String = "", val bal: Double = 0.0)

@Composable
private fun PayDialog(store: Store, total: Double, lines: List<SaleLine>, isManager: Boolean, service: Double, servicePct: Double, discountOff: Boolean = false, chequeOk: Boolean = false, onDismiss: () -> Unit,
                      onConfirm: (Double, Offer?, String, Double, String, String, DeliveryInfo, Double, Double, String) -> Unit,
                      onSplit: (List<PayPart>, Double, Offer?, String, String, DeliveryInfo) -> Unit) {
    var dOn by remember { mutableStateOf(false) }
    var dFee by remember { mutableStateOf("") }
    var dPhone by remember { mutableStateOf("") }
    var dName by remember { mutableStateOf("") }
    var customerId by remember { mutableStateOf("") }
    var mgrCode by remember { mutableStateOf("") }
    var mgrOk by remember { mutableStateOf<User?>(null) }
    var lockTick by remember { mutableStateOf(0) }
    val mgrLockedSec = remember(lockTick) { store.pinLockedSeconds() }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); lockTick++ } }
    var custQ by remember { mutableStateOf("") }
    var newCust by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var askCredit by remember { mutableStateOf<Boolean?>(null) }
    var keepChange by remember { mutableStateOf(false) }   // سيب الباقي رصيد للعميل
    var keepPending by remember { mutableStateOf(false) } // سيب الباقي معلّق على المحل لحد ما العميل يجي ياخده
    var splitOn by remember { mutableStateOf(false) }
    // تقسيم الفاتورة على أفراد: كل فرد بطريقته، والفاتورة تفضل واحدة
    var byPersons by remember { mutableStateOf(false) }
    var pCount by remember { mutableStateOf("2") }
    val pShares = remember { mutableStateListOf<PersonShareRow>() }
    val partRaw = remember { mutableStateMapOf<String, String>() }
    val partComm = remember { mutableStateMapOf<String, String>() }
    // طرق التقسيم المفتوحة: الكاش مفتوح افتراضيًا، والباقي بيتضاف من قايمة «أضف طريقة دفع»
    val added = remember { mutableStateListOf<String>() }
    var addMenu by remember { mutableStateOf(false) }
    var receivedRaw by remember { mutableStateOf<String?>(null) }
    var commRaw by remember { mutableStateOf<String?>(null) }
    // الشيك بييجي في قايمة extra بعد فحص صلاحية الكاشير، فمابنكررهوش هنا
    val methods = store.enabledMethods().filter { it != Pay.CHEQUE }
    var method by remember { mutableStateOf(methods.first()) }
    // العروض بتتطبق تلقائي: أحسن خصم للعميل من العروض المنطبقة على اللي في الفاتورة
    val matched = store.matchingOffers(lines)
    var removed by remember { mutableStateOf(discountOff) }
    val offer = if (removed) null else matched.firstOrNull()
    val discount = store.discountFor(offer, lines)
    val finalTotal = total - discount + service + store.taxAdd(lines, discount, service)
    // عربون حجز الطاولة: اتحصّل قبل كده، فبيتخصم من المطلوب — وإلا الكاشير هياخده من العميل تاني
    val prepaidDep = if (TableState.active > 0 && TableState.bookingDeposit > 0.004)
        Math.round(Math.min(TableState.bookingDeposit, finalTotal) * 100.0) / 100.0 else 0.0
    val belowCost = store.offerBelowCost(offer, lines)
    val eligible = if (offer != null) store.eligibleTotal(offer, lines) else 0.0
    val cash = Pay.isCash(method) && !splitOn
    val credit = method == Pay.CREDIT && !splitOn
    val feeVal = Math.round((dFee.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0) / 100.0
    /** الكاش المطلوب من العميل: الفاتورة + التوصيل (التوصيل بيتسلّم للمندوب، مش بيدخل الدرج) */
    // رصيد العميل (لو له رصيد): بيتخصم من المطلوب مع الكاش أو الدفع المقسّم، ومابيدخلش الدرج
    var scanRaw by remember { mutableStateOf("") }
    var useBal by remember { mutableStateOf(true) }
    val credAvail = if (customerId.isNotBlank()) store.custCredit(customerId) else 0.0
    val balApplied = if (useBal && !keepChange && !keepPending && !credit && (cash || splitOn || byPersons)) Math.round(Math.min(credAvail, (finalTotal - prepaidDep).coerceAtLeast(0.0)) * 100.0) / 100.0 else 0.0
    val due = Math.round((finalTotal - prepaidDep - balApplied) * 100.0) / 100.0 + if (dOn && cash) feeVal else 0.0
    val defaultReceived = if (due % 1.0 == 0.0) due.toInt().toString() else due.toString()
    val received = receivedRaw ?: defaultReceived
    val lastComm = store.commDefault(method)
    val commDefault = if (lastComm > 0) (if (lastComm % 1.0 == 0.0) lastComm.toInt().toString() else lastComm.toString()) else ""
    val commText = commRaw ?: commDefault
    val commission = if (cash || credit) 0.0 else Math.round((commText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0) / 100.0
    LaunchedEffect(offer?.id) { receivedRaw = null }
    LaunchedEffect(method) { commRaw = null }
    val r = if (cash) (received.toDoubleOrNull() ?: 0.0) else finalTotal
    val change = r - due
    val keepAmt = if ((keepChange || keepPending) && cash && !splitOn && change > 0.004) Math.round(change * 100.0) / 100.0 else 0.0
    LaunchedEffect(change > 0.004) { if (change <= 0.004) { keepChange = false; keepPending = false } }
    /** ناقص كام من المطلوب: الكاش لازم يغطي الفاتورة كاملة، مفيش بيع بكاش ناقص */
    val short = if (cash && change < -0.005) Math.round(-change * 100.0) / 100.0 else 0.0
    val partial = cash && short > 0 && r > 0.004
    val partialBad = partial && short > finalTotal + 0.005
    fun commOf(m: String): Double {
        val t = partComm[m] ?: store.commDefault(m).let { if (it > 0) it.toString() else "" }
        return Math.round((t.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0) / 100.0
    }
    val splitParts = added.mapNotNull { m ->
        val a = Math.round((partRaw[m]?.toDoubleOrNull() ?: 0.0) * 100.0) / 100.0
        if (a > 0.004) PayPart(m, a, if (Pay.isCash(m)) 0.0 else commOf(m)) else null
    }
    // أنصبة الأفراد: المجموع لازم يطابق المطلوب بالقرش، وآخر نصيب بياخد فرق التقريب
    val pBase = Math.round((finalTotal - prepaidDep - balApplied) * 100.0) / 100.0
    val personParts = pShares.mapNotNull { r ->
        val a = Math.round((parseNum(r.amount).value ?: 0.0) * 100.0) / 100.0
        if (a > 0.004) PayPart(r.method, a, if (Pay.isCash(r.method)) 0.0 else commOf(r.method), "", r.person) else null
    }
    val pRem = Math.round((pBase - personParts.sumOf { it.amount }) * 100.0) / 100.0
    val pOver = byPersons && pRem < -0.004
    val splitRem = Math.round((finalTotal - prepaidDep - balApplied - splitParts.sumOf { it.amount }) * 100.0) / 100.0
    val splitOwed = if (splitOn && splitRem > 0.004) splitRem else 0.0
    val splitOver = splitOn && splitRem < -0.004
    // الشيك بيمشي على حساب العميل (الرصيد ماينقصش غير عند التحصيل) فمحتاج عميل زيه زي الآجل
    val needCust = if (splitOn) splitOwed > 0.004 else credit || method == "cheque" || (partial && askCredit == true)
    val owedAmt = if (splitOn) splitOwed else if (credit) finalTotal else if (partial) short else 0.0
    val overL = needCust && customerId.isNotBlank() && store.overLimit(customerId, owedAmt)
    LaunchedEffect(short > 0) { if (short <= 0) askCredit = null }
    val dBad = dOn && (dFee.isBlank() || dName.isBlank() || dPhone.filter { it.isDigit() }.length < 7)
    @Composable
    fun CustBlock(owedAmt: Double) {
                    Spacer(Modifier.height(dp(12)))
                    Text("العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(custQ, { custQ = it }, "ابحث بالاسم أو التليفون أو اقرا باركود العميل…", Modifier.fillMaxWidth(), height = 54)
                    Spacer(Modifier.height(dp(8)))
                    store.customerByBarcode(custQ.filter { it.isDigit() })?.takeIf { custQ.filter { c -> c.isDigit() }.length == 8 }?.let { customerId = it.id; custQ = "" }
                    // مفيش اقتراحات: النتايج بتظهر بس لما الكاشير يكتب بحث (اسم أو تليفون) أو يقرأ باركود العميل
                    val shown = if (custQ.isBlank()) emptyList() else store.db.customers.filter { it.name.contains(custQ.trim()) || it.phone.contains(custQ.trim()) }.take(6)
                    shown.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { c ->
                                Chip(c.name, customerId == c.id, { customerId = c.id }, Modifier.weight(1f),
                                    badge = if (isManager) money(store.balanceOf(c.id)) else "")
                            }
                            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(dp(8)))
                    }
                    if (store.db.customers.isEmpty()) {
                        Text(if (isManager) "مفيش عملاء لسه. ضيف أول عميل." else "مفيش عملاء آجل. اطلب من المدير يضيف العميل.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                    if (isManager || keepChange) {
                        if (!newCust) GhostBtn("+ عميل جديد", { newCust = true }, Modifier.fillMaxWidth(), height = 48)
                        else Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                            BigField(newName, { newName = it }, "اسم العميل", Modifier.fillMaxWidth(), height = 52)
                            BigField(newPhone, { newPhone = it.filter { c -> c.isDigit() || c == '+' } }, "رقم التليفون", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                            PrimaryBtn("حفظ العميل", {
                                customerId = store.newCustomer(newName, newPhone).id
                                newCust = false; newName = ""; newPhone = ""; custQ = ""
                            }, Modifier.fillMaxWidth(), color = Pal.tealBtn, height = 50, enabled = newName.isNotBlank())
                        }
                    }
                    if (customerId.isNotBlank()) {
                        val bal = store.balanceOf(customerId)
                        val c = store.customerById(customerId)
                        val over = store.overLimit(customerId, owedAmt)
                        Spacer(Modifier.height(dp(10)))
                        if (isManager) Text("عليه دلوقتي ${money(bal)} ج.م، بعد الفاتورة ${money(bal + owedAmt)} ج.م" + (if (c != null && c.limit > 0) " (الحد ${money(c.limit)})" else ""),
                            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        val avail = store.creditAvailable(customerId)
                        if (avail != null) Text("المتاح للعميل ${money(avail)} ج.م", color = if (over) Pal.red else Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        // تحذير مش منع (قاعدة أمر): البيع بيكمّل عادي، والتحذير بيقول الرقم والحد
                        if (over) Text(store.creditWarning(customerId, owedAmt) ?: "", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
    }
    WideAlertDialog(width = 648, 
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            val blocked = dBad || (splitOn && (splitParts.isEmpty() || splitOver || (balApplied > 0.004 && splitParts.isEmpty()))) ||
                (byPersons && (personParts.isEmpty() || pOver || kotlin.math.abs(pRem) > 0.011)) || (cash && short > 0 && (!partial || partialBad || askCredit != true)) ||
                (needCust && customerId.isBlank()) || (keepAmt > 0 && customerId.isBlank())
            val ovBy = ""   // تحذير مش منع: مفيش موافقة مدير على تعدّي حد الآجل
            val dInfo = DeliveryInfo(dOn, if (dOn) feeVal else 0.0, dPhone.trim(), dName.trim(), balApplied)
            // قفل بعد أول ضغطة: ضغطتين ورا بعض على بطيء ما يسجلوش فاتورتين
            var busy by remember { mutableStateOf(false) }
            TextButton(tip = "تم البيع", enabled = !blocked && !busy, onClick = {
                if (busy) return@TextButton
                busy = true
                if (byPersons) onSplit(personParts, balApplied, offer, if (balApplied > 0.004) customerId else "", ovBy, dInfo)
                else if (splitOn) onSplit(splitParts, splitOwed + balApplied, offer, if (splitOwed > 0.004 || balApplied > 0.004) customerId else "", ovBy, dInfo)
                else try {
                    onConfirm(r, offer, method, commission, if (needCust || balApplied > 0.004 || keepAmt > 0) customerId else "", ovBy, dInfo, (if (partial && askCredit == true) short else 0.0) + balApplied, keepAmt, if (keepPending) "pending" else if (keepChange) "credit" else "")
                } catch (t: Throwable) {
                    // البيع مااتسجلش: الديالوج المشترك بيقول للمحل إيه اللي فشل، والفاتورة تفضل زي ما هي في الشاشة
                    ErrorBus.show("مقدرتش أتمم البيع", "PAY", t = t)
                }
            }) {                Text("تم البيع", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (blocked || busy) Pal.ink2 else Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("دفع", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(600)).heightIn(max = dp(560))) {
                if (discount > 0) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("الإجمالي", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("${money(total)} ج.م", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                }
                Spacer(Modifier.height(dp(8)))
                Row(Modifier.fillMaxWidth().clickable { dOn = !dOn }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    androidx.compose.material3.Checkbox(checked = dOn, onCheckedChange = { dOn = it }, modifier = Modifier.graphicsLayer(scaleX = 1.4f, scaleY = 1.4f))
                    Text("توصيل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (dOn) {
                    Text("سعر التوصيل (ج.م)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    BigField(dFee, { dFee = it.filter { c -> c.isDigit() || c == '.' } }, "0", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(8)))
                    Text("اسم العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    BigField(dName, { dName = it.take(40) }, "اسم العميل", Modifier.fillMaxWidth(), height = 56)
                    Spacer(Modifier.height(dp(8)))
                    Text("رقم العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    BigField(dPhone, { dPhone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "01xxxxxxxxx", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                    if (dBad) Text("اكتب سعر التوصيل واسم العميل ورقمه", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    else Text("العميل هيدفع ${money(finalTotal + feeVal)} ج.م (الفاتورة ${money(finalTotal)} + توصيل ${money(feeVal)}). التوصيل بيروح للمندوب، مش من مبيعات المحل.",
                        color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(10)))
                Text("طريقة الدفع", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                PayMethodsRow(
                    store, if (byPersons) "persons" else if (splitOn) "split" else method,
                    { m ->
                        if (m == "split") { splitOn = true; byPersons = false }
                        else if (m == "persons") { byPersons = true; splitOn = false }
                        else { method = m; splitOn = false; byPersons = false }
                    },
                    cashLabel = Pay.label(Pay.CASH),
                    extra = listOf(Pay.CREDIT to Pay.label(Pay.CREDIT)) +
                        (if (chequeOk) listOf("cheque" to "شيك") else emptyList()) +
                        listOf("split" to "مقسّم", "persons" to "أفراد"),
                    columns = 3
                )
                Spacer(Modifier.height(dp(6)))
                // رصيد العميل: سكان باركود العميل أو اختيار من اللي له رصيد
                run {
                    val withCredit = store.db.customers.filter { store.custCredit(it.id) > 0.004 }
                    if (withCredit.isNotEmpty() || customerId.isNotBlank()) {
                        Spacer(Modifier.height(dp(8)))
                        BigField(scanRaw, { v ->
                            scanRaw = v.filter { ch -> ch.isDigit() }.take(8)
                            if (scanRaw.length == 8) store.customerByBarcode(scanRaw)?.let { customerId = it.id; scanRaw = "" }
                        }, "باركود العميل أو اختاره", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                        Spacer(Modifier.height(dp(6)))
                        // صفّين ظاهرين والباقي بيتزحلق جواهم، فالصف اللي تحتهم ثابت في مكانه
                        ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(120)), verticalArrangement = Arrangement.spacedBy(dp(6)), tail = dp(0)) {
                            withCredit.chunked(3).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    row.forEach { c -> Chip(c.name, customerId == c.id, { customerId = if (customerId == c.id) "" else c.id }, Modifier.weight(1f), badge = "له " + money(store.custCredit(c.id))) }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        if (customerId.isNotBlank()) {
                            val cn = store.customerById(customerId)?.name ?: ""
                            if (credAvail > 0.004) {
                                Row(Modifier.fillMaxWidth().clickable { useBal = !useBal }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                                    androidx.compose.material3.Checkbox(checked = useBal, onCheckedChange = { useBal = it }, modifier = Modifier.graphicsLayer(scaleX = 1.4f, scaleY = 1.4f))
                                    Text("$cn له رصيد ${money(credAvail)} ج.م — استخدمه في الفاتورة", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
                                }
                                if (balApplied > 0.004) Text("هيتخصم ${money(balApplied)} ج.م من رصيده ويفضل ${money(credAvail - balApplied)} ج.م" + (if (!cash && !splitOn) "" else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                                else if (useBal && !credit && !cash && !splitOn) Text("الرصيد بيتستخدم مع الكاش أو «مقسّم» بس", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            } else Text("$cn: مفيش رصيد", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                    }
                }
                if (matched.isNotEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                            .background(if (removed) Pal.sand else Pal.tealSoft)
                            .padding(horizontal = dp(14), vertical = dp(12))
                    ) {
                        Column {
                            if (offer != null) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text((if (isManager) "عرض متطبّق: ${offer.name}" else "خصم من المدير: ${offer.name}"), color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                    Text("− ${money(discount)} ج.م", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, color = Pal.tealDeep)
                                }
                                if (isManager && matched.size > 1) {
                                    Text("فيه عروض تانية منطبقة، اتطبق الأكبر خصم للعميل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                if (isManager && belowCost) {
                                    Text("تحذير: الخصم ده هيخلي الفاتورة تحت تكلفة الشراء", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                                }
                            } else {
                                Text("الخصم اتشال من الفاتورة دي (المدير)", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                            if (isManager) {
                                Spacer(Modifier.height(dp(6)))
                                Text(if (removed) "رجّع الخصم" else "شيل الخصم", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
                                    modifier = Modifier.clickable { removed = !removed })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(dp(8)))
                if (service > 0.004) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("رسوم الخدمة (" + (if (servicePct == Math.floor(servicePct)) servicePct.toInt().toString() else servicePct.toString()) + "%)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("+${money(service)} ج.م", color = Pal.ink2, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (prepaidDep > 0.004) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("عربون الحجز (مدفوع مقدمًا)", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("−${money(prepaidDep)} ج.م", color = Pal.tealDeep, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(if (cash && dOn) "المطلوب (فاتورة + توصيل)" else "المطلوب", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("${money(if (cash) due else finalTotal)} ج.م", fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                if (byPersons) {
                    Spacer(Modifier.height(dp(12)))
                    Text("تقسيم على أفراد: البرنامج بيقسّم بالتساوي، وآخر نصيب بياخد فرق القروش. دوس على طريقة الفرد عشان تغيّرها.",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        BigField(pCount, { v -> pCount = v.filter { c -> c.isDigit() }.take(2) }, "عدد الأفراد", Modifier.width(dp(160)), height = 52, keyboardNumbers = true)
                        GhostBtn("قسّم بالتساوي", {
                            val n = pCount.toIntOrNull() ?: 0
                            if (n > 0) {
                                pShares.clear()
                                PersonSplit.shares(Math.round((finalTotal - prepaidDep - balApplied) * 100.0) / 100.0, n).forEachIndexed { i, a ->
                                    pShares += PersonShareRow(i + 1, Pay.CASH, if (a % 1.0 == 0.0) a.toInt().toString() else a.toString())
                                }
                            }
                        }, Modifier.width(dp(190)), height = 52)
                        Text(if (kotlin.math.abs(pRem) < 0.005) "المجموع مطابق ✓" else (if (pRem > 0) "فاضل " else "زيادة ") + money(kotlin.math.abs(pRem)) + " ج.م",
                            color = if (kotlin.math.abs(pRem) < 0.005) Pal.tealDeep else Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(8)))
                    pShares.forEachIndexed { idx, r ->
                        val row = r
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Text("فرد ${row.person}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(80)))
                            GhostBtn(Pay.label(row.method), {
                                val i = methods.indexOf(row.method)
                                val next = methods[(if (i < 0) 0 else (i + 1) % methods.size)]
                                pShares[idx] = row.copy(method = next)
                            }, Modifier.width(dp(170)), height = 48)
                            BigField(row.amount, { v -> pShares[idx] = row.copy(amount = v.filter { c -> c.isDigit() || c == '.' || c == ',' }) }, "0", Modifier.width(dp(140)), height = 48, keyboardNumbers = true)
                            Text(if (Pay.isCash(row.method)) "كاش" else "تحويل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                    }
                    Spacer(Modifier.height(dp(8)))
                }
                if (splitOn) {
                    LaunchedEffect(splitOn) { if (added.isEmpty()) added += methods.first() }
                    Spacer(Modifier.height(dp(12)))
                    Text("اختار طريقة دفع من القايمة واكتب مبلغها — الباقي بيروح آجل على العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    added.forEach { m ->
                        Column(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(Pay.label(m), fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Spacer(Modifier.weight(1f))
                                Text("الباقي هنا", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                                    modifier = Modifier.clickable {
                                        val others = added.filter { it != m }.sumOf { partRaw[it]?.toDoubleOrNull() ?: 0.0 }
                                        val remv = Math.round((finalTotal - others).coerceAtLeast(0.0) * 100.0) / 100.0
                                        partRaw[m] = if (remv % 1.0 == 0.0) remv.toInt().toString() else remv.toString()
                                    }.padding(horizontal = dp(8), vertical = dp(2)))
                                Text("مسح ✕", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                                    modifier = Modifier.clickable { added.remove(m); partRaw.remove(m); partComm.remove(m) }.padding(horizontal = dp(8), vertical = dp(2)))
                            }
                            Spacer(Modifier.height(dp(4)))
                            BigField(partRaw[m] ?: "", { partRaw[m] = it.filter { c -> c.isDigit() || c == '.' } }, "0", Modifier.fillMaxWidth(), height = 48, keyboardNumbers = true)
                            if (!Pay.isCash(m) && (partRaw[m]?.toDoubleOrNull() ?: 0.0) > 0) {
                                Spacer(Modifier.height(dp(3)))
                                BigField(partComm[m] ?: (store.commDefault(m).let { if (it > 0) (if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()) else "" }),
                                    { partComm[m] = it.filter { c -> c.isDigit() || c == '.' } }, "عمولة", Modifier.fillMaxWidth(), height = 42, keyboardNumbers = true)
                            }
                        }
                        Spacer(Modifier.height(dp(8)))
                    }
                    val remainingMethods = methods.filter { it !in added }
                    if (remainingMethods.isNotEmpty()) {
                        Box {
                            GhostBtn("+ أضف طريقة دفع (${remainingMethods.size})", { addMenu = true }, Modifier.fillMaxWidth(), height = 50)
                            androidx.compose.material3.DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }, modifier = Modifier.background(Pal.white)) {
                                remainingMethods.forEach { m ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(Pay.label(m), fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
                                        onClick = {
                                            val rv = Math.round(splitRem.coerceAtLeast(0.0) * 100.0) / 100.0
                                            added.add(m); addMenu = false
                                            if (rv > 0.004 && (partRaw[m] ?: "").isBlank()) partRaw[m] = if (rv % 1.0 == 0.0) rv.toInt().toString() else rv.toString()
                                        })
                                }
                            }
                        }
                        Spacer(Modifier.height(dp(8)))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text("اتدفع", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Spacer(Modifier.weight(1f))
                        Text("${money(splitParts.sumOf { it.amount })} ج.م", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    if (splitOver) Text("المجموع أكبر من الفاتورة بـ ${money(-splitRem)} ج.م. صحّح.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    else if (splitRem > 0.004) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Text("الباقي آجل على العميل", color = Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text("${money(splitRem)} ج.م", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head, color = Pal.amber)
                        }
                        CustBlock(splitRem)
                    } else if (splitParts.isNotEmpty()) Text("المجموع بيساوي الفاتورة بالظبط", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (dOn) Text("رسوم التوصيل ${money(feeVal)} ج.م بيدفعها العميل للمندوب كاش، خارج الأسطر دي.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                } else if (cash) {
                    Spacer(Modifier.height(dp(12)))
                    Text("المستلم من العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(received, { receivedRaw = it.filter { c -> c.isDigit() || c == '.' } }, "0", Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(14)))
                    if (short > 0) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Text("ناقص من المطلوب", color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text("${money(short)} ج.م", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head, color = Pal.red)
                        }
                        Spacer(Modifier.height(dp(4)))
                        if (r <= 0.004) Text("اكتب المبلغ المستلم، أو اختار «آجل» لو العميل ما دفعش حاجة.", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                        else if (partialBad) Text("المستلم أقل من رسوم التوصيل. صحّح المبلغ.", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                        else {
                            Spacer(Modifier.height(dp(8)))
                            Text("هل العميل آجل؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                            Spacer(Modifier.height(dp(6)))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                Chip("أيوه، الباقي آجل", askCredit == true, { askCredit = true }, Modifier.weight(1f))
                                Chip("لا، هصحّح المبلغ", askCredit == false, { askCredit = false }, Modifier.weight(1f))
                            }
                            if (askCredit == false) Text("صحّح المبلغ المستلم لحد ما يغطي المطلوب.", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                            if (askCredit == true) {
                                Spacer(Modifier.height(dp(6)))
                                Text("هيدخل الدرج ${money(r - (if (dOn) feeVal else 0.0))} ج.م والباقي ${money(short)} ج.م آجل على العميل.", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                CustBlock(short)
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Text("الباقي", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text("${money(if (change > 0) change else 0.0)} ج.م", fontSize = fs(26), fontWeight = FontWeight.Bold,
                                fontFamily = Head, color = if (change > 0) Pal.tealDeep else Pal.ink)
                        }
                        if (cash && !splitOn && change > 0.004) {
                            Spacer(Modifier.height(dp(8)))
                            // الباقي بالقرش بالظبط: مفيش تقريب. والكاشير بيقول الفكة رايحة فين
                            Text("الباقي بالقرش بالظبط — مفيش تقريب. الفكة رايحة فين؟", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            Spacer(Modifier.height(dp(6)))
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                Chip("أرجّعله الفكة كاش", !keepChange && !keepPending, { keepChange = false; keepPending = false }, Modifier.weight(1f))
                                Chip("رصيد على العميل", keepChange, { keepChange = true; keepPending = false }, Modifier.weight(1f))
                                Chip("معلّق — هياخده بعدين", keepPending, { keepPending = true; keepChange = false }, Modifier.weight(1f))
                            }
                            if (keepChange) {
                                Spacer(Modifier.height(dp(4)))
                                Text("الباقي مش هيتدفع للعميل: هيتسجل رصيد في حسابه ويتخصم من فاتورته الجاية. اختار العميل:", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                CustBlock(0.0)
                            }
                            if (keepPending) {
                                Spacer(Modifier.height(dp(4)))
                                Text("الباقي هيفضل في الدرج معلّق باسم العميل، وبيبان في تقفيل اليوم والوردية لحد ما يتسلّم.", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                    }
                } else if (credit || method == "cheque") {
                    CustBlock(finalTotal)
                } else {
                    Spacer(Modifier.height(dp(12)))
                    Text("عمولة التحويل (لو العميل دفعها)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(commText, { commRaw = it.filter { c -> c.isDigit() || c == '.' } }, "0 (من غير عمولة)",
                        Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
                    if (commission > 0) {
                        Spacer(Modifier.height(dp(10)))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Text("العميل هيدفع", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text("${money(finalTotal + commission)} ج.م", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                        Spacer(Modifier.height(dp(4)))
                        Text("الفاتورة ${money(finalTotal)} ج.م + عمولة ${money(commission)} ج.م",
                            color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(14)))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.tealSoft)
                            .padding(horizontal = dp(14), vertical = dp(12))
                    ) {
                        Text(
                            "العمولة بتتسجل لوحدها في سجل العمليات، ومش بتتحسب في المبيعات." +
                                " الفاتورة بتتسجل ${Pay.label(method)} ومفيش باقي.",
                            color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
                        )
                    }
                }
            }
        }
    )
}

@Composable
internal fun ReturnDialog(store: Store, user: User, preselect: Invoice? = null, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    // الفواتير اللي ممكن ترجع: أطول مدة من الاتنين (المعيب أو السليم)، والرفض بيتقرر بعد اختيار السبب
    val cutoff = java.time.LocalDate.now().minusDays(Math.max(store.returnDays(), store.returnDaysDefective()).toLong()).toString()
    val recent = store.db.invoices.filter { it.status == "sale" && it.ts.take(10) >= cutoff && !store.fullyReturned(it) }.sortedByDescending { it.id }
    var sel by remember { mutableStateOf<Invoice?>(preselect) }
    var pickQ by remember { mutableStateOf("") }
    val qtys = remember { mutableStateMapOf<String, Int>() }
    var method by remember { mutableStateOf("") }
    val inv = sel
    fun key(l: SaleLine) = l.itemId + "|" + l.unit
    val pcs = remember { mutableStateMapOf<String, Int>() }   // قطع مرتجعة من سطر علبة
    var ovr by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val qtxt = remember { mutableStateMapOf<String, String>() }
    var lossRaw by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    var otherReason by remember { mutableStateOf("") }
    var damaged by remember { mutableStateOf(false) }
    var retPin by remember { mutableStateOf("") }
    var retMgr by remember { mutableStateOf<User?>(null) }
    var lockTick by remember { mutableStateOf(0) }
    val lockedSec = remember(lockTick) { store.pinLockedSeconds() }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); lockTick++ } }
    val isManager = user.role == "manager"
    val retLimit = store.db.settings.returnPinLimit
    // الحد التراكمي: مرتجعات الموظف قبل كده في الشيفت + المرتجع الحالي
    val priorRefunds = if (isManager) 0.0 else store.empShiftRefunds(user)
    fun fillAll(i: Invoice) { pcs.clear(); qtxt.clear(); i.lines.forEach { l -> qtys[key(l)] = store.returnableQty(i, l); val rest = store.returnablePieces(i, l) - store.returnableQty(i, l) * l.unit; if (l.unit > 1 && rest > 0) pcs[key(l)] = rest } }
    val picks = if (inv == null) emptyList() else inv.lines.flatMap { l ->
        val a = (qtys[key(l)] ?: 0).takeIf { it > 0 }?.let { listOf(l.copy(qty = it)) } ?: emptyList()
        val b = if (l.unit > 1) (pcs[key(l)] ?: 0).takeIf { it > 0 }?.let { listOf(l.copy(qty = it, unit = 1, price = l.price / l.unit, fromUnit = l.unit)) } ?: emptyList() else emptyList()
        a + b
    }
    val autoAmount = if (inv == null) 0.0 else store.returnValue(inv, picks)
    val ovrVal = if (ovr.isBlank()) null else parseNum(ovr).value
    val amount = ovrVal ?: autoAmount
    val split = if (inv == null) (0.0 to 0.0) else store.creditSplit(inv, amount)
    val refund = split.second
    val lossText = lossRaw ?: (inv?.deliveryFee?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "")
    val lossVal = lossText.toDoubleOrNull() ?: 0.0
    val canFail = inv != null && inv.delivery && !store.failedDelivery(inv.id)
    val rMethod = if (failed && inv != null) (if (inv.payMethod == Pay.CREDIT) Pay.CASH else inv.payMethod) else method
    WideAlertDialog(width = 568, 
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            if (inv == null) TextButton(tip = "إغلاق", onClick = onDismiss) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) }
            else {
                val needReason = !isManager && !failed
                val needPin = needReason && refund + priorRefunds > retLimit
                val reasonOk = reason.isNotBlank() && (reason != "أخرى" || otherReason.isNotBlank())
                val ageNote = if (inv == null || failed) null else store.returnAgeProblem(inv.ts, if (reason == "أخرى") otherReason else reason)
                // مبلغ يدوي مكتوب ومش مفهوم = يمنع التأكيد برسالة، زي سعر المقاس بالظبط (مفيش رجوع صامت للمقترح)
                val ovrBad = ovr.isNotBlank() && ovrVal == null
                val canConfirm = !ovrBad && ageNote == null && picks.isNotEmpty() && (failed || refund <= 0 || method.isNotBlank()) && (!needReason || reasonOk) && (!needPin || retMgr != null)
                TextButton(enabled = canConfirm, onClick = {
                val err = store.returnItems(inv.id, picks, if (refund > 0) rMethod else Pay.CASH, user, ovrVal, failed, if (failed) lossVal else 0.0, if (reason == "أخرى") otherReason.trim() else reason.trim(), damaged, if (needPin) retMgr?.name ?: "" else "")
                if (err != null) onDone(err)
                else if (failed) onDone("فشل توصيل ${ltr("#${inv.id}")}: رجعت الأصناف للمخزون" + (if (lossVal > 0) " · ${money(lossVal)} ج.م للمندوب اتسجلوا مصروف" else ""))
                else onDone(if (split.first > 0) "اتسجل المرتجع واتخصم ${money(split.first)} ج.م من اللي على العميل" + (if (refund > 0) " · رجّع له ${money(refund)} ج.م" else "")
                            else "اتسجل المرتجع ${money(amount)} ج.م ورجعت الكميات للمخزون")
            }) { Text("تأكيد المرتجع", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (canConfirm) Pal.red else Pal.ink2) }
            }
        },
        dismissButton = { if (inv != null) TextButton(tip = "رجوع", onClick = { if (preselect != null) onDismiss() else { sel = null; qtys.clear(); pcs.clear(); qtxt.clear(); ovr = ""; method = ""; failed = false; lossRaw = null } }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (inv == null) "إرجاع من فاتورة" else "مرتجع فاتورة ${ltr("#${inv.id}")}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520))) {
                if (inv == null) {
                    PageSearchField(pickQ, { pickQ = it }, "دوّر برقم الفاتورة أو اسم العميل أو المبلغ", keyLabel = "بحث")
                    Spacer(Modifier.height(dp(10)))
                    val shown = if (pickQ.isBlank()) recent else recent.filter { i ->
                        searchRow(pickQ, i.total, i.id.toString(), i.customerName, i.sellerName, i.deliveryName)
                    }
                    if (recent.isEmpty()) Text("مفيش فواتير آخر ١٤ يوم", fontSize = fs(18), fontFamily = Body)
                    else if (shown.isEmpty()) Text("مفيش فاتورة مطابقة لـ «$pickQ» — جرّب رقم أو اسم تاني، أو امسح البحث", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    else if (pickQ.isNotBlank()) Text("المعروض ${shown.size} من ${recent.size} فاتورة", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    shown.forEach { i ->
                        Row(Modifier.fillMaxWidth().clickable { sel = i }.padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("فاتورة ${ltr("#${i.id}")} — ${money(i.total)} ج.م · ${Pay.label(i.payMethod)}" + (if (i.delivery) " · توصيل: ${i.deliveryName}" else ""), fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(fmtTime(i.ts) + " — " + i.lines.joinToString("، ") { it.fullLabel }, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text("اختار", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                        }
                        HLine()
                    }
                } else {
                    Text("اضبط الكمية اللي اترجعت من كل صنف", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    inv.lines.forEach { l ->
                        val curP = pcs[key(l)] ?: 0
                        val left = store.returnablePieces(inv, l)
                        val cur = qtys[key(l)] ?: 0
                        val max = if (l.unit > 1) (left - curP) / l.unit + cur else store.returnableQty(inv, l)
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Column(Modifier.weight(1f)) {
                                Text(l.label, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("اتباع ${l.qtyText}" + (if (l.scale > 1) " · ${money(l.price)} ج.م للـ${l.unitWord}" else "") + (if (max < l.qty) " · اترجع ${if (l.scale > 1) fmtQ(l.qty - max, l.scale) else (l.qty - max).toString()}" else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            if (max > 0 && l.scale > 1) {
                                BigField(qtxt[key(l)] ?: (if (cur > 0) fmtQ(cur, l.scale) else ""), { v ->
                                    val raw = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(9)
                                    // قيمة محلية بدل smart cast على خاصية من موديول تاني (مش مسموح)
                                    val pv: Double? = parseNum(raw).value
                                    val t = if (pv == null) raw else plainNum(pv)
                                    qtxt[key(l)] = t
                                    qtys[key(l)] = minOf(parseQ(t, l.scale) ?: 0, max).coerceAtLeast(0)
                                }, "ال${l.unitWord} (حتى ${fmtQty(max, l.scale, l.unitWord)})", Modifier.width(dp(190)), height = 50, keyboardNumbers = true, onEnter = {})
                            } else if (max > 0) {
                                StepBtn("−") { if (cur > 0) qtys[key(l)] = cur - 1 }
                                Text("$cur", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                                StepBtn("+") { if (cur < max) qtys[key(l)] = cur + 1 }
                            } else if (left <= 0) Text("اترجع بالكامل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                        if (l.unit > 1 && left > 0) {
                            Row(Modifier.fillMaxWidth().padding(bottom = dp(6)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                Column(Modifier.weight(1f)) {
                                    Text("أو قطع من العلبة دي", fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text("القطعة = ${money(l.price / l.unit)} ج.م (سعر العلبة ÷ ${l.unit})", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                                }
                                StepBtn("−") { if (curP > 0) pcs[key(l)] = curP - 1 }
                                Text("$curP", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                                StepBtn("+") { if (left - cur * l.unit - curP > 0) pcs[key(l)] = curP + 1 }
                            }
                        }
                        HLine()
                    }
                    Spacer(Modifier.height(dp(8)))
                    GhostBtn("رجّع كل المتبقي", { fillAll(inv) }, Modifier.fillMaxWidth(), height = 46)
                    if (canFail) {
                        Spacer(Modifier.height(dp(10)))
                        Row(Modifier.fillMaxWidth().clickable { failed = !failed; if (failed) { fillAll(inv); ovr = "" } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                            androidx.compose.material3.Checkbox(checked = failed, onCheckedChange = { failed = it; if (it) { fillAll(inv); ovr = "" } }, modifier = Modifier.graphicsLayer(scaleX = 1.4f, scaleY = 1.4f))
                            Column { Text("فشل توصيل (العميل مستلمش)", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                                Text("بيرجّع كل الأصناف للمخزون ويلغي الفاتورة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body) }
                        }
                        if (failed) {
                            Spacer(Modifier.height(dp(6)))
                            Text("اللي هتدفعه للمندوب (توصيل ${money(inv.deliveryFee)} ج.م) هيتسجل مصروف على المحل (تقدر تغيّره):", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            BigField(lossText, { lossRaw = it.filter { c -> c.isDigit() || c == '.' } }, "0", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true, onEnter = {})
                            Text("العميل: ${inv.deliveryName} · ${inv.deliveryPhone}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                    }
                    Spacer(Modifier.height(dp(12)))
                    // سبب المرتجع (إجباري للموظف) + تالف
                    if (!failed) {
                        Text("سبب المرتجع" + (if (!isManager) " (إجباري)" else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                            listOf("عيب في المنتج", "العميل غيّر رأيه", "غلط في الفاتورة", "أخرى").chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    pair.forEach { r0 -> Chip(r0, reason == r0, { reason = if (reason == r0) "" else r0 }, Modifier.weight(1f), stretch = true) }
                                    repeat(2 - pair.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        if (reason == "أخرى") {
                            Spacer(Modifier.height(dp(6)))
                            BigField(otherReason, { otherReason = it.take(80) }, "اكتب السبب", Modifier.fillMaxWidth(), height = 54, onEnter = {})
                        }
                        // المدة حسب السبب: المعيب ليه مدة تانية، ولو الاتنين مقفولين مفيش مرتجع خالص
                        run {
                            val note = if (failed) null else store.returnAgeProblem(inv.ts, if (reason == "أخرى") otherReason else reason)
                            Spacer(Modifier.height(dp(6)))
                            // الصفر معناه «مقفول» — بنكتبها بالكلام بدل «٠ يوم»
                            val dDay = store.returnDaysDefective()
                            val sDay = store.returnDays()
                            val dTxt = if (dDay <= 0) "مقفول" else "$dDay يوم"
                            val sTxt = if (sDay <= 0) "مقفول" else "$sDay يوم"
                            Text("المدة: المعيب $dTxt · غيره $sTxt",
                                color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            if (note != null) {
                                Spacer(Modifier.height(dp(4)))
                                Text("✕ " + note, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                        run {
                            val needReason2 = !isManager && !failed
                            val needPin2 = needReason2 && refund + priorRefunds > retLimit
                            val reasonOk2 = reason.isNotBlank() && (reason != "أخرى" || otherReason.isNotBlank())
                            val missing = mutableListOf<String>()
                            if (picks.isNotEmpty()) {
                                if (needReason2 && reason.isBlank()) missing += "اختار السبب"
                                if (needReason2 && reason == "أخرى" && otherReason.isBlank()) missing += "اكتب السبب"
                                if (!failed && refund > 0 && method.isBlank()) missing += "اختار طريقة رد الفلوس"
                                if (needPin2 && retMgr == null) missing += "محتاج كود المدير"
                            }
                            if (missing.isNotEmpty()) {
                                Spacer(Modifier.height(dp(6)))
                                Text("لسه: " + missing.joinToString(" · "), color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                        Spacer(Modifier.height(dp(8)))
                        Row(Modifier.fillMaxWidth().clickable { damaged = !damaged }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                            androidx.compose.material3.Checkbox(checked = damaged, onCheckedChange = { damaged = it }, modifier = Modifier.graphicsLayer(scaleX = 1.4f, scaleY = 1.4f))
                            Column { Text("المرتجع تالف", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("مش هيترجع للمخزون — هيتسجل هالك بالتكلفة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body) }
                        }
                        Spacer(Modifier.height(dp(10)))
                    }
                    Text("قيمة المرتجع المقترحة ${money(autoAmount)} ج.م" + (if (inv.discount > 0) " (بعد نصيبه من الخصم)" else ""), fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Text("المبلغ اللي هيترد (تقدر تغيّره):", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(ovr, { ovr = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, money(autoAmount), Modifier.weight(1f), height = 54, keyboardNumbers = true, onEnter = {})
                        if (ovr.isNotBlank()) GhostBtn("الافتراضي", { ovr = "" }, Modifier.width(dp(130)), height = 54)
                    }
                    if (ovrVal != null && ovrVal > inv.total) Text("المبلغ أكبر من قيمة الفاتورة (${money(inv.total)})", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (ovr.isNotBlank() && ovrVal == null) Text("المبلغ «${ovr.trim()}» مش مفهوم — اكتبه بنقطة عشرية، مثلاً 12.50", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    if (inv.payMethod == Pay.CREDIT && amount > 0) {
                        val owed = store.balanceOf(inv.customerId)
                        Spacer(Modifier.height(dp(6)))
                        Text("فاتورة آجل على ${inv.customerName}: عليه دلوقتي ${money(owed)} ج.م. هيتخصم ${money(split.first)} ج.م فيبقى عليه ${money((owed - split.first).coerceAtLeast(0.0))} ج.م",
                            color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (refund > 0) Text("المرتجع أكبر من الدين: رجّع للعميل ${money(refund)} ج.م", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    if (failed) {
                        Spacer(Modifier.height(dp(8)))
                        Text("الفاتورة ${money(amount)} ج.م بتتلغي (العميل ما دفعش) · مصروف توصيل فاشل ${money(lossVal)} ج.م", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    } else if (refund > 0) {
                        Spacer(Modifier.height(dp(10)))
                        Text("تم رد المبلغ ${money(refund)} ج.م: كاش من الدرج أم تحويل؟", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        PayMethodsRow(store, method, { method = it }, cashLabel = "كاش من الدرج",
                            extra = if (inv != null && inv.customerId.isNotBlank()) listOf("balance" to "رصيد للعميل") else emptyList())
                    }
                    if (!isManager && !failed && refund + priorRefunds > retLimit) {
                        Spacer(Modifier.height(dp(10)))
                        Text(if (priorRefunds > 0.004) "مرتجعاتك في الشيفت (${money(priorRefunds)} ج.م) + المرتجع ده هتعدّي ${money(retLimit)} ج.م — محتاج موافقة المدير:"
                            else "المرتجع فوق ${money(retLimit)} ج.م — محتاج موافقة المدير:", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        BigField(retPin, { v ->
                            retPin = v.filter { c -> c.isDigit() }.take(4)
                            retMgr = store.tryManagerPin(retPin)
                        }, "كود المدير", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                        if (lockedSec > 0) Text("محاولات كتير غلط. الكود اتقفل $lockedSec ثانية، استنى شوية.", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        else if (retMgr != null) Text("تمام، المدير ${retMgr!!.name} وافق", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        else if (retPin.length >= 4) Text("الكود مش صح", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    }
                }
            }
        }
    )
}

/** زرارين: قطعة بسعرها وعلبة بسعرها */
@Composable
internal fun PackBtns(item: Item, onClick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
        Box(Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.sand).clickable { onClick(1) }.padding(horizontal = dp(8), vertical = dp(7))) {
            Text("قطعة ${money(item.salePrice)}", color = Pal.ink, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
        }
        Box(Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.tealDeep).clickable { onClick(2) }.padding(horizontal = dp(8), vertical = dp(7))) {
            Text("علبة ${money(item.packSale)}", color = Pal.white, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
        }
    }
}

/** طباعة تلقائية بعد البيع الناجح على طابعة ويندوز الافتراضية (لو شغالة من الإعدادات) */
private var autoPrintWarned = false
private val lastPrintMsgState = mutableStateOf("")
private var lastPrintMsg: String
    get() = lastPrintMsgState.value
    set(v) { lastPrintMsgState.value = v }
private fun autoPrintReceipt(store: Store, invId: Long, toast: (String) -> Unit, saveNote: String? = null) {
    if (!store.db.settings.autoPrint) return
    val inv = store.db.invoices.firstOrNull { it.id == invId && it.status == "sale" } ?: return
    Thread {
        val err = pos.print.Printers.print(pos.print.Receipt.render(inv, store.db.settings.shopName, logo = Logo.buffered(store.db.settings.logoPng), brandMode = store.db.settings.brandMode, acctBal = if (inv.customerId.isNotBlank()) store.balanceAsOf(inv.customerId, inv.ts) else null, opts = pos.print.PrintOpts.of(store.db.settings), taxRateOf = { id -> store.taxRateOf(id) }), store.db.settings, silent = true, noPrinter = saveNote ?: pos.print.Printers.NO_PRINTER)
        // الطباعة التلقائية في السكات: لو مفيش طابعة بنقولها مرة واحدة في الجلسة، مش مع كل بيعة
        lastPrintMsg = err ?: "طبعت الفاتورة ${ltr("#${inv.id}")} على الطابعة"
        if (err != null && !autoPrintWarned) { autoPrintWarned = true; toast(err) }
    }.start()
}

/** استعلام عن حساب عميل: باركود العميل أو بحث بالاسم/التليفون، بيطلع الرصيد وآخر الحركات وتقرير مطبوع صغير */
@Composable
private fun AccountInquiryDialog(store: Store, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<Customer?>(null) }
    val digits = q.filter { it.isDigit() }
    if (sel == null && digits.length == 8) store.customerByBarcode(digits)?.let { sel = it; q = "" }
    val found = if (sel != null || q.isBlank()) emptyList() else store.db.customers.filter { it.name.contains(q.trim()) || it.phone.contains(q.trim()) }.take(6)
    val c = sel
    var byDate by remember { mutableStateOf(false) }
    var fromD by remember { mutableStateOf("") }
    var toD by remember { mutableStateOf("") }
    fun parseD(d: String): String? {
        val digits = d.filter { ch -> ch.isDigit() }
        if (digits.length != 8) return null
        return try { java.time.LocalDate.of(digits.substring(4).toInt(), digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt()).toString() } catch (e: Exception) { null }
    }
    fun showD(d: String): String { val iso = parseD(d); return if (iso == null) d else dmy(iso) }
    val fromIso = if (byDate) parseD(fromD) else null
    val toIso = if (byDate) parseD(toD) else null
    fun inRange(st: List<Store.StmtLine>) = st.filter { l -> val d = l.ts.substringBefore('T'); (fromIso == null || d >= fromIso) && (toIso == null || d <= toIso) }
    val dateBad = byDate && ((fromD.isNotEmpty() && fromIso == null) || (toD.isNotEmpty() && toIso == null) || (fromIso != null && toIso != null && fromIso > toIso))
    WideAlertDialog(width = 648, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            if (c != null) TextButton(tip = "اطبع التقرير", enabled = !dateBad, onClick = {
                val bal = store.balanceOf(c.id); val st = inRange(store.statement(c.id))
                val rt = if (byDate && (fromIso != null || toIso != null)) "الفترة: " + (if (fromIso != null) "من " + fmtDate(fromIso) else "") + (if (toIso != null) " إلى " + fmtDate(toIso) else "") else ""
                Thread {
                    val err = pos.print.Printers.print(pos.print.Receipt.renderStatement(c.name, c.phone, store.db.settings.shopName, bal, st, pos.data.nowStamp(), rt), store.db.settings)
                    toast(err ?: "اتطبع تقرير حساب ${c.name}")
                }.start()
            }) { Text("اطبع التقرير", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onDismiss) { Text("إغلاق", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("استعلام عن حساب عميل", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(600)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                BigField(q, { q = it; if (sel != null) sel = null }, "اقرا باركود العميل أو اكتب الاسم أو التليفون…", Modifier.fillMaxWidth(), height = 58)
                found.forEach { x -> Chip(x.name + (if (x.phone.isNotBlank()) "  ·  " + x.phone else ""), false, { sel = x; q = "" }, Modifier.fillMaxWidth()) }
                if (c == null && q.isNotBlank() && found.isEmpty() && digits.length != 8) Text("مفيش عميل بالاسم أو التليفون ده", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                if (c != null) {
                    val bal = store.balanceOf(c.id)
                    val st = inRange(store.statement(c.id))
                    Text(c.name + (if (c.phone.isNotBlank()) "  ·  " + c.phone else ""), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text(if (bal > 0.009) "عليه ${money(bal)} ج.م" else if (bal < -0.009) "له رصيد ${money(-bal)} ج.م" else "الحساب مقفول",
                        color = if (bal < -0.009) Pal.tealDeep else if (bal > 0.009) Pal.red else Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
                    HLine()
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        Chip("آخر 20 حركة", !byDate, { byDate = false }, Modifier.weight(1f))
                        Chip("اختار فترة", byDate, { byDate = true }, Modifier.weight(1f))
                    }
                    if (byDate) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        BigField(fromD, { v -> fromD = v.filter { ch -> ch.isDigit() || ch == '-' }.take(10) }, "من تاريخ", Modifier.weight(1f), height = 52, keyboardNumbers = true)
                        BigField(toD, { v -> toD = v.filter { ch -> ch.isDigit() || ch == '-' }.take(10) }, "إلى تاريخ", Modifier.weight(1f), height = 52, keyboardNumbers = true)
                    }
                    if (byDate && fromD.isEmpty() && toD.isEmpty()) Text("اكتب التاريخ يوم-شهر-سنة، مثال 25-11-2026", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    if (byDate && !dateBad && (fromIso != null || toIso != null)) Text("الفترة: " + (if (fromIso != null) "من " + showD(fromD) else "") + (if (toIso != null) "  إلى " + showD(toD) else ""), color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (dateBad) Text("التاريخ مش مظبوط (مثال 25-11-2026)", color = Pal.red, fontSize = fs(16), fontFamily = Body)
                    else if (byDate && st.size > 20) Text("الفترة فيها ${st.size} حركة، هيتطبع آخر 20 منهم", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Text("آخر الحركات", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    ScrollCol(Modifier.heightIn(max = dp(250)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                        if (st.isEmpty()) Text("مفيش حركات", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        st.takeLast(20).asReversed().forEach { l ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(l.text, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(l.ts.replace("T", " ").take(16), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                                }
                                Text((if (l.amount > 0) "زاد " else "قل ") + money(Math.abs(l.amount)), color = if (l.amount > 0) Pal.amber else Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                    }
                }
            }
        }
    )
}

/** شريط هادي تحت الأصناف: آخر اللي اتباع النهاردة، دوسة واحدة ترجّعه للفاتورة. بيملا الفراغ بحاجة مفيدة مش بفراغ */
/** لما البحث مايلاقيش حاجة: العمود بيتحول لاختيارات حقيقية بدل فراغ — آخر ما اتباع النهاردة والأكثر مبيعًا */
@Composable
private fun QuickPickPanel(message: String, recent: List<Item>, movers: List<Item>, modifier: Modifier = Modifier, onAdd: (Item) -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(dp(16))).background(Pal.chipBg)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(16)))
            .padding(dp(16)),
        verticalArrangement = Arrangement.spacedBy(dp(10))
    ) {
        Text(message, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
        if (recent.isEmpty() && movers.isEmpty()) {
            Text("ضيف أصناف من شاشة المخزون عشان تبيع.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
        } else {
            LazyCol(Modifier.fillMaxWidth().weight(1f)) {
                if (recent.isNotEmpty()) item { PickSection("آخر ما اتباع النهاردة", recent, onAdd) }
                if (movers.isNotEmpty()) item { PickSection("الأكثر مبيعًا", movers, onAdd) }
            }
        }
    }
}

@Composable
private fun PickSection(title: String, list: List<Item>, onAdd: (Item) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = dp(10)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        Text(title, color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Head)
        list.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                row.forEach { it ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(dp(12))).background(Pal.white)
                            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(12)))
                            .clickable { onAdd(it) }.padding(horizontal = dp(12), vertical = dp(9)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(it.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(dp(8)))
                        Text(money(it.salePrice), color = Pal.accent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun LastSoldStrip(recent: List<Item>, invoices: Int, total: Double, modifier: Modifier = Modifier, onAdd: (Item) -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(dp(16)))
            .background(Pal.chipBg)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(16)))
            .padding(horizontal = dp(16), vertical = dp(12)),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("آخر ما اتباع النهاردة", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f), maxLines = 1)
            Text("النهاردة: $invoices فاتورة · ${money(total)} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically
        ) {
            recent.forEach { it ->
                Row(
                    Modifier.clip(RoundedCornerShape(dp(12)))
                        .background(Pal.white)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(12)))
                        .clickable { onAdd(it) }
                        .padding(horizontal = dp(14), vertical = dp(9)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(it.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(dp(8)))
                    Text(money(it.salePrice), color = Pal.accent, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
            }
        }
        Text("دوس على أي حاجة تبيعها تاني", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
    }
}

/** زرار ورق مضغوط لشريط الأدوات الشمال: سطر واحد بس، بنصه الكامل */
@Composable
private fun PaperBtn(label: String, height: androidx.compose.ui.unit.Dp, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(dp(12))).background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(12)))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) Pal.ink else Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
    }
}

/** «عرض سعر»: جنب الطابعة، بنفس الشكل — بيسجّل عرض برقمه ويطبعه من غير ما يخصم مخزون أو يقفل الفاتورة */
@Composable
private fun QuoteBtn(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.width(dp(104)).clip(RoundedCornerShape(dp(16))).background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(16)))
            .clickable(enabled = enabled) { onClick() },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("عرض سعر", color = if (enabled) Pal.ink else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(dp(4)))
        Text("مش فاتورة", color = Pal.ink2, fontSize = fs(12), fontFamily = Body, maxLines = 1, softWrap = false)
    }
}

/** زرار الطابعة على شاشة البيع: نقطة ملوّنة بتقول آخر طباعة نجحت ولا فشلت، والضغط بيفتح حالة الطابعة */
@Composable
private fun PrinterBtn(msg: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val dot = when {
        msg.isEmpty() -> Pal.ink2
        msg.startsWith("⚠️") || msg.contains("مش") || msg.contains("مفيش") -> Pal.red
        else -> Pal.teal
    }
    Column(
        modifier.width(dp(104)).clip(RoundedCornerShape(dp(16))).background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(16)))
            .clickable { onClick() },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("الطابعة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
        Spacer(Modifier.height(dp(6)))
        Box(Modifier.size(dp(10)).clip(RoundedCornerShape(dp(5))).background(dot))
    }
}

/** حالة الطابعة: الاسم الافتراضي، آخر رسالة طباعة، وزرار تجربة — عشان رسالة الطابعة تفضل موجودة بعد ما التنبيه يختفي */
@Composable
private fun PrinterDialog(store: Store, onDismiss: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    val name = remember { pos.print.Printers.defaultPrinterName() }
    val msg = lastPrintMsgState.value
    WideAlertDialog(
        width = 608,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "جرّب", enabled = !busy, onClick = {
                busy = true
                Thread {
                    val err = pos.print.Printers.print(pos.print.Printers.testImage(store.db.settings.shopName), store.db.settings, silent = true, noPrinter = "مفيش طابعة متسجلة على الجهاز — اتأكد من إعدادات الطباعة الأول")
                    lastPrintMsg = err ?: "طبعت صفحة تجربة على الطابعة"
                    busy = false
                }.start()
            }) { Text(if (busy) "بتبعت…" else "جرّب طباعة", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onDismiss) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("الطابعة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560))) {
                Text("الطابعة الافتراضية", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(4)))
                Text(if (name.isBlank()) "مفيش طابعة متعرّفة على الجهاز" else name, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(14)))
                Text("آخر رسالة", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(4)))
                Text(if (msg.isBlank()) "لسه مطبعتش حاجة من البرنامج على الجهاز ده" else msg, color = if (msg.startsWith("⚠️")) Pal.red else Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(14)))
                Text("الطباعة بتحصل لوحدها بعد كل فاتورة لو «طباعة تلقائية» شغالة في الإعدادات.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }
        }
    )
}

/** سهم صغير مستقل لتحريك نافذة الشرايط شريحة كاملة — مش شريحة مقطوعة */
@Composable
private fun ChipArrow(right: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sh = RoundedCornerShape(dp(10))
    Box(modifier.size(dp(34)).clip(sh).background(Pal.chipBg)
        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), sh)
        .clickable { onClick() }, contentAlignment = Alignment.Center) {
        // المثلث مرسوم مش حرف: الحروف بتتعكس في الاتجاه العربي فالسهم يبان عكس اللي بيعمله
        androidx.compose.foundation.Canvas(Modifier.size(dp(9))) {
            val w = size.width; val h = size.height
            val path = androidx.compose.ui.graphics.Path()
            if (right) { path.moveTo(0f, 0f); path.lineTo(w, h / 2f); path.lineTo(0f, h) }
            else { path.moveTo(w, 0f); path.lineTo(0f, h / 2f); path.lineTo(w, h) }
            path.close()
            drawPath(path, color = Pal.ink)
        }
    }
}

/** شريحة مقاس/لون في اختيار الخانة: الفاضل مكتوب جنبها، واللي خلص مقفول ومكتوب عليه «خلص» */
@Composable
private fun VCellChip(text: String, left: Int, on: Boolean, onClick: () -> Unit) {
    val dead = left <= 0
    Column(
        Modifier.clip(RoundedCornerShape(dp(12)))
            .background(if (dead) Pal.chipBg else if (on) Pal.tealSoft else Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(if (on) 2f else 1.5f), if (dead) Pal.hair else if (on) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
            .then(if (dead) Modifier else Modifier.clickable { onClick() })
            .padding(horizontal = dp(16), vertical = dp(9)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text, color = if (dead) Pal.ink2 else if (on) Pal.tealDeep else Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
        Text(if (dead) "خلص" else "فاضل " + left, color = if (dead) Pal.red else Pal.ink2, fontSize = fs(14), fontFamily = Body)
    }
}

/** شيب اختيار المقاس أو اللون في نافذة الملابس */
@Composable
private fun VChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(dp(12)))
            .background(if (on) Pal.tealSoft else Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(if (on) 2f else 1.5f), if (on) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
            .clickable { onClick() }
            .padding(horizontal = dp(18), vertical = dp(12))
    ) { Text(text, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body) }
}

/** بدايل الصنف لما يخلص: الكاشير بيشوف المتاح فعلًا ويضيفه بضغطة */
/** اختيار مقاس المشروب: أزرار بالأسماء والأسعار، والصنف بيتضاف بسعر المقاس */
@Composable
private fun SizePickDialog(item: Item, onPick: (SizePrice) -> Unit, onDismiss: () -> Unit) {
    WideAlertDialog(width = 560,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(item.name + " — اختار المقاس", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                item.sizes.forEach { s ->
                    GhostBtn(s.name + "  ·  " + money(s.price) + " ج.م", { onPick(s) }, Modifier.fillMaxWidth(), height = 56)
                }
            }
        })
}

@Composable
private fun AlternativesDialog(base: Item, alts: List<Item>, onAdd: (Item) -> Unit, onDismiss: () -> Unit) {
    WideAlertDialog(width = 640,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", fontSize = fs(19), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("بدايل «" + base.name + "»", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(590)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("الصنف خلص. دي البدايل المتاحة في المحل دلوقتي:",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                if (alts.isEmpty()) {
                    Text("مفيش بديل متاح دلوقتي. اتكلم مع المسؤول عن المخزون.",
                        color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                alts.forEach { alt ->
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(alt.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("باقي " + alt.stockText(alt.qty) + " · " + money(alt.salePrice) + " ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        GhostBtn("ضيف", { onAdd(alt) }, Modifier.width(dp(90)), height = 44)
                    }
                }
            }
        }
    )
}

/**
 * سطر «السعر اتغير» فوق السلة: بيتعرض لما السلة المحفوظة ترجع بسعر مختلف عن سعرها
 * وقت الحفظ (سعر الجرام اتغير، أو رفع أسعار). الفاتورة بتتحسب بالسعر الجديد،
 * والسطر ده بيقول للمستخدم القديم والجديد قبل الدفع.
 */
@Composable
private fun PriceChangeCard(lines: List<String>, onDismiss: () -> Unit) {
    CardBox(Modifier.fillMaxWidth().padding(bottom = dp(6))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("السعر اتغير والسلة محفوظة", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                lines.forEach { t ->
                    Text(t, color = Pal.ink, fontSize = fs(15), fontFamily = Body, maxLines = 1)
                }
            }
            GhostBtn("تمام", { onDismiss() }, Modifier.width(dp(80)), height = 38)
        }
    }
}


/**
 * الخلطة: مكوّنين من السوبر ماركت، الوزن الكلي، والنسبة (أزرار جاهزة أو كتابة).
 * سطر واحد في الفاتورة، سعره محسوب من وزن كل مكوّن × سعره، والرصيد بيتخصم من كل مكوّن بوزنه.
 * النسبة بتتغير لكل عميل — مفيش وصفة محفوظة ولا صنف خلطة.
 */
@Composable
private fun MixDialog(store: Store, onClose: () -> Unit, onAdd: (SaleLine) -> Unit) {
    var qA by remember { mutableStateOf("") }
    var qB by remember { mutableStateOf("") }
    var a by remember { mutableStateOf<Item?>(null) }
    var b by remember { mutableStateOf<Item?>(null) }
    var totalKg by remember { mutableStateOf("") }
    var tareG by remember { mutableStateOf("") }
    var pctA by remember { mutableStateOf(50) }
    var pctTxt by remember { mutableStateOf("50") }
    var err by remember { mutableStateOf("") }
    var confirmBig by remember { mutableStateOf(false) }
    fun find(q: String) = if (q.isBlank()) emptyList() else store.liveItems
        .filter { it.scale > 1 && (it.name.contains(q.trim()) || it.code.contains(q.trim()) || it.barcode == q.trim()) }
        .take(6)
    val a0 = a; val b0 = b
    val totalG = Math.round((totalKg.toDoubleOrNull() ?: 0.0) * 1000.0).toInt() - (tareG.toIntOrNull() ?: 0)
    val wA = Math.round(totalG * pctA / 100.0).toInt()
    val wB = totalG - wA
    val pricePerKg = if (a0 != null && b0 != null && totalG > 0)
        Math.round((a0.salePrice * wA / a0.scale + b0.salePrice * wB / b0.scale) / (totalG / 1000.0) * 100.0) / 100.0
    else 0.0
    // التحقق جوه الديالوج: الرصيد بيتقارن أول ما الوزن/النسبة يتغيروا، مش عند الحفظ بس
    val availA = a0?.let { store.available(it.id) } ?: 0
    val availB = b0?.let { store.available(it.id) } ?: 0
    val shortMsg = when {
        a0 != null && b0 != null && totalG > 0 && wA > availA -> "رصيد «${a0.name}» ${fmtQ(availA, a0.scale)} — المطلوب ${fmtQ(wA, a0.scale)}"
        a0 != null && b0 != null && totalG > 0 && wB > availB -> "رصيد «${b0.name}» ${fmtQ(availB, b0.scale)} — المطلوب ${fmtQ(wB, b0.scale)}"
        else -> ""
    }
    val blocked = shortMsg.isNotBlank()
    val bigKg = totalG > 100000
    WideAlertDialog(
        width = 760,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(enabled = !blocked, onClick = confirm@{
                if (bigKg && !confirmBig) { confirmBig = true; return@confirm }
                err = when {
                    a0 == null || b0 == null -> "اختار المكوّنين الأول"
                    totalG <= 0 -> "اكتب الوزن الكلي (أكبر من التارة)"
                    pctA < 0 || pctA > 100 -> "النسبة من ٠ لـ١٠٠"
                    wA > store.available(a0.id) -> "رصيد «${a0.name}» مش كفاية: محتاج ${fmtQ(wA, a0.scale)} والمتاح ${fmtQ(store.available(a0.id), a0.scale)}"
                    wB > store.available(b0.id) -> "رصيد «${b0.name}» مش كفاية: محتاج ${fmtQ(wB, b0.scale)} والمتاح ${fmtQ(store.available(b0.id), b0.scale)}"
                    pricePerKg <= 0.0 -> "سعر المكوّنين مش محدد"
                    else -> ""
                }
                if (err.isBlank()) {
                    val nm = "خلطة " + a0!!.name + " + " + b0!!.name + " (" + pctA + "/" + (100 - pctA) + ")"
                    onAdd(
                        SaleLine(
                            itemId = "mix:" + System.nanoTime(), name = nm, price = pricePerKg, qty = totalG,
                            unit = 1, scale = 1000, unitWord = "كيلو",
                            mix = listOf(
                                MixPart(a0.id, a0.name, wA, a0.scale, a0.unitWord, a0.salePrice),
                                MixPart(b0.id, b0.name, wB, b0.scale, b0.unitWord, b0.salePrice)
                            )
                        )
                    )
                }
            }) { Text("ضيف للفاتورة", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", color = Pal.ink, fontSize = fs(18), fontFamily = Body) } },
        title = { Text("خلطة", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(700))) {
                Text("اختار المكوّنين، اكتب الوزن الكلي، وحدّد النسبة. سطر واحد في الفاتورة، والرصيد بيتخصم من كل مكوّن بوزنه.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (err.isNotBlank()) { Spacer(Modifier.height(dp(6))); Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
                Spacer(Modifier.height(dp(8)))
                // المكوّن الأول
                MixPick("المكوّن الأول", qA, { qA = it; err = "" }, a0, { a = it }, { a = null }, find(qA))
                Spacer(Modifier.height(dp(8)))
                MixPick("المكوّن التاني", qB, { qB = it; err = "" }, b0, { b = it }, { b = null }, find(qB))
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(totalKg, { v -> totalKg = v.filter { c -> c.isDigit() || c == '.' }; err = ""; confirmBig = false }, "الوزن الكلي (كجم)", Modifier.width(dp(230)), height = 54, keyboardNumbers = true)
                    BigField(tareG, { v -> tareG = v.filter { c -> c.isDigit() }.take(5); err = "" }, "التارة (جم)", Modifier.width(dp(170)), height = 54, keyboardNumbers = true)
                }
                Spacer(Modifier.height(dp(10)))
                Text("النسبة", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    listOf(50, 70, 30, 60, 100).forEach { p ->
                        Chip("$p/${100 - p}", pctA == p, { pctA = p; pctTxt = "$p" })
                    }
                    BigField(pctTxt, { v -> val t = v.filter { c -> c.isDigit() }.take(3); pctTxt = t; pctA = (t.toIntOrNull() ?: 0).coerceIn(0, 100); err = "" }, "% للأول", Modifier.width(dp(140)), height = 50, keyboardNumbers = true)
                }
                Spacer(Modifier.height(dp(10)))
                if (a0 != null && b0 != null && totalG > 0) {
                    Text("وزن أول ${fmtQ(wA, a0.scale)} " + a0.unitWord + " · وزن تاني ${fmtQ(wB, b0.scale)} " + b0.unitWord,
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    if (blocked) {
                        Text(shortMsg, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("الرصيد مش كفاية — قلّل الوزن أو غيّر النسبة", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    } else {
                        Text("سعر الكيلو ${money(pricePerKg)} ج.م · إجمالي السطر ${money(pricePerKg * totalG / 1000.0)} ج.م",
                            color = Pal.tealDeep, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (bigKg && !confirmBig) Text("الوزن أكبر من ١٠٠ كجم — اضغط «ضيف للفاتورة» تاني للتأكيد", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                    }
                }
            }
        }
    )
}

@Composable
private fun MixPick(label: String, q: String, onQ: (String) -> Unit, picked: Item?, onPick: (Item) -> Unit, onClear: () -> Unit, found: List<Item>) {
    Column(Modifier.fillMaxWidth()) {
        if (picked == null) {
            BigField(q, onQ, "$label — ابحث بالاسم أو الكود", Modifier.fillMaxWidth(), height = 50)
            found.forEach { it0 ->
                Row(Modifier.fillMaxWidth().clickable { onPick(it0) }.padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                    Text(it0.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    Text(it0.stockText(it0.qty) + " · " + money(it0.salePrice) + " ج.م/" + it0.unitWord, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(picked.name + " · " + money(picked.salePrice) + " ج.م/" + picked.unitWord, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                GhostBtn("تغيير", onClear, Modifier.width(dp(110)), height = 44)
            }
        }
    }
}
