package pos.data

/** أنواع النشاط: كل نوع له مجموعات افتراضية، وإعداد للأصناف بالوزن/اللتر، ولون هادي. مفيش خلط: اللي مش للنوع بيختفي (مفيش «اعرض الكل»). */
data class BizType(val id: String, val label: String, val hint: String, val groups: List<String>, val loose: Boolean?)

object BusinessTypes {
    val all = listOf(
        BizType("super", "سوبر ماركت", "بقالة وبيع بالوزن واللتر والهالك", listOf("بقالة", "ألبان وجبن", "مشروبات", "منظفات", "حلويات وسناكس", "خضار وفاكهة"), true),
        BizType("mobile", "موبايلات وما شابه", "موبايلات وإكسسوارات وكروت، من غير وزن ولا لتر", listOf("موبايلات", "إكسسوارات", "كفرات وجرابات", "شواحن وكابلات", "كروت وشحن", "صيانة"), false),
        BizType("wholesale", "جملة", "علب وقطع بسعرين، والوزن/اللتر ظاهر (تقدر تقفله من الإعدادات)", listOf("بقالة", "مشروبات", "منظفات", "حلويات وسناكس", "أدوات منزلية"), true),
        BizType("general", "عام", "من غير تغيير في الشاشات", emptyList(), null),
    )
    fun of(id: String): BizType = all.firstOrNull { it.id == id } ?: all.last()
    /** النوع الفعلي: لسه ما اتختارش = عام */
    fun effective(s: Settings): String = s.businessType.ifBlank { "general" }
}
