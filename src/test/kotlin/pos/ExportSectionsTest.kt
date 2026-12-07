package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** الأقسام الأربعة اللي كانت ناقصة في التصدير: الجرد، العروض، الحضور، طلبات التوريد */
class ExportSectionsTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("expsections").toFile())

    @Test fun fourSectionsExportToFiles() {
        val s = newStore()
        User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
        listOf("stocktake", "offers", "attendance", "orders").forEach { section ->
            val f = ExcelExport.saveSection(s, section, "1111")
            assertNotNull(f, "قسم $section لازم يطلع ملف")
            assertTrue(f!!.length() > 0, "ملف $section فاضي")
        }
    }

    @Test fun wrongPinWritesNothing() {
        val s = newStore()
        User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
        assertTrue(ExcelExport.saveSection(s, "orders", "9999") == null, "كود غلط = مفيش ملف")
    }
}
