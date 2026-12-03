package pos.data

import kotlinx.serialization.json.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * أوامر الأندرويد (cmd.v1): casherk-cmd-<cmdId>.json بيكتبه الأندرويد مرة واحدة، وويندوز ينفّذ ويرد
 * بـ casherk-reply-<cmdId>.json ويمسح ملف الأمر. كل القيم في ملف الأمر/الرد strings (حتى schemaVersion "1")
 * عشان تنسيق الأرقام ميكسرش التوقيع: الكمية رقم صحيح بالوحدة الأساسية كنص ("250")، والفلوس نص عشري ("12.50")،
 * وts بيتساب verbatim. البيلدات القديمة من الطرفين بتتجاهل البادئتين.
 *
 * التوقيع: sig = HMAC-SHA256 hex (lowercase) على canonical JSON للأمر كله ما عدا "sig":
 * مفاتيح مرتبة أبجديًا (كلها ASCII)، من غير مسافات، arrays بترتيبها، strings بأقل escapes، UTF-8 خام.
 * replay: ts أقدم من 10 دقايق أو قدام أكتر من دقيقتين أو cmdId متشاف قبل كده = مرفوض، والرد idempotent.
 * مفتاح الاقتران 32 بايت بيتولد من إعدادات ويندوز (للمدير) وبيتحط على الموبايل بكود base32 — مابيعدّيش من درايف.
 */
object CmdMap {
    const val PREFIX = "casherk-cmd-"
    const val REPLY_PREFIX = "casherk-reply-"
    val TYPES = setOf("item.upsert", "price.set")

    private fun esc(s: String): String {
        val b = StringBuilder(); b.append('"')
        for (c in s) when (c) {
            '"' -> b.append("\\\""); '\\' -> b.append("\\\\"); '\b' -> b.append("\\b")
            '\u000C' -> b.append("\\f"); '\n' -> b.append("\\n"); '\r' -> b.append("\\r"); '\t' -> b.append("\\t")
            else -> if (c < ' ') b.append("\\u%04x".format(c.code)) else b.append(c)
        }
        return b.append('"').toString()
    }
    private fun canonEl(e: JsonElement): String = when (e) {
        is JsonObject -> e.keys.sorted().joinToString(",", "{", "}") { esc(it) + ":" + canonEl(e.getValue(it)) }
        is JsonArray -> e.joinToString(",", "[", "]") { canonEl(it) }
        is JsonPrimitive -> esc(e.content)
    }
    fun canonical(root: JsonObject): String = canonEl(JsonObject(root.filterKeys { it != "sig" }))

    fun hmacHex(keyB64: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256"); mac.init(SecretKeySpec(Base64.getDecoder().decode(keyB64), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun newPairKey(): String = Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

    /** base32 (RFC 4648 من غير padding) مجموعات 4، الإدخال case-insensitive والمسافات بتتجاهل */
    fun pairCode(keyB64: String): String {
        val alpha = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val sb = StringBuilder(); var buf = 0; var bits = 0
        for (x in Base64.getDecoder().decode(keyB64)) { buf = (buf shl 8) or (x.toInt() and 0xFF); bits += 8; while (bits >= 5) { sb.append(alpha[(buf shr (bits - 5)) and 31]); bits -= 5 } }
        if (bits > 0) sb.append(alpha[(buf shl (5 - bits)) and 31])
        return sb.toString().chunked(4).joinToString(" ")
    }

    fun parse(text: String): JsonObject? = try { Json.parseToJsonElement(text).jsonObject } catch (_: Throwable) { null }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull ?: ""
    fun bodyOf(root: JsonObject): Map<String, String> = (root["body"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.contentOrNull ?: "" } ?: emptyMap()

    /** التحقق قبل التنفيذ. يرجع سبب الرفض، أو null لو الأمر سليم */
    fun verify(root: JsonObject, pairKey: String, processed: Set<String>, now: java.time.OffsetDateTime = java.time.OffsetDateTime.now()): String? {
        if (pairKey.isBlank()) return "مفيش اقتران"
        if (root.str("schemaVersion") != "1") return "schemaVersion مش مدعوم"
        val id = root.str("cmdId"); if (id.isBlank()) return "cmdId ناقص"
        if (id in processed) return "متنفذ قبل كده"
        if (root.str("type") !in TYPES) return "نوع مش معروف"
        val t = try { java.time.OffsetDateTime.parse(root.str("ts")) } catch (_: Throwable) { return "ts مش مفهوم" }
        if (t.isBefore(now.minusMinutes(10)) || t.isAfter(now.plusMinutes(2))) return "توقيت قديم أو قدام"
        val sig = root.str("sig"); if (sig.isBlank()) return "sig ناقص"
        if (!MessageDigest.isEqual(hmacHex(pairKey, canonical(root)).toByteArray(Charsets.UTF_8), sig.lowercase().toByteArray(Charsets.UTF_8))) return "توقيع غلط"
        return null
    }

    fun reply(root: JsonObject, status: String, reason: String, pairKey: String): JsonObject {
        val m = LinkedHashMap<String, JsonElement>()
        m["schemaVersion"] = JsonPrimitive("1"); m["cmdId"] = JsonPrimitive(root.str("cmdId"))
        m["status"] = JsonPrimitive(status); m["reason"] = JsonPrimitive(reason)
        m["ts"] = JsonPrimitive(java.time.OffsetDateTime.now().toString())
        m["sig"] = JsonPrimitive(if (pairKey.isBlank()) "" else hmacHex(pairKey, canonical(JsonObject(m))))
        return JsonObject(m)
    }
}
