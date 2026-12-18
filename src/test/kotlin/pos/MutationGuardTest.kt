package pos

import kotlin.test.Test
import kotlin.test.assertTrue
import pos.data.Store
import pos.licence.LicPhase
import pos.licence.Licence
import java.io.File
import java.nio.file.Files

/**
 * بوابة ضد «النجاح الكاذب»: أي عملية بتعدّل بيانات المحل وترجّع String?
 * لازم تسأل beginWrite() الأول (ترخيص منتهي / ملف مش مقروء)، ولازم ترجّع
 * writeFailed() لو الكتابة نفسها فشلت — مش null. ولو العملية رجّعت null
 * معناها اتكتبت فعلًا، فالواجهة مسموح لها تقول «اتحفظ».
 */
class MutationGuardTest {

    private data class Fn(val name: String, val sig: String, val body: String)

    /** يمشي على دوال Store.kt ويطلع الاسم والتوقيع والجسم */
    private fun functions(src: File): List<Fn> {
        val lines = src.readLines()
        val out = ArrayList<Fn>()
        var i = 0
        while (i < lines.size) {
            val m = Regex("^    (?:private |internal )?fun ([A-Za-z0-9_]+)\\(").find(lines[i]) ?: run { i++; null } ?: continue
            val name = m.groupValues[1]
            var j = i
            var depth = 0
            var bodyStart = -1
            while (j < lines.size) {
                // دالة بتعبير واحد (fun x() = mutate { ... }) مالهاش قوس فتح لوحدها —
                // من غير السطر ده البارسر بياكل الدالة اللي بعدها ويعزوها للدالة دي
                if (j > i && Regex("^    (?:private |internal )?fun ").containsMatchIn(lines[j])) break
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
            out += Fn(name, sig, lines.subList(bodyStart, minOf(k, lines.size - 1) + 1).joinToString("\n"))
            i = k + 1
        }
        return out
    }

    private fun stringMutations(): List<Fn> {
        val src = File("src/main/kotlin/pos/data/Store.kt")
        assertTrue(src.exists(), "ملف Store.kt مش موجود من مكان تشغيل الاختبار")
        return functions(src).filter {
            Regex("\\)\\s*:\\s*String\\?\\s*\\{").containsMatchIn(it.sig) &&
                (it.body.contains("mutate {") || it.body.contains("mutate{"))
        }
    }

    @Test fun everyStringMutationIsGuarded() {
        val bad = stringMutations().filter { !it.body.contains("beginWrite()?.let { return it }") }.map { it.name }
        assertTrue(bad.isEmpty(), "عمليات بتعدّل بيانات وممكن تقول «تمت» من غير ما تسأل الترخيص: " + bad.joinToString("، "))
    }

    @Test fun everyStringMutationReportsFailedSave() {
        val bad = stringMutations().filter { !it.body.contains("writeFailed()") }.map { it.name }
        assertTrue(bad.isEmpty(), "عمليات بترجّع null (يعني «تمت») حتى لو الحفظ على القرص فشل: " + bad.joinToString("، "))
    }

    @Test fun noDiscardedStoreMutationInUi() {
        val ui = File("src/main/kotlin/pos/ui").listFiles()?.filter { it.name.endsWith(".kt") } ?: emptyList()
        val pat = Regex("^\\s*(?:else\\s+)?store\\.(hold|sell)\\s*\\(")
        val bad = ArrayList<String>()
        for (f in ui) f.readLines().forEachIndexed { idx, line ->
            if (pat.containsMatchIn(line)) bad += f.name + ":" + (idx + 1)
        }
        assertTrue(bad.isEmpty(), "نتيجة عملية حفظ اترمت من غير ما الكاشير يشوف السبب: " + bad.joinToString("، "))
    }

    /** عملية تعديل بترجع Unit وبتتنادى كسطر لوحده وبعدها رسالة نجاح: لازم تتأكد من lastWriteError */
    @Test fun unitMutationsWithSuccessToastAreChecked() {
        // Boolean/Unit (أو من غير نوع رجوع) = نتيجتها ممكن تتنسى؛ String? مستثناها لأن اختبار تاني بيغطيها
        val unitMuts = functions(File("src/main/kotlin/pos/data/Store.kt")).filter { f ->
            if (!(f.body.contains("mutate {") || f.body.contains("mutate{"))) return@filter false
            val t = Regex("""\)\s*:\s*([A-Za-z?]+)\s*[{=]""").find(f.sig)?.groupValues?.get(1)
            t == null || t == "Boolean" || t == "Unit"
        }.map { it.name }.toSet()
        val bad = ArrayList<String>()
        File("src/main/kotlin/pos/ui").listFiles()?.filter { it.name.endsWith(".kt") }?.forEach { f ->
            val lines = f.readLines()
            lines.forEachIndexed { i, line ->
                val m = Regex("""store\.([A-Za-z0-9_]+)\(""").find(line) ?: return@forEachIndexed
                if (m.groupValues[1] !in unitMuts) return@forEachIndexed
                val before = line.substringBefore("store.")
                // نتيجتها بتتستخدم كوسيط لدالة تانية (toast(store.x())) = مقروءة، مش مترمية
                if (before.trimEnd().endsWith("(")) return@forEachIndexed
                if (Regex("""(=\s*|if\s*\(|else\s|\?\.|return\s|val\s|var\s|\.let|count|any)""").containsMatchIn(before)) return@forEachIndexed
                val window = lines.subList(i, minOf(i + 3, lines.size)).joinToString(" ")
                if (window.contains("toast(") && !window.contains("lastWriteError") && !window.contains("writeFailed"))
                    bad += f.name + ":" + (i + 1)
            }
        }
        assertTrue(bad.isEmpty(), "عملية تعديل بترجع Unit وبعدها رسالة نجاح من غير ما تتأكد إنها اتكتبت: " + bad.joinToString("، "))
    }

    /** أي دالة بتكتب تحت synchronized(lock) لازم تعدي على بوابة الترخيص، أو تحمل أنكور الترخيص (بداية/استرجاع) */
    @Test fun everyLockedWriteIsGuarded() {
        // noteLicenceGraceStart/clearLicenceGraceStart هم أنكور الترخيص: لازم يشتغلوا والترخيص موقوف،
        // وإلا مسح licence.json كل أسبوع يرجّع السماح من الأول
        // noteLicenceTrialStart: أنكور التجربة — زيه زي أنكور السماح، لازم يشتغل حتى والترخيص موقوف
        // setDisplayPref: تفضيلات العرض (uiScale/darkMode) مش بيانات محل — بتتحفظ والترخيص مقفول،
        // والاستثناء مقفول على الحقلين دول (DisplayPrefsTest بيحرسه).
        val allow = setOf("mutate", "retryLoad", "markLicenceActivated", "noteLicenceGraceStart", "clearLicenceGraceStart", "noteLicenceSeen", "noteLicenceTrialStart", "setDisplayPref")
        val bad = functions(File("src/main/kotlin/pos/data/Store.kt")).filter { f ->
            val writes = f.body.contains("synchronized(lock)") &&
                (Regex("\\bdb = ").containsMatchIn(f.body) || f.body.contains("save("))
            if (!writes || f.name in allow) return@filter false
            !(f.body.contains("writeBlockReason()") || f.body.contains("beginWrite()") || f.body.contains("licenceAnchor("))
        }.map { it.name }
        assertTrue(bad.isEmpty(), "كتابة بتعدي على بوابة الترخيص: " + bad.joinToString("، "))
    }

    /** مسح أنكور السماح مسموح من مكان واحد بس (قبول توكن جديد). أي مكان تاني = تجربة بتتكرر */
    @Test fun onlyAcceptTokenClearsTheGraceAnchor() {
        val lic = File("src/main/kotlin/pos/licence/Licence.kt")
        val lines = lic.readLines()
        var inAccept = false
        var depth = 0
        val inAcceptCalls = ArrayList<Int>()
        lines.forEachIndexed { i, line ->
            if (line.contains("fun acceptToken(")) { inAccept = true; depth = 0 }
            if (inAccept) {
                if (line.contains("shopGraceSink?.invoke(0L)")) inAcceptCalls += i + 1
                depth += line.count { it == '{' } - line.count { it == '}' }
                if (depth <= 0 && line.contains('}')) inAccept = false
            }
        }
        assertTrue(inAcceptCalls.size == 1, "قبول التوكن لازم يمسح الأنكور مرة واحدة: " + inAcceptCalls)
        val others = ArrayList<String>()
        for (d in listOf("data", "ui", "licence")) {
            File("src/main/kotlin/pos/$d").listFiles()?.filter { it.name.endsWith(".kt") }?.forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    if (line.contains("clearLicenceGraceStart(") && !line.contains("fun clearLicenceGraceStart")) {
                        val ok = (f.name == "Licence.kt" && inAcceptCalls.contains(i + 1)) ||
                            (f.name == "App.kt" && line.contains("v <= 0"))
                        if (!ok) others += f.name + ":" + (i + 1)
                    }
                }
            }
        }
        assertTrue(others.isEmpty(), "أنكور السماح بيتمسح من مكان مش مسموح: " + others.joinToString("، "))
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

