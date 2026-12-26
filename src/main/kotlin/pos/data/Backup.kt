package pos.data

import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.*
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * نسخة احتياطية على Google Drive (مجلد التطبيق المخفي appDataFolder).
 * الملف المحلي هو الأساس وبيشتغل أوفلاين؛ النسخة بتترفع لما النت يكون موجود.
 * مفيش مكتبات خارجية: OAuth (loopback + PKCE) وطلبات Drive REST بـ java.net.http.
 */
class Backup(private val store: Store, private val dir: File = store.dir) {
    private val PO_COUNTER_FILE = "casherk-po-counter.json"
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
    private val cfgFile = File(dir, "google.json")

    // ---------- الإعدادات المحفوظة محليًا ----------
    data class Cfg(val clientId: String = "", val clientSecret: String = "", val refreshToken: String = "", val email: String = "",
                   val lastOk: String = "", val lastError: String = "")

    @Volatile var cfg: Cfg = loadCfg()
        private set
    @Volatile var busy = false
        private set
    @Volatile var dirty = false

    // مزامنة طلبات التوريد (ملفات casherk-po-*.json في نفس المجلد)
    @Volatile var lastPo: String = ""
        private set
    @Volatile var lastPoError: String = ""
        private set
    @Volatile var poDirty = false
    @Volatile var poBusy = false
        private set

    /** Client ID/Secret جاهزين مع البرنامج (من وقت البناء) أو متسجلين يدويًا */
    private val builtIn: Pair<String, String>? by lazy {
        try {
            Backup::class.java.getResourceAsStream("/google-client.properties")?.use {
                val p = java.util.Properties().also { pr -> pr.load(it.reader(Charsets.UTF_8)) }
                val id = p.getProperty("clientId", "").trim(); val sec = p.getProperty("clientSecret", "").trim()
                if (id.isEmpty() || sec.isEmpty()) null
                else if (id.startsWith("GOCSPX-") && sec.endsWith(".apps.googleusercontent.com")) sec to id  // اتبدلوا في الإعدادات
                else id to sec
            }
        } catch (_: Throwable) { null }
    }
    val clientId: String get() = builtIn?.first ?: cfg.clientId
    private val clientSecret: String get() = builtIn?.second ?: cfg.clientSecret
    val hasClient: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()
    val builtInClient: Boolean get() = builtIn != null
    val signedIn: Boolean get() = cfg.refreshToken.isNotBlank()

