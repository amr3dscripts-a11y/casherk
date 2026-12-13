package pos

import kotlinx.serialization.json.Json
import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * «مش معروف» ≠ «صفر».
 *
 * العيب اللي التست ده بيمسكه: فترة مفتوحة من يوم فات (البرنامج اتقفل قبل الانصراف، ومفيش نبضة قريبة)
 * كانت بتتحسب من وقت الدخول لحد **دلوقتي** — يعني يوم مش محسوم من ٣ أيام كان بيدخل مجموع الأسبوع
 * بمدة ٣ أيام. والصفر في الإكسل كان بيقول «ماشتغلش» على حالة معناها «مش عارف».
 */
class AttendanceUnknownTest {

    private fun store(): Store = Store(Files.createTempDirectory("att-unknown").toFile())
    private fun day(back: Int): String = java.time.LocalDate.now().minusDays(back.toLong()).toString()

    private fun row(date: String, out: String = "", by: String = "منى") =
        Attendance(id = 1, userId = "u1", userName = "منى", date = date, inTs = date + "T09:00", outTs = out, byName = by)

    @Test fun anOpenRowFromAPastDayIsUnknownNotZero() {
        val s = store()
        val past = row(day(3))
        assertTrue(s.attUnknown(past), "صف مفتوح من يوم فات = مش معروف")
        assertNull(s.attMinutesOrNull(past), "ماتخترعش وقت وماتقولش صفر — الاتنين مش حاجة واحدة")
    }

    @Test fun todaysOpenRowStillCountsToNow() {
        val s = store()
        val open = row(day(0))
        assertFalse(s.attUnknown(open), "النهاردة المفتوح معروف — الموظف لسه في الشغل")
        val m = s.attMinutesOrNull(open)
        assertTrue(m != null && m >= 0, "النهاردة المفتوح بيتحسب لحد دلوقتي — رجع: $m")
    }

    @Test fun aClosedRowIsAlwaysKnown() {
        val s = store()
        val closed = row(day(2), out = day(2) + "T17:00")
        assertFalse(s.attUnknown(closed))
        assertEquals(8 * 60, s.attMinutesOrNull(closed), "من ٩ لـ٥ = ٨ ساعات")
    }

    @Test fun anUnresolvedSpanMakesTheDerivedRowUnknown() {
        // صف الملخص المشتق (byName = «تلقائي») ليوم فيه فترة عليها unresolved
        val dir = Files.createTempDirectory("att-unresolved").toFile()
        val d = day(2)
        val db = Db(
            users = listOf(User("u1", "منى", "employee", "1", "employee")),
            attendance = listOf(Attendance(id = 1, userId = "u1", userName = "منى", date = d,
                inTs = d + "T09:00", outTs = "", byName = AUTO_ATT_MARK)),
            attDays = listOf(AttDay(id = 1, userId = "u1", userName = "منى", date = d,
                spans = listOf(AttSpan(inTs = d + "T09:00", closedBy = "غير محسوم", unresolved = true))))
        )
        File(dir, "shop.json").writeText(Json.encodeToString(Db.serializer(), db))
        val s = Store(dir)
        val r = s.db.attendance.first()
        assertTrue(s.attUnknown(r), "ملخص يوم فيه فترة غير محسومة = مش معروف")
        assertNull(s.attMinutesOrNull(r), "مفيش رقم بيتخترع لفترة غير محسومة")
    }

    @Test fun aSpanClosedOnTheHeartbeatIsMarkedEstimated() {
        val dir = Files.createTempDirectory("att-estimated").toFile()
        val d = day(1)
        val db = Db(
            users = listOf(User("u1", "منى", "employee", "1", "employee")),
            attendance = listOf(Attendance(id = 1, userId = "u1", userName = "منى", date = d,
                inTs = d + "T09:00", outTs = d + "T16:58", byName = AUTO_ATT_MARK)),
            attDays = listOf(AttDay(id = 1, userId = "u1", userName = "منى", date = d,
                spans = listOf(AttSpan(inTs = d + "T09:00", outTs = d + "T16:58", closedBy = "نبضة", estimated = true))))
        )
        File(dir, "shop.json").writeText(Json.encodeToString(Db.serializer(), db))
        val s = Store(dir)
        val r = s.db.attendance.first()
        assertFalse(s.attUnknown(r), "الفترة المقفولة على نبضة ليها وقت — معروفة بس مقدّرة")
        assertTrue(s.attEstimated(r), "لازم تتعلّم إنها تقدير مش بصمة حقيقية")
    }
}
