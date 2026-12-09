package pos.licence

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * الاتصال بسيرفر الترخيص. مفيش أي سر هنا: السيرفر عام، والتوكن بيتشاف على الجهاز بالمفتاح المثبّت.
 * كل الدوال بترجع نتيجة واضحة، ومابتقفلش البرنامج ولا بتمسح أي حاجة لو النت فصل.
 */
object LicenceNet {
    const val BASE = "https://casherk-licence.amr3dscripts.workers.dev"
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val json = Json { ignoreUnknownKeys = true }

    sealed class Activate {
        data class Pending(val requestId: String) : Activate()
        data class AlreadyActive(val expiresAt: String) : Activate()
        data class BadField(val field: String) : Activate()   // bad_email | bad_name | bad_fingerprint
        object RateLimited : Activate()
        data class Failed(val why: String) : Activate()
    }

    sealed class Fetch {
        data class Ok(val token: String) : Fetch()
        data class Refused(val reason: String, val expiresAt: String) : Fetch()  // pending | no_licence | revoked | expired
        data class BadField(val field: String) : Fetch()
        data class Failed(val why: String) : Fetch()
    }

    private fun post(path: String, body: String): Triple<Int, String, String> {
        val req = HttpRequest.newBuilder(URI.create(BASE + path))
            .timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, Charsets.UTF_8)).build()
        val r = http.send(req, HttpResponse.BodyHandlers.ofString(Charsets.UTF_8))
        val retry = r.headers().firstValue("Retry-After").orElse("")
        return Triple(r.statusCode(), r.body(), retry)
    }

    private fun str(body: String, key: String): String = try {
        json.parseToJsonElement(body).jsonObject[key]?.jsonPrimitive?.content ?: ""
    } catch (_: Throwable) { "" }

    /** طلب تفعيل جديد */
    fun activate(email: String, name: String, fingerprint: String, appVersion: String, trialStart: Long = 0L): Activate {
        val body = buildString {
            append("{").append("\"email\":").append(JsonStr.of(email)).append(",")
            append("\"name\":").append(JsonStr.of(name)).append(",")
            append("\"fingerprint\":").append(JsonStr.of(fingerprint)).append(",")
            append("\"app_version\":").append(JsonStr.of(appVersion))
            // بداية التجربة الفعلية على الجهاز (ثانية) — اختياري على السيرفر: السيرفر بيشوف بيه
            // المحل اللي بيفعّل بعد «تجربة جديدة». العميل القديم مش بيبعته وبيتفعّل عادي.
            if (trialStart > 0) append(",").append("\"trial_start\":").append(trialStart)
            append("}")
        }
        return try {
            val (code, text, retry) = post("/v1/activate", body)
            when {
                code == 202 && str(text, "status") == "pending" -> Activate.Pending(str(text, "request_id"))
                code == 200 && str(text, "status") == "active" -> Activate.AlreadyActive(str(text, "expires_at"))
                code == 429 || retry.isNotBlank() -> Activate.RateLimited
                code == 400 -> Activate.BadField(str(text, "error"))
                else -> Activate.Failed("السيرفر رد $code")
            }
        } catch (t: Throwable) { Activate.Failed(t.message ?: t.javaClass.simpleName) }
    }

    /** قراءة الترخيص (/v1/licence و /v1/refresh نفس الحاجة) */
    fun fetch(email: String, fingerprint: String, path: String = "/v1/licence"): Fetch {
        val body = buildString {
            append("{").append("\"email\":").append(JsonStr.of(email)).append(",")
            append("\"fingerprint\":").append(JsonStr.of(fingerprint)).append("}")
        }
        return try {
            val (code, text, _) = post(path, body)
            when {
                code == 200 && str(text, "token").isNotBlank() -> Fetch.Ok(str(text, "token"))
                code == 403 -> Fetch.Refused(str(text, "reason"), str(text, "expires_at"))
                code == 400 -> Fetch.BadField(str(text, "error"))
                else -> Fetch.Failed("السيرفر رد $code")
            }
        } catch (t: Throwable) { Fetch.Failed(t.message ?: t.javaClass.simpleName) }
    }
}

/** تغليف نص في JSON من غير مكتبات زيادة */
internal object JsonStr {
    fun of(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
        }
        return sb.append("\"").toString()
    }
}
