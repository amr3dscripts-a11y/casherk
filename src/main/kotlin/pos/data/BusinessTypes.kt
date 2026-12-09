package pos.data

/** أنواع النشاط: كل نوع له مجموعات افتراضية، وإعداد للأصناف بالوزن/اللتر، ولون هادي. مفيش خلط: اللي مش للنوع بيختفي (مفيش «اعرض الكل»). */
data class BizType(
    val id: String, val label: String, val hint: String, val groups: List<String>, val loose: Boolean?,
    val sections: Set<String> = BizTabs.common,
    // سطرين التأكيد في أول تشغيل: النوع نظامه إيه، وبيوفر للمحل إيه
    val line1: String = "", val line2: String = ""
)

/** الأقسام اللي النوع بيملكها: القائمة والتنقل والاختصارات والتقارير كلها بتتولد من هنا — مفيش قسم بيظهر من غير ما النوع يطلبه. */
object BizTabs {
    val all = listOf(
        "sale", "testing", "stock", "purchases", "stocktake", "deadstock",
        "orders", "suppliers", "expenses", "customers", "day", "invoices",
        "shifts", "summary", "reports", "staff", "offers", "raise", "settings", "perms", "ps", "attendance", "repairs", "serial", "preorders", "coils", "liquids", "workorders",
        // الأقسام اللي القايمة بتبنيها لكل الأنواع: العربية والتوصيل واستلام الموردين.
        // كانت بره القايمة دي فالفلتر كان بيرميها، فالتلات شاشات مكانتش بتوصل من أي نوع.
        "van", "delivery", "receive"
    )
    /** كل مفتاح بتستخدمه القايمة في App.kt. اختبار في src/test بيتأكد إن كل واحد منهم موجود في all،
     *  عشان أي قسم جديد مايتحذفش بالفلتر من غير ما حد ياخد باله. */
    val usedByMenu: Set<String> = setOf(
        "sale", "repairs", "serial", "preorders", "delivery", "coils", "liquids", "workorders",
        "ps", "testing", "stock", "purchases", "stocktake", "van", "deadstock", "orders", "suppliers",
        "expenses", "customers", "day", "invoices", "shifts", "summary", "reports", "staff", "attendance",
        "offers", "raise", "settings", "perms", "receive"
    )

    /**
     * اللي بيشتغل في كل الأنواع، مكتوب بالاسم مش «الكل ناقص كام».
     * الأقسام الخاصة (تجربة القطع، البلايستيشن، السيريال، الصيانة، الطلبات المسبقة، الكويلات والسوائل،
     * أوامر الشغل) كل نوع بيضيفها لنفسه، عشان نوع مايورّثش قسم مش بتاعه ويبان في قايمته.
     */
    val common: Set<String> = setOf(
        "sale", "stock", "purchases", "stocktake", "deadstock", "orders", "suppliers", "expenses",
        "customers", "day", "invoices", "shifts", "summary", "reports", "staff", "offers", "raise",
        "settings", "perms", "attendance", "van", "delivery", "receive"
    )
}

object SpareParts {
    val sections = listOf("شاشات", "بطاريات", "فلاتات ووصلات", "بورد وIC", "زجاج وعدسات", "سماعات وميكات", "أدوات", "معدات صيانة", "أخرى")
    /** أقسام بتتجرب جوه المحل قبل البيع (الباقي بيع نهائي على طول) */
    val testable = setOf("شاشات", "بطاريات", "فلاتات ووصلات", "زجاج وعدسات", "سماعات وميكات")
}

