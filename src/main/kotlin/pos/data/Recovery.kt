package pos.data

import java.security.SecureRandom

/**
 * الكود الاحتياطي (اختياري) لصاحب المحل — المدير بيطلّعه من الإعدادات وقت ما يحب، وبيتخزن **هاش** بس
 * (نفس طريقة أكواد الدخول: ملح + SHA-256)، ومربوط ببصمة الجهاز. مش بيتحفظ نصًا في أي ملف ولا في السجل.
 * المسار الأساسي بقى كود الدعم من السيرفر (SupportRecovery).
 */
object Recovery {
    // نفس أبجدية كود الدعم بالحرف: من غير I O L U B S Z 0 1 2 5 8
    const val ABC = "ACDEFGHJKMNPQRTVWXY34679"
    const val BLOCKS = 4
    const val BLOCK_LEN = 3
    const val LEN = BLOCKS * BLOCK_LEN

    /** كود جديد بصيغة ABC-DEF-GHI-JKL (١٢ حرف في ٤ بلوكات) */
    fun newCode(): String {
        val r = SecureRandom()
        val sb = StringBuilder()
        for (b in 0 until BLOCKS) {
            if (b > 0) sb.append('-')
            for (i in 0 until BLOCK_LEN) sb.append(ABC[r.nextInt(ABC.length)])
        }
        return sb.toString()
    }

    /** الشكل اللي بيتخزن ويتقارن: حروف كبيرة من غير شرطات ولا مسافات */
    fun normalize(code: String): String = code.uppercase().filter { it.isLetterOrDigit() }

    /** نفس الكود بشكل مقروء */
    fun pretty(code: String): String = normalize(code).chunked(BLOCK_LEN).joinToString("-")

    fun hash(code: String): String = Pins.new(normalize(code))

    fun verify(code: String, stored: String): Boolean {
        val n = normalize(code)
        if (n.length != LEN || stored.isBlank()) return false
        return Pins.verify(n, stored)
    }

    /**
     * رقم الجهاز اللي بيتعرض لصاحب المحل: أول ٦ أرقام من بصمة الجهاز.
     * مش سر ومش هو اللي بيتحقق — السيرفر بياخد البصمة الكاملة.
     */
    fun deviceNo(fingerprint: String): String {
        val d = fingerprint.filter { it.isDigit() }
        return if (d.length >= 6) d.take(6) else "%06d".format(kotlin.math.abs(fingerprint.hashCode()) % 1_000_000)
    }

    /** كود لسه ما اتعرضش — بيتعرض مرة واحدة على الشاشة وبعدها بيتفضّى (مفيش نسخة نصية على القرص) */
    var pending: String = ""
}
