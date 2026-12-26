package pos.data

import kotlinx.serialization.Serializable
import pos.AppInfo

/** سعر بعد زيادة بنسبة، مع تقريب اختياري بخطوة على حسب السعر (5/1/0.5/0.25) ومنع سعر صفر */
fun raisedPrice(old: Double, percent: Double, round5: Boolean): Double {
    var np = old * (1 + percent / 100.0)
    if (round5) {
        val step = if (np >= 50) 5.0 else if (np >= 10) 1.0 else if (np >= 5) 0.5 else 0.25
        np = Math.round(np / step) * step
        if (np <= 0.0) np = step
    }
    return Math.round(np * 100.0) / 100.0
}

/** إضافة على الصنف (سكر زيادة، بدون بصل…): الاسم وسعرها (0 = مجانية) */
@Serializable
data class ItemMod(val name: String, val price: Double = 0.0)

/** خلية في مصفوفة المقاسات والألوان (ملابس): مقاس × لون بكميتها. كمية الصنف هي مجموع الخلايا */
@Serializable
data class Variant(
    val size: String = "",
    val color: String = "",
    val qty: Int = 0,
    val price: Double = 0.0,     // سعر الخلية لو مختلف عن سعر الصنف (0 = سعر الصنف)
    val barcode: String = ""     // باركود الخلية (فاضي = مفيش)
)

/** سطر في وصفة الصنف: خامة وكميتها وتكلفة وحدتها — منه بتتحسب تكلفة الصنف والهامش */
@Serializable
data class RecipeLine(
    val name: String, val qty: Double = 1.0, val unit: String = "جم", val unitCost: Double = 0.0,
    val itemId: String = ""   // لو الخامة مسجّلة كصنف في المخزون
)

