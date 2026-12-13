package pos

import pos.data.Attendance
import pos.data.Db
import pos.data.Store
import pos.data.User
import pos.data.json
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * الحضور التلقائي بيتكتب في attDays (الفترات الخام)، والملخص في attendance لازم يتحدّث **مشتق** منه
 * جوه نفس الكتابة. الشاشة والتقارير وتصدير الإكسل بيقروا attendance، والنسخة الأقدم كمان.
 * من غير كده الحضور التلقائي بيبقى كتابة في الفراغ (اللي كان حاصل قبل الإصلاح ده).
 */
class AttendanceSummaryTest {

    private fun store(): Pair<Store, File> {
        val dir = Files.createTempDirectory("att").toFile()
        return Store(dir) to File(dir, "shop.json")
    }

    @Test
    fun autoAttendanceShowsUpInTheSummary() {
        val (st, f) = store()
        val u = User("u1", "أحمد", "manager", "1234", "manager")
        st.upsertUser(u)
        assertEquals(null, st.attAutoIn(u))
        // ١) الحضور التلقائي لازم يبان في attendance (اللي الشاشة والإكسل بيقروا منه)
        val open = st.db.attendance.lastOrNull { it.userId == u.id }
        assertNotNull(open, "الحضور التلقائي مالمسش attendance — الشاشة مش هتشوف حاجة")
        assertEquals(pos.data.today(), open.date)
        assertTrue(open.inTs.isNotBlank(), "مفيش وقت حضور في الملخص")
        assertTrue(open.outTs.isBlank(), "اليوم لسه مفتوح المفروض")

        // ٢) الانصراف التلقائي يقفل نفس الصف
        assertEquals(null, st.attAutoOut(u))
        val closed = st.db.attendance.lastOrNull { it.userId == u.id }
        assertNotNull(closed)
        assertTrue(closed.outTs.isNotBlank(), "الانصراف التلقائي مقفلش الملخص")

        // ٣) وعلى القرص كمان: نفس الملف اللي نسخة أقدم هتقراه
        val onDisk = json.decodeFromString(Db.serializer(), f.readText())
        val row: Attendance? = onDisk.attendance.lastOrNull { it.userId == u.id }
        assertNotNull(row, "الملخص مش مكتوب في shop.json — النسخة الأقدم هتلاقي اليوم فاضي")
        assertTrue(row.inTs.isNotBlank() && row.outTs.isNotBlank(), "صف اليوم على القرص ناقص أوله")
    }

    @Test
    fun summaryFollowsRawSpansNotItsOwnWrites() {
        val (st, _) = store()
        val u = User("u2", "منى", "manager", "1234", "manager")
        st.upsertUser(u)
        st.attAutoIn(u)
        st.attAutoOut(u)
        st.attAutoIn(u)   // دخول تاني في نفس اليوم = فترة جديدة
        val row = st.db.attendance.lastOrNull { it.userId == u.id }!!
        val day = st.attDayOf(u.id)!!
        assertEquals(2, day.spans.size, "الفترتين المفروض متسجلين")
        // الشكل النهائي للملخص: بداية اليوم = أول فترة، ومفتوح لأن آخر فترة لسه مفتوحة
        assertEquals(day.spans.first().inTs, row.inTs, "بداية الملخص مش بداية أول فترة")
        assertEquals("", row.outTs, "فيه فترة مفتوحة فاليوم المفروض يبان مفتوح في الملخص")
        // ولما الفترة التانية تتقفل، الملخص لازم يقفل على نهاية آخر فترة بالظبط
        st.attAutoOut(u)
        val day2 = st.attDayOf(u.id)!!
        val row2 = st.db.attendance.lastOrNull { it.userId == u.id }!!
        assertTrue(day2.spans.all { it.outTs.isNotBlank() }, "الفترتين المفروض مقفولين")
        assertEquals(day2.spans.first().inTs, row2.inTs)
        assertEquals(day2.spans.last().outTs, row2.outTs, "نهاية الملخص مش نهاية آخر فترة")
    }
}