    private fun key(): SecretKeySpec {
        val seed = "casherk|" + System.getProperty("user.name", "") + "|" + (System.getenv("COMPUTERNAME") ?: "")
        return SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(seed.toByteArray()), "AES")
    }
    private fun enc(s: String): String {
        if (s.isEmpty()) return ""
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").also { it.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        return Base64.getEncoder().encodeToString(iv + c.doFinal(s.toByteArray()))
    }
    private fun dec(s: String): String = try {
        if (s.isEmpty()) "" else {
            val b = Base64.getDecoder().decode(s)
            val c = Cipher.getInstance("AES/GCM/NoPadding").also { it.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b.copyOfRange(0, 12))) }
            String(c.doFinal(b, 12, b.size - 12))
        }
    } catch (_: Throwable) { "" }

    private fun loadCfg(): Cfg = try {
        if (!cfgFile.exists()) Cfg() else {
            val o = Json.parseToJsonElement(cfgFile.readText()).jsonObject
            fun g(k: String) = o[k]?.jsonPrimitive?.contentOrNull ?: ""
            Cfg(g("clientId"), dec(g("clientSecret")), dec(g("refreshToken")), g("email"), g("lastOk"), g("lastError"))
        }
    } catch (_: Throwable) { Cfg() }

    /** true = الإعدادات اتكتبت على القرص فعلًا (مش بس في الذاكرة) */
    private fun saveCfg(c: Cfg): Boolean {
        cfg = c
        return try {
            val o = buildJsonObject {
                put("clientId", c.clientId); put("clientSecret", enc(c.clientSecret)); put("refreshToken", enc(c.refreshToken))
                put("email", c.email); put("lastOk", c.lastOk); put("lastError", c.lastError)
            }
            cfgFile.writeText(o.toString())
            true
        } catch (_: Throwable) { false }
    }

    fun setClient(id: String, secret: String): Boolean = saveCfg(cfg.copy(clientId = id.trim(), clientSecret = secret.trim()))
    fun signOut(): Boolean = saveCfg(cfg.copy(refreshToken = "", email = ""))

    // ---------- تسجيل الدخول (loopback + PKCE) ----------
    private fun b64url(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun enc(v: String, url: Boolean) = URLEncoder.encode(v, StandardCharsets.UTF_8)

    private fun postForm(url: String, form: Map<String, String>): JsonObject {
        val body = form.entries.joinToString("&") { "${enc(it.key, true)}=${enc(it.value, true)}" }
        val r = http.send(
            HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString()
        )
        val o = try { Json.parseToJsonElement(r.body()).jsonObject } catch (_: Throwable) { JsonObject(emptyMap()) }
        if (r.statusCode() !in 200..299) throw RuntimeException(o["error_description"]?.jsonPrimitive?.contentOrNull ?: o["error"]?.jsonPrimitive?.contentOrNull ?: "HTTP ${r.statusCode()}")
        return o
    }

    /** بيفتح المتصفح ويستنى موافقة المستخدم. بيرجع null لو نجح أو رسالة خطأ بالعربي. بيتنادى من thread خلفي. */
    fun signIn(openBrowser: (String) -> Unit): String? {
        if (!hasClient) return "النسخ على درايف مش مفعّل في النسخة دي"
        var server: HttpServer? = null
        return try {
            val verifier = b64url(ByteArray(48).also { SecureRandom().nextBytes(it) })
            val challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
            val state = b64url(ByteArray(16).also { SecureRandom().nextBytes(it) })
            server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            val port = server.address.port
            val redirect = "http://127.0.0.1:$port/"
            val latch = CountDownLatch(1)
            var code: String? = null
            var err: String? = null
            server.createContext("/") { ex ->
                val q = (ex.requestURI.rawQuery ?: "").split("&").filter { it.contains("=") }
                    .associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("="), "UTF-8") }
                if (q["state"] == state && q["code"] != null) code = q["code"] else err = q["error"] ?: "مفيش رد من جوجل"
                val html = "<html><head><meta charset='utf-8'></head><body style='font-family:sans-serif;text-align:center;padding-top:80px;font-size:28px'>" +
                    (if (code != null) "تمام. ارجع لبرنامج الكاشير." else "اتلغى. ارجع للبرنامج وجرب تاني.") + "</body></html>"
                val bytes = html.toByteArray()
                ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                ex.sendResponseHeaders(200, bytes.size.toLong()); ex.responseBody.use { it.write(bytes) }
                latch.countDown()
            }
            server.start()
            val url = "https://accounts.google.com/o/oauth2/v2/auth?" + listOf(
                "client_id" to clientId, "redirect_uri" to redirect, "response_type" to "code",
                "scope" to "https://www.googleapis.com/auth/drive.appdata openid email",
                "code_challenge" to challenge, "code_challenge_method" to "S256", "state" to state,
                "access_type" to "offline", "prompt" to "consent"
            ).joinToString("&") { "${it.first}=${enc(it.second, true)}" }
            openBrowser(url)
            if (!latch.await(5, TimeUnit.MINUTES)) return "الوقت خلص. جرب تاني."
            if (code == null) return "جوجل رفض أو اتلغى الدخول ($err)"
            val tok = postForm("https://oauth2.googleapis.com/token", mapOf(
                "code" to code!!, "client_id" to clientId, "client_secret" to clientSecret,
                "redirect_uri" to redirect, "grant_type" to "authorization_code", "code_verifier" to verifier))
            val refresh = tok["refresh_token"]?.jsonPrimitive?.contentOrNull ?: return "جوجل ما رجّعش تصريح دائم. جرب تاني."
            var email = ""
            try {
                val idt = tok["id_token"]?.jsonPrimitive?.contentOrNull
                if (idt != null) {
                    val payload = String(Base64.getUrlDecoder().decode(idt.split(".")[1]))
                    email = Json.parseToJsonElement(payload).jsonObject["email"]?.jsonPrimitive?.contentOrNull ?: ""
                }
            } catch (_: Throwable) {}
            saveCfg(cfg.copy(refreshToken = refresh, email = email, lastError = ""))
            null
        } catch (t: Throwable) {
            friendly(t)
        } finally {
            try { server?.stop(0) } catch (_: Throwable) {}
        }
    }

    private fun friendly(t: Throwable): String = when (t) {
        is java.net.ConnectException, is java.net.UnknownHostException, is java.net.http.HttpConnectTimeoutException -> "مفيش إنترنت دلوقتي"
        else -> t.message ?: t.javaClass.simpleName
    }

    // ---------- Drive ----------
    private fun accessToken(): String {
        val o = postForm("https://oauth2.googleapis.com/token", mapOf(
            "client_id" to clientId, "client_secret" to clientSecret,
            "refresh_token" to cfg.refreshToken, "grant_type" to "refresh_token"))
        return o["access_token"]?.jsonPrimitive?.content ?: throw RuntimeException("مفيش تصريح")
    }

    private fun api(token: String, method: String, url: String, body: ByteArray? = null, contentType: String? = null): HttpResponse<ByteArray> {
        val b = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(60)).header("Authorization", "Bearer $token")
        if (contentType != null) b.header("Content-Type", contentType)
        b.method(method, if (body != null) HttpRequest.BodyPublishers.ofByteArray(body) else HttpRequest.BodyPublishers.noBody())
        val r = http.send(b.build(), HttpResponse.BodyHandlers.ofByteArray())
        if (r.statusCode() !in 200..299) throw RuntimeException("Drive ${r.statusCode()}: " + String(r.body()).take(160))
        return r
    }

    data class Remote(val id: String, val name: String, val modified: String)

    private fun list(token: String): List<Remote> {
        // بكل الصفحات، مش أول 100 ملف بس
        val out = ArrayList<Remote>()
        var page: String? = null
        do {
            val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=100&orderBy=modifiedTime%20desc&fields=" +
                URLEncoder.encode("nextPageToken,files(id,name,modifiedTime)", "UTF-8") +
                (page?.takeIf { it.isNotBlank() }?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val o = Json.parseToJsonElement(String(api(token, "GET", url).body())).jsonObject
            o["files"]?.jsonArray?.forEach {
                val f = it.jsonObject
                out += Remote(f["id"]!!.jsonPrimitive.content, f["name"]!!.jsonPrimitive.content, f["modifiedTime"]?.jsonPrimitive?.contentOrNull ?: "")
            }
            page = o["nextPageToken"]?.jsonPrimitive?.contentOrNull
        } while (!page.isNullOrBlank())
        return out
    }

    private fun upload(token: String, existing: Remote?, name: String, data: ByteArray, mime: String = "application/gzip") {
        val boundary = "casherk" + System.nanoTime()
        val meta = if (existing == null) """{"name":"$name","parents":["appDataFolder"]}""" else """{"name":"$name"}"""
        val out = java.io.ByteArrayOutputStream()
        out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: $mime\r\n\r\n".toByteArray())
        out.write(data); out.write("\r\n--$boundary--".toByteArray())
        val base = "https://www.googleapis.com/upload/drive/v3/files"
        if (existing == null) api(token, "POST", "$base?uploadType=multipart", out.toByteArray(), "multipart/related; boundary=$boundary")
        else api(token, "PATCH", "$base/${existing.id}?uploadType=multipart", out.toByteArray(), "multipart/related; boundary=$boundary")
    }

    /** ملف بالاسم جوه appDataFolder (من غير ما نعتمد على قايمة 100 ملف بس) */
    private fun findByName(token: String, name: String): Remote? {
        val q = "name='" + name.replace("'", "\\'") + "' and 'appDataFolder' in parents and trashed=false"
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=10&fields=" +
            URLEncoder.encode("files(id,name,modifiedTime)", "UTF-8") + "&q=" + URLEncoder.encode(q, "UTF-8")
        val o = Json.parseToJsonElement(String(api(token, "GET", url).body())).jsonObject
        val f = o["files"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        return Remote(f["id"]!!.jsonPrimitive.content, f["name"]!!.jsonPrimitive.content, f["modifiedTime"]?.jsonPrimitive?.contentOrNull ?: "")
    }

    @Volatile var lastSummary: String = ""
        private set
    @Volatile var lastSummaryError: String = ""
        private set

    /** ملخص المدير للموبايل (قراءة بس). بيتكتب فوق نفس الملف. */
    private fun publishSummary(token: String) {
        try {
            val json = Summary.build(store, pos.AppInfo.VERSION).toByteArray(Charsets.UTF_8)
            upload(token, findByName(token, Summary.FILE), Summary.FILE, json, "application/json")
            lastSummary = nowStamp(); lastSummaryError = ""
        } catch (t: Throwable) { lastSummaryError = friendly(t) }
        publishBrand(token)
    }

    @Volatile private var lastBrandKey = ""

    /** صورة الشعار لتابلت الأسعار: casherk-shop-logo.png جوه appDataFolder (الوضع logoMode والاسم shopName في الملخص). بتترفع لما تتغير بس. */
    private fun publishBrand(token: String) {
        try {
            val st = store.db.settings
            val key = "logo|" + st.logoPng.hashCode()
            if (key == lastBrandKey) return
            if (st.logoPng.isNotBlank()) {
                val png = java.util.Base64.getDecoder().decode(st.logoPng)
                upload(token, findByName(token, Summary.LOGO_FILE), Summary.LOGO_FILE, png, "image/png")
            } else findByName(token, Summary.LOGO_FILE)?.let { deleteRemote(token, it.id) }
            lastBrandKey = key
        } catch (_: Throwable) { /* بيتعاد في الدورة الجاية */ }
    }

    private val poLock = java.util.concurrent.locks.ReentrantLock()

    /** رقم طلب توريد قصير متسلسل من عدّاد مشترك مع الموبايل: casherk-po-counter.json
     *  القاعدة زي ملفات الطلبات: قراءة كاملة قبل الكتابة → خد next → اكتب next+1 → نقرأ تاني نتأكد إن كتابتنا هي اللي اتسجلت (وإلا نحاول بالرقم اللي بعده).
     *  قفل منفصل بانتظار ثانيتين عشان الشاشة متقفش لو المزامنة ماسكة؛ أي فشل → نطاق الويندوز المحلي 8001+ (الموبايل أوفلاين بيستخدم 9001+). */
    fun allocatePoNumber(): Int {
        if (!signedIn || !hasClient) return localPoCounter()
        val got = try { poLock.tryLock(2, java.util.concurrent.TimeUnit.SECONDS) } catch (_: Throwable) { false }
        if (!got) return localPoCounter()
        try {
            repeat(2) {
                try {
                    val token = accessToken()
                    val remote = findByName(token, PO_COUNTER_FILE)
                    val root = remote?.let { try { Json.parseToJsonElement(downloadText(token, it.id)).jsonObject } catch (_: Throwable) { null } }
                    val next = root?.get("next")?.jsonPrimitive?.intOrNull ?: 1
                    val rev = (root?.get("rev")?.jsonPrimitive?.intOrNull ?: 0) + 1
                    uploadJson(token, remote, PO_COUNTER_FILE, "{\"schemaVersion\":1,\"next\":${next + 1},\"rev\":$rev}")
                    val check = findByName(token, PO_COUNTER_FILE)?.let { try { Json.parseToJsonElement(downloadText(token, it.id)).jsonObject } catch (_: Throwable) { null } }
                    if ((check?.get("rev")?.jsonPrimitive?.intOrNull ?: -1) == rev) return next
                    // حد كتب في نفس اللحظة: نحاول تاني بالرقم الجديد
                } catch (_: Throwable) { return localPoCounter() }
            }
        } finally { poLock.unlock() }
        return localPoCounter()
    }

    /** عدّاد محلي احتياطي لما درايف مش متاح: بيتخزن جنب shop.json ونطاقه 8001+ بعيد عن الموبايل. */
    private fun localPoCounter(): Int {
        val f = File(store.dir, "po-counter-local.json")
        val n = try { Json.parseToJsonElement(f.readText()).jsonObject["next"]?.jsonPrimitive?.intOrNull ?: 8001 } catch (_: Throwable) { 8001 }
        try { f.writeText("{\"next\":${n + 1}}") } catch (_: Throwable) {}
        return n
    }

    /** رفع الملخص لوحده فورًا (من غير ما نستنى دورة النسخ الاحتياطي). */
    @Synchronized fun publishSummaryNow() {
        if (!signedIn || !hasClient) return
        try { publishSummary(accessToken()) } catch (t: Throwable) { lastSummaryError = friendly(t) }
    }

    private fun gzip(b: ByteArray): ByteArray { val o = java.io.ByteArrayOutputStream(); java.util.zip.GZIPOutputStream(o).use { it.write(b) }; return o.toByteArray() }
    private fun gunzip(b: ByteArray): ByteArray = java.util.zip.GZIPInputStream(b.inputStream()).use { it.readBytes() }

    /** بيرفع آخر نسخة + نسخة اليوم، ويمسح اللي أقدم من 30 يوم. بيرجع null لو نجح أو رسالة. */
    @Synchronized fun backupNow(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        if (store.loadFailed) return "بيانات الجهاز ماتحمّلتش سليمة، مش هرفع نسخة"
        busy = true
        return try {
            val data = gzip(store.rawJson().toByteArray())
            val token = accessToken()
            val latest = findByName(token, "shop-latest.json.gz")
            upload(token, latest, "shop-latest.json.gz", data)
            val dayName = "shop-${today()}.json.gz"
            upload(token, findByName(token, dayName), dayName, data)
            list(token).filter { it.name.startsWith("shop-2") }.sortedByDescending { it.name }.drop(30).forEach {
                try { api(token, "DELETE", "https://www.googleapis.com/drive/v3/files/${it.id}") } catch (_: Throwable) {}
            }
            publishSummary(token)
            saveCfg(cfg.copy(lastOk = nowStamp(), lastError = ""))
            dirty = false
            null
        } catch (t: Throwable) {
            val m = friendly(t)
            saveCfg(cfg.copy(lastError = m))
            m
        } finally { busy = false }
    }

    /** بيرجع (نص JSON) لآخر نسخة، أو رسالة خطأ. */
    @Synchronized fun fetchLatest(): Pair<String?, String?> {
        if (!signedIn || !hasClient) return null to "مش مربوط بجوجل"
        return try {
            val token = accessToken()
            val f = findByName(token, "shop-latest.json.gz") ?: return null to "مفيش نسخة على الحساب ده"
            val bytes = api(token, "GET", "https://www.googleapis.com/drive/v3/files/${f.id}?alt=media").body()
            String(gunzip(bytes)) to null
        } catch (t: Throwable) { null to friendly(t) }
    }

    // ---------- طلبات التوريد ----------
    /** كل ملفات الطلبات في appDataFolder (بكل الصفحات، مش أول 100 بس) */
    private fun listPo(token: String, prefix: String = PoMap.PREFIX): List<Remote> {
        val out = ArrayList<Remote>()
        val q = "name contains '" + prefix + "' and 'appDataFolder' in parents and trashed=false"
        var page: String? = null
        do {
            val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=100&fields=" +
                URLEncoder.encode("nextPageToken,files(id,name,modifiedTime)", "UTF-8") +
                "&q=" + URLEncoder.encode(q, "UTF-8") +
                (page?.takeIf { it.isNotBlank() }?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val o = Json.parseToJsonElement(String(api(token, "GET", url).body())).jsonObject
            o["files"]?.jsonArray?.forEach {
                val f = it.jsonObject
                out += Remote(f["id"]!!.jsonPrimitive.content, f["name"]!!.jsonPrimitive.content,
                    f["modifiedTime"]?.jsonPrimitive?.contentOrNull ?: "")
            }
            page = o["nextPageToken"]?.jsonPrimitive?.contentOrNull
        } while (!page.isNullOrBlank())
        return out
    }

    private fun downloadText(token: String, id: String): String =
        String(api(token, "GET", "https://www.googleapis.com/drive/v3/files/$id?alt=media").body(), Charsets.UTF_8)

    private fun uploadJson(token: String, existing: Remote?, name: String, text: String) =
        upload(token, existing, name, text.toByteArray(Charsets.UTF_8), "application/json")

    // تتبع modifiedTime لكل ملف على درايف: ماننزّلش ملف ما اتغيّرش (بيقلل الطلبات جدًا في كل دورة)
    private val syncStateFile by lazy { File(store.dir, "sync-state.json") }
    private val seen: MutableMap<String, String> by lazy {
        try { Json.parseToJsonElement(syncStateFile.readText()).jsonObject.entries.associateTo(HashMap()) { it.key to it.value.jsonPrimitive.content } }
        catch (_: Throwable) { HashMap() }
    }
    private fun saveSeen() { try { syncStateFile.writeText(JsonObject(seen.mapValues { JsonPrimitive(it.value) }).toString()) } catch (_: Throwable) {} }
    private fun deleteRemote(token: String, id: String) { try { api(token, "DELETE", "https://www.googleapis.com/drive/v3/files/$id") } catch (_: Throwable) {} }

    /** ملف اتنزّل قبل كده وماتغيّرش من ساعتها؟ (نسجّل modifiedTime بعد المعالجة الناجحة بس) */
    private fun unchanged(f: Remote): Boolean = seen[f.id] == f.modified
    private val countMiss = HashMap<String, Int>()   // أوراق جرد غايبة من درايف: عدّاد دورات الغياب (مسح من الموبايل)

    /**
     * مزامنة الطلبات: اللي أحدث (rev أكبر) بيكسب. اللي جاي من الموبايل بيتقرأ ويتطبق على المخزون
     * وبنكتب له rev+1 و appliedQty اللي طبقناه؛ واللي عندنا أحدث بيترفع. مفيش حذف خالص.
     * الملفات اللي modifiedTime بتاعها ماتغيّرش من آخر دورة مابتتنزّلش تاني.
     */
    @Synchronized fun syncOrders(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        poBusy = true
        return try {
            val token = accessToken()
            val files = listPo(token)
            val remote = HashMap<String, Remote>()
            for (f in files) remote[PoMap.uuidOf(f.name)] = f
            // 1) اللي جاي من الموبايل
            for ((uuid, f) in remote) {
                if (uuid.isBlank()) continue
                // ملف ماتغيّرش من آخر دورة وعندنا نسخة محلية منه: ماننزّلوش تاني
                val known = store.orderByUuid(uuid) != null
                if (known && unchanged(f)) continue
                val root = try { Json.parseToJsonElement(downloadText(token, f.id)).jsonObject } catch (_: Throwable) { continue }
                val ver = root["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                if (ver > 1) continue                     // نسخة أحدث من اللي فاهمها: منلمسهاش
                val incoming = PoMap.fromJson(root, store.db.items, store.db.suppliers) ?: continue
                val local = store.orderByUuid(uuid)
                if (local == null) { store.importOrder(incoming); seen[f.id] = f.modified; continue }
                if (incoming.rev > local.rev) {
                    store.importOrder(incoming)
                    val now = store.orderByUuid(uuid) ?: continue
                    uploadJson(token, f, f.name, PoMap.toJson(now.copy(rev = now.rev + 1), store.db.items, root).toString())
                    store.setOrderRev(uuid, now.rev + 1)
                } else if (local.rev > incoming.rev) {
                    uploadJson(token, f, f.name, PoMap.toJson(local, store.db.items, root).toString())
                }
                seen[f.id] = f.modified
            }
            saveSeen()
            // 2) طلبات عملناها هنا ولسه ملهاش ملف على درايف
            for (o in store.db.orders.filter { it.uuid.isNotBlank() && !remote.containsKey(it.uuid) }) {
                uploadJson(token, null, PoMap.fileName(o.uuid), PoMap.toJson(o, store.db.items, null).toString())
            }
            lastPo = nowStamp(); lastPoError = ""; poDirty = false
            null
        } catch (t: Throwable) {
            val m = friendly(t)
            lastPoError = m
            m
        } finally { poBusy = false }
    }


    // ---------- جرد الموبايل ----------
    @Volatile var lastCountError: String = ""

    /**
     * مزامنة ملفات الجرد: الجديد من الموبايل (pending) بيتسجل عندنا ويستنى مراجعة المدير،
     * واللي المدير راجعه (applied/dismissed بـ rev أعلى) بيترفع تاني عشان الموبايل يشوف النتيجة.
     * الملفات المتقفولة (applied/discarded) الأقدم من 30 يوم بتتمسح من درايف، واللي ماتغيّرش مابيتنزّلش تاني.
     */
    @Synchronized fun syncCounts(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        return try {
            val token = accessToken()
            val files = listPo(token, CountMap.PREFIX)
            val remote = HashMap<String, Remote>()
            for (f in files) remote[CountMap.uuidOf(f.name)] = f
            val cutoff = java.time.LocalDateTime.now().minusDays(30).toString()
            for ((uuid, f) in remote) {
                if (uuid.isBlank()) continue
                // ورقة اتمسحت من السجل عندنا: نرمي ملفها من درايف ونكمل
                if (uuid in store.db.deletedCounts) { deleteRemote(token, f.id); seen.remove(f.id); continue }
                val local = store.db.mobileCounts.firstOrNull { it.uuid == uuid }
                // ملف متقفول عندنا وقديم: نمسحه من درايف (النتيجة محفوظة عندنا وعلى الموبايل بـ rev الأعلى)
                if (local != null && local.status != "submitted" && local.reviewedAt.isNotBlank() && local.reviewedAt < cutoff) {
                    deleteRemote(token, f.id); seen.remove(f.id); continue
                }
                if (local != null && unchanged(f)) continue
                val root = try { Json.parseToJsonElement(downloadText(token, f.id)).jsonObject } catch (_: Throwable) { continue }
                val ver = root["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                if (ver > 1) continue
                val incoming = CountMap.fromJson(root) ?: continue
                if (local == null) {
                    // الجرد الجديد من الموبايل بيتكتب submitted (لينك سبيك) — pending محطوط لأي كلاينت قديم
                    if (incoming.status == "submitted" || incoming.status == "pending") store.importMobileCount(incoming.copy(status = "submitted"))
                } else if (local.rev > incoming.rev) {
                    uploadJson(token, f, f.name, CountMap.toJson(local, root).toString())
                }
                seen[f.id] = f.modified
            }
            // ورقة اتمسحت من الموبايل (الملف غايب من درايف دورتين ورا بعض): نسقطها من السجل — إلا لو إحنا اللي رميناها بالتنضيف التلقائي (الأقدم من 25 يوم)
            val missCut = java.time.LocalDateTime.now().minusDays(25).toString()
            for (c in store.db.mobileCounts) {
                if (remote.containsKey(c.uuid)) { countMiss.remove(c.uuid); continue }
                if (c.reviewedAt.isNotBlank() && c.reviewedAt < missCut) { countMiss.remove(c.uuid); continue }
                val n = (countMiss[c.uuid] ?: 0) + 1
                if (n >= 2) { store.deleteMobileCount(c.uuid); countMiss.remove(c.uuid) } else countMiss[c.uuid] = n
            }
            saveSeen()
            // طلبات اعتماد الجرد الجاية من الموبايل: نطبق على المخزون (idempotent)، نرجّع ملف الجرد بحالة applied، ونمسح ملف الطلب
            for (f in listPo(token, CountMap.APPLY_PREFIX)) {
                try {
                    val root = try { Json.parseToJsonElement(downloadText(token, f.id)).jsonObject } catch (_: Throwable) { continue }
                    val ver = root["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                    if (ver > 1) continue
                    val countId = (root["countId"]?.jsonPrimitive?.contentOrNull ?: "").ifBlank { CountMap.uuidOfApply(f.name) }
                    if (countId.isBlank()) { deleteRemote(token, f.id); continue }
                    val appliedBy = root["appliedBy"]?.jsonPrimitive?.contentOrNull ?: ""
                    val apply = CountMap.applyMapOf(root)
                    val local = store.db.mobileCounts.firstOrNull { it.uuid == countId }
                    when {
                        // الجرد اتمسح من السجل: الطلب ملوش لازمة، نمسحه. (الجرد اللي لسه ماوصلناش بنسيب طلبه للدورة الجاية)
                        local == null -> { if (countId in store.db.deletedCounts) deleteRemote(token, f.id) }
                        // اتقفل قبل كده (اتطبق أو اتجاهل): مفيش تاني مرة، نمسح الطلب
                        local.status != "submitted" -> deleteRemote(token, f.id)
                        apply.isEmpty() -> deleteRemote(token, f.id)
                        else -> {
                            store.applyMobileCount(countId, null, apply, byName = appliedBy, rejected = CountMap.rejectedOf(root))
                            val after = store.db.mobileCounts.firstOrNull { it.uuid == countId }
                            if (after != null && after.status == "applied") {
                                uploadJson(token, remote[countId], CountMap.fileName(countId), CountMap.toJson(after, null).toString())
                                deleteRemote(token, f.id)
                            }
                        }
                    }
                } catch (_: Throwable) {}
            }
            saveSeen()
            store.countsDirty = false
            lastCountError = ""
            null
        } catch (t: Throwable) {
            val m = friendly(t)
            lastCountError = m
            m
        }
    }

    /** مسح ورقة جرد: بيشيلها من السجل المحلي ويرمي ملفها (وأي طلب اعتماد مرتبط بيها) من درايف */
    @Synchronized fun deleteCount(uuid: String): String? {
        store.deleteMobileCount(uuid)
        if (!signedIn || !hasClient) return null
        return try {
            val token = accessToken()
            listPo(token, CountMap.PREFIX).firstOrNull { CountMap.uuidOf(it.name) == uuid }?.let { deleteRemote(token, it.id); seen.remove(it.id) }
            listPo(token, CountMap.APPLY_PREFIX).filter { CountMap.uuidOfApply(it.name) == uuid }.forEach { deleteRemote(token, it.id) }
            saveSeen()
            null
        } catch (t: Throwable) { friendly(t) }
    }

    /** مزامنة طلبات الأصناف الجديدة من الموبايل: pending بيتستورد، وقرارات المدير (approved/dismissed) بترجع لنفس الملف.
     *  الملفات المتقفولة الأقدم من 30 يوم بتتمسح من درايف، واللي ماتغيّرش مابيتنزّلش تاني. */
    @Synchronized fun syncNewItems(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        return try {
            store.convertPendingDrafts()
            val token = accessToken()
            val cutoff = java.time.LocalDateTime.now().minusDays(30).toString()
            for (f in listPo(token, NewItemMap.PREFIX)) {
                val uuid = NewItemMap.uuidOf(f.name)
                if (uuid.isBlank()) continue
                val local = store.db.newItemDrafts.firstOrNull { it.uuid == uuid }
                if (local != null && local.status != "pending" && local.decidedAt.isNotBlank() && local.decidedAt < cutoff) {
                    deleteRemote(token, f.id); seen.remove(f.id); continue
                }
                if (local != null && unchanged(f)) continue
                val root = try { Json.parseToJsonElement(downloadText(token, f.id)).jsonObject } catch (_: Throwable) { continue }
                val ver = root["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                if (ver > 1) continue
                val incoming = NewItemMap.fromJson(root) ?: continue
                if (local == null) {
                    if (incoming.status == "pending") store.importNewItemDraft(incoming)
                } else if (local.status != "pending" && incoming.status == "pending") {
                    uploadJson(token, f, f.name, NewItemMap.toJson(local, root).toString())
                }
                seen[f.id] = f.modified
            }
            saveSeen()
            store.newItemsDirty = false
            null
        } catch (t: Throwable) { friendly(t) }
    }

    @Volatile var lastNewSupplierError: String = ""
    @Volatile var lastNewSupplierSync: String = ""
    /** طلبات مورد جديد من الموبايل (casherk-newsupplier-<uuid>.json): بتتستورد مرة واحدة، وبعدها ويندوز بيكتب status=added + supplierId في نفس الملف. */
    @Volatile var lastCmdError: String = ""
    /** أوامر الأندرويد (cmd.v1): casherk-cmd-*.json — تحقق HMAC/replay، تنفيذ، رد casherk-reply-*.json، ومسح الأمر */
    @Synchronized fun syncCmds(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        return try {
            val token = accessToken()
            for (f in listPo(token, CmdMap.PREFIX)) {
                try {
                    if (unchanged(f)) continue
                    val root = CmdMap.parse(downloadText(token, f.id))
                    if (root == null) { deleteRemote(token, f.id); seen[f.id] = f.modified; continue }
                    val cmdId = (root["cmdId"] as? JsonPrimitive)?.contentOrNull?.ifBlank { null } ?: f.name.removePrefix(CmdMap.PREFIX).removeSuffix(".json")
                    val type = (root["type"] as? JsonPrimitive)?.contentOrNull ?: ""
                    val by = (root["by"] as? JsonPrimitive)?.contentOrNull ?: ""
                    val err = CmdMap.verify(root, store.db.settings.pairKey, store.db.processedCmds.keys)
                    val res = err ?: store.applyCmd(cmdId, type, CmdMap.bodyOf(root), by)
                    val status = if (res == "applied") "applied" else "rejected"
                    val reason = if (res == "applied") "" else res.removePrefix("rejected: ")
                    val rName = "${CmdMap.REPLY_PREFIX}$cmdId.json"
                    val rExisting = listPo(token, CmdMap.REPLY_PREFIX).firstOrNull { it.name == rName }
                    uploadJson(token, rExisting, rName, CmdMap.reply(root, status, reason, store.db.settings.pairKey).toString())
                    deleteRemote(token, f.id); seen[f.id] = f.modified
                } catch (_: Throwable) {}
            }
            saveSeen(); lastCmdError = ""; null
        } catch (t: Throwable) { lastCmdError = friendly(t); lastCmdError }
    }

    /** نبضة ويندوز للموبايل: casherk-heartbeat.json (نسخة + قدرات مدعومة) كل دورة مزامنة */
    @Synchronized fun syncHeartbeat(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        return try {
            val token = accessToken()
            val existing = listPo(token, "casherk-heartbeat").firstOrNull { it.name == "casherk-heartbeat.json" }
            uploadJson(token, existing, "casherk-heartbeat.json", buildJsonObject {
                put("schemaVersion", "1"); put("ts", java.time.OffsetDateTime.now().toString()); put("version", pos.AppInfo.VERSION)
                put("caps", buildJsonArray {
                    add("scale.v1"); add("units.v1")
                    if (store.showsWarehouse) add("warehouse")
                    if (store.db.settings.pairKey.isNotBlank()) add("cmd.v1")
                })
            }.toString())
            null
        } catch (t: Throwable) { friendly(t) }
    }

    @Synchronized fun syncNewSuppliers(): String? {
        if (!signedIn || !hasClient) return "مش مربوط بجوجل"
        return try {
            val token = accessToken()
            val cutoff = java.time.LocalDateTime.now().minusDays(30).toString()
            var changed = false
            for (f in listPo(token, "casherk-newsupplier-")) {
                if (unchanged(f)) continue
                val root = try { Json.parseToJsonElement(downloadText(token, f.id)).jsonObject } catch (_: Throwable) { continue }
                val ver = root["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                if (ver > 1) continue
                fun str(k: String) = root[k]?.let { if (it is JsonPrimitive) it.contentOrNull else null } ?: ""
                val uuid = str("id").ifBlank { f.name.removePrefix("casherk-newsupplier-").removeSuffix(".json") }
                val st = str("status")
                if (st == "added") {
                    if (str("decidedAt").let { it.isNotBlank() && it < cutoff }) { deleteRemote(token, f.id); seen.remove(f.id); continue }
                    seen[f.id] = f.modified; continue
                }
                val sid = store.importNewSupplier(uuid, str("name"), str("phone"), str("note")) ?: continue
                val m = LinkedHashMap<String, JsonElement>(); root.forEach { (k, v) -> m[k] = v }
                m["status"] = JsonPrimitive("added"); m["decidedAt"] = JsonPrimitive(nowStamp()); m["supplierId"] = JsonPrimitive(sid)
                uploadJson(token, f, f.name, JsonObject(m).toString())
                seen[f.id] = f.modified
                changed = true
            }
            saveSeen()
            lastNewSupplierSync = nowStamp(); lastNewSupplierError = ""
            if (changed) publishSummaryNow()
            null
        } catch (t: Throwable) { lastNewSupplierError = friendly(t); lastNewSupplierError }
    }

    // ---------- تلقائي ----------
    private var started = false
    /**
     * thread خلفي: طلبات التوريد بتتزامن كل دقيقة (لو فيه تغيير أو كل دقيقتين كفحص)،
     * والنسخة الاحتياطية كل دقيقتين لو فيه تغيير. أوفلاين بيحاول تاني لوحده.
     */
    fun startAuto() {
        if (started) return
        started = true
        // أي حفظ (بيع، طلب توريد، جرد...) بيطلب مزامنة سريعة: الطلبات + الملخص بيطلعوا خلال ثواني للموبايل
        store.onSaved = { dirty = true; poDirty = true; fastWanted = true }
        Thread {
            var tick = 0
            while (true) {
                try { Thread.sleep(60_000) } catch (_: InterruptedException) { return@Thread }
                tick++
                // نبضة محلية كل دقيقة: ملف صغير مستقل، بيدي «آخر حركة محفوظة» لو البرنامج اتقفل فجأة
                try { store.writeHeartbeat() } catch (_: Throwable) {}
                try {
                    if (signedIn && hasClient && (poDirty || tick % 2 == 0)) syncOrders()
                } catch (_: Throwable) {}
                try {
                    if (signedIn && hasClient && (store.countsDirty || tick % 2 == 0)) syncCounts()
                } catch (_: Throwable) {}
                try {
                    if (signedIn && hasClient && (store.newItemsDirty || tick % 2 == 0)) syncNewItems()
                } catch (_: Throwable) {}
                try {
                    if (signedIn && hasClient && tick % 2 == 0) syncNewSuppliers()
                } catch (_: Throwable) {}
                try {
                    if (signedIn && hasClient && store.db.settings.pairKey.isNotBlank()) syncCmds()
                } catch (_: Throwable) {}
                try {
                    if (signedIn && hasClient && tick % 2 == 0) syncHeartbeat()
                } catch (_: Throwable) {}
                try {
                    if (dirty && signedIn && hasClient && tick % 2 == 0) backupNow()
                } catch (_: Throwable) {}
            }
        }.also { it.isDaemon = true; it.name = "casherk-backup" }.start()
        // مزامنة سريعة كل 10 ثواني لو فيه تغيير: طلبات التوريد + ملخص الموبايل (النسخة الكاملة تفضل كل دقيقتين)
        Thread {
            while (true) {
                try { Thread.sleep(10_000) } catch (_: InterruptedException) { return@Thread }
                if (!signedIn || !hasClient) continue
                // الأصناف والموردين الجداد من الموبايل بتتفحص كل 10 ثواني دايمًا (اضافة فورية)
                try { syncNewItems() } catch (_: Throwable) {}
                try { syncNewSuppliers() } catch (_: Throwable) {}
                if (!fastWanted) continue
                fastWanted = false
                try { syncOrders() } catch (_: Throwable) {}
                try { syncCounts() } catch (_: Throwable) {}
                try { publishSummaryNow() } catch (_: Throwable) {}
            }
        }.also { it.isDaemon = true; it.name = "casherk-fast-sync" }.start()
    }

    @Volatile private var fastWanted = false
}
