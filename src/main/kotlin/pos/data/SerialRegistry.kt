package pos.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pos.licence.JsonStr
import pos.licence.Licence
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * سجل السيريال المشترك (نفس Worker الترخيص). قاعدة الأمان: أي فشل شبكة أو توكن = «مش معروف»،
 * مش «نظيف» — والبيع مابيتوقفش أبدًا بسبب السجل.
 * البلاغ بيروح بس لما المحل يبعته بنفسه (رقم بلاغ/محضر إلزامي). الشك المحلي مابيطلعش من المحل.
 */
object SerialRegistry {
    private const val BASE = "https://casherk-licence.amr3dscripts.workers.dev"
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val json = Json { ignoreUnknownKeys = true }

    /** kind: clean | stolen | recovered | withdrawn | unknown. proof: police | owner (نوع الإثبات اللي السجل راجعه) */
    data class State(
        val kind: String = "unknown", val reportNo: String = "", val reportDate: String = "", val why: String = "",
        val proof: String = "", val ownerName: String = "", val ownerPhone: String = ""
    ) {
        val clean: Boolean get() = kind == "clean"
        val stolen: Boolean get() = kind == "stolen"
        val recovered: Boolean get() = kind == "recovered"
        val unknown: Boolean get() = kind == "unknown"
        /** شريط أحمر للبلاغ، أصفر لاسترجاع، مفيش حاجة للنظيف/المجهول */
        val level: String get() = when (kind) { "stolen" -> "red"; "recovered" -> "amber"; else -> "" }
    }

    fun digits(imei: String): String = imei.filter { it.isDigit() }
    fun valid(imei: String): Boolean = digits(imei).length in 14..16

    private fun token(): String = Licence.token()

    private fun send(req: HttpRequest): Pair<Int, String> = try {
        val r = http.send(req, HttpResponse.BodyHandlers.ofString(Charsets.UTF_8))
        r.statusCode() to r.body()
    } catch (t: Throwable) {
        -1 to (t.message ?: "network")
    }

    private fun post(path: String, body: String): Pair<Int, String> {
        val t = token()
        if (t.isBlank()) return 401 to "missing_token"
        val req = HttpRequest.newBuilder(URI.create(BASE + path))
            .timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $t")
            .POST(HttpRequest.BodyPublishers.ofString(body, Charsets.UTF_8)).build()
        return send(req)
    }

    private fun get(path: String): Pair<Int, String> {
        val t = token()
        if (t.isBlank()) return 401 to "missing_token"
        val req = HttpRequest.newBuilder(URI.create(BASE + path))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer $t")
            .GET().build()
        return send(req)
    }

    private fun field(body: String, key: String): String = try {
        val el = json.parseToJsonElement(body).jsonObject[key] ?: return ""
        if (el is kotlinx.serialization.json.JsonNull) "" else el.jsonPrimitive.content
    } catch (_: Throwable) { "" }

    private fun parse(code: Int, body: String): State {
        if (code == -1) return State("unknown", why = "مفيش اتصال بالسيرفر")
        if (code == 401) return State("unknown", why = "الترخيص مش متأكد منه دلوقتي")
        val st = field(body, "state")
        val err = field(body, "error")
        if (st.isBlank()) {
            val why = when (err) {
                "bad_imei" -> "رقم السيريال مش صح (١٤–١٦ رقم)"
                "bad_report_no" -> "اكتب رقم البلاغ/المحضر"
                "bad_report_date" -> "تاريخ البلاغ مش صح"
                "bad_status" -> "الحالة مش مسموحة"
                "not_owner" -> "البلاغ ده مش بتاع المحل ده"
                "no_report" -> "مفيش بلاغ على السيريال ده عند المحل"
                "already_reported" -> "فيه بلاغ ساري من محل تاني على السيريال ده"
                "bad_evidence_type" -> "السجل رفض نوع الإثبات — ابعت «بلاغ بوليس» أو «المالك جه بالعلبة»"
                "bad_proof", "proof_not_supported", "unsupported_proof", "bad_proof_type" ->
                    "السجل ما زال بيرفض نوع الإثبات ده — البلاغ متسجل عندك محليًا"
                "bad_owner", "bad_owner_name" -> "اكتب اسم المالك"
                "bad_owner_phone" -> "اكتب تليفون المالك"
                else -> if (code in 200..299) "رد غير مفهوم من السجل" else "السجل رفض الطلب ($code)"
            }
            return State("unknown", why = why)
        }
        return State(
            st, field(body, "report_no"), field(body, "report_date"), "",
            field(body, "evidence_type").ifBlank { field(body, "proof").ifBlank { field(body, "proof_type") } },
            "", ""
        )
    }

    /** استعلام. الفشل بيرجع unknown — مش clean */
    fun check(imei: String): State {
        if (!valid(imei)) return State("unknown", why = "رقم السيريال لازم ١٤–١٦ رقم")
        val (code, body) = get("/serial/check?imei=" + digits(imei))
        return parse(code, body)
    }

    /** بلاغ: نوع الإثبات (evidence_type) بيتبعت صريح — police (رقم بلاغ وتاريخ) أو owner_box (المالك جه بالعلبة). */
    fun report(
        imei: String, proof: String = "police", reportNo: String = "", reportDate: String = "",
        ownerName: String = "", ownerPhone: String = "", note: String = ""
    ): State {
        if (!valid(imei)) return State("unknown", why = "رقم السيريال لازم ١٤–١٦ رقم")
        val ev = if (proof == "owner_box" || proof == "owner") "owner_box" else "police"
        val body = if (ev == "owner_box") {
            if (ownerName.isBlank()) return State("unknown", why = "اكتب اسم المالك")
            if (ownerPhone.isBlank()) return State("unknown", why = "اكتب تليفون المالك")
            """{"imei":"${digits(imei)}","evidence_type":"owner_box","owner_name":${JsonStr.of(ownerName)},"owner_phone":${JsonStr.of(ownerPhone)},"report_date":"${reportDate.ifBlank { java.time.LocalDate.now().toString() }}","note":${JsonStr.of(note.take(200))}}"""
        } else {
            if (reportNo.isBlank()) return State("unknown", why = "اكتب رقم البلاغ/المحضر الأول")
            if (reportDate.isBlank()) return State("unknown", why = "اكتب تاريخ البلاغ")
            """{"imei":"${digits(imei)}","evidence_type":"police","report_no":${JsonStr.of(reportNo)},"report_date":"$reportDate"}"""
        }
        val (code, res) = post("/serial/report", body)
        val err = field(res, "error")
        if (code in 200..299 && err.isBlank()) {
            return State("stolen", field(res, "report_no"), field(res, "report_date"), "", field(res, "evidence_type").ifBlank { ev })
        }
        if (code == 409) {
            val other = parse(code, res)
            return State(other.kind, other.reportNo, other.reportDate, "فيه بلاغ ساري من محل تاني على السيريال ده", other.proof)
        }
        return parse(code, res)
    }

    /** تغيير بلاغ المحل نفسه: recovered (اتسترجع) أو withdrawn (اتسحب) */
    fun status(imei: String, status: String): State {
        if (!valid(imei)) return State("unknown", why = "رقم السيريال لازم ١٤–١٦ رقم")
        if (status != "recovered" && status != "withdrawn") return State("unknown", why = "الحالة مش مسموحة")
        val body = """{"imei":"${digits(imei)}","status":"$status"}"""
        val (code, res) = post("/serial/status", body)
        return parse(code, res)
    }
}
