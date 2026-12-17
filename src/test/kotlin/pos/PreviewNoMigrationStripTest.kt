package pos

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * رسالة «اترقّت بيانات المحل من إصدار … لإصدار …» تقنية وبتاكل مساحة فوق شريط المعاينة،
 * وظهرت في نسخة معاينة بأرقام بتناقض اللي قدامها (٠ صنف والمحل فيه ١٢).
 * التست ده بيمنع رجوعها: لازم تبقى مربوطة بشرط مش نسخة معاينة.
 */
class PreviewNoMigrationStripTest {
    @Test fun theMigrationNoteIsHiddenInThePreviewBuild() {
        val src = SrcFiles.read("src/main/kotlin/pos/ui/App.kt")
        val line = src.lines().firstOrNull { it.contains("store.migrationNote.isNotEmpty()") }
        assertTrue(line != null, "سطر رسالة الترقية مش موجود — اتأكد من الشاشة")
        assertTrue(line!!.contains("BuildFlags.PREVIEW"),
            "رسالة الترقية لازم تكون مربوطة بـ !BuildFlags.PREVIEW عشان ماتظهرش في المعاينة: $line")
    }
}
