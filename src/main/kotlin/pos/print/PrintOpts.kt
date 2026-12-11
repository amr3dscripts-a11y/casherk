package pos.print

import pos.data.Settings

/**
 * خيارات الطباعة اللي بتيجي من الإعدادات (للمدير بس).
 * عرض الورق بيحدد عرض الصورة: 58 مم = 384 نقطة، 80 مم = 576 نقطة (203 نقطة/بوصة).
 * كل عنصر في الإيصال ليه مفتاح تشغيل/إيقاف.
 */
data class PrintOpts(
    val paperMm: Int = 80,
    val logo: Boolean = true,
    val shopName: Boolean = true,
    val sub: Boolean = true,
    val seller: Boolean = true,
    val time: Boolean = true,
    val payMethod: Boolean = true,
    val footer: Boolean = true,
    val footerText: String = "",
    val subText: String = "",      // سطر تحت اسم المحل: تليفون المحل من الإعدادات
    val returnDays: Int = 14,      // مدة المرتجع اللي تتطبع على الإيصال (نفس إعداد شاشة المرتجع)
    val taxInclusive: Boolean = false // الضريبة شاملة جوه السعر ولا بتتضاف على الإجمالي (للطباعة بس)
) {
    /** عرض الصورة بالنقط — الورق مقاسه بالمم والطابعة 203 نقطة/بوصة */
    val widthPx: Int get() = if (paperMm <= 58) WIDTH_58 else Receipt.WIDTH_PX

    companion object {
        const val WIDTH_58 = 384        // 48 مم طباعة على ورق 58 مم
        const val WIDTH_80 = 576        // 72 مم طباعة على ورق 80 مم

        /** كل حاجة زي الأول: 80 مم وكل العناصر شغالة */
        val DEFAULT = PrintOpts()

        fun of(s: Settings) = PrintOpts(
            paperMm = s.paperMm,
            logo = s.printLogo,
            shopName = s.printShopName,
            sub = s.printSub,
            seller = s.printSeller,
            time = s.printTime,
            payMethod = s.printPayMethod,
            footer = s.printFooter,
            footerText = s.printFooterText,
            subText = s.shopPhone,
            returnDays = s.returnDays,
            taxInclusive = s.taxInclusive
        )
    }
}
