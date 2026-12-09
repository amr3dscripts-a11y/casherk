package pos

import kotlin.test.Test
import kotlin.test.assertTrue
import pos.data.Store
import pos.licence.LicPhase
import pos.licence.Licence
import java.nio.file.Files

/**
 * بوابة ضد «النجاح الكاذب»: أي عملية بتعدّل بيانات المحل وترجّع String?
 * لازم تسأل writeBlockReason() الأول، وإلا هتقول «تمت» وهي مش كاتبة حاجة.
 */
class MutationGuardTest {

    @Test fun everyStringMutationIsGuarded() {
        val src = java.io.File("src/main/kotlin/pos/data/Store.kt")
        assertTrue(src.exists(), "ملف Store.kt مش موجود من مكان تشغيل الاختبار")
        val lines = src.readLines()
        val bad = ArrayList<String>()
        var i = 0
        while (i < lines.size) {
            val m = Regex("^    fun ([A-Za-z0-9_]+)\\(").find(lines[i])
            if (m == null) { i++; continue }
            val name = m.groupValues[1]
            var j = i
            var depth = 0
            var bodyStart = -1
            while (j < lines.size) {
                for (c in lines[j]) { if (c == '(') depth++ else if (c == ')') depth-- }
                if (depth <= 0 && lines[j].trimEnd().endsWith("{")) { bodyStart = j; break }
                j++
            }
            if (bodyStart < 0) { i++; continue }
            val sig = lines.subList(i, bodyStart + 1).joinToString("\n")
            var d = 0
            var k = bodyStart
            var started = false
            while (k < lines.size) {
                d += lines[k].count { it == '{' } - lines[k].count { it == '}' }
                if (lines[k].contains('{')) started = true
                if (started && d == 0) break
                k++
            }
            val body = lines.subList(i, minOf(k, lines.size - 1) + 1).joinToString("\n")
            val returnsString = Regex("\\)\\s*:\\s*String\\?\\s*\\{").containsMatchIn(sig)
            val mutates = body.contains("mutate {") || body.contains("mutate{")
            if (returnsString && mutates && !body.contains("writeBlockReason()?.let { return it }")) bad += name
            i = k + 1
        }
        assertTrue(bad.isEmpty(), "عمليات بتعدّل بيانات وممكن تقول «تمت» من غير ما تكتب: " + bad.joinToString("، "))
    }

    @Test fun expiredLicenceRefusesInsteadOfPretending() {
        val dir = Files.createTempDirectory("postest").toFile()
        val st = Store(dir)
        val saved = Licence.phase
        try {
            Licence.phase = LicPhase.READ_ONLY
            val reason = st.writeBlockReason()
            assertTrue(reason != null && reason.contains("الترخيص"), "السبب مش واضح: $reason")
            val before = st.allGroups.size
            val err = st.addGroup("مجموعة اختبار")
            assertTrue(err != null && err.contains("الترخيص"), "الرفض مش بيقول السبب: $err")
            assertTrue(st.allGroups.size == before, "المجموعة اتضافت رغم إن الترخيص منتهي")
        } finally { Licence.phase = saved }
    }
}
