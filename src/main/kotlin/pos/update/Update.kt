package pos.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pos.AppInfo
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration

/**
 * التحديث من جوه البرنامج: بنقرأ latest.json من ريبو الإصدارات العام، ولو في نسخة أحدث
 * بننزّل ملف التثبيت كامل ونشغّله، وهو بيستبدل النسخة القديمة بالكامل (مفيش باتشات ولا ملفات قديمة).
 * ملف التثبيت المؤقت بيتمسح بعد التشغيل وعند كل تشغيل للبرنامج، فحجم البرنامج مابيزيدش.
 */
object Update {
    /**
     * مصادر latest.json بالترتيب: بنجرّب الأول، ولو فشل (نت/404/ملف بايظ) بنجرّب اللي بعده.
     * الرابط القديم بيفضل في القايمة لحد ما نتأكد إن مفيش نسخة متسطبة عند أي حد بتقراه —
     * التغيير في القايمة سطر واحد، والقايمة نفسها هي اللي بتحدد الترتيب.
     */
    private val LATEST_URLS: List<String> = listOf(
        // الجديد (ريبو الإصدارات بعد النقل) — بيتضاف هنا أول ما الريبو يبقى موجود
        "https://raw.githubusercontent.com/amr3dscripts-a11y/casherk-releases/main/latest.json"
    )
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val json = Json { ignoreUnknownKeys = true }

    data class Latest(val version: Int, val versionText: String, val url: String, val sha256: String, val size: Long, val notes: String)

    /** رقم النسخة الحالية (1.0.X -> X) — للعرض بس؛ المقارنة بقت بالنسخة الكاملة */
    fun currentVersion(): Int = AppInfo.VERSION.substringAfterLast('.').toIntOrNull() ?: 0

    /**
     * النسخة الحالية كاملة زي ما هي مكتوبة (1.1.101).
     * المصدر الوحيد للرقم في البرنامج كله: gradle.properties (appVersion) -> BuildVer.V -> AppInfo.VERSION.
     * أي مكان في الواجهة بيعرض نسخة البرنامج لازم يقرأ من هنا (أو من AppInfo.VERSION_LABEL)،
     * وممنوع رقم مكتوب بالإيد في أي شاشة.
     */
    fun currentText(): String = AppInfo.VERSION

