package pos

import pos.data.Store
import pos.data.dataDirName
import pos.data.today
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * نسخة المعاينة بتزرع محل تجريبي وبتعرض زر «امسح البيانات وابدأ من الأول».
 * لو الاتنين على نفس مجلد المحل الحقيقي، تشغيل المعاينة على جهاز فيه محل حقيقي
 * بيعدّل إعداداته أو يمسحها. التست ده بيقفل الباب ده من ناحيتين:
 * ١) اسم المجلد مختلف، ٢) محل معاينة على نفس الجهاز مايغيّرش ولا بايت في مجلد المحل الحقيقي.
 */
class PreviewDataIsolationTest {
    private fun fingerprint(dir: File): List<String> =
        (dir.listFiles() ?: emptyArray()).sortedBy { it.name }.map { f ->
            f.name + ":" + f.readBytes().joinToString("") { b -> "%02x".format(b) }
        }

    @Test fun thePreviewBuildNeverSharesTheRealShopFolder() {
        assertEquals("MobileShopPOS", dataDirName(preview = false), "مجلد المحل الحقيقي اتغير")
        assertEquals("MobileShopPOS-Preview", dataDirName(preview = true), "المعاينة مش في مجلد خاص")
        assertNotEquals(dataDirName(preview = false), dataDirName(preview = true),
            "المعاينة والمحل الحقيقي على نفس المجلد")
    }

    @Test fun aPreviewShopOnAMachineWithARealShopChangesNothingInTheRealFolder() {
        val base = Files.createTempDirectory("isolation").toFile()
        // محل حقيقي فيه بيانات
        val real = File(base, dataDirName(preview = false)).also { it.mkdirs() }
        File(real, "shop.json").writeText("""{"schemaVersion":3,"settings":{"shopName":"محل حقيقي"},"items":[{"id":"x","name":"صنف"}]}""")
        File(real, "licence.json").writeText("""{"ok":true}""")
        val before = fingerprint(real)
        assertTrue(before.isNotEmpty(), "المحل الحقيقي اتعمل فاضي")

        // محل معاينة جنبه على نفس الجهاز
        val prevDir = File(base, dataDirName(preview = true)).also { it.mkdirs() }
        val prev = Store(prevDir)
        prev.completeSetup("سوبر ماركت النور", "مدير التجربة", "amr", "1111")
        prev.addItem("أرز مصري ١ ك", "بقالة جافة", 38.0, 26.6, today(), 60, 10, "")
        assertTrue(File(prevDir, "shop.json").exists(), "المعاينة كتبت في مجلدها")

        assertEquals(before, fingerprint(real), "تشغيل المعاينة غيّر ملفات المحل الحقيقي")
    }
}
