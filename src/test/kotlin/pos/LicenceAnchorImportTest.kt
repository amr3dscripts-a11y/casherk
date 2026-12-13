package pos

import pos.data.ExcelExport
import pos.data.ExcelImport
import pos.data.Store
import pos.data.User
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * أنكور التجربة بيسافر مع ملف التصدير: تصدير من محل تجربته بدأت قديم، واستيراد في تركيب نضيف
 * لازم يرجّع نفس البداية القديمة — يعني التصدير/الاستيراد مايبدأش ٣٠ يوم جداد.
 */
class LicenceAnchorImportTest {

    private fun storeWithManager(): Store {
        val st = Store(Files.createTempDirectory("lic").toFile())
        st.upsertUser(User("m1", "مدير", "manager", "1234", "manager"))
        return st
    }

    @Test
    fun exportedTrialAnchorWinsOnImport() {
        val oldTrial = java.time.LocalDate.now().minusDays(60).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        val a = storeWithManager()
        a.noteLicenceTrialStart(oldTrial)
        assertEquals(oldTrial, a.db.settings.licenceTrialStart, "الأنكور القديم ماتسجلش في المحل الأول")

        val file = ExcelExport.saveSection(a, "settings", "1234")
        assertNotNull(file, "ملف الإعدادات ماتصدّرش")

        val b = storeWithManager()
        assertTrue(b.db.settings.licenceTrialStart == 0L, "التركيب الجديد المفروض يبدأ من غير أنكور")
        val res = ExcelImport.run(b, "settings", file!!, "1234")
        assertTrue(res.issues.isEmpty(), "الاستيراد رجّع مشاكل: " + res.issues.joinToString { it.text })
        assertEquals(oldTrial, b.db.settings.licenceTrialStart, "الأنكور مارجعش مع الملف — التصدير/الاستيراد بيبدأ تجربة جديدة")
        // والأقدم هو اللي يمشي: أنكور أحدث في المحل مايرجّعش البداية لقدام
        val newer = java.time.LocalDate.now().minusDays(5).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        b.noteLicenceTrialStart(newer)
        assertEquals(oldTrial, b.db.settings.licenceTrialStart, "أنكور أحدث مسح الأقدم")
    }
}