    /**
     * مقارنة نسختين رقم برقم (1.1.0 أحدث من 1.0.59، ومش بس آخر رقم).
     * رقم لوحده زي «60» بيتقري على نظام الإصدارات الحالي: 1.0.60.
     */
    fun isNewer(latest: String, current: String): Boolean {
        fun norm(v: String): List<Int> {
            val p = v.trim().split('.').mapNotNull { it.toIntOrNull() }
            if (p.isEmpty()) return listOf(0, 0, 0)
            val full = if (p.size == 1) listOf(1, 0) + p else p
            return full + List((3 - full.size).coerceAtLeast(0)) { 0 }
        }
        val a = norm(latest)
        val b = norm(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * يقرا نص latest.json. بيرجع null لو النص ناقص حقل أو مش JSON — مفيش استثناء بيطلع بره.
     *
     * نص النسخة المنشورة بيتقرا من «versionText» لو موجود، وبعدها «version».
     * السبب: ملف latest.json القديم كان بيحط رقم تشغيل الـCI في «version» (زي 81)، والعميل كان
     * بيعرضه كأنه نسخة البرنامج. الـCI بقى بيكتب النسخة الحقيقية (1.1.101) في «versionText»،
     * وبيسيب «version» رقم صحيح للتوافق مع الأجهزة القديمة اللي لسه بتقارن رقم برقم.
     */
    fun parseLatest(body: String): Latest? = try {
        val o = json.parseToJsonElement(body).jsonObject
        val vt = (o["versionText"] ?: o.getValue("version")).jsonPrimitive.content
        Latest(
            vt.substringAfterLast('.').toIntOrNull() ?: 0,
            vt,
            o.getValue("url").jsonPrimitive.content,
            o.getValue("sha256").jsonPrimitive.content,
            o.getValue("size").jsonPrimitive.content.toLong(),
            o["notes"]?.jsonPrimitive?.content ?: ""
        )
    } catch (_: Throwable) { null }

    /** بيرجع آخر نسخة منشورة من أول مصدر بيرد، أو null لو كل المصادر فشلت */
    fun fetchLatest(): Latest? {
        for (u in LATEST_URLS) {
            val l = try {
                val req = HttpRequest.newBuilder(URI.create(u)).timeout(Duration.ofSeconds(15)).GET().build()
                parseLatest(http.send(req, HttpResponse.BodyHandlers.ofString(Charsets.UTF_8)).body())
            } catch (_: Throwable) { null }
            if (l != null) return l
        }
        return null
    }

    /** المصادر المتاحة للفحص — للعرض في الإعدادات واختبار الترتيب */
    fun sources(): List<String> = LATEST_URLS

    /** في نسخة أحدث منشورة؟ null = مقدرناش نتحقق */
    fun check(): Latest? = fetchLatest()?.takeIf { isNewer(it.versionText, currentText()) }

    /** تقدّم التنزيل: اللي نزل من إجمالي الملف، وهل بيكمّل من ملف قديم */
    data class Progress(val done: Long, val total: Long, val resuming: Boolean)

    private fun partFile(dir: File, latest: Latest) = File(dir, "Casherk-${latest.version}.part")

    /** حجم اللي نزل قبل كده في ملف مؤقت (0 لو مفيش) */
    fun partialBytes(latest: Latest): Long = try {
        partFile(tempDir(), latest).takeIf { it.isFile }?.length() ?: 0L
    } catch (_: Throwable) { 0L }

    /** إلغاء: بيمسح الملف الناقص عشان المحاولة الجاية تبدأ نضيفة */
    fun discardPartial(latest: Latest) {
        try { partFile(tempDir(), latest).delete() } catch (_: Throwable) {}
    }

    private fun sha256Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { inp ->
            val buf = ByteArray(256 * 1024)
            while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * تنزيل قابل للاستكمال: الملف الناقص بيفضل على القرص كـ .part، والمحاولة اللي بعدها بتكمل بـ Range
     * من آخر بايت نزل. لو السيرفر رجّع 200 (مش 206) بنبدأ من الأول عشان الملف مايبوظش.
     * بيعيد المحاولة لوحده مع انتظار قصير، وبيتحقق من sha256 قبل التثبيت.
     * cancelled = true معناها المستخدم ألغى: بنمسح الـ .part وبنرجع.
     */
    fun download(
        latest: Latest,
        dir: File,
        onProgress: (Progress) -> Unit,
        cancelled: () -> Boolean = { false },
        paused: () -> Boolean = { false },
        attempts: Int = 8
    ): Pair<File?, String?> {
        dir.mkdirs()
        val part = partFile(dir, latest)
        var lastErr = ""
        var waitMs = 2000L
        for (attempt in 1..attempts) {
            if (cancelled()) { try { part.delete() } catch (_: Throwable) {}; return null to "اتلغى التنزيل" }
            try {
                var have = if (part.isFile) part.length() else 0L
                if (latest.size > 0 && have > latest.size) { part.delete(); have = 0 }
                if (latest.size > 0 && have == latest.size) {
                    // الملف كامل من محاولة سابقة: بنتحقق منه وبس
                    if (latest.sha256.isBlank() || sha256Of(part).equals(latest.sha256, true)) {
                        val ok = File(dir, "Casherk-setup-${latest.version}-${System.currentTimeMillis()}.exe")
                        if (part.renameTo(ok)) return ok to null else return part to null
                    }
                    part.delete(); have = 0
                }
                val b = HttpRequest.newBuilder(URI.create(latest.url)).timeout(Duration.ofMinutes(30)).GET()
                if (have > 0) b.header("Range", "bytes=$have-")
                val resp = http.send(b.build(), HttpResponse.BodyHandlers.ofInputStream())
                val code = resp.statusCode()
                if (code != 200 && code != 206) { lastErr = "التنزيل فشل (${code})"; throw java.io.IOException("http $code") }
                val append = code == 206 && have > 0
                if (!append) have = 0
                var done = have
                val md = MessageDigest.getInstance("SHA-256")
                // لو بنكمل، بنحسب الهاش للموجود الأول عشان التحقق في الآخر يبقى على الملف كله
                if (append && part.isFile) {
                    part.inputStream().use { inp ->
                        val buf = ByteArray(256 * 1024)
                        while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) }
                    }
                }
                java.io.FileOutputStream(part, append).use { out ->
                    val inp = resp.body(); val buf = ByteArray(256 * 1024)
                    while (true) {
                        if (cancelled()) { inp.close(); throw java.io.IOException("cancelled") }
                        // إيقاف مؤقت: بنقفل الاتصال ونسيب الملف الناقص زي ما هو عشان نكمّل منه
                        if (paused()) { try { inp.close() } catch (_: Throwable) {}; return null to "PAUSED" }
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); md.update(buf, 0, n); done += n
                        onProgress(Progress(done, if (latest.size > 0) latest.size else done, append))
                    }
                }
                if (latest.size > 0 && done != latest.size) { lastErr = "التنزيل ناقص، هيكمّل"; throw java.io.IOException("short") }
                val hex = md.digest().joinToString("") { "%02x".format(it) }
                if (latest.sha256.isNotBlank() && !hex.equals(latest.sha256, ignoreCase = true)) {
                    part.delete()
                    return null to "الملف وصل بايظ — هنزّله من الأول تاني"
                }
                val ok = File(dir, "Casherk-setup-${latest.version}-${System.currentTimeMillis()}.exe")
                if (part.renameTo(ok)) return ok to null
                return part to null
            } catch (t: Throwable) {
                if (paused()) return null to "PAUSED"
                if (cancelled()) { try { part.delete() } catch (_: Throwable) {}; return null to "اتلغى التنزيل" }
                if (lastErr.isBlank()) lastErr = t.message ?: t.javaClass.simpleName
                if (attempt < attempts) { try { Thread.sleep(waitMs) } catch (_: Throwable) {}; waitMs = (waitMs * 2).coerceAtMost(15000) }
            }
        }
        val have = if (part.isFile) part.length() else 0L
        val left = if (latest.size > have) latest.size - have else 0
        return null to ("النت فصل والتنزيل وقف. نزّل ${mb(have)} م.ب، فاضل ${mb(left)} م.ب — هيكمّل من نفس المكان أول ما النت يرجع. ($lastErr)")
    }

