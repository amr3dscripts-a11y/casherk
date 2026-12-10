package pos.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * حماية الوقت من رجوع ساعة الجهاز.
 * الترخيص عنده حماية، وجلسات البلايستيشن كانت بتحسب الوقت من ساعة الويندوز على طول،
 * فتأخير الساعة كان بيقلل قيمة الجلسة. هنا بنمسك لحظة مرجعية (ساعة الحائط + عدّاد
 * أحادي الاتجاه مش بيتأثر بتغيير ساعة الويندوز)، والوقت المحسوب = الأكبر بين الاتنين.
 * يعني الساعة لو رجعت لورا، العدّاد الأحادي بيكمّل لقدام.
 */
object Clock {
    private val baseMs = System.currentTimeMillis()
    private val baseNano = System.nanoTime()

    /** اللحظة الحالية المحمية: مش بترجع لورا داخل نفس تشغيل البرنامج */
    fun now(): LocalDateTime {
        val monoMs = (System.nanoTime() - baseNano) / 1_000_000L
        val byMono = baseMs + monoMs
        val ms = maxOf(System.currentTimeMillis(), byMono)
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    }

    /** نص الوقت بنفس صيغة nowStamp() عشان يتخزن ويتقارن زي باقي البرنامج */
    fun stamp(): String = now().toString()

    /** أكبر وقتين من نصين بصيغة ISO: بيحمي القيمة المخزنة لو الساعة رجعت بين تشغيلين */
    fun later(a: String, b: String): String = when {
        a.isBlank() -> b
        b.isBlank() -> a
        a >= b -> a
        else -> b
    }
}
