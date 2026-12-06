package pos.data

/** أنواع النشاط: كل نوع له مجموعات افتراضية، وإعداد للأصناف بالوزن/اللتر، ولون هادي. مفيش خلط: اللي مش للنوع بيختفي (مفيش «اعرض الكل»). */
data class BizType(val id: String, val label: String, val hint: String, val groups: List<String>, val loose: Boolean?, val sections: Set<String> = BizTabs.common)

/** الأقسام اللي النوع بيملكها: القائمة والتنقل والاختصارات والتقارير كلها بتتولد من هنا — مفيش قسم بيظهر من غير ما النوع يطلبه. */
object BizTabs {
    val all = listOf(
        "sale", "testing", "stock", "purchases", "stocktake", "deadstock",
        "orders", "suppliers", "expenses", "customers", "day", "invoices",
        "shifts", "summary", "reports", "staff", "offers", "raise", "settings", "perms", "ps", "attendance"
    )
    /** اللي بيشتغل في كل الأنواع. «بيتجرب دلوقتي» لقطع الغيار بس، و«البلايستيشن» لبلايستيشن كافيه بس. */
    val common: Set<String> = all.toSet() - setOf("testing", "ps")
}

object SpareParts {
    val sections = listOf("شاشات", "بطاريات", "فلاتات ووصلات", "بورد وIC", "زجاج وعدسات", "سماعات وميكات", "أدوات", "معدات صيانة", "أخرى")
    /** أقسام بتتجرب جوه المحل قبل البيع (الباقي بيع نهائي على طول) */
    val testable = setOf("شاشات", "بطاريات", "فلاتات ووصلات", "زجاج وعدسات", "سماعات وميكات")
}

object BusinessTypes {
    val all = listOf(
        BizType("super", "سوبر ماركت", "بقالة وبيع بالوزن واللتر والهالك", listOf("بقالة", "ألبان وجبن", "مشروبات", "منظفات", "حلويات وسناكس", "خضار وفاكهة"), true),
        BizType("mobile", "موبايلات وما شابه", "موبايلات وإكسسوارات وكروت، من غير وزن ولا لتر", listOf("موبايلات", "إكسسوارات", "كفرات وجرابات", "شواحن وكابلات", "كروت وشحن", "صيانة"), false),
        BizType("spare", "قطع غيار موبايلات", "أقسام قطع الغيار، يركب على موديلات، جملة للمحلات، وصينية بيتجرب دلوقتي", SpareParts.sections, false, (BizTabs.all - setOf("ps")).toSet()),
        BizType("wholesale", "جملة", "علب وقطع بسعرين، والوزن/اللتر ظاهر (تقدر تقفله من الإعدادات)", listOf("بقالة", "مشروبات", "منظفات", "حلويات وسناكس", "أدوات منزلية"), true),
        BizType("restaurant", "مطاعم وكافيهات", "طاولات وطلبات مفتوحة، والفاتورة بتتقفل في الآخر", listOf("مشروبات ساخنة", "مشروبات باردة", "أكل", "حلويات", "سناكس"), false),
        BizType("play", "بلايستيشن كافيه", "أجهزة وجلسات بالوقت، ومشروبات على الجلسة", listOf("مشروبات", "سناكس"), false, BizTabs.common + "ps"),
        BizType("general", "عام", "من غير تغيير في الشاشات", emptyList(), null),
    )
    fun of(id: String): BizType = all.firstOrNull { it.id == id } ?: all.last()
    /** النوع الفعلي: لسه ما اتختارش = عام */
    fun effective(s: Settings): String = s.businessType.ifBlank { "general" }
    fun isSpare(s: Settings): Boolean = s.businessType == "spare"
    /** الأقسام اللي نوع النشاط بيملكها — مصدر واحد للقائمة والتنقل والاختصارات والتقارير */
    fun sectionsOf(s: Settings): Set<String> = of(effective(s)).sections
    fun owns(s: Settings, tab: String): Boolean = tab in sectionsOf(s)
}
