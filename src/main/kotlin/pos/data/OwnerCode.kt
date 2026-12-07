package pos.data

/**
 * كود المالك: كود واحد لأمرو بس — مش كود المدير، ومش بيتحفظ في بيانات المحل ولا بيظهر في أي شاشة.
 * اللي بيستخدمه: تغيير نوع النشاط (مجموعة الأقسام اللي بتظهر). التغيير عرض بس: مفيش بيانات بتتمسح ولا أرقام بتتغير.
 * محفوظ بنفس طريقة أكواد الدخول (ملح + SHA-256)، والكود نفسه مش مكتوب في الكود.
 */
object OwnerCode {
    private const val H = "sd47eef7868970e48\$30a644aa71ea66cd6e550b7a7f7c1b25c2522f0294d1575683d1c804a3eaca5c"
    fun check(code: String): Boolean {
        val c = code.trim()
        return c.isNotEmpty() && Pins.verify(c, H)
    }
}