object BusinessTypes {
    val all = listOf(
        BizType("super", "سوبر ماركت", "بقالة وبيع بالوزن واللتر والهالك", listOf("بقالة", "ألبان وجبن", "مشروبات", "منظفات", "حلويات وسناكس", "خضار وفاكهة"), true,
            line1 = "بيع بالقطعة والوزن واللتر، وأقسام جاهزة للبقالة والألبان والمشروبات.", line2 = "بيخصم من المخزون مع كل بيعة، وينبهك على النواقص."),
        BizType("mobile", "موبايلات وما شابه", "موبايلات وإكسسوارات وكروت، من غير وزن ولا لتر", listOf("موبايلات", "إكسسوارات", "كفرات وجرابات", "شواحن وكابلات", "كروت وشحن", "صيانة"), false, BizTabs.common + "repairs" + "serial",
            line1 = "موبايلات وإكسسوارات وكروت، من غير وزن ولا لتر.", line2 = "كروت وشحن وصيانة، وكل صنف بسعره على الشاشة."),
        BizType("spare", "قطع غيار موبايلات", "أقسام قطع الغيار مربوطة بموديلات الموبايلات", SpareParts.sections, false, (BizTabs.all - setOf("ps")).toSet(),
            line1 = "أقسام قطع الغيار مربوطة بموديلات الموبايلات.", line2 = "بيع قطعة أو جملة للمحلات، وتجربة القطعة قبل ما تبيعها."),
        BizType("wholesale", "جملة", "بيع بالعلبة والقطعة، وكل واحدة بسعرها", listOf("بقالة", "مشروبات", "منظفات", "حلويات وسناكس", "أدوات منزلية"), true,
            line1 = "بيع بالعلبة والقطعة، وكل واحدة بسعرها.", line2 = "الوزن واللتر موجودين لو احتجتهم، وتقفلهم من الإعدادات."),
        BizType("restaurant", "مطاعم وكافيهات", "طاولات وطلبات مفتوحة، والفاتورة بتتقفل في الآخر", listOf("مشروبات ساخنة", "مشروبات باردة", "أكل", "حلويات", "سناكس"), false,
            line1 = "طاولات وطلبات مفتوحة، والفاتورة بتتقفل في الآخر.", line2 = "المشروبات والأكل على الطاولة، والحساب بيتجمع لوحده."),
        BizType("play", "بلايستيشن كافيه", "أجهزة وجلسات بالوقت، ومشروبات على الجلسة", listOf("مشروبات", "سناكس"), false, BizTabs.common + "ps",
            line1 = "أجهزة وجلسات بالوقت.", line2 = "الوقت بيتحسب لوحده، والمشروبات والسناكس بتتحسب على الجلسة."),
        BizType("sweets", "حلويات", "تورته وحلويات بالكيلو والقطعة والعلبة، وطلبات مسبقة", listOf("شرقي", "غربي", "تورت", "بتيفور", "كحك وبسكوت", "علب وهدايا"), true, BizTabs.common + "preorders",
            line1 = "حلويات بالكيلو والقطعة والعلبة، مع طلبات مسبقة بمواصفاتها.", line2 = "التورتة بمقاسها وطبقاتها ونكهتها، والعربون بيتسجل على الطلب."),
        BizType("gold", "ذهب ومجوهرات", "البيع بالجرام والعيار، والسعر بيتحسب من سعر جرام اليوم", listOf("خواتم", "سلاسل", "أسورة", "حلقان", "تعليقات", "سبائك", "كسر"), true,
            line1 = "بيع بالوزن والعيار، والسعر بيتحسب من سعر جرام اليوم.", line2 = "تحدّث سعر الجرام مرة واحدة، وكل القطع تتسعّر لوحدها."),
        BizType("vape", "فيب", "أجهزة وبودات وكويلات وسوائل — البيع ١٨ سنة وطالع، ومن غير أي سطر ضريبة", listOf("أجهزة", "بودات", "كويلات", "سوائل", "ديسپوزابل", "إكسسوارات"), false, BizTabs.common + "coils" + "liquids",
            line1 = "أجهزة وبودات وكويلات وسوائل، والبيع ١٨ سنة وطالع.", line2 = "الكويل بيتباع بالعلبة والمخزون بيتخصم بالكويل، والسوائل بالزجاجة والمل."),
        BizType("camera", "كاميرات مراقبة", "أنظمة كاميرات: جملة وتجزئة، سيريال لكل جهاز، تركيبات وضمانات وعقود صيانة", listOf("كاميرات", "أجهزة تسجيل", "إنتركم", "كابلات ومحولات", "تركيب", "صيانة"), false, BizTabs.common + "serial" + "workorders",
            line1 = "أنظمة كاميرات: أجهزة وتركيبات وعقود صيانة.", line2 = "سيريال لكل جهاز، وضمان، وتسليم الأجهزة جزء من أمر التركيب."),
        BizType("general", "عام", "السوبر ماركت من غير ميزان ولا عروض", listOf("بقالة", "ألبان وجبن", "مشروبات", "منظفات", "حلويات وسناكس", "خضار وفاكهة", "أدوات منزلية", "أخرى"), false, BizTabs.common - "offers",
            line1 = "بضاعة عامة بالقطعة، من غير ميزان ولا عروض.", line2 = "أصناف وباركود ووحدات ومخزون وموردين وآجل، زي السوبر ماركت بالظبط."),
    )
    fun of(id: String): BizType = all.firstOrNull { it.id == id } ?: all.last()
    /** النوع الفعلي: لسه ما اتختارش = عام */
    fun effective(s: Settings): String = s.businessType.ifBlank { "general" }
    fun isSpare(s: Settings): Boolean = s.businessType == "spare"
    /** الأقسام اللي نوع النشاط بيملكها — مصدر واحد للقائمة والتنقل والاختصارات والتقارير */
    fun sectionsOf(s: Settings): Set<String> = of(effective(s)).sections
    fun owns(s: Settings, tab: String): Boolean = tab in sectionsOf(s)

    /** الكافيه مفيش فيه كيلو ولا لتر ولا متر: وحدة الصنف «قطعة» بس.
     *  الصنف المعمول في المحل دايمًا قطعة، وأي صنف في مجموعة من مجموعات الكافيه (مشروبات/سناكس/أكل) قطعة.
     *  البقالة والجملة زي ما هما — فيهم كيلو ولتر ومتر. */
    fun pieceOnly(s: Settings, group: String, noStock: Boolean): Boolean {
        if (noStock) return true
        // الوحدة حسب نوع النشاط: كافيه/مطاعم/بلايستيشن/موبايلات/قطع غيار = قطعة بس، والذهب قطعة (الجرام له حسابه لوحده).
        return when (effective(s)) {
            "restaurant", "play", "mobile", "spare", "gold", "vape", "camera" -> true
            else -> false
        }
    }

    /** في النوع ده طاولات وطلبات مفتوحة؟ المطعم دايمًا، والحلويات بس لو صاحب المحل فعّل «فيه صالة» */
    fun hasTables(s: Settings): Boolean = effective(s) == "restaurant" || (effective(s) == "sweets" && s.hasHall)

    /** الوحدات المسموحة للنوع: الحلويات كيلو وقطعة بس (مفيش لتر ولا متر)، والباقي زي ما كان */
    fun unitsOf(s: Settings): Set<String> = when (effective(s)) {
        "sweets" -> setOf("piece", "kg")
        "restaurant", "play", "mobile", "spare", "gold", "vape", "camera" -> setOf("piece")
        else -> setOf("piece", "kg", "l", "m")
    }

}
