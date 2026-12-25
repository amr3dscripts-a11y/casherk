package pos.data

import java.security.SecureRandom

/**
 * كود استرجاع صاحب المحل — بيتعرض مرة واحدة وقت الإعداد، وبيتخزن **هاش** بس (نفس طريقة أكواد الدخول:
 * ملح + SHA-256)، ومربوط ببصمة الجهاز. مش بيتحفظ نصًا في أي ملف ولا في السجل.
 */
object Recovery {
    // حروف وأرقام من غير اللي بتتلخبط في الكتابة بالإيد: مفيش I / O / 0 / 1
    private const val ABC = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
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
    fun normalize(code: String): String = code.uppercase().filter { it in ABC }

    /** نفس الكود بشكل مقروء */
    fun pretty(code: String): String = normalize(code).chunked(BLOCK_LEN).joinToString("-")

    fun hash(code: String): String = Pins.new(normalize(code))

    fun verify(code: String, stored: String): Boolean {
        val n = normalize(code)
        if (n.length != LEN || stored.isBlank()) return false
        return Pins.verify(n, stored)
    }

    /** كود لسه ما اتعرضش — بيتعرض مرة واحدة على الشاشة وبعدها بيتفضّى (مفيش نسخة نصية على القرص) */
    var pending: String = ""
}
