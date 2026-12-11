package pos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * اللي بيتكتب على الشاشة: بناء تطوير محلي مايظهرش كأنه نسخة مسلَّمة.
 * الرقم المسلَّم بييجي من الـ CI بس، والهارنس المحلي اللي كان بيختم 1.1.39 على كود مش هو ده كان دليل كاذب.
 */
class VersionLabelTest {
    @Test fun aDevStampIsNotShownAsAReleaseNumber() {
        val dev = listOf("0.0.0-LOCAL", "0.0.0-dev")
        dev.forEach { v ->
            assertEquals("نسخة تطوير", labelFor(v), "البناء التطويري «$v» لازم يظهر «نسخة تطوير»")
        }
    }

    @Test fun aReleaseNumberShowsAsIs() {
        listOf("1.1.70", "1.1.71", "1.0.81").forEach { v ->
            assertEquals(v, labelFor(v), "رقم النسخة المسلَّم لازم يظهر زي ما هو")
        }
    }

    @Test fun theScreenUsesTheLabelNotTheRawStamp() {
        // الحارس اللي بيمنع رجوع الغلطة: اللي على الشاشة هو VERSION_LABEL مش VERSION
        assertTrue(AppInfo.VERSION_LABEL.isNotBlank())
        if (AppInfo.VERSION.startsWith("0.0.0")) assertEquals("نسخة تطوير", AppInfo.VERSION_LABEL)
        else assertEquals(AppInfo.VERSION, AppInfo.VERSION_LABEL)
    }

    private fun labelFor(v: String): String = if (v.startsWith("0.0.0")) "نسخة تطوير" else v
}
