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
    private const val LATEST_URL = "https://raw.githubusercontent.com/amr3dscripts-a11y/casherk-releases/main/latest.json"
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val json = Json { ignoreUnknownKeys = true }

    data class Latest(val version: Int, val versionText: String, val url: String, val sha256: String, val size: Long, val notes: String)

    /** رقم النسخة الحالية (1.0.X -> X) — للعرض بس؛ المقارنة بقت بالنسخة الكاملة */
    fun currentVersion(): Int = AppInfo.VERSION.substringAfterLast('.').toIntOrNull() ?: 0

    /** النسخة الحالية كاملة زي ما هي مكتوبة (1.0.59) */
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

    /** بيرجع آخر نسخة منشورة، أو null لو مفيش نت أو مفيش نسخة */
    fun fetchLatest(): Latest? = try {
        val req = HttpRequest.newBuilder(URI.create(LATEST_URL)).timeout(Duration.ofSeconds(15)).GET().build()
        val body = http.send(req, HttpResponse.BodyHandlers.ofString(Charsets.UTF_8)).body()
        val o = json.parseToJsonElement(body).jsonObject
        val vt = o.getValue("version").jsonPrimitive.content
        Latest(
            vt.substringAfterLast('.').toIntOrNull() ?: 0,
            vt,
            o.getValue("url").jsonPrimitive.content,
            o.getValue("sha256").jsonPrimitive.content,
            o.getValue("size").jsonPrimitive.content.toLong(),
            o["notes"]?.jsonPrimitive?.content ?: ""
        )
    } catch (_: Throwable) { null }

    /** في نسخة أحدث منشورة؟ null = مقدرناش نتحقق */
    fun check(): Latest? = fetchLatest()?.takeIf { isNewer(it.versionText, currentText()) }

    /** تنزيل ملف التثبيت مع تحقق الحجم والهاش. بيرجع الملف الجاهز أو رسالة الخطأ */
    fun download(latest: Latest, dir: File, onProgress: (Int) -> Unit): Pair<File?, String?> {
        return try {
            dir.mkdirs()
            // اسم ملف مختلف كل محاولة: لو ملف قديم مسكوك (انتي فيروس/محاولة شغالة) التنزيل مابيفشلش
            val f = File(dir, "Casherk-setup-${latest.version}-${System.currentTimeMillis()}.exe")
            val req = HttpRequest.newBuilder(URI.create(latest.url)).timeout(Duration.ofMinutes(10)).GET().build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream())
            if (resp.statusCode() != 200) return null to "التنزيل فشل (${resp.statusCode()})"
            val sha = MessageDigest.getInstance("SHA-256")
            var total = 0L
            f.outputStream().use { out ->
                val inp = resp.body(); val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    out.write(buf, 0, n); sha.update(buf, 0, n); total += n
                    if (latest.size > 0) onProgress(((total * 100) / latest.size).toInt().coerceIn(0, 99))
                }
            }
            if (latest.size > 0 && total != latest.size) { f.delete(); return null to "التنزيل ناقص، جرّب تاني" }
            val hex = sha.digest().joinToString("") { "%02x".format(it) }
            if (latest.sha256.isNotBlank() && !hex.equals(latest.sha256, ignoreCase = true)) { f.delete(); return null to "الملف وصل بايظ، جرّب تاني" }
            f to null
        } catch (t: Throwable) { null to "التنزيل فشل: " + (t.message ?: t.javaClass.simpleName) }
    }

    /** تثبيت صامت تمامًا وإعادة تشغيل تلقائية: المثبّت بيشتغل من غير أي نافذة (VERYSILENT)، والبرنامج بيفتح تاني بعدها بنفسه */
    fun installAndExit(installer: File) {
        try {
            val appExe = ProcessHandle.current().info().command().orElse((System.getenv("LOCALAPPDATA") ?: "") + "\\Casherk\\Casherk.exe")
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
                    "if exist \"$local\\Casherk\\Casherk.exe\" (start \"\" \"$local\\Casherk\\Casherk.exe\") else (start \"\" \"$appExe\")\r\n" +
                    "echo relaunched >> \"${log.absolutePath}\"\r\n" +
                    "del \"%~f0\"\r\n"
            )
            ProcessBuilder("cmd", "/c", "start", "\"\"", "/min", "cmd", "/c", bat.absolutePath).directory(installer.parentFile).start()
        } catch (_: Throwable) { return }
        kotlin.system.exitProcess(0)
    }

    /** تنظيف بقايا التنزيلات المؤقتة — بتتنادى عند تشغيل البرنامج */
    fun cleanupTemp() {
        try { File(System.getenv("TEMP") ?: return, "casherk-update").deleteRecursively() } catch (_: Throwable) {}
    }

    fun tempDir(): File = File(System.getenv("TEMP") ?: ".", "casherk-update")
}
