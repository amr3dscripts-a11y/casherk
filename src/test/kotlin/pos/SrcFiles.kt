package pos

import java.io.File

/**
 * التستات بتتشغل من مجلد تاني (مش من جذر الشغلة)، فمسار الملفات النسبي بيلاقي نسخة قديمة من الكود.
 * هنا بنطلع من المجلد اللي فيه التستات دي نفسها — الملف ده موجود في الشغلة الحالية بس.
 */
object SrcFiles {
    private fun hasTests(d: File) = File(d, "src/test/kotlin/pos/SrcFiles.kt").exists()

    fun root(): File {
        var d: File? = File(System.getProperty("user.dir")).absoluteFile
        while (d != null) {
            if (hasTests(d)) return d
            d = d.parentFile
        }
        for (c in listOf("/tmp/pos/wtqa")) {
            val f = File(c)
            if (hasTests(f)) return f
        }
        error("مش لاقي جذر المشروع من ${System.getProperty("user.dir")}")
    }

    fun read(rel: String): String = File(root(), rel).readText()
}
