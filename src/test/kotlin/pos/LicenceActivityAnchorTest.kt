package pos

import pos.data.Attendance
import pos.data.Db
import pos.data.Purchase
import pos.data.Store
import pos.data.WorkOrder
import pos.data.json
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * أنكور التجربة بيتاخد من أقدم أثر حقيقي في بيانات المحل — مش من البيع بس.
 * محل رفع بضاعة ووصّل أوامر شغل واستخدم البرنامج فعلاً تجربته ماتبدأش من الصفر،
 * وأي تاريخ أقدم من أول إصدار (ملف تمبلت أو نسخة تجريبية) بيتجاهل.
 */
class LicenceActivityAnchorTest {

    private fun sec(date: String): Long =
        java.time.LocalDate.parse(date).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()

    private fun storeWith(db: Db): Store {
        val dir = Files.createTempDirectory("lic-act").toFile()
        File(dir, "shop.json").writeText(json.encodeToString(Db.serializer(), db))
        return Store(dir)
    }

    private fun purchase(date: String) =
        Purchase(1, "$date 10:00", date, "shop", "مورد", emptyList(), 1000.0, "cash", "مدير")

    @Test
    fun purchaseAndWorkOrderAndAttendanceAnchorTrial() {
        val db = Db(
            purchases = listOf(purchase("2026-12-05")),
            workOrders = listOf(WorkOrder(createdAt = "2026-12-02 09:00")),
            attendance = listOf(Attendance(id = 1, userId = "u1", userName = "موظف", date = "2026-12-03"))
        )
        assertEquals(sec("2026-12-02"), storeWith(db).earliestActivitySec(),
            "أقدم أثر (أمر شغل) هو اللي يمشي، مش البيع")
    }

    @Test
    fun supplierReturnCountsAsActivity() {
        val db = Db(supplierReturns = listOf(
            pos.data.SupplierReturn(1, "2026-12-04 12:00", "2026-12-04", "s1", "مورد", "shop", emptyList(), "تالف", "cash", 200.0)
        ))
        assertEquals(sec("2026-12-04"), storeWith(db).earliestActivitySec(), "مرتجع المورد مش أثر حقيقي")
    }

    @Test
    fun datesBeforeFirstReleaseAreIgnored() {
        val db = Db(
            purchases = listOf(purchase("2020-05-01")),
            workOrders = listOf(WorkOrder(createdAt = "2019-01-01 08:00")),
            attendance = listOf(Attendance(id = 1, userId = "u1", userName = "موظف", date = "2021-03-03"))
        )
        assertEquals(0L, storeWith(db).earliestActivitySec(),
            "تاريخ تمبلت قديم اتحسب أنكور وحرق تجربة محل جديد")
    }

    @Test
    fun floorDateItselfCounts() {
        val db = Db(purchases = listOf(purchase("2026-11-01")))
        assertEquals(sec("2026-11-01"), storeWith(db).earliestActivitySec(), "أرضية الإصدار نفسها نشاط حقيقي")
    }

    @Test
    fun anchorDoesNotMoveForwardWhenOldDataDisappears() {
        val st = storeWith(Db(purchases = listOf(purchase("2026-12-05"))))
        st.noteLicenceTrialStart(sec("2026-12-05"))
        assertEquals(sec("2026-12-05"), st.db.settings.licenceTrialStart, "الأنكور ماتسجلش")
        // المستخدم مسح البيانات القديمة: مفيش أثر خالص
        val empty = storeWith(Db())
        assertEquals(0L, empty.earliestActivitySec(), "المحل الفاضي المفروض مالوش أنكور")
        empty.noteLicenceTrialStart(0L)
        assertEquals(0L, empty.db.settings.licenceTrialStart, "أنكور صفر اتحسب")
        // وأنكور أحدث مايرجّعش البداية لقدام
        st.noteLicenceTrialStart(sec("2026-12-20"))
        assertEquals(sec("2026-12-05"), st.db.settings.licenceTrialStart, "أنكور أحدث مسح الأقدم")
    }
}
