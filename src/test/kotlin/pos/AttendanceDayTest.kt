package pos

import kotlinx.serialization.json.*
import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * يوم الحضور: صف واحد لكل موظف في اليوم، والفترات جواه، والإجمالي = مجموع الفترات بس.
 * الوقت اللي البرنامج كان مقفول فيه مش داخل، والقفل المفاجئ بيتقفل على آخر نبضة أو يبقى «غير محسوم».
 */
class AttendanceDayTest {
    private fun dir(): File = Files.createTempDirectory("attday").toFile()
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // ad1) فتح وقفل طبيعي كذا مرة = صف يوم واحد وتلات فترات، من غير صفوف بصفر مدة
    @Test fun reopenSameDayAddsSpansNotRows() {
        val d = dir(); val s = Store(d); val m = manager(s)
        s.attAutoIn(m); s.attAutoOut(m)
        s.attAutoIn(m); s.attAutoOut(m)
        s.attAutoIn(m)
        val day = s.attDayOf(m.id) ?: error("مفيش صف يوم")
        assertEquals(1, s.db.attDays.count { it.userId == m.id }, "لازم صف يوم واحد بس")
        assertEquals(3, day.spans.size, "تلات فترات")
        assertTrue(day.open, "آخر فترة مفتوحة")
        assertEquals(0, s.attDayMinutes(day), "كل الفترات لحظية فالإجمالي صفر")
        // من إصلاح الملخص: attendance بقى فيه صف واحد مشتق من الفترات (ده اللي الشاشة بتقراه)
        assertEquals(1, s.db.attendance.count { it.userId == m.id }, "لازم صف ملخص واحد بس، مش صف لكل فترة")
        assertEquals(day.spans.first().inTs, s.db.attendance.last().inTs, "بداية الملخص مش بداية أول فترة")
    }

    // ad2) قفل مفاجئ بنبضة قريبة = الفترة تتقفل على النبضة وبتتعلم estimated
    @Test fun crashClosesOnLastHeartbeatWhenRecent() {
        val d = dir()
        // نبضة محقونة: بعد بداية الفترة بثانية واحدة بالظبط، مش ساعة الجهاز.
        // قبل كده كان `writeHeartbeat()` بياخد الوقت الحقيقي، فلو الفتح والنبضة وقعوا في نفس
        // الثانية كان التست بيروح أحمر عشوائيًا (المقارنة كانت نصية — اتصلحت في Store).
        val s1 = Store(d)
        val m1 = manager(s1)
        s1.attAutoIn(m1)
        val inTs = s1.db.attDays.first { it.userId == m1.id }.spans.last().inTs
        val hbMs = java.time.LocalDateTime.parse(inTs).plusSeconds(1)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        File(d, "att-heartbeat.txt").writeText(hbMs.toString())
        val s2 = Store(d)
        s2.attAutoIn(manager(s2))
        val day = s2.attDayOf("m1") ?: error("مفيش صف يوم")
        assertEquals(2, day.spans.size, "فترة قديمة مقفولة + فترة جديدة مفتوحة")
        val first = day.spans.first()
        assertTrue(first.outTs.isNotBlank(), "الفترة القديمة اتقفلت")
        assertTrue(first.estimated, "اتقفلت على نبضة")
        assertEquals("نبضة", first.closedBy)
        assertTrue(day.spans.last().open, "الفترة الجديدة مفتوحة")
    }

    // ad3) نبضة قديمة (أكتر من ٣ دقايق) = الفترة «غير محسومة»، ومش بنخترع وقت ومش بتتحسب
    @Test fun staleHeartbeatLeavesSpanUnresolved() {
        val d = dir()
        Store(d).let { s -> s.attAutoIn(manager(s)) }
        File(d, "att-heartbeat.txt").writeText((System.currentTimeMillis() - 10 * 60_000L).toString())
        val s2 = Store(d)
        s2.attAutoIn(manager(s2))
        val day = s2.attDayOf("m1") ?: error("مفيش صف يوم")
        val first = day.spans.first()
        assertTrue(first.unresolved, "الفترة القديمة لازم تبقى غير محسومة")
        assertTrue(first.outTs.isBlank(), "مفيش وقت مخترع")
        assertTrue(day.unresolved, "اليوم عليه علامة غير محسوم")
        assertEquals(0, s2.attSpanMinutes(first), "الفترة غير المحسومة مش بتتحسب")
    }

    // ad5) الفترة غير المحسومة مابتقفلش اليوم: فتح تاني = فترة جديدة، وغير المحسومة تفضل معلّمة ومش محسوبة
    @Test fun unresolvedSpanDoesNotCloseTheDay() {
        val d = dir()
        Store(d).let { s -> s.attAutoIn(manager(s)) }
        File(d, "att-heartbeat.txt").writeText((System.currentTimeMillis() - 10 * 60_000L).toString())
        val s2 = Store(d); s2.attAutoIn(manager(s2))
        s2.attAutoOut(manager(s2)); s2.attAutoIn(manager(s2))
        val day = s2.attDayOf("m1") ?: error("مفيش صف يوم")
        assertEquals(3, day.spans.size, "تلات فترات")
        assertTrue(day.spans.first().unresolved, "الأولى لسه غير محسومة")
        assertTrue(day.open, "اليوم مفتوح بفترة جديدة")
        assertEquals(0, s2.attDayMinutes(day), "غير المحسومة مش بتتحسب")
    }

    // ad6) صف قديم مفتوح من يوم تاني مايمنعش حضور النهاردة
    @Test fun oldOpenLegacyRowDoesNotBlockToday() {
        val d = dir(); val s = Store(d); val m = manager(s)
        s.attIn(m, "قديم")
        val f = File(d, "shop.json")
        val js = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val db = js.decodeFromString(Db.serializer(), f.readText())
        f.writeText(js.encodeToString(Db.serializer(), db.copy(attendance = db.attendance.map { it.copy(date = "2020-01-01") })))
        val s2 = Store(d); s2.attAutoIn(manager(s2))
        val day = s2.attDayOf("m1") ?: error("لازم يتفتح صف يوم النهاردة")
        assertTrue(day.open, "فترة النهاردة مفتوحة")
    }

    // ad7) تراجع الساعة: المدة عمرها ما تطلع سالبة
    @Test fun clockRollbackNeverNegative() {
        val d = dir(); val s = Store(d); val m = manager(s)
        s.attAutoIn(m)
        val sp = (s.attDayOf(m.id) ?: error("مفيش يوم")).spans.last()
        assertEquals(0, s.attSpanMinutes(sp.copy(outTs = "2000-01-01T00:00:00")), "مش سالبة")
    }

    // ad4) الصفوف القديمة في attendance[] بتتقرا زي ما هي ومبتتعدلش
    @Test fun legacyRowsAreUntouched() {
        val d = dir(); val s = Store(d); val m = manager(s)
        s.attIn(m, "قديم")
        s.attAutoOut(m)              // قفل الصف القديم المفتوح — السلوك القديم نفسه
        val before = s.db.attendance.toList()
        s.attAutoIn(m); s.attAutoOut(m)
        assertEquals(before, s.db.attendance, "الصفوف القديمة ما اتغيرتش")
        assertEquals(1, s.db.attendance.size)
    }
}
