package pos.data

import java.io.File

/**
 * أول تشغيل بعد ما البرنامج بقى Odycash: ننضّف ملفات النسخة القديمة (Casherk) — مجلد البرنامج القديم
 * واختصار Start menu القديم. بيانات المحل نفسها في %APPDATA%\MobileShopPOS ومابنلمسهاش خالص.
 * بيشتغل مرة واحدة بس (علامة في مجلد البيانات)، ولو حصلت أي مشكلة بيكمّل من غير ما يعطّل البرنامج.
 */
object OldInstall {
    fun cleanupOnce() {
        try {
            val marker = File(dataDir(), "renamed-to-odycash.txt")
            if (marker.exists()) return
            val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
            if (!isWin) { marker.writeText("skipped (not windows)\n"); return }
            val local = System.getenv("LOCALAPPDATA").orEmpty()
            val appdata = System.getenv("APPDATA").orEmpty()
            val done = StringBuilder()
            if (local.isNotBlank()) {
                val old = File(local, "Casherk")
                if (old.exists()) { old.deleteRecursively(); done.append("program:$old;") }
            }
            if (appdata.isNotBlank()) {
                val menu = File(appdata, "Microsoft/Windows/Start Menu/Programs")
                listOf("Casherk.lnk", "Casherk").forEach { rel ->
                    val f = File(menu, rel)
                    if (f.exists()) { if (f.isDirectory) f.deleteRecursively() else f.delete(); done.append("menu:$f;") }
                }
            }
            marker.writeText("done " + java.time.LocalDateTime.now() + " " + done + "\n")
        } catch (_: Throwable) { }
    }
}
