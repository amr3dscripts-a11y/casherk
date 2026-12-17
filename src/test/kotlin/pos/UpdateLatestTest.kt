package pos

import pos.update.Update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * قراءة latest.json: المصدر بيتجرّب بالترتيب، والنص البايظ مايكسرش البرنامج.
 * الحقل الغائب أو النص غير الصالح = null (مفيش تحديث)، مش استثناء يطلع للشاشة.
 */
class UpdateLatestTest {

    private val good = """{"version":"1.1.9","url":"https://example.com/a.exe","sha256":"ab12","size":12345,"notes":"ملاحظات"}"""

    @Test fun aValidDocumentParses() {
        val l = Update.parseLatest(good)
        assertNotNull(l, "ملف صالح لازم يتقري")
        assertEquals("1.1.9", l.versionText)
        assertEquals(9, l.version)
        assertEquals("https://example.com/a.exe", l.url)
        assertEquals("ab12", l.sha256)
        assertEquals(12345L, l.size)
        assertEquals("ملاحظات", l.notes)
    }

    @Test fun aMissingRequiredFieldIsNullNotAnException() {
        assertNull(Update.parseLatest("""{"version":"1.1.9","url":"x"}"""), "ناقص sha256/size = مش صالح")
        assertNull(Update.parseLatest("مش JSON خالص"))
        assertNull(Update.parseLatest(""))
    }

    @Test fun notesAreOptional() {
        val l = Update.parseLatest("""{"version":"2.0.0","url":"u","sha256":"h","size":1}""")
        assertNotNull(l)
        assertEquals("", l.notes)
        assertEquals(0, l.version) // 2.0.0 -> آخر رقم 0
    }

    @Test fun thereIsAlwaysAtLeastOneSource() {
        assertTrue(Update.sources().isNotEmpty(), "لازم يبقى فيه مصدر واحد على الأقل لـlatest.json")
        assertTrue(Update.sources().all { it.startsWith("https://") }, "كل المصادر https: ${Update.sources()}")
    }

    /** الملف اللي الـCI بيكتبه: النسخة الحقيقية في versionText، ورقم صحيح في version للتوافق */
    @Test fun thePublishedVersionIsTheAppVersionNotABuildCounter() {
        val l = Update.parseLatest("""{"version":101,"versionText":"1.1.101","url":"u","sha256":"h","size":1}""")
        assertNotNull(l)
        assertEquals("1.1.101", l.versionText, "اللي بيتعرض في «آخر نسخة منشورة» لازم يكون نسخة البرنامج مش رقم build")
        assertEquals(101, l.version)
    }

    /** الملف القديم اللي على سيرفر التحديث: version = رقم تشغيل الـCI (81) */
    @Test fun anOldFileWithOnlyABuildCounterStillParses() {
        val l = Update.parseLatest("""{"version":81,"url":"u","sha256":"h","size":1}""")
        assertNotNull(l, "الملف القديم لازم يتقري عشان الأجهزة القديمة ماتقفش عن التحديث")
        assertEquals("81", l.versionText)
        assertFalse(Update.isNewer(l.versionText, "1.1.101"), "رقم build قديم مش نسخة أحدث من اللي عندنا")
    }

    /** الهيدر وكروت «تحديث البرنامج» و«عن البرنامج» كلهم بيقروا نفس المصدر */
    @Test fun theScreenVersionIsTheSameSourceAsTheHeader() {
        assertTrue(Update.currentText().isNotBlank())
        assertEquals(AppInfo.VERSION, Update.currentText(), "رقم النسخة اللي بيتعرض لازم يكون نفس اللي الهيدر بيقراه")
    }
}
