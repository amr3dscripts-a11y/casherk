package pos

/**
 * اسم البرنامج في مكان واحد.
 * لو الاسم اتغير، غيّر NAME و SUB هنا، وكمان packageName و menuGroup في build.gradle.kts.
 */
object AppInfo {
    const val NAME = "Odycash"
    const val SUB = "كاشير المحلات"
    const val VERSION = BuildVer.V

    /** اللي بيتكتب على الشاشة: بناء تطوير محلي (0.0.0-LOCAL أو 0.0.0-dev) مايظهرش كأنه نسخة مسلَّمة.
     *  الرقم المسلَّم بييجي من الـ CI بس (-PappVersion)، وأي بناء من غيره بيفشل في gradle. */
    val VERSION_LABEL: String = if (VERSION.startsWith("0.0.0")) "نسخة تطوير" else VERSION
    // صفحة «عن البرنامج»: الدعم والجهة اللي بتقدم الخدمة
    const val PHONE = "+20 155 750 2167"
    const val PHONE_TEL = "+201557502167"
    const val PHONE_WA = "201557502167"
    const val MADE_BY = "خدمة مقدمة من Amr3D"
}
