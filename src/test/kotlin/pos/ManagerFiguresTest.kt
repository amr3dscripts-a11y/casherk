package pos

import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipFile
import kotlin.test.*
import pos.data.*
import pos.print.ReportPdf
import pos.ui.shiftRowShowsOpenFloat

class ManagerFiguresTest {
    private val manager = User("m2", "مدير تاني", "manager", "4444", "manager2")
    private val employee = User("e1", "موظف", "employee", "2222", "employee", perms = listOf("reports", "settings"))

    @Test fun reportsPermissionDoesNotGrantManagerFigures() {
        listOf("reports", "shifts", "summary", "day").forEach { assertTrue(TabAccess.allows(employee, it, false), it) }
        assertFalse(employee.maySeeManagerFigures)
        assertTrue(manager.maySeeManagerFigures)
        assertTrue(employee.copy(role = "manager").maySeeManagerFigures)
    }

    private fun shop() = Store(Files.createTempDirectory("manager-figures").toFile()).also { s ->
        s.upsertUser(manager)
        s.upsertUser(employee)
        assertNull(s.startShift(employee, 111.0))
        val item = s.addItem("صنف تجربة", "بقالة", 100.0, 46.0, today(), 4, 0)
        assertTrue(s.sell(listOf(SaleLine(item.id, item.name, 100.0, 1)), employee, null, Pay.CASH, 100.0) > 0)
        assertNotNull(s.closeShift(employee, 194.0))
        s.logException("shift_diff", employee.name, manager.name, 211.0, 194.0, "عد", "وردية #1")
        s.logException("discount", employee.name, manager.name, 100.0, 90.0, "عرض", "فاتورة #1")
    }

    @Test fun dayExportsAreSeparateAndEmployeeStillGetsTheSales() {
        val store = shop()
        val managementCopy = assertNotNull(store.closeDay(manager))
        val original = managementCopy.readText()
        val employeeCopy = assertNotNull(store.closeDay(employee))
        assertNotEquals(managementCopy, employeeCopy)
        assertEquals(original, managementCopy.readText())
        assertTrue(original.contains("الربح التقديري"))
        assertFalse(employeeCopy.readText().contains("الربح التقديري"))
        assertTrue(employeeCopy.readText().contains("إجمالي المبيعات"))
    }

    private fun cells(f: File): String = ZipFile(f).use { zip ->
        zip.entries().asSequence().filter { it.name.endsWith(".xml") }
            .joinToString("\n") { zip.getInputStream(it).bufferedReader().use { r -> r.readText() } }
    }

    @Test fun reportsAndShiftExcelRedactWithoutChangingAccessEvenWithManagerPin() {
        val store = shop()
        val managerReport = cells(assertNotNull(ExcelExport.saveSection(store, "reports", manager.pin, manager)))
        val employeeReport = cells(assertNotNull(ExcelExport.saveSection(store, "reports", manager.pin, employee)))
        for (label in listOf("مجمل الربح", "صافي الربح", "تكلفة البضاعة المباعة", "فروقات الورديات")) {
            assertTrue(label in managerReport, label)
            assertFalse(label in employeeReport, label)
        }
        assertContains(employeeReport, "صافي المبيعات")
        val managerShift = cells(assertNotNull(ExcelExport.saveSection(store, "shifts", manager.pin, manager)))
        val employeeShift = cells(assertNotNull(ExcelExport.saveSection(store, "shifts", manager.pin, employee)))
        for (label in listOf("المتوقع", "المعدود", "فرق الافتتاح")) {
            assertContains(managerShift, label)
            assertFalse(label in employeeShift, label)
        }
        assertContains(employeeShift, "مبيعات كاش")
    }

    @Test fun employeePdfPixelsDoNotDependOnProfitsOrDrawerComparison() {
        val store = shop()
        val r = store.reportFor(LocalDate.now(), LocalDate.now())
        val altered = r.copy(cogs = 456.78, gross = -345.67, netProfit = -123.45, wasteTotal = 987.65,
            shifts = r.shifts.map { it.copy(expected = 876.54, counted = 765.43, variance = -111.11) }, shiftVariance = -111.11)
        fun pixels(report: Report, viewer: User) = ReportPdf.render(report, "تجربة", false, viewer).map {
            it.getRGB(0, 0, it.width, it.height, null, 0, it.width).contentHashCode()
        }
        assertEquals(pixels(r, employee), pixels(altered, employee))
        assertNotEquals(pixels(r, manager), pixels(altered, manager))
        assertNotEquals(ReportPdf.save(r, "تجربة", false, store.dir, employee), ReportPdf.save(r, "تجربة", false, store.dir, manager))
    }

    @Test fun employeeAuditAndExceptionPaginationDoNotIncludeShiftDifferences() {
        val store = shop()
        assertTrue(store.cashAudit().any { "وردية" in it.text })
        assertFalse(store.cashAudit(includeShiftDiff = false).any { "وردية" in it.text })
        val (rows, count) = store.exceptionPage(limit = 1, includeShiftDiff = false)
        assertEquals(1, count)
        assertEquals("discount", rows.single().kind)
        assertEquals(0, store.exceptionPage(kind = "shift_diff", includeShiftDiff = false).second)
    }

    @Test fun employeeShiftRowDoesNotShowTheOpenFloat() {
        // صف الوردية عند الموظف من غير «أول الدرج»: مع مبيعات كاش ومصروفات وعدّه كانت معادلة جاهزة
        assertFalse(shiftRowShowsOpenFloat(employee.maySeeManagerFigures))
        assertTrue(shiftRowShowsOpenFloat(manager.maySeeManagerFigures))
        assertTrue(shiftRowShowsOpenFloat(employee.copy(role = "manager").maySeeManagerFigures))
    }
}