@Serializable
data class Item(
    val id: String,
    val name: String,
    val group: String = "أخرى",
    val salePrice: Double = 0.0,
    val buyPrice: Double = 0.0,
    val buyDate: String = "",
    val qty: Int = 0,          // في المحل
    val wqty: Int = 0,         // في المخزن
    val lowAt: Int = 2,
    val code: String = "",
    val soldCount: Int = 0,
    val barcode: String = "",       // باركود القطعة
    val packBarcode: String = "",   // باركود العلبة (لو ليها باركود لوحدها)
    val archived: Boolean = false,   // اتمسح من المخزون بس ليه فواتير قديمة
    val perPack: Int = 1,            // عدد القطع في العلبة (1 = مفيش علب)
    val packPrice: Double = 0.0,     // سعر العلبة (اختياري، لو صفر = سعر القطعة × العدد)
    val unitType: String = "piece",  // piece | kg | l | m  (كيلو/لتر بيتخزنوا بالألف: 1.5 = 1500، متر بالمئة: 2.5 م = 250 سم)
    val wastePct: Double = 0.0,      // نسبة الهالك المتوقعة % (اختياري)
    val needsCompletion: Boolean = false,  // اتضاف من الموبايل بسرعة (سعر 0): محتاج المدير يكمل السعر والتفاصيل
    val models: List<String> = emptyList(),   // قطع الغيار: «يركب على» موديلات الموبايلات (إضافة جديدة، النسخ القديمة بتتجاهله)
    val wholePrice: Double = 0.0,             // سعر الجملة للمحلات (0 = مفيش، بيتباع بسعر البيع)
    val warrantyMonths: Int = 0,              // ضمان بالشهور (0 = من غير ضمان)
    val serialOnSale: Boolean = false,        // بيتطلب سيريال عند البيع (موبايلات وكاميرات) — الخانة على الصنف
    val mods: List<ItemMod> = emptyList(),    // إضافات على الصنف بتختار وقت البيع (مطاعم: سكر زيادة، حليب، بدون بصل)
    // مقاسات المشروب (مطاعم وكافيهات): اسم + سعر بس. مفيش باركود ولا رصيد للمقاس — الرصيد بيفضل على الصنف.
    // فاضي = نفس السلوك القديم بالحرف: الصنف بيتفتح على طول بسعره
    val sizes: List<SizePrice> = emptyList(),
    // محطة تحضير الصنف (مطاعم وكافيهات): "" = مطبخ، "bar" = بار. فاضي = نفس السلوك القديم (كله مطبخ)
    val station: String = "",
    val addedAt: String = "",                 // تاريخ إضافته للمحل (فاضي = صنف قديم قبل التحديث). بيحمي تقرير الراكد من إنه يعلّم الأصناف الجديدة
    val variants: List<Variant> = emptyList(), // مصفوفة المقاسات والألوان (ملابس/أحذية). qty بيفضل مجموع الخلايا
    val karat: Int = 0,                       // عيار الذهب (0 = مش ذهب) | 18 | 21 | 24
    val weightG: Double = 0.0,                // وزن القطعة بالجرام (ذهب ومجوهرات)
    val makingPerG: Double = 0.0,             // مصنعية الجرام
    val makingFixed: Double = 0.0,            // مصنعية مقطوعة على القطعة
    val noStock: Boolean = false,             // معمول في المحل (شاي/قهوة/كركديه/عناب): بيتبيع بسعره، بيظهر في التقارير، ومش بيتخصم من المخزون
    val taxFree: Boolean = false,             // معفى من الضريبة (زي الفيب) — بيتحدد على الصنف
    // صنف اتعمل من مربع الإضافة السريعة في الكاشير: بيتباع من غير فحص رصيد لحد ما يبقى له عدّ.
    // افتراضي false، فكل الأصناف الموجودة قبل الحقل ده بتفضل بالسلوك القديم بالحرف
    val tillCreated: Boolean = false,
    val taxPct: Double = -1.0,                // نسبة ضريبة خاصة بالصنف (٪). -1 = يورث نسبة المحل. 0 = معفى
    val recipe: List<RecipeLine> = emptyList(),  // وصفة الصنف (حلويات وكافيه): خاماته وتكلفتها (إضافة جديدة، النسخ القديمة بتتجاهلها)
    val tareG: Double = 0.0,                    // وزن التارة/العلبة الفارغة بالجرام: بيتخصم من الوزن عند البيع بالكيلو
    val transitQty: Int = 0,                    // بضاعة خرجت مع مندوب التوصيل ولسه ما اتوقعتش (جملة: في الطريق)
    val puffs: Int = 0,                         // ديسپوزابل: عدد السحبات
    val nicMg: Double = 0.0,                    // تركيز النيكوتين (فيب)
    val specs: Map<String, String> = emptyMap(), // مقاسات كخصائص: مقطع السلك، أمبير القاطع، قطر الماسورة، قاعدة اللمبة، الواط، اللون
    val techPrice: Double = 0.0,                // سعر الفني (0 = سعر البيع)
    val contractorPrice: Double = 0.0,          // سعر المقاول (0 = سعر البيع)
    val rollSize: Int = 0,                      // متر في اللفة (0 = مفيش لفة) — للأسلاك والمواسير
    val vqty: Int = 0,                          // رصيد العربية (مخزن مستقل للمندوب)
    val altItemIds: List<String> = emptyList(), // بدايل الصنف: لو خلص يتباع مكانه
    val units: List<ItemUnit> = emptyList(),    // وحدات الصنف بمعامل التحويل (قطعة/علبة/كرتونة)
    // نوع النشاط اللي الصنف اتعمل فيه. فاضي = صنف قديم (قبل التقسيم) وبيظهر في كل الأنواع
    val type: String = "",
    val tierPrices: List<Double> = emptyList(), // أسعار شرائح الجملة (نص جملة/جملة/جملة خاصة) — 0 = سعر التجزئة
    // كاميرات المراقبة: ماركة وموديل ونوع الجهاز، وسعر شريحة المشروع (0 = مفيش شريحة مشروع)
    val brand: String = "",
    val modelName: String = "",
    val deviceKind: String = "",
    val projectPrice: Double = 0.0,
    val installPrice: Double = 0.0,          // سعر التركيب (كاميرات) — سطر لوحده في الفاتورة، مش مدموج في سعر المشروع
    val warrantyFrom: String = "",           // بداية الضمان: install (من تاريخ التركيب) | sale (من البيع) | فاضي = مش محدد
    val serviceKind: String = ""             // صنف خدمة (كاميرات): تركيب | صيانة | تصوير — من غير مخزون
) {
    val loose: Boolean get() = unitType == "kg" || unitType == "l" || unitType == "m"
    /** صنف بمصفوفة مقاسات وألوان؟ */
    val matrix: Boolean get() = variants.isNotEmpty()
    /** قطعة ذهب/مجوهرات؟ (عيارها متسجل) */
    val isGold: Boolean get() = karat > 0
    /** سعر الخلية: سعرها لو محدد، وإلا سعر الصنف */
    fun cellPrice(v: Variant): Double = if (v.price > 0) v.price else salePrice
    /** كمية خلية معينة */
    fun cellQty(size: String, color: String): Int = variants.firstOrNull { it.size == size && it.color == color }?.qty ?: 0
    val scale: Int get() = when (unitType) { "kg", "l" -> 1000; "m" -> 100; else -> 1 }
    val unitWord: String get() = when (unitType) { "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "قطعة" }
    val hasPack: Boolean get() = perPack > 1 && !loose
    /** سعر العلبة أعلى من سعر القطعة × العدد (غلط غالبًا) */
    val badPack: Boolean get() = hasPack && packPrice > salePrice * perPack + 0.001
    val packSale: Double get() = if (packPrice > 0) packPrice else salePrice * perPack
    /** المخزون مكتوب علب وقطع: «3 علب و4 قطع» */
    fun stockText(q: Int): String {
        if (loose) return fmtQty(q, scale, unitWord)
        if (!hasPack) return "$q"
        if (q < 0) return "$q قطعة"
        val p = q / perPack; val r = q % perPack
        return when {
            p == 0 -> "$r قطعة"
            r == 0 -> if (p == 1) "علبة" else if (p == 2) "علبتين" else if (p <= 10) "$p علب" else "$p علبة"
            else -> (if (p == 1) "علبة" else if (p == 2) "علبتين" else if (p <= 10) "$p علب" else "$p علبة") + " و$r قطعة"
        }
    }
    // صنف معمول في المحل مالوش مخزون ولا تنبيه كمية — ميتحسبش في النواقص
    val low: Boolean get() = !noStock && qty <= lowAt
    /** المحل خلص أو قارب بس في المخزن بضاعة */
    val moveHint: Boolean get() = low && wqty > 0
    val belowCost: Boolean get() = buyPrice > 0 && salePrice < buyPrice
    /** شريحة المشروع متسجلة؟ */
    val hasProject: Boolean get() = projectPrice > 0.0
    /** هامش التجزئة = سعر البيع − التزويد (0 لو التزويد مش مسجل) */
    val margin: Double get() = if (buyPrice > 0) salePrice - buyPrice else 0.0
    /** هامش شريحة المشروع = سعر المشروع − التزويد */
    val projectMargin: Double get() = if (buyPrice > 0 && projectPrice > 0) projectPrice - buyPrice else 0.0
}

/** مقاس مشروب: اسم ظاهر للكاشير وسعر. الاسم بيدخل في سطر الفاتورة وتذكرة المطبخ («شاي بالنعناع — دبل») */
@Serializable
data class SizePrice(val name: String = "", val price: Double = 0.0)

/** مكوّن في سطر خلطة: كمية من صنف بوزنه، وبسعره هو — السطر بيتباع بسعر محسوب من المكوّنين */
@Serializable
data class MixPart(
    val itemId: String, val name: String, val qty: Int, val scale: Int = 1000,
    val unitWord: String = "", val price: Double = 0.0
) {
    val total: Double get() = Math.round(price * qty / scale.coerceAtLeast(1) * 100.0) / 100.0
}

@Serializable
data class SaleLine(
    val itemId: String,
    val name: String,
    val price: Double,
    val qty: Int,
    val unit: Int = 1,         // 1 = قطعة، أكبر من 1 = علبة (عدد القطع فيها)
    val scale: Int = 1,        // 1000 للكيلو واللتر (الكمية بالألف)
    val unitWord: String = "",
    val fromUnit: Int = 0,     // مرتجع قطع من سطر علبة: عدد القطع في العلبة الأصلية
    val cost: Double = -1.0,   // تكلفة الوحدة الصغرى وقت البيع (ثابتة، عشان تغيير سعر الشراء بعدين ميغيرش أرباح زمان). -1 = قديمة
    val mods: List<ItemMod> = emptyList(),  // الإضافات اللي اتختارت على السطر ده (سعرها داخل في إجمالي السطر)
    val size: String = "",                 // المقاس المختار من المصفوفة (ملابس)
    val color: String = "",                // اللون المختار من المصفوفة
    val karat: Int = 0,                    // عيار الذهب على السطر (0 = مش ذهب)
    val weightG: Double = 0.0,             // وزن القطعة بالجرام
    val serials: List<String> = emptyList(), // كاميرات وأجهزة: سيريال كل قطعة في السطر (فاضي = مفيش سيريال)
    val serialOverride: Boolean = false,     // السيريال اتعدّى بموافقة المدير في السطر ده (مفيش سيريال مسجل)
    val discount: Double = 0.0,            // خصم على السطر نفسه (بالجنيه): بيتشال قبل خصم العرض — الترتيب المعتمد
    val priceBefore: Double = 0.0,         // سعر القايمة وقت البيع قبل العرض/سعر الفئة — صفر = مفيش «قبل»
    // محطة التحضير وقت ما السطر راح للمطبخ (snapshot): تغيير محطة الصنف بعد كده بيأثر على التكتات الجديدة بس
    val station: String = "",
    // سطر خلطة: المكوّنين ووزن كل واحد — الرصيد بيتخصم من كل مكوّن بوزنه، والسطر نفسه مالوش صنف
    val mix: List<MixPart> = emptyList()
) {
    val pieces: Int get() = qty * unit
    val isPack: Boolean get() = unit > 1
    val label: String get() = if (isPack) "$name (علبة)" else name
    // قاعدة تقريب واحدة: كل سطر بيتقرّب لقرشين قبل الجمع، وإجمالي الفاتورة = مجموع الأسطر المقرّبة
    val total: Double get() = Math.round((((price + mods.sumOf { it.price }) * qty / scale) - discount.coerceAtLeast(0.0)).coerceAtLeast(0.0) * 100.0) / 100.0
    /** مفتاح السطر في السلة: نفس الصنف بنفس الوحدة وبنفس الإضافات = سطر واحد */
    /** المقاس واللون كنص للطباعة: «M / أحمر» */
    // المقاس مش بيتكرر لو الاسم نفسه فيه (مقاسات المشروب: «شاي بالنعناع — دبل»)
    val variantText: String get() = listOf(size, color).filter { it.isNotBlank() && !name.contains(it) }.joinToString(" / ")
    /** نص الذهب: «عيار ٢١ · ٥.٢٥ جم» */
    val goldText: String get() = if (karat <= 0) "" else "عيار " + karat + (if (weightG > 0) " · " + fmtQ(Math.round(weightG * 1000.0).toInt(), 1000) + " جم" else "")
    /** كل مواصفات السطر (مقاس/لون أو عيار/وزن) */
    val specText: String get() = listOf(variantText, goldText).filter { it.isNotBlank() }.joinToString(" · ")
    /** الاسم كامل مع المقاس واللون أو العيار والوزن */
    val fullLabel: String get() = if (specText.isBlank()) label else label + " (" + specText + ")"
    val lineKey: String get() = itemId + "|" + unit + "|" + mods.joinToString(",") { it.name } + "|" + size + "|" + color + "|" + serials.joinToString(",")
    /** الإضافات كنص للطباعة: «سكر زيادة، حليب» */
    val modsText: String get() = mods.joinToString("، ") { it.name }
    val qtyText: String get() = if (scale > 1) fmtQty(qty, scale, unitWord) else "$qty"
}

/** توزيع مبلغ على أوزان بالتناسب: أقرب قرش لكل وزن، والباقي بيتحمّل على آخر وزن.
 *  الضمان: مجموع الناتج = المبلغ بالظبط، مفيش قرش يضيع ولا يزيد. */
fun allocateProportional(weights: List<Double>, amount: Double): List<Double> {
    if (weights.isEmpty() || amount <= 0.0) return weights.map { 0.0 }
    val sum = weights.sum()
    if (sum <= 0.0) return weights.map { 0.0 }
    val out = ArrayList<Double>(weights.size)
    var given = 0.0
    weights.forEachIndexed { i, w ->
        val v = if (i == weights.size - 1) Math.round((amount - given) * 100.0) / 100.0
                else Math.round(amount * (w / sum) * 100.0) / 100.0
        out.add(v); given += v
    }
    return out
}

@Serializable
data class Invoice(
    val id: Long,
    val ts: String,
    val lines: List<SaleLine>,
    val total: Double,
    val status: String = "sale",   // sale | held | return
    val sellerName: String = "",
    val sellerId: String = "",     // ثابت حتى لو الاسم اتغير — التقارير بتجمع بيه
    val offerName: String = "",
    val discount: Double = 0.0,
    val payMethod: String = "cash",  // cash | vodafone | instapay | visa
    val paid: Double = 0.0,          // اللي اتدفع كاش (لحساب الباقي)
    val commission: Double = 0.0,    // عمولة التحويل — منفصلة عن سعر البيع
    val customerId: String = "",     // لو الدفع آجل
    val customerName: String = "",
    val overrideBy: String = "",     // مدير سمح بتعدّي حد الآجل بكوده
    val stockOverrideBy: String = "",     // مدير سمح بالبيع بمخزون سالب بكوده
    val stockOverrideReason: String = "", // سبب الاستثناء — إلزامي مع الموافقة
    val delivery: Boolean = false,   // فاتورة توصيل
    val deliveryFee: Double = 0.0,   // سعر التوصيل: بيروح للمندوب، مش من مبيعات المحل ولا من الدرج
    val deliveryPhone: String = "",  // رقم العميل
    val deliveryName: String = "",   // اسم العميل
    val balanceUsed: Double = 0.0,   // جزء اتدفع من رصيد العميل (جوه owed، وبيتقفل بحركة applied)
    val owed: Double = 0.0,          // جزء من الفاتورة اتسجل آجل على العميل (دفع جزء والباقي عليه)
    val service: Double = 0.0,       // رسوم الخدمة (مطاعم: للأكل في المطعم بس)، جوه total
    val prepaid: Double = 0.0,        // مبلغ مدفوع قبل الفاتورة (عربون حجز) — جوه الدرج قبلها فمش بيتحسب تاني
    val chequeNo: String = "",        // رقم الشيك لو الدفع بشيك
    val chequeDue: String = "",       // تاريخ استحقاق الشيك
    val table: Int = 0,              // رقم الطاولة (مطاعم). 0 = مش طاولة، ومن TAKE_FROM وطالع = سفري
    val source: String = "",         // مصدر الطلب (مطاعم): صالة | سفري | دليفري | تطبيق — نص عربي جاهز للطباعة والتقارير
    val parts: List<PayPart> = emptyList(), // دفع مقسّم: كل سطر بطريقته (كاش + تحويلات). فاضية = طريقة واحدة
    val workDay: String = "",   // يوم العمل اللي الحركة اتسجلت فيه (بيبدأ من الوردية المفتوحة). فاضي = بيانات قديمة، بنحسبها بتاريخها
    val ageCheckedBy: String = "",  // فيب: اسم اللي أكد إن العميل ١٨ سنة أو أكتر (البيع بيتقفل من غيره)
    val persons: Int = 0,           // عدد الأفراد لو الفاتورة اتقسمت عليهم (0 = مش مقسومة بأفراد)
    val changeGiven: Double = 0.0,  // الفكة اللي رجعت للعميل كاش في الفاتورة دي (تقرير الفكة لكل كاشير)
    val tax: Double = 0.0,          // قيمة الضريبة في الفاتورة (شامل أو غير شامل حسب الإعداد)
    val taxAdded: Double = 0.0,     // الضريبة اللي اتزادت فوق الأسعار (غير شاملة بس) — مش إيراد، بتتشال من الأرباح
    // الإجمالي اللي على العميل شاملًا التوصيل — فواتير جديدة بس (0 = فاتورة قديمة، تفضل على total زي ما هي)
    // total بيفضل إيراد المحل من غير التوصيل، فمفيش حساب مزدوج في التقارير
    val grandTotal: Double = 0.0
) {
    /**
     * المبلغ المطلوب من العميل — القاعدة في مكان واحد:
     * grandTotal == 0 معناها «مش محسوب» (فاتورة قديمة) فنرجع لـtotal، وإلا grandTotal شامل التوصيل.
     * أي شاشة أو إيصال أو تقرير بيعرض المطلوب من العميل يستخدم الدالة دي، مش شرط متكرر.
     */
    val payable: Double get() = if (grandTotal > 0.004) grandTotal else total
    /** اللي اتدفع بالطريقة دي (بعد التقسيم) */
    fun viaMethod(m: String): Double = if (parts.isEmpty()) (if (payMethod == m) paidNow else 0.0) else parts.filter { it.method == m }.sumOf { it.amount }
    fun commVia(m: String): Double = if (parts.isEmpty()) (if (payMethod == m) commission else 0.0) else parts.filter { it.method == m }.sumOf { it.commission }
    val isSplit: Boolean get() = parts.size > 1
    /** اللي دخل فعلًا (كاش/تحويل) من الفاتورة: الآجل الكامل = 0، والجزئي = الإجمالي ناقص الباقي */
    val paidNow: Double get() = if (parts.isNotEmpty()) parts.sumOf { it.amount } else if (payMethod == "credit") 0.0 else (total - owed).coerceAtLeast(0.0)
    /** اللي على العميل من الفاتورة دي */
    val onCredit: Double get() = if (payMethod == "credit") total else owed
    /** اللي العميل بيدفعه فعليًا: اللي اتدفع + عمولة التحويل */
    val chargeTotal: Double get() = paidNow + commission
}

/**
 * سطر في سجل العمليات.
 * كل عملية دفع بتتسجل هنا كسطر واحد، والسطر ده هو اللي بيتحسب
 * ضمن حد السطور الشهري لما اودي كاش يتدمج مع فودا شوب.
 */
@Serializable
data class Txn(
    val id: Long,
    val ts: String,
    val invoiceId: Long = 0,
    val kind: String = "payment",   // payment | return
    val method: String = Pay.CASH,
    val amount: Double = 0.0,       // قيمة الفاتورة
    val commission: Double = 0.0,   // عمولة التحويل
    val total: Double = 0.0,        // amount + commission
    val seller: String = "",
    val lines: Int = 1,             // عدد السطور اللي بتتخصم من حد الشهر
    val workDay: String = ""        // يوم العمل وقت العملية
)

@Serializable
data class User(
    val id: String,
    val name: String,
    val role: String = "employee",  // manager | employee
    val pin: String = "",
    val username: String = "",   // اسم الدخول (مميّز لكل حساب)
    val canSupReturn: Boolean = false,   // مرتجع لمورد
    val canCustReturn: Boolean = true,   // إرجاع صنف من عميل
    val canExpense: Boolean = false,     // تسجيل مصروف (لسه مفيش شاشة مقيّدة)
    val canStocktake: Boolean = false,   // جرد (لسه مفيش شاشة مقيّدة)
    val canReceive: Boolean = false,  // موظف مسموحله يستلم بضاعة ويعمل مرتجع لمورد (للأصناف المسجلة بس، السعر تلقائي)
    val perms: List<String> = emptyList(),   // صلاحيات إضافية بيديها المدير للموظف (مفاتيح Perm.all). إضافة جديدة، النسخ القديمة بتتجاهلها
    val approvalPin: String = "",           // كود موافقة المدير (منفصل عن كود الدخول). فاضي = بيستخدم كود الدخول
    val discountLimit: Double = 0.0         // الخصم للمدير بس. الحد ده للمدير: فوقه محتاج موافقة شخص تاني. صفر = مفيش حد إضافي للمدير
)

/** كل الصلاحيات اللي المدير يقدر يدّيها لموظف. المدير نفسه معاه كلها دايمًا. */
object Perm {
    val all: List<Pair<String, String>> = listOf(
        "stock" to "فتح شاشة المخزون",
        "item.add" to "إضافة صنف جديد",
        "item.edit" to "تعديل بيانات الصنف",
        "item.delete" to "مسح صنف",
        // الإضافة السريعة من الكاشير: مسموحة افتراضيًا، و"till.add.off" هي اللي بتقفلها
        "till.add" to "إضافة صنف سريع من الكاشير",
        "till.add.off" to "إيقاف الإضافة السريعة من الكاشير",
        "stock.adjust" to "تعديل الكميات (زيادة، نقل، هالك، طبقات)",
        // سحب مكونات من المخزون للتصنيع: صلاحية لوحدها — الكاشير اللي معاه الصلاحية يسحب،
        // واللي مش معاه مايشوفش الزرار والسحب يترفض من الـStore كمان
        "manu.pull" to "سحب مكونات من المخزون للتصنيع",
        "prices" to "تعديل الأسعار ورفع الأسعار",
        "offers" to "العروض والخصومات",
        "invoices" to "عرض الفواتير",
        "void" to "إلغاء فاتورة",
        "reports" to "التقارير وآخر اليوم والملخص والورديات",
        "customers" to "العملاء والتحصيل والأرصدة",
        "collect" to "استلام دفعات من عملاء الآجل",
        "suppliers" to "الموردين والتوريد والمشتريات",
        "staff" to "ترتيب الموظفين",
        "settings" to "الإعدادات والحسابات والصلاحيات",
        // صلاحيات فرعية (P1-11): باب ضيق لكل حركة بتلمس فلوس أو عقد
        "wallet.drawer" to "المحافظ الإلكترونية (درج مستقل)",
        "scrap.buy" to "شراء كسر ومستعمل",
        "session.cancel" to "إلغاء جلسة بلايستيشن",
        "session.discount" to "خصم على جلسة بلايستيشن",
        "gold.price" to "تعديل سعر جرام الذهب",
        "gold.waste" to "تسجيل هالك الذهب بالجرام",
        "price.tier" to "تغيير شريحة سعر العميل (فني/مقاول)",
        "approve.other" to "الموافقة على استثناء شخص تاني (خصم فوق الحد وغيره)",
        "cheque" to "الدفع بشيك",
        "serial.report" to "سجل السيريال والضمان",
        "workorder.close" to "إقفال أوامر الشغل",
        "table.void" to "إلغاء حجز طاولة"
    )
    /**
     * الصلاحيات اللي ليها معنى في نشاط معيّن. أي صلاحية مش مذكورة هنا معناها في كل الأنشطة.
     * الكتالوج في شاشة الصلاحيات بيتقفل بالنشاط: اللي مالوش لازمة في المحل مايتعرضش.
     */
    val byActivity: Map<String, List<String>> = mapOf(
        "session.cancel" to listOf("play"),
        "session.discount" to listOf("play"),
        "table.void" to listOf("restaurant", "sweets"),
        "gold.price" to listOf("gold"),
        "gold.waste" to listOf("gold"),
        "cheque" to listOf("gold", "wholesale"),
        "serial.report" to listOf("camera", "mobile"),
        "workorder.close" to listOf("camera", "electric"),
        "price.tier" to listOf("wholesale", "electric", "camera"),
        "scrap.buy" to listOf("mobile", "gold"),
        "wallet.drawer" to listOf("mobile")
    )

    /** الصلاحية دي ليها معنى في النشاط ده؟ */
    fun applies(key: String, biz: String): Boolean = byActivity[key]?.contains(biz) ?: true
}
/** المدير معاه كل حاجة، والموظف معاه اللي المدير فتحهاله */
fun User.allows(p: String): Boolean = role == "manager" || p in perms

@Serializable
data class Offer(
    val id: String,
    val name: String,
    val kind: String = "percent",   // percent | amount
    val value: Double = 0.0,
    val startDate: String = "",
    val endDate: String = "",
    val active: Boolean = true,
    val scope: String = "all",              // all | items | groups
    val itemIds: List<String> = emptyList(),
    val groups: List<String> = emptyList(),
    // باكدج بلايستيشن: ساعات محددة + صنف مجاني بسعر واحد (مثال: ٢ ساعة + مشروب بـ ٦٠)
    val psHours: Double = 0.0,
    val psItemId: String = "",
    val psPrice: Double = 0.0
) {
    val scopeLabel: String
        get() = when (scope) {
            "items" -> "أصناف محددة"
            "groups" -> "مجموعات محددة"
            "ps" -> "بلايستيشن: ساعات + صنف"
            else -> "كل الفاتورة"
        }
}

/** صنف راكد مع اقتراح خصم بيفضل فوق تكلفة الشراء */
/** سطر في إدخال الأصناف بجملة (فاتورة أول المدة): اسم | سعر بيع | سعر شراء | كمية | وحدة | مجموعة */
data class BulkRow(
    val name: String,
    val sale: Double,
    val buy: Double = 0.0,
    val qty: Int = 0,
    val unitType: String = "piece",
    val group: String = "أخرى",
    // رقم السطر في الخانة (1 = أول سطر) — بيتطبع في رسالة الرفض عشان المحل يعرف يظبط أنهي سطر
    val line: Int = 0
)

/** سطر اترفض في الإدخال بالجملة: رقمه واسمه وسبب الرفض (نفس سبب الدايلوج العادي) */
data class BulkReject(val line: Int, val name: String, val why: String)

/** نتيجة الإدخال بالجملة: كام سطر اتسجل، وأنهي سطور اترفضت وليه */
data class BulkResult(val added: Int, val rejected: List<BulkReject>)

/** صنف راكد: آخر بيع (null = ماباعش خالص)، عدد الأيام من آخر بيع (-1 = ماباعش خالص)، والقيمة المحجوزة بسعر الشراء */
@Serializable
data class DeadRow(
    val item: Item,
    val lastSale: String?,
    val daysSince: Int,
    val value: Double
)

data class SlowItem(
    val item: Item,
    val soldInWindow: Int,
    val days: Int,
    val suggestedPercent: Double
)

@Serializable
data class Settings(
    val shopName: String = AppInfo.NAME,
    val shopPhone: String = "",              // تليفون المحل اللي بيطبع في هيدر الفاتورة (إضافة جديدة، الافتراضي فاضي)
    // ملاحظة: الملف مابيكتبش القيم الافتراضية، فـ uiScale = 1.0 وdarkMode = false بيبقوا مش موجودين في shop.json.
    // يعني «الحقل مش موجود» معناها القيمة الافتراضية (1.0 / فاتح)، مش إن الحفظ فشل.
    val uiScale: Float = 1f,
    val darkMode: Boolean = false,
    // ترتيب قايمة المخزون اللي المستخدم اختاره آخر مرة (طلب عمرو): فاضي = زي ما هي.
    // القيم: name | code | wh | shop | sale | buy | date — والاتجاه في stockSortDesc.
    val stockSort: String = "",
    val stockSortDesc: Boolean = false,
    val lastDayClose: String = "",
    val roundTo5: Boolean = true,
    val looseItems: Boolean = false,
    val cafeDrinksSeeded: Boolean = false,   // اتسجلت أصناف الكافيه الجاهزة (شاي/قهوة) مرة واحدة
    val serialFlagSeeded: Boolean = false,   // اتعبت خانة «بيتطلب سيريال» على الأصناف القديمة مرة واحدة
    val scalePrefix: String = "2", val scaleCodeLen: Int = 5, val scaleValLen: Int = 5, val scaleMode: String = "weight",  // weight = جرام | price = قرش   // أصناف بالوزن/اللتر والهالك (مقفول افتراضيًا)
    val payCash: Boolean = true,
    val payVodafone: Boolean = true,
    val payInstapay: Boolean = true,
    val payVisa: Boolean = true,
    val shiftDiffLimit: Double = 0.0,   // أقصى فرق في الدرج يتقفل من غير موافقة شخص تاني. صفر = مفيش حد
    // طرق الدفع المسموحة لكل نشاط على حدة (قاعدة أمر): مفتاح = نوع النشاط، وقيمة = الطرق المسموحة فيه.
    // النشاط اللي مش مذكور بياخد الافتراضي: التحويلات المفتوحة من الإعدادات، والشيك مقفول.
    val payByBiz: Map<String, List<String>> = emptyMap(),
    val groups: List<String> = listOf("أخرى"),
    val pairKey: String = "",   // مفتاح اقتران الموبايل (base64 لـ 32 بايت) — بيتولد من إعدادات المدير، فاضي = مفيش اقتران
    val commDefault: Map<String, Double> = emptyMap(),   // آخر عمولة مستخدمة لكل طريقة دفع
    val returnPinLimit: Double = 500.0,   // مرتجع موظف فوق المبلغ ده محتاج كود المدير
    val brandMode: String = "both",       // شكل الهوية على الشاشة والفاتورة وتابلت الأسعار: both (صورة واسم) | image (صورة بس) | name (اسم بس)
    val logoPng: String = "",             // شعار المحل: PNG صغير base64 (إضافة جديدة، النسخ القديمة بتتجاهله)
    val licenceActivated: Boolean = false,   // الجهاز اتفعّل مرة واحدة على الأقل (إضافة جديدة، النسخ القديمة بتتجاهلها)
    val licenceGraceStart: Long = 0,          // بداية أسبوع السماح بالثانية — نسخة في قاعدة البيانات عشان مسح licence.json مايبدأش سماح جديد
    val licenceSeen: Long = 0,                // آخر تاريخ شافه البرنامج بالثانية: بيكشف رجوع ساعة الجهاز لورا
    val licenceTrialStart: Long = 0,          // بداية التجربة (٣٠ يوم) في قاعدة البيانات — مسح licence.json مايبدأش تجربة جديدة
    val recHash: String = "",                 // هاش كود استرجاع صاحب المحل (ملح + SHA-256) — النص عمره ما بيتحفظ
    val recDev: String = "",                  // بصمة الجهاز اللي الكود بتاعها — الكود مايشتغلش على جهاز تاني
    val businessType: String = "",        // "" = لسه ما اتختارش (بيتعامل كـ عام) | super | mobile | wholesale | general
    val servicePct: Double = 0.0,         // نسبة رسوم الخدمة للأكل في المطعم بس (0 = مفيش)
    val serviceOn: Boolean = true,        // مفتاح رسوم الخدمة: مقفول = مفيش سطر خدمة خالص والإجمالي من غيرها
    val serviceMinBill: Double = 0.0,     // أقل فاتورة بتتحسب عليها الخدمة (0 = مفيش حد أدنى)
    val wifiRate: Double = 0.0,           // سعر ساعة الواي فاي (0 = الواي فاي مش متسعّر — مينفعش يتشغّل)
    val pauseCapMin: Int = 30,            // سقف الإيقاف المؤقت بالدقايق — 0 = الإيقاف مقفول
    // قواعد فلوس البلايستيشن: كلها صفر = زي السلوك القديم بالظبط، ومحل شغال مايتغيرش عليه حاجة غير لما حد يختار
    val psMinMinutes: Int = 0,            // أقل مدة بتتحسب على الجلسة العادية (0 = مفيش)
    val psVipMinMinutes: Int = 0,         // أقل مدة لأجهزة VIP (0 = زي العادي)
    val psEveningFromHour: Int = 0,       // بداية فترة المساء بالساعة (0 = مفيش مضاعف مساء)
    val psEveningFactor: Double = 0.0,    // مضاعف المساء (1.25 مثلًا). 0 = مقفول
    val psRoundToPound: Boolean = false,  // تقريب الحساب لأقرب جنيه
    val psDiscountCapPct: Double = 0.0,   // سقف الخصم على جلسة البلايستيشن بالنسبة المئوية (صفر = مفيش سقف)
    val filmSection: Boolean = false,     // قسم الأفلام شغال (منصات + سعر ساعة مستقل). مقفول = كل حاجة الأفلام مستخبية
    val tableCount: Int = 0,              // عدد الطاولات (مطاعم وكافيهات): 0 = الافتراضي 8
    val kitchenPrepMin: Int = 15,          // وقت التحضير المتوقع للطلب بالمطاعم (شاشة المطبخ بتنبه بعد كده)
    val hasHall: Boolean = false,          // الحلويات: «فيه صالة» — بيفعّل الطاولات والطلبات المفتوحة زي المطعم (مقفول افتراضيًا)
    val deliveryEnabled: Boolean = false,  // التوصيل متفعّل للنشاط (ملابس وموبايلات: بيتفعّل من الإعدادات)
    val repCommissionPct: Double = 0.0,     // عمولة المندوب: نسبة من التحصيل (0 = مفيش عمولة)
    val warrantyMonths: Int = 3,            // ضمان الشغل الافتراضي بالشهور (المدير يغيّره من الإعدادات)
    val tierNames: List<String> = listOf("تجزئة", "نص جملة", "جملة", "جملة خاصة"),  // أسماء شرائح السعر الأربعة (قابلة للتسمية)
    val deliveryAreaFees: Map<String, Double> = emptyMap(),  // سعر مقترح لكل منطقة — اقتراح بس، الكاشير بيغيّره أو يخليه صفر
    val deliveryApps: List<DeliveryApp> = emptyList(),       // تطبيقات التوصيل: أسماء ونسب يضيفها المدير
    val autoPrint: Boolean = true,        // طباعة تلقائية بعد البيع على الطابعة الافتراضية (الإعدادات للمدير بس، وتشتغل مع كل البائعين)
    val printMode: String = "driver",     // driver = درايفر ويندوز (الافتراضي) | net = IP:9100 خام | com = منفذ COM خام
    val printHost: String = "", val printPort: Int = 9100,   // طابعة الشبكة
    val printCom: String = "",            // اسم منفذ COM على ويندوز (مثل COM1)
    val printLegacy: Boolean = false,     // توافق أقدم: ESC * بدل GS v 0 (لطابعات قديمة)
    val deadStockWindow: Int = 30,            // مدة اعتبار الصنف راكد (يوم): 30/60/90
    val deadStockValueAlert: Double = 5000.0, // تنبيه لو قيمة الراكد عدّت المبلغ ده (0 = مقفول)
    val deadStockCountAlert: Int = 20,        // تنبيه لو عدد الأصناف الراكدة عدّى الرقم ده (0 = مقفول)
    val deadStockAlertDate: String = "",      // آخر يوم اتشاف فيه التنبيه (مرة واحدة في اليوم)
    val setupDone: Boolean = false,           // خلّص شاشة «جهّز محلك» (أصناف + أول بيعة)
    val firstSaleSeen: Boolean = false,       // اتفرج على ملخص «شغلك جاهز» بعد أول فاتورة (مرة واحدة في عمر المحل)
    val goldPrice24: Double = 0.0,            // سعر جرام الذهب عيار ٢٤ (سعر اليوم) — أسعار باقي العيارات بتتحسب منه
    val goldMakingDefault: Double = 0.0,      // مصنعية الجرام الافتراضية لأي قطعة ذهب جديدة
    // ---------- إعدادات الطباعة (للمدير بس) ----------
    val paperMm: Int = 80,                    // عرض ورق الطابعة بالمم: 58 أو 80 (بيغيّر عرض صورة الإيصال)
    // طابعة البوفيه (بلايستيشن): منفصلة عن طابعة الكاشير، ولو مقفولة مفيش أي تغيير في السلوك
    val buffetOn: Boolean = false,
    val buffetMode: String = "driver",      // driver | net | com
    val buffetName: String = "",            // اسم الطابعة في ويندوز (فاضي = الافتراضية)
    val buffetHost: String = "", val buffetPort: Int = 9100,
    val buffetCom: String = "",
    val buffetPaperMm: Int = 80,
    val printLogo: Boolean = true,            // طباعة شعار المحل
    val printShopName: Boolean = true,        // طباعة اسم المحل
    val printSub: Boolean = true,             // طباعة العنوان والتليفون تحت الاسم
    val printSeller: Boolean = true,          // طباعة اسم البائع
    val printTime: Boolean = true,            // طباعة وقت الفاتورة جنب الرقم
    val printPayMethod: Boolean = true,       // طباعة طريقة الدفع
    val printFooter: Boolean = true,          // طباعة التذييل (الشكر + الباركود + سياسة الاستبدال)
    val printFooterText: String = "",         // سطر زيادة من المحل في التذييل (فاضي = مفيش)
    val repairSlipMsg: String = "",          // رسالة اختيارية على إيصال الصيانة (فاضي = مفيش)
    val labelMm: Int = 40,                    // عرض ليبل الباركود بالمم
    val dayCloseHour: Int = -1,               // ساعة قفل اليوم: -1 = افتراضي حسب النشاط (٥ الصبح للبلايستيشن والكافيه، ٠ لغيره)
    val returnDays: Int = 14,                 // مدة المرتجع بالأيام: رقم واحد يظهر على الإيصال وفي شاشة المرتجع
    val returnDaysDefective: Int = 30,
    // تواريخ الصلاحية: null = افتراضي حسب النشاط (الأنشطة اللي أقسامها بتفسد بس)
    val expiryOn: Boolean? = null,
    // الوردية إجبارية قبل أي بيعة؟ null = الافتراضي حسب النشاط (سوبر ماركت = إجباري، والباقي لأ).
    // الإعداد ده بيقفلها/يفتحها لأي نوع من غير ما نلمس السلوك الافتراضي.
    val shiftRequiredForSale: Boolean? = null,        // مدة مرتجع المعيب بالأيام (رقم تاني جنب مدة السليم)
    val excludeUnderwear: Boolean = true,     // استثناء الملابس الداخلية من الاستبدال
    val excludeWeddingDressIfOpened: Boolean = true,  // استثناء فستان الزفاف لو الغلاف اتشال
    val changeWarnCap: Double = 200.0,        // سقف تحذيري للفكة المسجلة لكل كاشير في اليوم (المدير بيعدّله)
    val taxEnabled: Boolean = false,          // الضريبة اختيارية: مقفولة افتراضيًا، والمدير بيفعّلها
    val taxPct: Double = 0.0,                 // نسبة الضريبة %
    val taxInclusive: Boolean = false,        // true = شامل (جوه السعر)، false = غير شامل (بيتضاف على الإجمالي)
)

/** مشتريات: بضاعة استلمها المدير بنفسه. الدفع بيتسجل مصروف مربوط بيها (عشان الدرج يفضل مظبوط) */
@Serializable
data class Purchase(val id: Long, val ts: String, val date: String, val place: String, val supplier: String,
                    val lines: List<String>, val total: Double, val payMethod: String, val byName: String,
                    val kind: String = "", val returnId: Long = 0,   // kind = "return" لو مرتجع لمورد (الإجمالي بالسالب)
                    val supplierId: String = "", val paidNow: Double? = null,   // paidNow: null = فاتورة قديمة مسددة، غير كده = اللي اتدفع وقت الاستلام والباقي آجل
                    val cafe: Boolean = false)   // مشتريات كافيه/بار: بتتحسب لوحدها في التقارير

/** دفعة لمورد (كاملة أو جزئية). purchaseId = 0 يعني دفعة على الحساب مش مربوطة بفاتورة معينة */
/** طبقة تكلفة FIFO: كل استلام بيضيف طبقة (واتنين لو تقسيم محل/مخزن). البيع والهالك ومرتجع المورد بيخصموا من الأقدم أولًا في نفس المكان، والنقل بين المحل والمخزن بينقل الطبقات بتواريخها. cost = تكلفة الوحدة الصغرى (قطعة، أو الكيلو/اللتر للموزون) */
@Serializable
data class CostLayer(
    val id: Long,
    val itemId: String,
    val ts: String,
    val qtyInit: Int,
    val qtyLeft: Int,
    val cost: Double,
    val place: String = "shop",   // shop | wh
    // تاريخ الصلاحية للطبقة (دفعة الشراء). فاضي = مفيش صلاحية، وبتتخصم بعد اللي له صلاحية
    val expiry: String = ""
)

@Serializable
data class SupPayment(val id: Long, val ts: String, val date: String, val supplierId: String, val supplierName: String,
                      val purchaseId: Long = 0L, val amount: Double, val method: String, val by: String = "", val byId: String = "")

/** مرتجع لمورد. settle: cash / exchange / credit. status: open (تبديل لسه مستني البضاعة) أو done */
@Serializable
data class SupplierReturn(val id: Long, val ts: String, val date: String, val supplierId: String, val supplierName: String, val place: String,
                          val lines: List<String>, val reason: String, val settle: String, val amount: Double,
                          val method: String = "", val status: String = "done", val byName: String = "")

/** حركة رصيد عند مورد: موجب = ليك عنده (مرتجع)، سالب = اتخصم من مشتريات */
@Serializable
data class SupCredit(val id: Long, val date: String, val supplierId: String, val amount: Double, val note: String = "")

/** سطر استلام بضاعة مباشر: units = عدد (علب أو قطع)، unit = قطع في الوحدة، cost = سعر الوحدة */
data class GoodsLine(val itemId: String, val units: Int, val unit: Int = 1, val cost: Double = 0.0, val scale: Int = 1,
                     val whUnits: Int = 0,
                     val expiry: String = "") {   // صلاحية الدفعة (سنة-شهر-يوم) — FEFO بيمشي عليها   // جزء الكمية اللي رايح للمخزن (بوحدة السطر)؛ الباقي للمحل — 0 = كله محل
    val total: Double get() = cost * units / scale
}

/** كمية بالألف لنص: 1500 -> 1.5 */
fun fmtQ(q: Int, scale: Int): String {
    if (scale <= 1) return q.toString()
    val neg = q < 0; val a = Math.abs(q)
    val w = a / scale; val f = a % scale
    val digits = (scale - 1).toString().length
    val s = if (f == 0) "$w" else "$w." + f.toString().padStart(digits, '0').trimEnd('0')
    return (if (neg) "-" else "") + s
}
/**
 * كمية بالشكل اللي بيتقري في المحل: «54 جرام»، «750 مل»، «1.5 كيلو».
 * تحت الوحدة بنكتب الوحدة الصغيرة (جرام/مل/سم)، وفوق كده الكسر العشري — عشان مفيش «0.054» على الشاشة ولا على الورق.
 */
/** رصيد باللفات: "٢ لفة و٣٠ متر" — للأصناف اللي بتتباع بالمتر وجاية لفة */
fun rollText(q: Int, scale: Int, rollSize: Int): String {
    if (rollSize <= 0 || scale <= 1 || q <= 0) return ""
    val meters = q / scale
    if (meters <= 0) return ""
    val rolls = meters / rollSize
    val rest = meters % rollSize
    return when {
        rolls > 0 && rest > 0 -> "$rolls لفة و$rest متر"
        rolls > 0 -> "$rolls لفة"
        else -> "$rest متر"
    }
}
fun fmtQty(q: Int, scale: Int, unitWord: String): String {
    val (n, u) = qtyParts(q, scale, unitWord)
    return if (u.isEmpty()) n else "$n $u"
}

/** الوحدة الصغيرة اللي بتتقري تحت الوحدة الكبيرة: كيلو -> جرام، لتر -> مل، متر -> سم */
fun smallUnit(unitWord: String): String = when (unitWord) { "كيلو" -> "جرام"; "لتر" -> "مل"; "متر" -> "سم"; else -> unitWord }

/** الكمية على جزئين (الرقم، الوحدة): «54» و«جرام» أو «1.5» و«كيلو» — الرقم يبان كبير والوحدة تحته */
fun qtyParts(q: Int, scale: Int, unitWord: String): Pair<String, String> {
    if (scale <= 1) return q.toString() to ""
    if (unitWord.isBlank()) return fmtQ(q, scale) to ""
    val a = Math.abs(q)
    val sign = if (q < 0) "-" else ""
    // قرار الوالد: الكيلو بيتكتب بالكيلو في كل الشاشات والورق («0.5 كيلو»، «24.5 كيلو») — مفيش «500 جرام» ولا «24500 جرام»
    if (unitWord == "كيلو") return sign + fmtQ(a, scale) to unitWord
    if (a in 1 until scale) return sign + a to smallUnit(unitWord)
    return sign + fmtQ(a, scale) to unitWord
}

/** نص لكمية: "1.25" أو "1,25" -> 1250 */
fun parseQ(t: String, scale: Int): Int? {
    val d = t.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return Math.round(d * scale).toInt()
}

/** هالك / تلف: بينقص المخزون بسعر الشراء ويظهر لوحده في التقارير */
@Serializable
data class Waste(val id: Long, val ts: String, val date: String, val itemId: String, val itemName: String,
                 val qty: Int, val scale: Int, val unitWord: String, val reason: String, val cost: Double, val byName: String = "")

/**
 * تيكيت الملابس: بيتطلع تلقائي مع أي بيع لسطر عليه مقاس أو لون (بيع المصفوفة).
 * السعر اللي على التيكيت هو الحاكم — هو اللي العميل دفعه، وأي فرق بينه وبين سعر الصنف في النظام بيتسجل هنا وبيتنبّه عليه.
 * التيكيت هو اللي بيسمح بالمرتجع، وفيه بنعرف القطعة اتباعت إمتى وبكام.
 */
@Serializable
data class ClothesTicket(
    val id: Long = 0, val no: String = "", val ts: String = "", val workDay: String = "",
    val invoiceId: Long = 0, val itemId: String = "", val itemName: String = "",
    val size: String = "", val color: String = "", val qty: Int = 1,
    val price: Double = 0.0,          // سعر التيكيت (اللي اتحاسب عليه)
    val listPrice: Double = 0.0,      // سعر الصنف/الخلية في النظام وقت البيع
    val diff: Double = 0.0,           // فرق التيكيت عن النظام: موجب = التيكيت أغلى
    val sellerName: String = "", val customerId: String = "", val customerName: String = "",
    val returnedPieces: Int = 0,      // اللي رجع من التيكيت ده
    val byName: String = ""
) {
    val label: String get() = (if (size.isNotBlank()) size else "—") + (if (color.isNotBlank() && color != "بدون") " / " + color else "")
    val hasDiff: Boolean get() = Math.abs(diff) > 0.004
}

/**
 * ترحيل الباقي: فكة مش بتترد كاش. يا رصيد على العميل (credit) يا معلّقة على المحل (pending)
 * لحد ما العميل ييجي ياخدها — والاتنين بيبانوا في تقفيل اليوم وتقفيل الوردية.
 * المبلغ بالقرش بالظبط: مفيش تقريب.
 */
@Serializable
data class ChangeCarry(
    val id: Long = 0, val ts: String = "", val workDay: String = "",
    val invoiceId: Long = 0, val amount: Double = 0.0,
    val kind: String = "pending",            // pending = معلّق على المحل · credit = رصيد على العميل
    val customerId: String = "", val customerName: String = "",
    val byName: String = "", val note: String = "",
    val settledTs: String = "", val settledByName: String = ""
) {
    val settled: Boolean get() = settledTs.isNotBlank()
    val label: String get() = if (kind == "credit") "رصيد على العميل" else "معلّق على المحل"
}

/** ملخص ترحيل الباقي في يوم: اللي بقى رصيد على العملاء، واللي لسه معلّق، واللي اتسلّم النهاردة */
@Serializable
data class ChangeCarrySum(
    val credit: Double = 0.0, val creditCount: Int = 0,
    val pending: Double = 0.0, val pendingCount: Int = 0,
    val settled: Double = 0.0, val settledCount: Int = 0
) {
    val total: Double get() = credit + pending
    val any: Boolean get() = credit > 0.004 || pending > 0.004 || settled > 0.004
}

/**
 * بصمة أرقام المحل: بتتحسب قبل الترقية وبعدها. لو اتغيّرت، يبقى الترقية ضيّعت أو غيّرت رقم —
 * وساعتها بنرفض الترقية وبنسيب البيانات القديمة زي ما هي.
 */
@Serializable
data class NumbersFingerprint(
    val invoices: Int = 0, val salesTotal: Double = 0.0, val returnsTotal: Double = 0.0,
    val items: Int = 0, val stockPieces: Double = 0.0, val customers: Int = 0,
    val creditTotal: Double = 0.0, val shifts: Int = 0, val countedTotal: Double = 0.0,
    val expensesTotal: Double = 0.0
) {
    fun sameAs(o: NumbersFingerprint): Boolean =
        invoices == o.invoices && salesTotal == o.salesTotal && returnsTotal == o.returnsTotal &&
        items == o.items && stockPieces == o.stockPieces && customers == o.customers &&
        creditTotal == o.creditTotal && shifts == o.shifts && countedTotal == o.countedTotal &&
        expensesTotal == o.expensesTotal
    val brief: String get() = "$invoices فاتورة · ${money(salesTotal)} ج.م · $items صنف · $customers عميل"
}

/**
 * ملخص نسخة احتياطية: الأرقام اللي جواها — عشان المدير يشوفها قبل ما يسترجع،
 * وبعد الاسترجاع نقارنها باللي على الجهاز ونتأكد إنها رجعت زي ما هي.
 */
@Serializable
data class BackupInfo(
    val file: String = "", val whenTs: String = "", val sizeKb: Long = 0,
    val invoices: Int = 0, val salesTotal: Double = 0.0, val items: Int = 0,
    val customers: Int = 0, val shifts: Int = 0, val lastInvoiceTs: String = ""
) {
    val numbers: String get() = "$invoices فاتورة · ${money(salesTotal)} ج.م · $items صنف · $customers عميل · $shifts وردية"
}

/** نتيجة تدقيق الكاش: سطر واحد لكل فلوس اتحركت من غير تفسير أو من غير اسم */
@Serializable
data class CashAuditRow(
    val sev: String = "warn",      // red = فلوس ناقصة أو زيادة من غير سبب · warn = حركة من غير اسم أو سبب
    val text: String = "",
    val who: String = "",
    val ts: String = ""
)

/** تقفيل يوم الملابس: اللي اتباع بالتيكيتات، والفرق، والمرتجعات والاستبدال والرصيد */
@Serializable
data class ClothesDayClose(
    val day: String = "", val tickets: Int = 0, val pieces: Int = 0, val total: Double = 0.0,
    val diffTickets: Int = 0, val diffTotal: Double = 0.0,
    val returns: Int = 0, val returnedValue: Double = 0.0, val creditGiven: Double = 0.0,
    val exchanges: Int = 0, val cashRefunds: Int = 0,
    val invoicesWithSizes: Int = 0, val invoicesWithoutTicket: Int = 0
)

/**
 * هالك الذهب بالجرام: الجرام اللي ضاع أو اتكسر في الورشة، لكل عيار ولوحده، بسبب مكتوب ومين سجله.
 * ده سجل مستقل عن كميات القطع: القطعة اللي بتتلف بتتسجل هالك صنف (بتنقص من المخزون)،
 * والجرام الضايع من غير قطعة (تراب، قص، ضياع) بيتسجل هنا عشان رصيد الجرامات يفضل مفهوم.
 */
@Serializable
data class GoldWaste(val id: Long, val ts: String, val workDay: String = "", val karat: Int = 0,
                     val weightG: Double = 0.0, val reason: String = "", val byName: String = "")

/** سطر في تقرير رصيد الجرامات: عيار واحد، والأرقام كلها بالجرام */
@Serializable
data class GoldKaratRow(val karat: Int, val stockG: Double, val scrapG: Double, val wasteG: Double,
                        val countedG: Double = 0.0, val counted: Boolean = false) {
    /** الفرق بين اللي اتعده في الجرد واللي النظام شايفه — بالسالب يعني ناقص */
    val diffG: Double get() = if (counted) Math.round((countedG - stockG) * 1000.0) / 1000.0 else 0.0
}

/** لفة سلك (كهرباء): طولها وكم اتحص منها وكم هالك. الأرقام بالسنتيمتر زي مخزون المتر في البرنامج. */
@Serializable
data class Roll(
    val id: Long = 0,
    val itemId: String = "",
    val label: String = "",       // رقم اللفة أو مكانها على الرف
    val totalCm: Int = 0,         // طول اللفة كامل
    val usedCm: Int = 0,          // اتحص منها
    val wasteCm: Int = 0,         // هالك قص (أطراف)
    val closed: Boolean = false,  // خلصت واتقفلت
    val ts: String = "",
    val byName: String = ""
) {
    val remainingCm: Int get() = (totalCm - usedCm - wasteCm).coerceAtLeast(0)
    val isOpen: Boolean get() = !closed && remainingCm > 0
    /** المتبقي بالمتر كنص */
    val remainingText: String get() = fmtQ(remainingCm, 100) + " م"
}

/** مرتجع (كلي أو جزئي) على فاتورة */
@Serializable
data class ReturnRec(
    val id: Long, val ts: String, val date: String, val invoiceId: Long,
    val lines: List<SaleLine>,            // اللي اترجع (الكمية المرتجعة بس)
    val amount: Double,                   // قيمة المرتجع بعد نصيبه من الخصم
    val origMethod: String,               // طريقة دفع الفاتورة الأصلية
    val creditReduced: Double = 0.0,      // اتخصم من دين العميل (فاتورة آجل)
    val refund: Double = 0.0,             // اتردّ فعلًا للعميل
    val refundMethod: String = Pay.CASH,  // cash = من الدرج، أو تحويل
    val customerId: String = "",
    val byName: String = "",
    val failedDelivery: Boolean = false,  // فشل توصيل: العميل مستلمش
    val deliveryLoss: Double = 0.0,       // اللي المحل دفعه للمندوب (مصروف)
    val reason: String = "",             // سبب المرتجع
    val damaged: Boolean = false,         // تالف: بيتسجل هالك ومابيرجعش للمخزون
    val overrideBy: String = "",         // مدير وافق على مرتجع فوق الحد
    val workDay: String = ""             // يوم العمل وقت المرتجع
)

/** أرقام الطلبات من هنا وطالع = سفري (من غير طاولة)؛ أقل من كده أرقام طاولات */
const val TAKE_FROM = 100

/** طلب مفتوح على طاولة (مطاعم وكافيهات): أسطر لسه ما اتباعتش، بتبقى فاتورة عادية لما الطلب يتقفل.
 *  sent = اللي اتبعت للمطبخ خلاص لكل سطر (مفتاح السطر: صنف + سعر + وحدة) عشان الإرسال التاني ما يكررش */
@Serializable
data class TableOrder(val table: Int, val ts: String = "", val lines: List<SaleLine> = emptyList(), val sent: Map<String, Int> = emptyMap(),
                      val sentAt: String = "",   // آخر مرة الطلب راح للمطبخ (وقت التحضير بيتحسب منه). فاضي = مفيش حاجة عند المطبخ
                      val billAt: String = "",  // وقت ما الحساب اتطلب/اتطبع على الطاولة. فاضي = الطاولة لسه بتاكل
                      val note: String = "",  // ملاحظات للمطبخ: نص حر واحد على الطلب كله (مش على كل سطر) — بيطبع على تذكرة المطبخ
                      // محطات التكت (شاشة المطبخ): بدء التحضير / جاهز / اتقدم للويتر. فاضي = لسه في الحالة اللي قبله
                      val startedAt: String = "", val readyAt: String = "", val servedAt: String = "") {

    val total: Double get() = lines.sumOf { it.total }
}

/** حجز طاولة: تاريخ ووقت وعدد ضيوف وعربون. الحالة: booked (محجوز) | arrived (وصل) | cancelled (ملغي بسبب) */
@Serializable
data class TableBooking(
    val id: Long, val table: Int, val date: String = "", val time: String = "", val guests: Int = 0,
    val name: String = "", val phone: String = "", val note: String = "",
    val deposit: Double = 0.0, val depositMethod: String = Pay.CASH,
    val status: String = "booked", val byName: String = "", val byId: String = "", val ts: String = "",
    val cancelReason: String = "",
    val invoiceId: Long = 0,          // فاتورة الطاولة اللي العربون اتخصم فيها
    val depositUsed: Double = 0.0     // العربون اللي اتخصم فعلاً من الفاتورة (أو اترد)
)

/** سطر في طلب مسبق: الصنف بمواصفاته (مقاس، طبقات، نكهة، كتابة، صورة مرجعية) */
@Serializable
data class PreorderLine(
    val itemId: String, val name: String, val qty: Double = 1.0, val unit: String = "piece", val price: Double = 0.0,
    val size: String = "", val layers: Int = 0, val flavor: String = "", val writing: String = "", val photo: String = ""
)

/** طلب مسبق (حلويات): عميل وميعاد تسليم وأصناف بمواصفاتها وعربون. الحالة: new | working | ready | delivered | canceled */
@Serializable
data class Preorder(
    val id: Long, val customer: String, val phone: String = "",
    val dueDate: String = "", val dueTime: String = "",
    val lines: List<PreorderLine> = emptyList(), val total: Double = 0.0,
    val deposit: Double = 0.0, val depositMethod: String = Pay.CASH,
    val note: String = "", val status: String = "new",
    val byName: String = "", val byId: String = "", val ts: String = "",
    val cancelReason: String = "", val deliveredTs: String = "", val invoiceId: Long = 0,
    val collected: Double = 0.0    // إجمالي اللي اتحصّل على الطلب بعد العربون (فاتورة/كل مرة)
)

@Serializable
data class CartDraft(val userId: String, val userName: String = "", val ts: String = "", val lines: List<SaleLine> = emptyList())

/** سطر سجل للسلة المعلقة: تعليق / استكمال / إلغاء — مين وامتى وبأي اسم وبأي مبلغ */
@Serializable
data class CartLogRow(
    val id: Long = 0, val ts: String = "",
    val action: String = "",          // hold | resume | drop
    val invoiceId: Long = 0,
    val name: String = "",
    val total: Double = 0.0,
    val lines: Int = 0,
    val who: String = ""
)

/** سجل مسح/عكس المصروفات: مين، امتى، ليه — مابيتشالش أبدًا */
@Serializable
data class ExpenseLog(
    val id: Long, val ts: String, val expenseId: Long,
    val action: String,            // delete | reverse
    val amount: Double = 0.0, val type: String = "",
    val byId: String = "", val byName: String = "",
    val managerName: String = "", val reason: String = "",
    val workDay: String = ""
)

/** عنوان العميل للتوصيل: محافظة، منطقة، شارع، علامة مميزة، وتليفون */
@Serializable
data class DeliveryAddress(
    val governorate: String = "", val area: String = "", val street: String = "",
    val landmark: String = "", val phone: String = ""
)

/** تطبيق توصيل خارجي: اسمه ونسبته (المطاعم) */
@Serializable
data class DeliveryApp(val name: String = "", val pct: Double = 0.0)

/** بيع كويل لعميل: أساس حساب ميعاد تغيير الكويل */
@Serializable
data class CoilSale(
    val id: String = java.util.UUID.randomUUID().toString(),
    val coilId: String = "", val coilName: String = "",
    val customerKey: String = "",     // تليفون العميل أو رقمه — اللي بنعرّفه بيه
    val customerName: String = "",
    val ts: String = ""
)

/** سطر عرض سعر مشروع: جهاز، أو كابل بالمتر، أو تركيب، أو خدمة */
@Serializable
data class QuoteLine(
    val name: String = "", val qty: Double = 1.0, val unit: String = "قطعة",
    val unitPrice: Double = 0.0, val itemId: String = ""
) {
    val total: Double get() = Math.round(qty * unitPrice * 100.0) / 100.0
}

/** عرض سعر مشروع (كاميرات): أجهزة وكابل بالمتر وتركيب وخدمات، ويتحول لأمر تركيب */
@Serializable
data class ProjectQuote(
    val id: String = java.util.UUID.randomUUID().toString(),
    val no: Long = 0,
    val customerName: String = "", val phone: String = "",
    val address: DeliveryAddress = DeliveryAddress(),
    val lines: List<QuoteLine> = emptyList(),
    val installFee: Double = 0.0,
    val servicesFee: Double = 0.0,
    val discount: Double = 0.0,         // خصم على إجمالي العرض — الصافي = الإجمالي − الخصم
    val note: String = "",
    val createdAt: String = "", val by: String = "",
    val status: String = "draft"        // draft | accepted | installed | canceled
) {
    val total: Double get() = Math.round((lines.sumOf { it.total } + installFee + servicesFee) * 100.0) / 100.0
    /** الصافي اللي العميل بيدفعه: الإجمالي بعد الخصم. مفيش خصم = نفس الإجمالي */
    val net: Double get() = Math.round((total - discount).coerceAtLeast(0.0) * 100.0) / 100.0
}

/** صلاحية عرض السعر بالأيام من تاريخ إنشائه — شاشة العرض والورقة المطبوعة بيقروا نفس الرقم */
const val QUOTE_VALID_DAYS = 7

/** جهاز بسيريال: اتباع لمين، اتركب فين، ورجع امتى (كاميرات وأي جهاز بسيريال) */
@Serializable
data class SerialUnit(
    val serial: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val customerName: String = "", val phone: String = "",
    val soldAt: String = "",
    val installedAt: String = "",
    val installedWhere: String = "",     // عنوان أو وصف المكان اللي اتركب فيه
    val workOrderNo: Long = 0,           // أمر التركيب اللي اتركب فيه
    val returnedAt: String = "",
    val note: String = "",
    val warrantyMonths: Int = 0,          // مدة الضمان بالشهور (0 = مفيش)
    val warrantyUntil: String = ""        // آخر يوم في الضمان yyyy-MM-dd
) {
    val inStock: Boolean get() = soldAt.isBlank()
    fun warrantyActive(today: String): Boolean = warrantyUntil.isNotBlank() && warrantyUntil >= today
    val installed: Boolean get() = installedAt.isNotBlank() && returnedAt.isBlank()
    val returned: Boolean get() = returnedAt.isNotBlank()
}

/** أمر تركيب أو شغل خارجي (كاميرات): العميل والعنوان والفني والميعاد والأعمال وتقرير الموقع */
@Serializable
data class WorkOrder(
    val id: String = java.util.UUID.randomUUID().toString(),
    val no: Long = 0,
    val kind: String = "install",            // install = تركيب | service = صيانة | external = شغل خارجي
    val customerName: String = "", val phone: String = "",
    val address: DeliveryAddress = DeliveryAddress(),
    val technician: String = "",
    val dueAt: String = "",                  // الميعاد
    val works: String = "",                  // الأعمال المطلوبة
    val expectedParts: String = "",          // قطع الغيار المتوقعة
    val items: List<SaleLine> = emptyList(), // الأجهزة المسلّمة مع الأمر (التسليم جزء من أمر التركيب)
    val status: String = "new",              // new | scheduled | onway | working | done | canceled
    val arrivedAt: String = "",              // وقت الوصول من الموقع
    val leftAt: String = "",                 // وقت الخروج من الموقع
    val report: String = "",                 // تقرير الفني
    val workWarrantyMonths: Int = 0,         // ضمان على الشغل نفسه
    val value: Double = 0.0,                 // قيمة الشغل (أساس عمولة الفني)
    val commissionPct: Double = 0.0,         // نسبة عمولة الفني %
    val createdAt: String = "",
    val by: String = "",
    val invoiceId: Long = 0,           // فاتورة تحصيل قيمة الشغل
    val collected: Double = 0.0,       // اللي اتحصّل فعلاً (أساس العمولة)
    val sourceInvoiceId: Long = 0      // فاتورة البيع اللي أمر التركيب اتعمل منها (0 = مش من فاتورة)
) {
    val open: Boolean get() = status != "done" && status != "canceled"
}

/** سطر في سجل تجديد عقد الصيانة */
@Serializable
data class ContractRenewal(
    val ts: String = "",
    val byName: String = "",
    val amount: Double = 0.0,
    val invoiceId: Long = 0,
    val method: String = "cash"
)

/** عقد صيانة دوري بيتجدد تلقائي مع تنبيه قبل التجديد */
@Serializable
data class MaintenanceContract(
    val id: String = java.util.UUID.randomUUID().toString(),
    val customerName: String = "", val phone: String = "",
    val address: DeliveryAddress = DeliveryAddress(),
    val startDate: String = "",
    val months: Int = 12,
    val price: Double = 0.0,
    val renewDaysBefore: Int = 15,           // تنبيه قبل التجديد بكام يوم
    val devices: Int = 0,                    // عدد الأجهزة اللي العقد بيغطيها (0 = مش محدد)
    val visitsIncluded: Int = 0,             // زيارات الصيانة المتضمنة في العقد (0 = مش محدد)
    val active: Boolean = true,
    val invoiceId: Long = 0,                 // آخر فاتورة تحصيل للعقد (إنشاء أو تجديد)
    val note: String = "",
    // مين عمل العقد وامتى، ومين جدد وامتى — العقد فلوس، فلازم يبقى مكتوب عليه مين وامتى
    val byName: String = "", val byId: String = "", val ts: String = "",
    val lastRenewedTs: String = "", val lastRenewedByName: String = "",
    val renewals: List<ContractRenewal> = emptyList()   // سجل التجديد: كل مرة اتجدد، مين، بكام، وعلى أنهي فاتورة
) {
    /** تاريخ التجديد = البداية + المدة */
    val renewDate: String get() = runCatching { java.time.LocalDate.parse(startDate).plusMonths(months.toLong()).toString() }.getOrDefault("")
}

/** سائل فيب: نيكوتين ونوعه ونكهته ونسبة VG/PG وحجم الزجاجة والدفعة وتاريخ الانتهاء */
@Serializable
data class VapeLiquid(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "", val brand: String = "",
    val nicotine: Double = 0.0,          // mg/ml
    val nicType: String = "freebase",    // freebase = فري بيس | salt = سولت
    val flavor: String = "", val family: String = "",   // عائلة النكهة
    val vg: Int = 0, val pg: Int = 0,    // نسبة VG/PG
    val bottleMl: Double = 0.0,          // حجم الزجاجة
    val batch: String = "",              // رقم الدفعة
    val madeDate: String = "", val expiry: String = "",
    val origin: String = ""              // بلد المنشأ
)

/** كويل (فيب): ماركة وموديل ومقاومة، ومربوط بموديلات الأجهزة اللي بيركب عليها */
@Serializable
data class Coil(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val ohm: Double = 0.0,             // المقاومة بالأوم
    val minWatt: Int = 0,              // أقل واط مناسب
    val maxWatt: Int = 0,              // أعلى واط مناسب
    val kind: String = "ready",        // ready = جاهز | rba = يتلف | pod = بود قابل للتعبئة | cartridge = خرطوش
    val devices: List<String> = emptyList(),  // موديلات الأجهزة المتوافقة
    val lifeDays: Int = 14            // عمر الكويل التقريبي بالأيام (لتنبيه التغيير)
)

/** عهدة نقدية للمندوب: خرجت من الدرج أو رجعت له */
@Serializable
data class RepFloat(val id: Long, val ts: String, val rep: String, val amount: Double,
                    val kind: String = "out",     // out = عهدة خرجت للمندوب | in = رجعت للدرج
                    val byName: String = "", val note: String = "", val expenseId: Long = 0L)

/** تسليم درج مندوب: المبلغ اللي كان معاه واتقفل */
@Serializable
data class RepSettlement(
    val id: String = java.util.UUID.randomUUID().toString(),
    val rep: String = "", val amount: Double = 0.0, val orders: Int = 0,
    val ts: String = "", val by: String = ""
)

/** طلب توصيل: رسوم بند منفصل، مندوب أو عربية، حالة الطلب، والتحصيل */
@Serializable
data class DeliveryOrder(
    val id: String = java.util.UUID.randomUUID().toString(),
    val no: Long = 0,                        // رقم الطلب
    val customerName: String = "",
    val address: DeliveryAddress = DeliveryAddress(),
    val fee: Double = 0.0,                   // رسوم التوصيل — بند منفصل على الفاتورة، الكاشير بيكتبها (ممكن صفر)
    val repName: String = "",                // المندوب أو العربية المسؤولة عن الطلب
    val status: String = "new",              // new | ready | onway | delivered | returned
    val payment: String = "cod",             // cod = تحصيل عند الاستلام | prepaid = مدفوع مقدمًا
    val prepaidMethod: String = "",          // طريقة الدفع لو مدفوع مقدمًا
    val items: List<SaleLine> = emptyList(),
    val subtotal: Double = 0.0,
    val note: String = "",
    val appName: String = "",                // لو الطلب جاي من تطبيق توصيل
    val dueAt: String = "",                  // ميعاد التسليم (حلويات: مربوط بميعاد تسليم الطلب المخصوص)
    val preorderId: Long = 0,                // لو الطلب جاي من طلب مسبق
    val createdAt: String = "",
    val outAt: String = "",                  // وقت خروج المندوب
    val deliveredAt: String = "",            // وقت التسليم
    val returnedAt: String = "",             // وقت الرجوع
    val settled: Boolean = false,            // اتقفل درجه مع ورديته
    val dispatched: Boolean = false,         // البضاعة خرجت من المخزن وبقت «في الطريق»
    val stockSettled: Boolean = false,       // اتسلمت واتخصمت نهائي من «في الطريق»
    val by: String = ""
) {
    val total: Double get() = subtotal + fee
    val open: Boolean get() = status != "delivered" && status != "returned"
}

/** سجل الاستثناءات: كل حركة عدّت بقرار شخص تاني — مين طلب، مين وافق، القيمة قبل وبعد، والسبب.
 *  سجل زيادة مش بديل: حقول overrideBy اللي على المستندات بتفضل زي ما هي. */
@Serializable
data class ExceptionLog(
    val id: Long = 0,
    val ts: String = "",
    val kind: String = "other",      // discount | stock | return | draft_takeover | shift_diff | other
    val askedBy: String = "",        // مين طلب الاستثناء
    val approvedBy: String = "",     // مين وافق (فاضي = نفّذ من غير موافقة، لعدم وجود شخص عنده التيك)
    val before: Double = 0.0,        // الإجمالي قبل التغيير
    val after: Double = 0.0,         // الإجمالي بعد التغيير
    val amount: Double = 0.0,        // المبلغ اللي اتغيّر فعلاً (للخصم: مبلغ الخصم نفسه) — صفر = مفيش
    val reason: String = "",
    val doc: String = ""             // رقم الفاتورة/المستند لو موجود
)

/** سطر في سجل تغيير الصلاحيات: مين غيّر، لمين، أنهي صلاحية، وفتح ولا قفل */
@Serializable
data class PermLogRow(
    val id: Long = 0, val ts: String = "", val byName: String = "",
    val userName: String = "", val key: String = "", val label: String = "", val on: Boolean = false
)

@Serializable
data class Db(
    val version: Int = 1,
    val nextCode: Int = 1,
    val nextInvoice: Long = 1,
    val items: List<Item> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val settings: Settings = Settings(),
    val users: List<User> = emptyList(),
    val offers: List<Offer> = emptyList(),
    val exceptions: List<ExceptionLog> = emptyList(),
    val nextExc: Long = 1,
    val txns: List<Txn> = emptyList(),
    val nextTxn: Long = 1,
    val suppliers: List<Supplier> = emptyList(),
    val orders: List<PurchaseOrder> = emptyList(),
    val nextOrder: Long = 1,
    val expenses: List<Expense> = emptyList(),
    val expenseLog: List<ExpenseLog> = emptyList(),   // سجل المسح/العكس — إضافة بس
    val cartLog: List<CartLogRow> = emptyList(),   // سجل السلات المعلقة — إضافة بس، الملفات القديمة بتتجاهله
    val nextCartLog: Long = 1,
    val permLog: List<PermLogRow> = emptyList(),   // سجل تغيير الصلاحيات — إضافة بس، الملفات القديمة بتتجاهله
    val nextPermLog: Long = 1,
    val cashTakes: List<CashTake> = emptyList(),   // سحوبات الإيراد من الدرج (المدير)
    val nextCashTake: Long = 1,
    val drawerDeposits: List<DrawerDeposit> = emptyList(),   // إيداعات في الدرج (عكس مصروف مقفول) — إضافة بس
    val nextDrawerDeposit: Long = 1,
    val nextExpense: Long = 1,
    val expSeen: Map<String, Long> = emptyMap(),   // آخر مصروف شافه كل مدير (للإشعار جوه البرنامج)
    val customers: List<Customer> = emptyList(),
    // بلايستيشن: أجهزة وجلسات لعب مفتوحة/مقفولة (إضافة بس — الملفات القديمة بتفتح بأجهزة فاضية)
    val psDevices: List<PsDevice> = emptyList(),
    val psSessions: List<PsSession> = emptyList(),
    val nextPsSession: Long = 1,
    // أصول بباركود (أجهزة، دراعات، طابعة، ميزان) + سجل صيانتها — إضافة بس، الملفات القديمة بتفتح فاضية
    val assets: List<Asset> = emptyList(),
    val maintRecs: List<MaintRec> = emptyList(),
    // صيانة الموبايلات (إضافة بس — الملفات القديمة بتفتح فاضية)
    val repairs: List<Repair> = emptyList(),
    val nextRepair: Long = 1,
    // سجل تبديل الدراعات: مين بدّل، امتى، من إيه لإيه، والسبب لو اتكتب — إضافة بس
    val dartSwaps: List<DartSwap> = emptyList(),
    val nextDartSwap: Long = 1,
    val platforms: List<Platform> = emptyList(),
    val nextPlatform: Long = 1,
    val nextAsset: Long = 1,
    val nextMaint: Long = 1,
    // بلاغات السيريال عند المحل (والشك المحلي اللي مابيطلعش للسجل) — إضافة بس
    val serialReports: List<SerialReport> = emptyList(),
    val nextSerialReport: Long = 1,
    val collections: List<DebtPayment> = emptyList(),
    val nextCollection: Long = 1,
    // الشيكات: إضافة جديدة، النسخ القديمة بتفتح فاضية
    val cheques: List<Cheque> = emptyList(),
    val nextCheque: Long = 1,
    val stocktake: StockCount? = null,
    val adjustments: List<StockAdjust> = emptyList(),
    val transfers: List<StockTransfer> = emptyList(),
    val vanOrders: List<VanOrder> = emptyList(),
    val repFloats: List<RepFloat> = emptyList(),
    val consignments: List<Consignment> = emptyList(),
    val delegateRoutes: List<DelegateRoute> = emptyList(),
    val scrapBuys: List<ScrapBuy> = emptyList(),
    // P0-4: محافظ بدرج مستقل وشراء مستعمل — إضافة بس، الملفات القديمة بتفتح فاضية
    val walletMoves: List<WalletMove> = emptyList(),
    val usedBuys: List<UsedBuy> = emptyList(),
    val spotChecked: Map<String, String> = emptyMap(),
    val returns: List<ReturnRec> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
    val supplierReturns: List<SupplierReturn> = emptyList(),
    val supCredits: List<SupCredit> = emptyList(),
    val supPayments: List<SupPayment> = emptyList(),   // دفعاتنا للموردين (المستحق = فواتير الشراء المتتبعة - المدفوع)
    val shifts: List<Shift> = emptyList(),
    // الحضور والانصراف بكود الموظف — إضافة جديدة، النسخ القديمة بتتجاهلها
    val attendance: List<Attendance> = emptyList(),
    val nextAtt: Long = 1,
    // يوم حضور واحد لكل (موظف + يوم) بفتراته — إضافة بس: الملفات القديمة بتفتح فاضية،
    // وساعتها القراءة بترجع لـattendance القديمة زي ما هي
    val attDays: List<AttDay> = emptyList(),
    val nextAttDay: Long = 1,
    // حجوزات الأجهزة المسبقة — إضافة جديدة، النسخ القديمة بتتجاهلها
    val psBookings: List<PsBooking> = emptyList(),
    val nextPsBooking: Long = 1,
    val wastes: List<Waste> = emptyList(),
    // تحويلات المخزون للتصنيع (مش مبيعات ومش مصروفات) — إضافة، الملفات القديمة بتتجاهلها
    val manuTransfers: List<ManuTransfer> = emptyList(),
    // إرجاعات من التصنيع للمخزون (صفوف عكس مرتبطة بسحب) — إضافة، الملفات القديمة بتتجاهلها
    val manuReturns: List<ManuReturn> = emptyList(),
    val goldWastes: List<GoldWaste> = emptyList(),   // هالك الذهب بالجرام لكل عيار (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val clothesTickets: List<ClothesTicket> = emptyList(),   // تيكيتات بيع الملابس (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val nextClothesTicket: Long = 1,
    val changeCarries: List<ChangeCarry> = emptyList(),   // ترحيل الباقي: فكة بقت رصيد أو معلّقة (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val nextChangeCarry: Long = 1,
    val rolls: List<Roll> = emptyList(),   // لفات الكهربا (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val nextRoll: Long = 1,
    val nextCount: Long = 1,
    val mobileCounts: List<MobileCount> = emptyList(),   // جرد وصل من الموبايل مستني مراجعة المدير
    val deletedCounts: List<String> = emptyList(),   // أوراق جرد اتمسحت من السجل: منع رجوعها أو تنفيذ اعتماد متأخر ليها
    val importedSuppliers: Map<String, String> = emptyMap(),   // uuid طلب مورد جديد من الموبايل -> id المورد اللي اتعمل (عشان الاستيراد مايتكررش)
    val processedCmds: Map<String, String> = emptyMap(),   // cmdId -> وقت التنفيذ (منع إعادة التنفيذ، بيتنضف بعد 30 يوم)
    val tableOrders: List<TableOrder> = emptyList(),   // الطلبات المفتوحة على الطاولات (مطاعم وكافيهات): إضافة جديدة
    val tableBookings: List<TableBooking> = emptyList(),   // حجوزات الطاولات (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val nextTableBooking: Long = 1,
    val deliveries: List<DeliveryOrder> = emptyList(),   // طلبات التوصيل (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val nextDeliveryNo: Long = 1,
    val repSettlements: List<RepSettlement> = emptyList(),  // تقفيل درج المناديب (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val coils: List<Coil> = emptyList(),                    // كويلات الفيب وجدول التوافق (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val vapeLiquids: List<VapeLiquid> = emptyList(),        // سوائل الفيب بدفعاتها وتواريخ انتهائها (إضافة جديدة)
    val coilSales: List<CoilSale> = emptyList(),            // كويلات اتباعت ومين اشتراها (إضافة جديدة)
    val workOrders: List<WorkOrder> = emptyList(),           // أوامر تركيب وشغل خارجي (كاميرات)
    val nextWorkOrderNo: Long = 1,
    val maintenanceContracts: List<MaintenanceContract> = emptyList(),  // عقود الصيانة الدورية
    val quotes: List<ProjectQuote> = emptyList(),            // عروض أسعار المشاريع (كاميرات)
    val serialUnits: List<SerialUnit> = emptyList(),         // أجهزة بسيريال: مين اشتراها واتركبت فين
    val nextQuoteNo: Long = 1,
    val preorders: List<Preorder> = emptyList(),   // الطلبات المسبقة (حلويات): تورتة بمواصفاتها وميعادها وعربونها (إضافة جديدة — النسخ القديمة بتتجاهلها)
    val nextPreorder: Long = 1,
    val cartDrafts: List<CartDraft> = emptyList(),   // مسودة الفاتورة المفتوحة لكل موظف: بتتحفظ مع كل تغيير عشان انقطاع الكهربا (محلي بس، مش بيتزامن)
    val newItemDrafts: List<NewItemDraft> = emptyList(),   // طلبات أصناف جديدة من الموبايل مستنية اعتماد المدير
    val layers: List<CostLayer> = emptyList(),   // طبقات التكلفة FIFO
    val nextLayer: Long = 1,
    val voids: List<VoidRec> = emptyList(),          // فواتير اتلغت (تصحيح مسجّل)
    val receipts: List<ReceiptRec> = emptyList(),    // استلامات طلبات التوريد (عشان التراجع عن استلام غلط)
    val nextReceipt: Long = 1,
    val layersSeeded: Boolean = false,   // أول تشغيل بعد التحديث بيبني طبقات من المخزون الحالي بسعر الشراء
    val testings: List<TestOut> = emptyList(),   // قطع غيار بتتجرب عند محلات (لسه ما اتباعتش)
    val nextTest: Long = 1,
    val schemaVersion: Int = 1   // رقم شكل البيانات. بيترقّى للأمام بس عند الفتح، وقبل أي ترقية بتتعمل نسخة احتياطية
)

/** قطعة خرجت من الرف عند محل صيانة بتتجرب: مش اتباعت لسه ومش اتخصمت من المخزون. لو اشتغلت بتتحول لفاتورة آجل على حسابه بسعر الجملة */
@Serializable
data class TestOut(val id: Long, val itemId: String, val customerId: String, val ts: String, val price: Double, val by: String = "")

/** طلب صنف جديد جاي من الموبايل: اسم + باركود بس. المدير يكمل التفاصيل (مجموعة/أسعار/علب) ويعتمد أو يتجاهل */
@Serializable
data class NewItemDraft(val uuid: String, val name: String, val barcode: String = "", val ts: String = "",
                      val status: String = "pending",   // pending | approved | dismissed
                      val decidedAt: String = "", val decidedBy: String = "", val createdItemId: String = "",
                      // حقول اختيارية جاية من الموبايل. فاضية أو صفر = نفس السلوك القديم بالحرف
                      // (صنف بسعر 0 و«محتاج إكمال»). الطلبات القديمة على درايف مفيهاش المفاتيح دي فبتتقرا زي ما هي.
                      val qty: Double = 0.0,          // الكمية بالوحدة الأساسية زي باقي البرنامج (كيلو/لتر بالجرام/المل، متر بالسم)
                      val sellPrice: Double = 0.0,    // سعر البيع للقطعة
                      val buyPrice: Double = 0.0,     // سعر الشراء للقطعة
                      val place: String = "",        // "" | "shop" (المحل) | "warehouse" (المخزن)
                      // وحدة الكمية اللي الموبايل سجل بيها: piece | kg | l | m (وفاضي = قطعة)،
                      // وscale معامل التحويل للوحدة الأساسية (كيلو/لتر 1000، متر 100، قطعة 1).
                      // الطلبات القديمة من غير المفتاحين دول بتتقرا قطعة × 1 — نفس السلوك القديم بالحرف
                      val unitWord: String = "", val scale: Int = 1)

/** وحدة الصنف من اللي بيبعته الموبايل: piece | kg | l | m (وبيقبل الكلمة العربي كمان).
 *  فاضي أو مش معروف = قطعة — الطلب القديم من غير المفتاح بيبقى قطعة زي الأول. */
fun unitTypeFromPhone(w: String): String = when (w.trim().lowercase()) {
    "kg", "كيلو", "كجم", "كيلوجرام", "كيلو جرام" -> "kg"
    "l", "لتر", "ليتر" -> "l"
    "m", "متر" -> "m"
    else -> "piece"
}

/** سطر جرد جاي من الموبايل: countedQty بالقطع (كسور بالألف للكيلو/اللتر). itemId فاضي = صنف مش متعرف عليه */
@Serializable
data class MobileCountLine(val lineId: String = "", val itemId: String = "", val name: String, val barcode: String = "",
                           val countedQty: Double = 0.0, val perPack: Int = 1, val note: String = "", val countedAt: String = "",
                           val unitWord: String = "", val scale: Int = 1, val countedBase: Double = 0.0)

/** جرد خلص على الأندرويد ووصل عن طريق درايف: المدير يراجع الفروقات ويقرر (الحالة: submitted | applied | discarded) */
@Serializable
data class MobileCount(val uuid: String, val number: String = "", val name: String = "", val createdAt: String,
                       val submittedAt: String = "", val countedBy: String = "", val place: String = "wh", val note: String = "",
                       val kind: String = "",   // random | full | group — حقل اختياري من الأندرويد (لينك سبيك v0.3)
                       val rev: Int = 0, val status: String = "submitted",
                       val lines: List<MobileCountLine> = emptyList(),
                       val reviewedAt: String = "", val appliedAt: String = "", val appliedBy: String = "",
                       val resMatched: Int = 0, val resUnmatched: Int = 0, val resDiff: Int = 0,
                       val resRejected: List<String> = emptyList())

/** عميل آجل. limit = أقصى دين مسموح للموظف (0 = من غير حد) */
@Serializable
data class Customer(val id: String, val name: String, val phone: String = "", val limit: Double = 0.0, val barcode: String = "",
                    val tier: Int = 0)   // شريحة السعر: 0 تجزئة | 1 نص جملة | 2 جملة | 3 جملة خاصة

/** تحصيل من عميل: بيدخل الدرج (cash) أو طريقة تحويل */
@Serializable
data class DebtPayment(val id: Long, val customerId: String, val customerName: String, val ts: String, val date: String,
                      val amount: Double, val method: String = "cash", val by: String = "", val kind: String = "collect", val note: String = "", val invoiceId: Long = 0, val workDay: String = "")   // kind: collect تحصيل | advance دفعة مقدمة | change باقي محتفظ بيه رصيد

/** خطوة في حياة الشيك: مين عملها وامتى وبكام */
@Serializable
data class ChequeMove(val ts: String = "", val action: String = "", val amount: Double = 0.0, val note: String = "", val by: String = "")

/**
 * شيك مستلم من عميل. الشيك مش كاش: رصيد العميل ماينقصش غير عند التحصيل،
 * والدرج مايتأثرش غير لما الفلوس تتحصّل فعلًا.
 * الحالات: received (مستلم/تحت التحصيل) | collected (محصّل) | bounced (مرتجع) | replaced (اتبدل)
 */
@Serializable
data class Cheque(
    val id: Long = 0,
    val no: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val bank: String = "",
    val amount: Double = 0.0,
    val dueDate: String = "",          // yyyy-MM-dd
    val receivedAt: String = "",
    val receivedBy: String = "",
    val state: String = "received",
    val collectedAmount: Double = 0.0, // تحصيل جزئي بيتراكم هنا
    val collectedAt: String = "",
    val bounceReason: String = "",
    val bounceFee: Double = 0.0,
    val replacedBy: Long = 0,
    val replacementOf: Long = 0,
    val invoiceId: Long = 0,
    val log: List<ChequeMove> = emptyList()
)

/** جرد شغال: لكل صنف اللي اتعد فعلًا واللي كان في النظام وقت العد */
@Serializable
data class CountEntry(val counted: Int, val sysAtCount: Int)

@Serializable
data class StockCount(val id: Long, val startedTs: String, val byName: String, val group: String = "", val all: Boolean = true, val place: String = "shop",
                      val entries: Map<String, CountEntry> = emptyMap(), val startQty: Map<String, Int> = emptyMap())

/** سجل تعديل المخزون بعد الجرد */
@Serializable
data class StockAdjust(val id: Long, val ts: String, val itemId: String, val itemName: String, val oldQty: Int, val newQty: Int,
                       val byName: String, val countId: Long, val place: String = "shop",
                       val reason: String = "",      // سبب الفرق — إلزامي لو فيه فرق (قاعدة أمر)
                       val approvedBy: String = "")  // المدير اللي وافق بكوده لو اللي اعتمد مش مدير

/** نقل بضاعة من المخزن للمحل */
@Serializable
data class StockTransfer(val id: Long, val ts: String, val itemId: String, val itemName: String, val qty: Int, val byName: String,
                         val unit: Int = 1, val units: Int = 0, val from: String = "wh", val to: String = "shop")

/** أمر تحميل أو رجوع للعربية: مستند واحد بسطوره، بيتطبع ويتسجل باسم اللي عمله */
@Serializable
data class VanOrder(val id: Long, val ts: String, val kind: String = "load", val from: String = "wh", val to: String = "van",
                    val byName: String = "", val note: String = "", val lines: List<VanOrderLine> = emptyList())

/** شراء كسر من عميل: الوزن والعيار وسعر الجرام، والمبلغ بيروح مصروف على الدرج */
@Serializable
data class ScrapBuy(val id: Long, val ts: String, val sellerName: String = "", val sellerPhone: String = "",
                    val sellerIdNo: String = "", val karat: Int = 21, val weightG: Double = 0.0,
                    val gramPrice: Double = 0.0, val amount: Double = 0.0, val note: String = "",
                    val byName: String = "", val workDay: String = "", val settledToSupplier: Boolean = false,
                    val expenseId: Long = 0L)

/** حركة محفظة إلكترونية: درج مستقل عن الكاش، وحركته ما بتلمسش رصيد الدرج خالص */
@Serializable
data class WalletMove(
    val id: Long = 0, val ts: String = "", val wallet: String = "vodafone",
    val kind: String = "deposit",   // deposit إيداع عندنا | withdraw سحب/تحويل للعميل
    val amount: Double = 0.0, val commission: Double = 0.0,
    val customerName: String = "", val phone: String = "", val byName: String = "",
    val note: String = "", val workDay: String = ""
)

/** شراء مستعمل من عميل: بيانات البائع والجهاز، والمبلغ بيخرج من الدرج كمصروف «شراء مستعمل» */
@Serializable
data class UsedBuy(
    val id: Long = 0, val ts: String = "", val date: String = "",
    val sellerName: String = "", val sellerPhone: String = "", val sellerIdNo: String = "",
    val itemName: String = "", val imei: String = "", val condition: String = "",
    val amount: Double = 0.0, val byName: String = "", val workDay: String = "",
    val expenseId: Long = 0L, val itemId: String = ""
)

/** خط سير المندوب: أيام المرور والمناطق اللي بيغطيها */
@Serializable
data class DelegateRoute(val id: Long, val delegate: String = "", val days: List<String> = emptyList(),
                         val areas: List<String> = emptyList(), val note: String = "", val active: Boolean = true,
                         val byName: String = "", val ts: String = "")

/** أمانة: بضاعة بتطلع مع مندوب أو فني للبيع، وبتتسوّى بكاش وبرجوع اللي ماتباعش */
@Serializable
data class Consignment(val id: Long, val ts: String, val holder: String = "", val from: String = "shop",
                       val lines: List<VanOrderLine> = emptyList(), val settled: Boolean = false, val settledAt: String = "",
                       val returnedQty: Map<String, Int> = emptyMap(), val cash: Double = 0.0,
                       val byName: String = "", val settledBy: String = "", val note: String = "")

/** وحدة بيع للصنف: الاسم والمعامل (كام قطعة فيها) */
@Serializable
data class ItemUnit(val name: String = "قطعة", val factor: Int = 1)

/** سطر في أمر التحميل/الرجوع */
@Serializable
data class VanOrderLine(val itemId: String, val itemName: String, val qty: Int, val scale: Int = 1,
                        val unitWord: String = "", val cost: Double = 0.0)

/** مصروف: بيتخصم من كاش الدرج. النوع كلام حر. */
@Serializable
data class Expense(
    val id: Long, val date: String, val type: String, val amount: Double, val note: String = "", val by: String = "",
    val paidFrom: String = "cash",   // cash = من الدرج، أو طريقة دفع (vodafone / instapay / visa)
    val paidTo: String = "",         // اتدفعت لمين (كلام حر)
    val byId: String = "", val ts: String = "",   // بيانات الحدث: تصلح لإشعار موبايل بعدين
    val purchaseId: Long = 0,                     // لو المصروف ده دفع مشتريات بضاعة، بيظهر في المشتريات مش المصروفات
    val workDay: String = "",                     // يوم العمل وقت التسجيل
    val reversalOf: Long = 0,                     // لو ده قيد عكسي لمصروف اتقفل يومه، ده رقم المصروف الأصلي
    // مصروف اتصرف على الكافيه نفسه (أنبوبة غاز، غاز طبيعي...). بيدخل في «حساب الكافيه» بس،
    // ومش بيتخلط مع مصاريف المحل العامة (كهربا/إيجار/صيانة). افتراضي false = مصروف عام زي الأول.
    val cafe: Boolean = false
)

/**
 * تحويل من المخزون للتصنيع: كمية خرجت من رصيد صنف **بغرض التصنيع**.
 * مش بيعة ومش مصروف: الرصيد بينقص بتكلفة FIFO، والقيمة دي بتتسجل كمدخل تصنيع.
 * (سوبر ماركت: «كيلو جبنة رايح للتصنيع» — مخزون اتحوّل، مش بيع ولا هالك.)
 */
@Serializable
data class ManuTransfer(
    val id: Long, val ts: String, val date: String, val itemId: String, val itemName: String,
    val qty: Int, val scale: Int = 1, val unitWord: String = "", val cost: Double = 0.0,
    val byName: String = "", val note: String = "", val workDay: String = ""
)

/**
 * إرجاع من التصنيع للمخزون: بيرجّع كمية من سحب تصنيع معيّن (transferId) بيكمّل رصيد الصنف
 * بنفس تكلفة السحب، وبيقلل تكلفة التصنيع في الحساب بمقدار اللي رجع.
 * السحب الأصلي مابيتمسحش — ده صف عكس مرتبط بيه، عشان الأثر التاريخي يفضل.
 */
@Serializable
data class ManuReturn(
    val id: Long, val ts: String, val date: String, val transferId: Long,
    val itemId: String, val itemName: String, val qty: Int, val scale: Int = 1,
    val unitWord: String = "", val cost: Double = 0.0,
    val byId: String = "", val byName: String = "", val reason: String = "", val workDay: String = ""
)

/** سحب إيراد من الدرج: المدير بياخد فلوس من الدرج كإيراد المحل (مش مصروف). مسجّلة بمين وامتى. */
@Serializable
data class CashTake(
    val id: Long, val ts: String, val amount: Double, val note: String = "",
    val byId: String = "", val byName: String = "", val workDay: String = ""
)

/**
 * إيداع في الدرج: كل جنيه بيدخل الدرج له سجل واسم.
 * عكس مصروف اتقفل يومه بيسجّل إيداع باسم المدير اللي عكسه — عشان المتوقع في الوردية الجاية يفضل مفهوم
 * والموظف مايظهرش عليه عجز مش بتاعه.
 */
@Serializable
data class DrawerDeposit(
    val id: Long, val ts: String, val amount: Double, val note: String = "",
    val byId: String = "", val byName: String = "", val workDay: String = "",
    val expenseId: Long = 0L   // المصروف المعكوس لو الإيداع جاي من عكس مصروف
)

/** مورد: اسم + تليفون + بيجيب إيه */
@Serializable
data class Supplier(val id: String, val name: String, val phone: String = "", val notes: String = "")

@Serializable
data class OrderLine(val itemId: String, val name: String, val qty: Int, val receivedQty: Int = 0, val unit: Int = 1,
                     val price: Double = 0.0,      // سعر الوحدة المتوقع (العلبة لو علبة، القطعة لو قطعة)
                     val lineId: String = "", val applied: Int = 0, val actualPrice: Double = 0.0) {
    val total: Double get() = price * qty
    val isPack: Boolean get() = unit > 1
    val unitWord: String get() = if (isPack) "علبة" else ""
    fun qtyText(n: Int = qty): String = if (isPack) "$n علبة" else "$n"
}

/** طلب شراء من مورد. status: draft (مسودة) | pending (اتبعت للمورد) | partial | received | canceled */
@Serializable
data class PurchaseOrder(
    val id: Long,
    val supplierId: String,
    val supplierName: String,
    val supplierPhone: String = "",
    val date: String,
    val lines: List<OrderLine>,
    val status: String = "pending",
    val receivedDate: String = "",
    val place: String = "shop",
    val uuid: String = "",           // رقم ثابت للطلب (بيتزامن مع الموبايل)
    val number: String = "",         // رقم العرض: قصير متسلسل (1, 2, 3...)؛ الطلبات القديمة بتحتفظ بصيغتها الطويلة PO-…
    val note: String = "",
    val createdBy: String = "windows",
    val rev: Int = 0,
    val updatedAt: String = "",
    val sentAt: String = ""
) {
    val total: Double get() = lines.sumOf { it.total }
    val open: Boolean get() = status == "draft" || status == "pending" || status == "partial"
}

/** طرق الدفع */
object Pay {
    const val CASH = "cash"
    const val VODAFONE = "vodafone"
    const val INSTAPAY = "instapay"
    const val VISA = "visa"
    const val CHEQUE = "cheque"   // شيك: مش كاش، وليه تاريخ استحقاق
    const val CREDIT = "credit"   // آجل: مش جوه all عشان مش طريقة قبض
    // مصروف اتدفع من بره الدرج (كارت أو المالك دفع من جيبه): مابيلمسش رصيد الدرج خالص
    const val OUTSIDE = "outside"

    // الشيك مش جوه all لحد ما شاشة البيع تجمع رقمه وتاريخ استحقاقه
    val all = listOf(CASH, VODAFONE, INSTAPAY, VISA)

    fun label(m: String): String = when (m) {
        CASH -> "كاش"
        CHEQUE -> "شيك"
        VODAFONE -> "فودافون كاش"
        INSTAPAY -> "إنستاباي"
        VISA -> "فيزا"
        CREDIT -> "آجل"
        OUTSIDE -> "اتدفع من بره الدرج"
        else -> m
    }

    fun short(m: String): String = when (m) {
        CASH -> "كاش"
        CHEQUE -> "شيك"
        VODAFONE -> "فودافون كاش"
        INSTAPAY -> "إنستاباي"
        VISA -> "فيزا"
        CREDIT -> "آجل"
        OUTSIDE -> "من بره الدرج"
        else -> m
    }

    /** الكاش بيدخل الدرج، والباقي تحويل أو ماكينة */
    fun isCash(m: String): Boolean = m == CASH

    /** وصف مختصر لمكان الفلوس */
    fun kind(m: String): String = when (m) {
        CASH -> "في الدرج"
        VISA -> "ماكينة"
        CREDIT -> "دين على العميل"
        OUTSIDE -> "من بره الدرج"
        else -> "تحويل"
    }
}

@Serializable
data class PayPart(
    val method: String,
    val amount: Double,
    val commission: Double = 0.0,
    val ref: String = "",     // رقم التحويل (فودافون/انستاباي) — بيتحفظ عشان مايتحصلش مرتين بنفس الرقم
    val person: Int = 0       // رقم الفرد لو الفاتورة متقسّمة على أفراد (0 = تقسيم بطريقة دفع، مش بأفراد)
)

data class MethodTotal(val method: String, val count: Int, val total: Double, val commission: Double = 0.0)

/** ملخص مبيعات تقرير X — محسوب لحظيًا، مش متخزن في ملف المحل */
data class XSales(
    val totalSales: Double = 0.0,
    val invoiceCount: Int = 0,
    val methods: List<MethodTotal> = emptyList(),
    val creditAmount: Double = 0.0,
    val creditCount: Int = 0,
    val returnsCount: Int = 0,
    val returnsTotal: Double = 0.0,
    val discounts: Double = 0.0,
    val deliveryTotal: Double = 0.0
)


/** حساب موظف واحد في اليوم */
data class SellerTotal(
    val name: String,
    val count: Int,
    val total: Double,
    val cash: Double,
    val transfers: Double,
    val commission: Double
)

/** شيفت: من أول ما الموظف يبدأ لحد ما يقفل الدرج. الفرق = اللي اتعد - المتوقع (سالب = عجز) */
/** حركة على الدرج: بيع كاش، تحصيل، مرتجع، مصروف، سحب إيراد، أو فتح درج — بالوقت والموظف والوردية */
data class DrawerMove(val ts: String, val kind: String, val label: String, val amount: Double, val person: String, val shift: String)

@Serializable
data class Shift(
    val id: Long, val userId: String, val userName: String, val startTs: String, val openFloat: Double,
    val endTs: String = "", val counted: Double = 0.0, val expected: Double = 0.0, val variance: Double = 0.0,
    val closed: Boolean = false, val auto: Boolean = false,
    val cashSales: Double = 0.0, val cashRefunds: Double = 0.0, val collected: Double = 0.0, val drawerExp: Double = 0.0,
    val byMethod: Map<String, Double> = emptyMap(), val salesCount: Int = 0,
    val deliveryLoss: Double = 0.0,   // توصيل فاشل دفعه المحل من الدرج (جزء من drawerExp)
    val closedBy: String = "",   // اسم المدير لو هو اللي قفل الشيفت بدل الموظف
    val openDiff: Double = 0.0,   // الفرق بين أول الدرج وآخر عدّ مؤكد وقت البداية (موجب = زيادة، سالب = عجز افتتاحي)
    val note: String = "",   // ملحوظة اختيارية من الموظف وقت عدّ الكاش في آخر الشيفت
    val cashTakes: Double = 0.0,   // إيراد سحبه المدير من الدرج جوه الشيفت (جزء من المتوقع)
    val cashDeposits: Double = 0.0   // إيداعات دخلت الدرج جوه الشيفت (عكس مصروف باسم المدير)
)


/**
 * حجز جهاز مسبقًا (أيام الذروة): يوم وساعة واسم العميل — من غير عربون.
 * الحجز بيفضل «محجوز» لحد ما العميل يقعد (بيتحول لجلسة) أو يتلغي بسبب،
 * ولو الميعاد عدّى ١٠ دقايق والعميل مجاش بيطلع تنبيه للمدير.
 */
@Serializable
data class PsBooking(
    val id: Long = 0,
    val deviceId: Long = 0,
    val deviceName: String = "",
    val date: String = "",            // yyyy-MM-dd
    val fromTime: String = "",        // HH:mm
    val hours: Double = 1.0,          // المدة المحجوزة (للعلم، الحساب وقت القعدة)
    val customerName: String = "",
    val customerPhone: String = "",
    val note: String = "",
    val status: String = "booked",    // booked | seated | cancelled | noshow
    val byName: String = "",          // مين سجّل الحجز
    val createdTs: String = "",
    val sessionId: Long = 0,          // الجلسة اللي الحجز اتحول عليها
    val cancelReason: String = "",    // سبب الإلغاء — مبيتمسحش
    // مهلة إضافية: المدير بيدي ١٠ دقايق كمان لو الظروف تسمح، والتنبيه بيرجع بعدها
    val graceMin: Int = 0,
    val graceLog: String = ""         // كل مهلة اتاخدت: الساعة + مين داها
)

/** حضور وانصراف بكود الموظف: كل تسجيل بيتسجل باسم صاحبه ووقته، والمدير يقدر يضيف/يعدّل بسبب مكتوب. */
@Serializable
data class Attendance(
    val id: Long = 0,
    val userId: String = "",
    val userName: String = "",
    val date: String = "",          // yyyy-MM-dd بتوقيت المحل
    val inTs: String = "",          // وقت الحضور
    val outTs: String = "",         // وقت الانصراف (فاضي = لسه في الشغل)
    val note: String = "",          // سبب التسجيل اليدوي أو ملحوظة المدير
    val byName: String = "",        // مين سجّل الحركة (الموظف بكوده أو المدير)
    val manual: Boolean = false     // تسجيل يدوي من المدير (مش بكود الموظف)
) {
    val open: Boolean get() = inTs.isNotBlank() && outTs.isBlank()
}

/** فترة عمل واحدة جوه اليوم: بداية ونهاية. نهاية فاضية = الفترة لسه مفتوحة */
@Serializable
data class AttSpan(
    val inTs: String = "",
    val outTs: String = "",
    val closedBy: String = "",        // قفل طبيعي / نبضة / يدوي
    val estimated: Boolean = false,   // اتقفلت على آخر نبضة، مش على قفل طبيعي
    val unresolved: Boolean = false   // مفيش نبضة صالحة — الوقت مش محسوم ومش بنخترعه
) {
    val open: Boolean get() = inTs.isNotBlank() && outTs.isBlank()
}

/**
 * يوم عمل موظف واحد. الفجوات بين الفترات مش محسوبة في الإجمالي بطبيعتها،
 * لأن كل فترة ليها بداية ونهاية والفترة اللي بينهم مالهاش وجود هنا.
 */
@Serializable
data class AttDay(
    val id: Long = 0,
    val userId: String = "",
    val userName: String = "",
    val date: String = "",
    val spans: List<AttSpan> = emptyList()
) {
    // الفترة غير المحسومة (نبضة قديمة/مفيش نبضة) مابتقفلش اليوم: بتفضل معلّمة ومش محسوبة،
    // والموظف يقدر يفتح فترة جديدة عادي — وإلا كان يومه اتقفل على فترة مش محسومة
    val open: Boolean get() = spans.lastOrNull()?.let { it.open && !it.unresolved } == true
    val unresolved: Boolean get() = spans.any { it.unresolved }
}

/** إلغاء فاتورة بيع غلط: تصحيح مسجّل باسم المدير (الفاتورة نفسها بتفضل في السجل). التفاصيل المالية في ReturnRec المرتبط. */
@Serializable
data class VoidRec(val id: Long, val ts: String, val invoiceId: Long, val byName: String, val reason: String, val amount: Double, val returnId: Long = 0)

/** استلام طلب توريد: اللي اتضاف فعلًا (طبقات + مخزون + فاتورة شراء) عشان نقدر نتراجع عنه لو اتسجل غلط */
@Serializable
data class ReceiptRec(val id: Long, val orderId: Long, val ts: String, val items: List<ReceiptItem>, val layerIds: List<Long>, val purchaseId: Long = 0,
                      val reversed: Boolean = false, val reversedAt: String = "", val reversedBy: String = "", val reason: String = "")

@Serializable
data class ReceiptItem(val itemId: String, val name: String, val units: Int, val unit: Int, val shopPcs: Int, val whPcs: Int)

// ---------------- بلايستيشن كافيه ----------------

/** جهاز في القاعة. السعر بالساعة، وبيختلف فردي/ملتي. */
@Serializable
data class PsDevice(
    val id: Long = 0,
    val name: String = "",            // «جهاز 1»
    val kind: String = "PS5",         // PS4 / PS5 / إلخ
    val singleRate: Double = 0.0,     // سعر الساعة فردي
    val multiRate: Double = 0.0,      // سعر الساعة ملتي (أكتر من لاعب)
    val duoRate: Double = 0.0,        // سعر الساعة زوجي (لاعبين اتنين) — 0 = زي الملتي
    val active: Boolean = true,
    val note: String = "",
    val maxHours: Double = 0.0,      // أقصى مدة للجلسة بالساعات (0 = مفيش حد). تحذير قبلها بربع ساعة
    val filmRate: Double = 0.0,      // سعر ساعة وضع الأفلام على الجهاز (0 = الجهاز مش بيعرض أفلام)
    val room: String = ""            // رقم/اسم الروم اللي الجهاز فيه — بيطلع على ورقة البوفيه
)

// ---------------- أصول بباركود وعدّاد ساعات وصيانة ----------------
// الأصل بيتعرف بالباركود مش بالاسم: لو الجهاز اتغير اسمه أو اتنقل، العدّاد بيفضل معاه.
// النوع مفتوح (playstation / controller / printer / scale / other) عشان نفس العدّاد يخدم أي أصل.

/** أصل بيتتبع بالساعات: عدّاد تراكمي + حد صيانة + حالة */
@Serializable
data class Asset(
    val id: Long = 0,
    val barcode: String = "",            // هوية الأصل — مش الاسم
    val kind: String = "playstation",
    val name: String = "",
    val hours: Double = 0.0,             // الساعات من آخر صيانة (ده اللي بيتقارن بالحد)
    val totalHours: Double = 0.0,        // عمر الأصل كله (مبيتصفرش)
    val maintLimit: Double = 0.0,        // حد الصيانة بالساعات (0 = مفيش حد)
    val status: String = "ok",           // ok / maint (في الصيانة) / broken
    val note: String = "",
    val active: Boolean = true,
    val psDeviceId: Long = 0,            // لو الأصل ده هو جهاز في القاعة
    val breakPrice: Double = 0.0         // قيمة الكسر اللي بتتحسب على العميل لو هو اللي كسره
)

/** سجل صيانة: مين عملها وامتى والعدّاد كان كام قبلها — التصفير بيحصل بالتسجيل ده بس */
@Serializable
data class DartSwap(
    val id: Long = 0,
    val sessionId: Long = 0,
    val deviceName: String = "",
    val oldBarcode: String = "",
    val newBarcode: String = "",
    val ts: String = "",
    val who: String = "",
    val reason: String = ""
)

@Serializable
data class MaintRec(
    val id: Long = 0,
    val assetId: Long = 0,
    val barcode: String = "",
    val name: String = "",
    val ts: String = "",
    val who: String = "",
    val work: String = "",               // صيانة دورية / إصلاح / تغيير قطع
    val hoursBefore: Double = 0.0,
    val reset: Boolean = true,           // هل العدّاد رجع صفر
    val cost: Double = 0.0,
    val note: String = ""
)

/**
 * منصة أفلام: اشتراك المحل (نتفلكس/شاهد/إلخ). التكلفة وتاريخ الاشتراك والتجديد بيدخلوا حسابات المحل،
 * والمنصة بتتسجل على الجلسة عشان نعرف العميل اتفرج على إيه وامتى.
 */
@Serializable
data class Platform(
    val id: Long = 0,
    val name: String = "",
    val cost: Double = 0.0,          // تكلفة الاشتراك
    val period: String = "month",    // month = شهري | year = سنوي
    val subDate: String = "",        // تاريخ الاشتراك
    val renewDate: String = "",      // تاريخ التجديد القادم
    val active: Boolean = true,
    val note: String = ""
)

/** بلاغ سيريال عند المحل — نسخة محلية دايمًا، والرفع للسجل المشترك بيتسجل معاها.
 *  نوع الإثبات: police (بلاغ بوليس برقم) أو owner (المالك جه بالعلبة) أو local (شك محلي — مابيطلعش للسجل). */
@Serializable
data class SerialReport(
    val id: Long = 0,
    val imei: String = "",
    val proof: String = "police",
    val reportNo: String = "",
    val reportDate: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val note: String = "",
    val state: String = "stolen",     // stolen | recovered | withdrawn | local
    val uploaded: Boolean = false,    // اترفع للسجل المشترك فعلًا
    val ts: String = "",
    val by: String = "",
    val serverWhy: String = ""        // رد السجل لو رفض النوع أو البلاغ
)

/** سطر مشروب/سناك على الجلسة */
@Serializable
data class PsLine(val itemId: String = "", val name: String = "", val qty: Int = 1, val price: Double = 0.0,
                  val player: Int = 0)   // رقم اللاعب اللي طلب البند (0 = على الجلسة كلها)

/** تغيير عدد اللاعبين في نص الجلسة: العدد قبل وبعد، ومين اللي قام (0 = زيادة لاعب) */
@Serializable
data class PsPlayerChange(val ts: String = "", val from: Int = 1, val to: Int = 1, val outPlayer: Int = 0, val by: String = "")

/** تسوية لاعب قام في نص الجلسة: نصيبه من الوقت وأصنافه، والفاتورة اللي اتحصّل عليها */
@Serializable
data class PsPlayerSettle(
    val id: Long = 0, val player: Int = 1, val ts: String = "", val minutes: Int = 0,
    val timeShare: Double = 0.0, val linesTotal: Double = 0.0, val amount: Double = 0.0,
    val method: String = "cash", val by: String = "", val invoiceId: Long = 0
)

/** تغيير شريحة أثناء الجلسة: من إيه لإليه، السعر القديم والجديد، ومين عملها وامتى */
@Serializable
data class PsTierChange(
    val ts: String = "",
    val from: String = "single",
    val to: String = "single",
    val fromRate: Double = 0.0,
    val rate: Double = 0.0,
    val user: String = ""
)

/** جلسة لعب: بتفتح على جهاز وبتتقفل بحساب الوقت + المشروبات اللي اتشربت */
@Serializable
data class PsSession(
    val id: Long = 0,
    val deviceId: Long = 0,
    val deviceName: String = "",
    val multi: Boolean = false,
    val tier: String = "",            // single | duo | multi | film (فاضي = جلسة قديمة: بيتستنتج من multi/mode)
    val ratePerHour: Double = 0.0,
    val startTs: String = "",
    val endTs: String = "",
    val open: Boolean = true,
    val lines: List<PsLine> = emptyList(),
    val minutes: Int = 0,             // المدة اللي اتحسبت عند القفل
    val timeTotal: Double = 0.0,      // قيمة الوقت عند القفل
    val invoiceId: Long = 0,
    val user: String = "",
    val customerName: String = "",   // مين قاعد على الجهاز — للرجوع له لو حاجة ضاعت
    val customerPhone: String = "",
    // اتفاق الجلسة: مفتوح، وقت محدد بالدقايق، أو مبلغ متفق عليه. صفر = مفتوح
    val targetMinutes: Int = 0,
    val targetAmount: Double = 0.0,
    // الإيقاف المؤقت: الوقت الموقوف مش بيتحسب على العميل، والسقف من الإعدادات
    val pausedAt: String = "",        // فاضي = شغال. فيه وقت = موقوف من اللحظة دي
    val pausedTotalMin: Int = 0,      // مجموع الدقايق الموقوفة اللي اتحسبت
    val matches: Int = 0,             // ماتشات اتضافت أثناء الجلسة
    val tierLog: List<PsTierChange> = emptyList(),   // تغييرات الشريحة بسعرها ولحظتها
    val canceled: Boolean = false,   // الجلسة اتلغت (مش فاتورة): الأصناف رجعت للمخزون
    val cancelReason: String = "",
    val canceledBy: String = "",
    val canceledAt: String = "",
    // الواي فاي: بيبدأ بطلب العميل ويفضل مفتوح لحد القفل، والسعر بيتثبت وقت التشغيل (مش وقت القفل)
    val wifiStart: String = "",      // بداية الفتحة الحالية (فاضي = مقفول دلوقتي)
    val wifiRate: Double = 0.0,      // سعر الساعة وقت ما اتشغّل
    val wifiMinutes: Int = 0,        // الدقايق المتراكمة من الفتحات اللي اتقفلت
    val wifiTotal: Double = 0.0,     // قيمة الواي فاي عند القفل
    // الدراعات اللي على الجلسة (باركودات) — الدراع أصل بيتتبع بالباركود، مش اسم على الجلسة
    // عدد اللاعبين على الجهاز (ملتي 2 لـ4)، وتغيير العدد مسجل بلحظته عشان كل فترة تتقاسم على عددها
    val players: Int = 0,             // 0 = جلسة قديمة (لاعب واحد)
    val playerLog: List<PsPlayerChange> = emptyList(),
    val settlements: List<PsPlayerSettle> = emptyList(),   // تسويات لاعبين اتحسبوا في نص الجلسة
    val darts: List<String> = emptyList(),
    // وضع الجلسة: play = لعب، film = فيلم. وفي وضع الفيلم بنسجل المنصة اللي اتفرج عليها
    val mode: String = "play",
    val platform: String = "",
    // باكدج مدفوع مقدماً: ساعات محددة بسعر واحد. أي وقت زيادة بعد الساعات دي بيتحسب بسعر ساعة الجهاز
    val bundleName: String = "",
    val bundleHours: Double = 0.0,
    // جلسة مجهّزة ومستنية البدء: الجهاز والعميل اتحددوا بس العدّاد لسه مابيمشيش (startTs فاضي)
    val pending: Boolean = false,
    // آخر لحظة شافها البرنامج على الجلسة دي: حماية من رجوع ساعة الجهاز (الوقت بيمشي لقدام بس)
    val maxSeenTs: String = ""
)

/**
 * صيانة الموبايلات: جهاز دخل المحل للتصليح.
 * مفيش غرامة تأخير (بقرار أستاذ عمرو) — تاريخ التسليم تسجيل بس.
 * سعر الكشف على العطل منفصل عن تكلفة التصليح التقديرية.
 */
@Serializable
data class Repair(
    val id: Long = 0,
    val code: String = "",             // كود/باركود الإيصال والليبل اللي بيتلزق على الجهاز
    val customerName: String = "",
    val customerPhone: String = "",
    val device: String = "",           // الموديل (مثال: سامسونج A15)
    val imei: String = "",             // سريال الجهاز لو اتكتب
    val fault: String = "",            // العطل زي ما العميل قاله
    val estimate: Double = 0.0,        // التكلفة التقديرية (0 = لسه ما اتحددتش)
    val inspectionFee: Double = 0.0,   // سعر الكشف على العطل — منفصل عن التصليح
    val dueDate: String = "",          // تاريخ التسليم المتفق عليه
    val status: String = "in",         // in = في الصيانة | done = خلص | delivered = اتسلّم | canceled = اتلغى
    val receivedAt: String = "",
    val receivedBy: String = "",
    val deliveredAt: String = "",
    val note: String = "",
    val invoiceId: Long = 0,           // فاتورة التحصيل عند التسليم
    val collected: Double = 0.0,       // اللي اتحصّل فعلاً على الجهاز
    val partsCost: Double = 0.0        // تكلفة قطع الغيار اللي المحل دفعها (بتخصم من الربح)
)