    fun mb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f", bytes / 1048576.0)

    /** تثبيت صامت تمامًا وإعادة تشغيل تلقائية: المثبّت بيشتغل من غير أي نافذة (VERYSILENT)، والبرنامج بيفتح تاني بعدها بنفسه */
    fun installAndExit(installer: File) {
        try {
            // بعد التسمية Odycash بقى في مجلد تاني: بنجرب الجديد الأول، وبعده القديم (محل لسه على 1.0.x)، وبعدهم الملف اللي شغال دلوقتي
            val appExe = ProcessHandle.current().info().command().orElse((System.getenv("LOCALAPPDATA") ?: "") + "\\OdyCash\\OdyCash.exe")
            val bat = File(installer.parentFile, "run-update-${installer.nameWithoutExtension}.bat")
            val log = File(installer.parentFile, "update-log.txt")
            val local = System.getenv("LOCALAPPDATA") ?: ""
            // مثبّت jpackage (MSI داخل exe) بيفهم أعلام msiexec مش أعلام Inno
            bat.writeText(
                "@echo off\r\n" +
                    "echo start %date% %time% > \"${log.absolutePath}\"\r\n" +
                    "timeout /t 3 /nobreak >nul\r\n" +
                    "start \"\" /wait \"${installer.absolutePath}\" /qn /norestart\r\n" +
                    "echo installer-exit %errorlevel% >> \"${log.absolutePath}\"\r\n" +
                    "timeout /t 3 /nobreak >nul\r\n" +
                    "if exist \"$local\\Odycash\\Odycash.exe\" (start \"\" \"$local\\Odycash\\Odycash.exe\") else if exist \"$local\\OdyCash\\OdyCash.exe\" (start \"\" \"$local\\OdyCash\\OdyCash.exe\") else if exist \"$local\\Casherk\\Casherk.exe\" (start \"\" \"$local\\Casherk\\Casherk.exe\") else (start \"\" \"$appExe\")\r\n" +
                    "echo relaunched >> \"${log.absolutePath}\"\r\n" +
                    "del \"%~f0\"\r\n"
            )
            ProcessBuilder("cmd", "/c", "start", "\"\"", "/min", "cmd", "/c", bat.absolutePath).directory(installer.parentFile).start()
        } catch (_: Throwable) { return }
        kotlin.system.exitProcess(0)
    }

    /** تنظيف بقايا التنزيلات المؤقتة — بتتنادى عند تشغيل البرنامج */
    fun cleanupTemp() {
        // بنمسح كل حاجة إلا ملفات .part — دي تنزيل ناقص بيكمّل بعد ما البرنامج يتقفل ويفتح
        try {
            val dir = File(System.getenv("TEMP") ?: return, "casherk-update")
            dir.listFiles()?.forEach { f -> if (!f.name.endsWith(".part")) { try { if (f.isDirectory) f.deleteRecursively() else f.delete() } catch (_: Throwable) {} } }
        } catch (_: Throwable) {}
    }

    fun tempDir(): File = File(System.getenv("TEMP") ?: ".", "casherk-update")
}
