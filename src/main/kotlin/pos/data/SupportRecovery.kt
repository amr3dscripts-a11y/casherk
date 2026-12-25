package pos.data

import java.net.HttpURLConnection
import java.net.URL

/**
 * مسار ب: كود الدعم. التحقق على السيرفر — الجهاز مابيتحققش من الكود بنفسه.
 *
 * العقد (اتفق عليه مع أمرو):
 *   POST https://casherk-licence.amr3dscripts.workers.dev/v1/recover
 *   {"fingerprint":"<بصمة الجهاز الكاملة>","code":"ABCDEFGH"}
 *   200 {"ok":true}                              → الكود صح
 *   200/403 {"ok":false,"reason":"invalid"}      → الكود غلط أو انتهى أو اتستخدم
 *   429 {"ok":false,"reason":"rate_limited"}     → كتير أوي (Retry-After: 60)
 *   أي حاجة تانية (5xx / شبكة / timeout)         → مفيش اتصال
 *
 * الكود ٨ حروف كابيتال من أبجدية من غير الحروف اللي بتتلخبط: ACDEFGHJKMNPQRTVWXY34679
 */
object SupportRecovery {
    const val ENDPOINT = "https://casherk-licence.amr3dscripts.workers.dev/v1/recover"
    const val LEN = 8
    const val ABC = "ACDEFGHJKMNPQRTVWXY34679"

    enum class Result { OK, INVALID, RATE_LIMITED, OFFLINE }

    /** الشكل اللي بيتبعت للسيرفر: كابيتال، من غير شرطات ولا مسافات */
    fun normalize(code: String): String = code.uppercase().filter { it.isLetterOrDigit() }

    /** الشكل اللي بيتعرض: XXXX-XXXX */
    fun pretty(code: String): String = normalize(code).chunked(4).joinToString("-")

    /** كل حروف الكود من الأبجدية؟ (التحقق الحقيقي على السيرفر) */
    fun looksRight(code: String): Boolean {
        val n = normalize(code)
        return n.length == LEN && n.all { it in ABC }
    }

    fun redeem(fingerprint: String, code: String): Result {
        val body = "{\"fingerprint\":\"" + esc(fingerprint) + "\",\"code\":\"" + esc(normalize(code)) + "\"}"
        var c: HttpURLConnection? = null
        return try {
            c = URL(ENDPOINT).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 12000
            c.readTimeout = 12000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val st = c.responseCode
            val txt = try {
                (if (st in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (_: Throwable) { "" }
            val reason = Regex("\"reason\"\\s*:\\s*\"([a-z_]+)\"").find(txt)?.groupValues?.get(1) ?: ""
            when {
                st == 429 || reason == "rate_limited" -> Result.RATE_LIMITED
                st in 200..299 && Regex("\"ok\"\\s*:\\s*true").containsMatchIn(txt) -> Result.OK
                reason == "invalid" || st == 403 -> Result.INVALID
                st in 200..299 -> Result.INVALID
                else -> Result.OFFLINE
            }
        } catch (_: Throwable) {
            Result.OFFLINE
        } finally {
            try { c?.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