    /** مسح licence.json والبيانات موجودة مايرجّعش التجربة من الأول: الأنكور في بيانات المحل */
    @Test fun deletingTheLicenceFileCannotRestartTheTrial() {
        val dir = Files.createTempDirectory("postest-lic").toFile()
        val st = Store(dir)
        val old = Licence.phase
        try {
            val eightDaysAgo = System.currentTimeMillis() / 1000 - 8 * 86400L
            st.noteLicenceGraceStart(eightDaysAgo)
            Licence.adoptShopActivation(true, st.db.settings.licenceGraceStart, st.db.settings.licenceSeen,
                { v -> if (v <= 0) st.clearLicenceGraceStart() else st.noteLicenceGraceStart(v) },
                { v -> st.noteLicenceSeen(v) }
            )
            val p = Licence.evaluate(hasData = true)
            assertTrue(p != LicPhase.TRIAL, "رجعت تجربة جديدة بعد مسح ملف الترخيص: $p")
            assertTrue(p == LicPhase.READ_ONLY, "المفروض قراءة فقط بعد أسبوع السماح: $p")
        } finally { Licence.phase = old }
    }

    /** قرص فاضي/مقفول: التعديل لازم يقول السبب، ومفيش «اتحفظ» ولا بيانات على القرص */
    @Test fun failedDiskSaveIsLoud() {
        val dir = Files.createTempDirectory("postest-disk").toFile()
        // مسار الملف المؤقت بقى مجلد: أي كتابة عليه بتفشل زي قرص مليان أو ملف مقفول
        File(dir, "shop.tmp").mkdirs()
        val st = Store(dir)
        val name = "مجموعة فشل الحفظ"
        val err = st.addGroup(name)
        assertTrue(err != null, "الحفظ فشل والعملية رجّعت null (نجاح كاذب)")
        assertTrue(st.saveError.isNotBlank(), "مفيش رسالة فشل ظاهرة للكاشير")
        assertTrue(st.saveFailureKeptPendingChange)
        assertTrue(err!!.contains("الحفظ") || err.contains("القرص"), "الرسالة مش مفهومة للكاشير: $err")
        assertTrue(st.writeFailed() != null, "writeFailed لسه بيقول تمام رغم إن الحفظ فشل")
        assertTrue(!File(dir, "shop.json").exists(), "اتكتب ملف المحل رغم إن الكتابة المفروض تفشل")
        val fresh = Store(dir)
        assertTrue(fresh.allGroups.none { it == name }, "البيانات بانها محفوظة وهي مش محفوظة")
    }
}
