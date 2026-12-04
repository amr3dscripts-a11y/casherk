package pos.data

/** أنواع النشاط: كل نوع له مجموعات افتراضية، وإعداد للأصناف بالوزن/اللتر، ولون هادي. مفيش خلط: اللي مش للنوع بيختفي (مفيش «اعرض الكل»). */
data class BizType(val id: String, val label: String, val hint: String, val groups: List<String>, val loose: Boolean?)

object SpareParts {
    val sections = listOf("شاشات", "بطاريات", "فلاتات ووصلات", "بورد وIC", "زجاج وعدسات", "سماعات وميكات", "أدوات", "معدات صيانة", "أخرى")
    /** أقسام بتتجرب جوه المحل قبل البيع (الباقي بيع نهائي على طول) */
    val testable = setOf("شاشات", "بطاريات", "فلاتات ووصلات", "زجاج وعدسات", "سماعات وميكات")
}

object BusinessTypes {
    val all = listOf(
        BizType("super", "سوبر ماركت", "بقالة وبيع بالوزن واللتر والهالك", listOf("بقالة", "ألبان وجبن", "مشروبات", "منظفات", "حلويات وسناكس", "خضار وفاكهة"), true),
        BizType("mobile", "موبايلات وما شابه", "موبايلات وإكسسوارات وكروت، من غير وزن ولا لتر", listOf("موبايلات", "إكسسوارات", "كفرات وجرابات", "شواحن وكابلات", "كروت وشحن", "صيانة"), false),
        BizType("spare", "قطع غيار موبايلات", "أقسام قطع الغيار، يركب على موديلات، جملة للمحلات، وصينية بيتجرب دلوقتي", SpareParts.sections, false),
        BizType("wholesale", "جملة", "علب وقطع بسعرين، والوزن/اللتر ظاهر (تقدر تقفله من الإعدادات)", listOf("بقالة", "مشروبات", "منظفات", "حلويات وسناكس", "أدوات منزلية"), true),
        BizType("restaurant", "مطاعم وكافيهات", "طاولات وطلبات مفتوحة، والفاتورة بتتقفل في الآخر", listOf("مشروبات ساخنة", "مشروبات باردة", "أكل", "حلويات", "سناكس"), false),
        BizType("general", "عام", "من غير تغيير في الشاشات", emptyList(), null),
    )
    fun of(id: String): BizType = all.firstOrNull { it.id == id } ?: all.last()
    /** النوع الفعلي: لسه ما اتختارش = عام */
    fun effective(s: Settings): String = s.businessType.ifBlank { "general" }
    fun isSpare(s: Settings): Boolean = s.businessType == "spare"
}
