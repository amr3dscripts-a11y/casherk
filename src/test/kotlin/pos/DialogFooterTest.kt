package pos

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * قاعدة واحدة لكل الدايلوجات: **الزرار الأساسي مثبت بره منطقة السكرول**.
 *
 * العيب اللي التست ده بيمنعه: دايلوج بيمرر `confirmButton = {}` ويحط زراره الأساسي جوه المحتوى.
 * على ٩٠٠×٦٠٠ المحتوى بيتقص، فالزرار بيقع تحت الشاشة — اللي حصل في دايلوج بيع البار
 * («تحصيل كاش») وفي «احجز الجهاز» و«جهّز الجلسة» و«وصل — افتح الفاتورة» و«سجّل الجهاز»
 * و«احفظ وابعت للمطبخ».
 *
 * الدايلوجات اللي مالهاش زرار أساسي (اختيار مقاس، اختيار مورد، اختيار محطة) بتبني أزرارها
 * من `GhostBtn` وهي نفسها الاختيار — مسموحة، ومفيش `PrimaryBtn` جواها.
 */
class DialogFooterTest {

    private fun uiFiles(): List<File> = SrcFiles.root().resolve("src/main/kotlin/pos/ui").listFiles()
        ?.filter { it.name.endsWith(".kt") } ?: emptyList()

    /** كل نداء WideAlertDialog في الملف بجسمه الكامل (بمطابقة الأقواس) */
    private fun calls(src: String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        var from = 0
        while (true) {
            val i = src.indexOf("WideAlertDialog(", from)
            if (i < 0) break
            val open = i + "WideAlertDialog".length
            var depth = 0
            var j = open
            while (j < src.length) {
                when (src[j]) {
                    '(' -> depth++
                    ')' -> { depth--; if (depth == 0) break }
                }
                j++
            }
            out += src.substring(0, i).count { it == '\n' } + 1 to src.substring(open, j + 1)
            from = j + 1
        }
        return out
    }

    @Test fun noPrimaryButtonHidesInsideTheScrollingContent() {
        val bad = ArrayList<String>()
        for (f in uiFiles()) {
            for ((line, block) in calls(f.readText())) {
                val emptyFooter = block.contains("confirmButton = {}") || block.contains("confirmButton = { }")
                if (emptyFooter && block.contains("PrimaryBtn(")) bad += "${f.name}:$line"
            }
        }
        assertTrue(bad.isEmpty(), "دايلوجات فيها زرار أساسي جوه المحتوى اللي بيسكرول: " + bad.joinToString("، "))
    }

    @Test fun thePriorityDialogsKeepTheirButtonInTheFooter() {
        // الأربعة اللي الوالد طلبهم بالأولوية، بالاسم — لو رجعوا جوه المحتوى التست يمسكهم
        val checks = listOf(
            "HallScreen.kt" to "وصل — افتح الفاتورة",
            "PlayStationScreen.kt" to "جهّز الجلسة",
            "PlayStationScreen.kt" to "احجز الجهاز",
            "PlayStationScreen.kt" to "تحصيل كاش",
            "RepairsScreen.kt" to "سجّل الجهاز",
            "RestaurantUi.kt" to "احفظ وابعت للمطبخ"
        )
        for ((file, label) in checks) {
            val src = File(SrcFiles.root(), "src/main/kotlin/pos/ui/$file").readText()
            val dialog = calls(src).firstOrNull { it.second.contains(label) }
            assertTrue(dialog != null, "$file: مفيش دايلوج فيه «$label»")
            val block = dialog!!.second
            assertTrue(block.contains("confirmButton = {"), "$file: «$label» مش في فوتر مثبت")
            val textPart = block.substringAfter("text = {", "")
            assertTrue(!textPart.contains(label), "$file: «$label» لسه جوه المحتوى اللي بيسكرول")
        }
    }
}
