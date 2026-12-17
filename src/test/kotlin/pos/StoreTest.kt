package pos

import pos.data.*
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class StoreTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("postest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun employee(s: Store) = User("e1", "موظف", "employee", "2222", "emp").also { s.upsertUser(it) }
    private fun layersOf(s: Store, itemId: String, place: String) = s.db.layers.filter { it.itemId == itemId && it.place == place }.sumOf { it.qtyLeft }

    // ١٥) التصدير والاستيراد بكود مدير: كود غلط أو فاضي = مفيش ملف ومفيش استيراد
    @Test fun exportImportNeedManagerCode() {
        val s = newStore(); val m = manager(s)
        s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 0, 1)
        // تصدير: فاضي أو غلط = مفيش ملف
        assertNull(pos.data.ExcelExport.saveSection(s, "items", ""))
        assertNull(pos.data.ExcelExport.saveSection(s, "items", "9999"))
        assertNull(pos.data.ExcelExport.saveAll(s, "9999"))
        val f = pos.data.ExcelExport.saveSection(s, "items", "1111")
        assertNotNull(f)
        assertTrue(f!!.exists() && f.length() > 0)
        // استيراد: كود غلط = مفيش حاجة اتستوردت والملف ماتقريش
        val empty = newStore()
        manager(empty)   // المحل التاني ليه مدير بكوده، وإلا الاستيراد بيترفض
        val bad = pos.data.ExcelImport.run(empty, "items", f, "")
        assertEquals(0, empty.db.items.size)
        assertTrue(bad.issues.isNotEmpty())
        assertTrue(bad.issues.first().text.contains("كود المدير"))
        val good = pos.data.ExcelImport.run(empty, "items", f, "1111")
        assertEquals(1, empty.db.items.size)
        assertTrue(good.added >= 1)
    }

    // ١٢) يوم العمل: وردية بتعدّي نص الليل — الفواتير والمصروفات بتتحسب على يوم بداية الوردية مش على الساعة
    @Test fun workDayFollowsShiftAcrossMidnight() {
        val dir = Files.createTempDirectory("postest").toFile()
        val s = Store(dir)
        val m = manager(s)
        val item = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 0, 1)
        s.startShift(m, 100.0)
        // بنرجّع بداية الوردية ٥ عصر أمس (زي وردية عدّت نص الليل) — من الملف نفسه، وبنعيد تحميل المحل
        val wd = LocalDate.now().minusDays(1).toString()
        val startedAt = s.db.shifts.last().startTs
        val f = java.io.File(dir, "shop.json")
        val raw = f.readText()
        val patched = Regex("\"startTs\"\\s*:\\s*\"${Regex.escape(startedAt)}\"").replaceFirst(raw, "\"startTs\":\"${wd}T17:00:00\"")
        assertTrue(patched != raw, "مش لاقي بداية الوردية في الملف")
        f.writeText(patched)
        val s2 = Store(dir)
        assertEquals(wd, s2.workDay())
        s2.receiveGoods(listOf(GoodsLine(item.id, 100, 1, 10.0)), "shop", "", Pay.VISA, m)   // الشراء بفيزا: مش من الدرج
        val invId = s2.sell(listOf(SaleLine(item.id, item.name, 20.0, 2)), m, null, Pay.CASH, 40.0)
        assertTrue(invId > 0)
        s2.addExpense("بوفيه", 15.0, "عشاء", m)
        val exp = s2.db.expenses.last()
        assertEquals(wd, s2.db.invoices.first { it.id == invId }.workDay)   // الساعة النهاردة، بس الحركة على يوم الوردية
        assertEquals(wd, exp.workDay)
        assertEquals(listOf(invId), s2.dayInvoices(wd).map { it.id })
        assertTrue(s2.dayInvoices(today()).isEmpty(), "فاتورة بعد نص الليل ماينفعش تتحسب على النهاردة")
        assertEquals(15.0, s2.expensesOf(wd).first { it.type == "بوفيه" }.amount, 0.000001)
        assertTrue(s2.expensesOf(today()).isEmpty(), "مصروف بعد نص الليل ماينفعش يتحسب على النهاردة")
        assertEquals(40.0, s2.revenueOf(wd), 0.000001)
        s2.closeShift(m, 125.0)
        s2.closeDay()
        assertEquals(wd, s2.db.settings.lastDayClose)                       // قفل اليوم اتسجل على يوم العمل
        s2.startShift(m, 0.0)                                              // وردية جديدة النهاردة
        assertEquals(today(), s2.workDay())
    }

    // ١٣) مصروف في وردية اتقفلت: مفيش مسح (حتى بكود مدير)، ولازم عكس بقيد عكسي بسبب — والأصل بيفضل ظاهر
    @Test fun expenseInClosedShiftCannotBeDeletedOnlyReversed() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 100.0)
        s.addExpense("بوفيه", 30.0, "غدا", m)
        s.addExpense("نقل", 20.0, "توصيل", m)
        val openExp = s.db.expenses.first { it.type == "بوفيه" }
        val closedExp = s.db.expenses.first { it.type == "نقل" }
        // يوم مفتوح: المسح بكود مدير، وميتسجلش مين مسحه
        assertNotNull(s.deleteExpense(openExp.id, null, "0000"))
        assertTrue(s.db.expenses.any { it.id == openExp.id })
        assertNull(s.deleteExpense(openExp.id, m))
        assertFalse(s.db.expenses.any { it.id == openExp.id })
        val dl = s.expenseHistory(openExp.id).first()
        assertEquals("delete", dl.action)
        assertEquals(m.name, dl.managerName)
        // الوردية قفلت (بسبب مكتوب للفرق لو فيه)
        s.closeShift(m, 50.0, note = "فرق الدرج وقت القفل")
        assertNotNull(s.deleteExpense(closedExp.id, m))                    // المسح مرفوض حتى للمدير
        assertTrue(s.db.expenses.any { it.id == closedExp.id })
        assertNotNull(s.reverseExpense(closedExp.id, "", m))               // السبب إلزامي
        assertNotNull(s.reverseExpense(closedExp.id, "اتسجل بالغلط", null, "9999"))  // كود المدير مطلوب
        assertNull(s.reverseExpense(closedExp.id, "اتسجل بالغلط", m))
        val rev = s.db.expenses.first { it.reversalOf == closedExp.id }
        assertEquals(-20.0, rev.amount, 0.000001)
        assertTrue(s.db.expenses.any { it.id == closedExp.id })            // الأصل لسه ظاهر
        assertNotNull(s.reverseExpense(closedExp.id, "تاني", m))           // مفيش عكس مرتين
        assertEquals(0.0, s.db.expenses.sumOf { it.amount }, 0.000001)     // صافي المصروفات رجع صفر
        assertEquals("reverse", s.expenseHistory(closedExp.id).first().action)
    }

    // ١٤) قفل الدخول: ٥ محاولات غلط = دقيقة، محفوظ على القرص (بيعدّي إعادة التشغيل)، وبيتصفّر بالدخول الصح
    @Test fun loginLocksAfterFiveAndPersists() {
        val dir = Files.createTempDirectory("postest").toFile()
        val s = Store(dir)
        manager(s)
        repeat(4) { assertNull(s.login("manager", "0000")) }
        val (u5, msg5) = s.loginChecked("manager", "0000")
        assertNull(u5)
        assertTrue(msg5.contains("استنى"), msg5)
        assertTrue(s.loginLockedSeconds("manager") in 55..60)
        assertNull(s.login("manager", "1111"))                             // الكود الصح مرفوض وقت القفل
        // نفس القفل بعد إعادة تشغيل البرنامج (العداد محفوظ على القرص)
        val s2 = Store(dir)
        assertTrue(s2.loginLockedSeconds("manager") > 0)
        assertNull(s2.login("manager", "1111"))
        assertTrue(s2.loginChecked("manager", "1111").second.contains("استنى"))
    }

    @Test fun moneyFormats() {
        assertEquals("0", money(0.0))
        assertEquals("1,234.50", money(1234.5))
        // السالب بيطلع معزول LTR (علامة LRM قبل الرقم) عشان الناقص مايقفش على الشمال في النص العربي
        assertEquals("-250.25", money(-250.25).replace("\u200E", ""))
        assertTrue(money(-250.25).startsWith("\u200E"), "الناقص لازم يطلع معزول LTR")
    }

    // 5ب) الخصم من الطبقات بالتاريخ (الأقدم أولًا) مش بترتيب القايمة: طبقة منقولة من المخزن بتاريخ أقدم تتاخد قبل استلام أحدث للمحل
    @Test fun fifoOldestTsFirstAfterMove() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("سكر", "بقالة", 50.0, 10.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(item.id, 5, 1, 10.0)), "wh", "", Pay.CASH, m)     // قديم بسعر 10
        s.receiveGoods(listOf(GoodsLine(item.id, 5, 1, 20.0)), "shop", "", Pay.CASH, m)   // أحدث بسعر 20
        assertTrue(s.transfer(item.id, 5, m))                                             // النقل بيضيف طبقة المحل في آخر القايمة بتاريخها القديم
        val inv = s.db.invoices.firstOrNull()
        val id = s.sell(listOf(SaleLine(item.id, item.name, 50.0, 5)), m, null, Pay.CASH, 250.0)
        assertTrue(id > 0)
        assertEquals(10.0, s.db.invoices.first { it.id == id }.lines[0].cost, 0.000001)   // الأقدم تاريخًا (10) مش الأقرب في القايمة (20)
        assertEquals(20.0, s.db.layers.first { it.itemId == item.id && it.place == "shop" && it.qtyLeft > 0 }.cost, 0.000001)
    }

    // 5أ) الهالك التلقائي بيتخصم من الطبقات: مجموع الطبقات يفضل = الرصيد
    @Test fun sellWithWasteKeepsLayersInSync() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("رز", "بقالة", 10.0, 5.0, "2026-01-01", 0, 1)
        s.upsertItem(s.db.items.first { it.id == item.id }.copy(unitType = "kg", wastePct = 10.0))
        s.receiveGoods(listOf(GoodsLine(item.id, 10000, 1, 5.0)), "shop", "", Pay.CASH, m)  // 10 كيلو بتكلفة 5
        val id = s.sell(listOf(SaleLine(item.id, item.name, 10.0, 1000, 1, 1000, "كيلو")), m, null, Pay.CASH, 10.0)
        assertTrue(id > 0)
        val cur = s.db.items.first { it.id == item.id }
        assertEquals(8900, cur.qty)                                                          // 1000 بيع + 100 هالك
        assertEquals(cur.qty, layersOf(s, item.id, "shop"))                                  // الطبقات = الرصيد
        assertEquals(1, s.db.wastes.size)
        assertEquals(5.0, s.db.invoices.first { it.id == id }.lines[0].cost, 0.000001)
        // بيع تاني: لسه متزامن
        s.sell(listOf(SaleLine(item.id, item.name, 10.0, 1000, 1, 1000, "كيلو")), m, null, Pay.CASH, 10.0)
        val cur2 = s.db.items.first { it.id == item.id }
        assertEquals(7800, cur2.qty)
        assertEquals(cur2.qty, layersOf(s, item.id, "shop"))
    }

    // المرتجع السليم بيرجع بطبقة بتكلفة سطر البيع
    @Test fun returnRestoresLayerAtSaleCost() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 5000.0)   // المرتجع كاش بيمشي من الدرج، فلازم وردية مفتوحة فيها فلوس
        val item = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(item.id, 10, 1, 60.0)), "shop", "", Pay.CASH, m)
        val id = s.sell(listOf(SaleLine(item.id, item.name, 100.0, 4)), m, null, Pay.CASH, 400.0)
        assertTrue(id > 0)
        val err = s.returnItems(id, listOf(SaleLine(item.id, item.name, 100.0, 4)), Pay.CASH, m, reason = "عيب")
        assertNull(err)
        val cur = s.db.items.first { it.id == item.id }
        assertEquals(10, cur.qty)
        assertEquals(10, layersOf(s, item.id, "shop"))
    }

    // 6) الحد التراكمي للمرتجعات في الشيفت
    @Test fun cumulativeReturnLimitNeedsManager() {
        val s = newStore(); manager(s); val e = employee(s)
        assertNull(s.startShift(e, 0.0))
        val item = s.addItem("شاحن", "شواحن", 100.0, 60.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(item.id, 20, 1, 60.0)), "shop", "", Pay.OUTSIDE, s.db.users.first { it.role == "manager" })
        val id = s.sell(listOf(SaleLine(item.id, item.name, 100.0, 10)), e, null, Pay.CASH, 1000.0)
        assertTrue(id > 0)
        // أول مرتجع 300 تحت الحد 500
        assertNull(s.returnItems(id, listOf(SaleLine(item.id, item.name, 100.0, 3)), Pay.CASH, e, reason = "عيب في المنتج"))
        // التراكمي 300 + 300 = 600 فوق الحد: مرفوض من غير كود مدير
        val err = s.returnItems(id, listOf(SaleLine(item.id, item.name, 100.0, 3)), Pay.CASH, e, reason = "عيب في المنتج")
        assertNotNull(err)
        // وبكود المدير بيعدّي
        assertNull(s.returnItems(id, listOf(SaleLine(item.id, item.name, 100.0, 3)), Pay.CASH, e, reason = "عيب في المنتج", overrideBy = "مدير"))
    }

    // 4 + 3) بداية الشيفت: رفض لو وردية حد تاني مفتوحة، وتسجيل الفرق الافتتاحي
    @Test fun shiftRefusalAndOpenDiff() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        assertNull(s.startShift(m, 500.0))
        val err = s.startShift(e, 500.0)
        assertNotNull(err)                                                       // وردية المدير لسه مفتوحة
        assertNull(s.openShiftOf(e))                                             // ومابتتفتحش
        assertNotNull(s.closeShift(m, 600.0, note = "فرق ١٠٠ ج.م في الدرج"))
        assertNull(s.startShift(e, 550.0))
        val sh = s.openShiftOf(e)
        assertNotNull(sh)
        assertEquals(-50.0, sh.openDiff, 0.0001)                                 // 550 - 600
    }

    // 1) قفل مركزي لكود المدير: 5 غلط = دقيقة، ومابيتصفّرش
    @Test fun managerPinLocksAfterFive() {
        val s = newStore(); val m = manager(s)
        repeat(4) { assertNull(s.tryManagerPin("9999")) }
        assertEquals(0, s.pinLockedSeconds())
        assertNull(s.tryManagerPin("9999"))
        assertTrue(s.pinLockedSeconds() > 0)
        assertNull(s.tryManagerPin("1111"))                                      // حتى الصح مرفوض أثناء القفل
        // managerByPin للفحص بس ومابيعدّش محاولات
        assertNotNull(s.managerByPin("1111"))
        assertTrue(s.pinLockedSeconds() > 0)
    }

    // 2) جرد الموبايل: تطبيق القيمة المطلقة على المحدد بس، وعدم مطابقة الاسم المكرر
    @Test fun mobileCountApplyAndAmbiguousName() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1, "555")
        val dup = s.addItem("كفر", "كفرات", 200.0, 90.0, "2026-01-01", 3, 1, "777")
        // اسم مكرر من غير باركود: غير متطابق
        assertNull(s.matchCountLine(MobileCountLine(lineId = "x", name = "كفر")))
        // بالباركود: متطابق
        assertEquals(item.id, s.matchCountLine(MobileCountLine(lineId = "y", name = "كفر", barcode = "555"))?.id)
        val c = MobileCount(uuid = "c1", createdAt = nowStamp(), place = "shop", lines = listOf(MobileCountLine(lineId = "l1", name = "كفر", barcode = "555", countedQty = 7.0)))
        s.importMobileCount(c)
        val n = s.applyMobileCount("c1", m, mapOf("l1" to 7), reasons = mapOf(item.id to "جرد فعلي في المحل"))
        assertEquals(1, n)
        assertEquals(7, s.db.items.first { it.id == item.id }.qty)
        assertEquals("applied", s.db.mobileCounts.first { it.uuid == "c1" }.status)
        // مابيتطبقش مرتين
        assertEquals(0, s.applyMobileCount("c1", m, mapOf("l1" to 7)))
    }

    // 2ب) اعتماد الجرد من الموبايل: بينفذ باسم اللي اعتمد، ومابيتطبقش مرتين، والحالة الفارغة/المتقفولة مابتعملش حاجة
    @Test fun mobileCountApplyRequestFromPhone() {
        val s = newStore()
        val item = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1, "555")
        val c = MobileCount(uuid = "c9", createdAt = nowStamp(), place = "shop", lines = listOf(MobileCountLine(lineId = "l1", name = "كفر", barcode = "555", countedQty = 4.0)))
        s.importMobileCount(c)
        val applyJson = kotlinx.serialization.json.buildJsonObject {
            put("schemaVersion", kotlinx.serialization.json.JsonPrimitive(1))
            put("countId", kotlinx.serialization.json.JsonPrimitive("c9"))
            put("appliedBy", kotlinx.serialization.json.JsonPrimitive("أحمد"))
            put("apply", kotlinx.serialization.json.buildJsonObject { put("l1", kotlinx.serialization.json.JsonPrimitive(4)) })
        }
        val map = CountMap.applyMapOf(applyJson)
        assertEquals(mapOf("l1" to 4), map)
        val n = s.applyMobileCount("c9", null, map, byName = "أحمد", reasons = mapOf(item.id to "جرد فعلي في المحل"), approvedBy = "مدير")
        assertEquals(1, n)
        val done = s.db.mobileCounts.first { it.uuid == "c9" }
        assertEquals("applied", done.status)
        assertEquals("أحمد", done.appliedBy)
        assertEquals(4, s.db.items.first { it.id == item.id }.qty)
        // idempotent: نفس الطلب تاني مابيغيرش حاجة
        assertEquals(0, s.applyMobileCount("c9", null, map, byName = "أحمد"))
        assertEquals(4, s.db.items.first { it.id == item.id }.qty)
        // سطر بكسر مرفوض ومش بيتطبق، وبيتسجل في rejectedLines بدل التجاهل الصامت
        val rejJson = kotlinx.serialization.json.buildJsonObject {
            put("apply", kotlinx.serialization.json.buildJsonObject {
                put("l-ok", kotlinx.serialization.json.JsonPrimitive(7))
                put("l-frac", kotlinx.serialization.json.JsonPrimitive(2.5))
                put("l-neg", kotlinx.serialization.json.JsonPrimitive(-1))
            })
        }
        assertEquals(listOf("l-frac", "l-neg").sorted(), CountMap.rejectedOf(rejJson).sorted())
        val c3 = MobileCount(uuid = "c-rej", createdAt = nowStamp(), place = "shop", lines = listOf(MobileCountLine(lineId = "l-ok", name = "كفر", barcode = "555", countedQty = 7.0)))
        s.importMobileCount(c3)
        assertEquals(1, s.applyMobileCount("c-rej", null, CountMap.applyMapOf(rejJson), rejected = CountMap.rejectedOf(rejJson), reasons = mapOf(item.id to "جرد فعلي في المحل")))
        val rej = s.db.mobileCounts.first { x -> x.uuid == "c-rej" }
        assertEquals(listOf("l-frac", "l-neg").sorted(), rej.resRejected.sorted())
        assertEquals(listOf("l-frac", "l-neg").sorted(), ((CountMap.toJson(rej, null)["result"] as kotlinx.serialization.json.JsonObject)["rejectedLines"] as kotlinx.serialization.json.JsonArray).map { it.toString().trim('"') }.sorted())

        // ملف جرد جاي من الموبايل بحالة submitted بيقرأ submitted (إصلاح الاستيراد)
        val cntJson = CountMap.toJson(MobileCount(uuid = "c10", createdAt = nowStamp(), lines = listOf(MobileCountLine(lineId = "l1", name = "كفر", barcode = "555", countedQty = 1.0, countedAt = "2026-12-03T14:02:11+02:00", unitWord = "متر", scale = 100, countedBase = 250.0))))
        assertEquals("submitted", CountMap.fromJson(cntJson)?.status)
        val rt = CountMap.fromJson(cntJson)!!.lines[0]
        assertEquals("2026-12-03T14:02:11+02:00", rt.countedAt); assertEquals("متر", rt.unitWord); assertEquals(100, rt.scale); assertEquals(250.0, rt.countedBase)
    }

    // 5ج) زرار + بيضيف طبقة تكلفة
    @Test fun restockAddsLayer() {
        val s = newStore()
        val item = s.addItem("سماعة", "سماعات", 300.0, 200.0, "2026-01-01", 5, 1)
        s.restock(item.id, 3)
        val cur = s.db.items.first { it.id == item.id }
        assertEquals(8, cur.qty)
        assertEquals(3, layersOf(s, item.id, "shop"))                            // الطبقة الجديدة بس (الإضافة اليدوية للصنف مبتعملش طبقة)
        assertEquals(200.0, s.db.layers.last { it.itemId == item.id }.cost, 0.000001)
    }

    // shiftFigures: المتوقع = أول الدرج + كاش - مرتجعات + تحصيل - مصروف
    @Test fun shiftFiguresMath() {
        val s = newStore(); val m = manager(s)
        assertNull(s.startShift(m, 100.0))
        val item = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1)
        s.sell(listOf(SaleLine(item.id, item.name, 100.0, 2)), m, null, Pay.CASH, 200.0)
        val f = s.shiftFigures(s.openShiftOf(m)!!.startTs, nowStamp(), 100.0)
        assertEquals(300.0, f.expected, 0.0001)
        assertEquals(1, f.salesCount)
    }

    // 1.1/1.3) قفل كود المدير: المحاولة الغلط تتحسب مرة لما الكود يكتمل (4 أرقام)، 5 غلط = دقيقة قفل، والقفل محفوظ بعد إعادة التشغيل
    @Test fun managerPinLockCountsOncePerFullCodeAndPersists() {
        val dir = Files.createTempDirectory("postest").toFile()
        val s = Store(dir); val m = manager(s)
        repeat(3) { assertNull(s.tryManagerPin("9")) }          // أقل من 4 أرقام مابتتحسبش
        assertEquals(0, s.pinLockedSeconds())
        repeat(4) { assertNull(s.tryManagerPin("9999")) }
        assertEquals(0, s.pinLockedSeconds())                    // لسه، 4 محاولات
        assertNull(s.tryManagerPin("9999"))                      // الخامسة تقفل
        assertTrue(s.pinLockedSeconds() > 0)
        assertNull(s.tryManagerPin("1111"))                      // والكود الصح مرفوض وقت القفل
        val s2 = Store(dir); manager(s2)                         // إعادة تحميل من نفس المكان
        assertTrue(s2.pinLockedSeconds() > 0)                    // القفل نجى إعادة التشغيل
    }

    // 2.1) مقدار الحركة بعد العدّ: اتباع/اتستلم يظهران، والهدف المعدّل = المعدود − المبيعات + الاستلام
    @Test fun countMovementBreakdownAndAdjustedTarget() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("مكرونة", "بقالة", 12.0, 8.0, "2026-01-01", 100, 1)
        val cnt = MobileCount(uuid = "c1", createdAt = "2020-01-01 00:00:00", place = "shop",
            lines = listOf(MobileCountLine(lineId = "l1", name = "مكرونة", countedQty = 100.0)))
        s.importMobileCount(cnt)
        s.sell(listOf(SaleLine(item.id, item.name, 12.0, 3)), m, null, Pay.CASH, 36.0)   // اتباع 3 بعد العدّ
        val mv = s.movesSince(item.id, cnt.createdAt)
        assertEquals(3, mv[0]); assertEquals(0, mv[1]); assertEquals(0, mv[2]); assertEquals(0, mv[3])
        assertTrue(s.movedAfter(item.id, cnt.createdAt))
        // الهدف المعدّل: 100 − 3 = 97 = الرصيد الحالي، فمفيش تعديل بيتسجل
        val n = s.applyMobileCount("c1", m, mapOf("l1" to (100 - mv[0] - mv[3] + mv[1])))
        assertEquals(0, n)
        assertEquals(97, s.qtyAt(s.db.items.first { it.id == item.id }, "shop"))
    }

    // إلغاء فاتورة: تصحيح مسجّل، المخزون والفلوس بيرجعوا، ومينفعش مرتين ولا لموظف
    @Test fun voidInvoiceRestoresStockAndMoney() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        s.startShift(m, 5000.0)   // إلغاء فاتورة كاش بيرجّع الفلوس من الدرج
        val item = s.addItem("سكر", "بقالة", 50.0, 10.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(item.id, 10, 1, 10.0)), "shop", "", Pay.CASH, m)
        val id = s.sell(listOf(SaleLine(item.id, item.name, 50.0, 4)), m, null, Pay.CASH, 200.0)
        assertTrue(id > 0)
        assertEquals(6, s.db.items.first { it.id == item.id }.qty)
        assertNotNull(s.voidInvoice(id, e, "غلط"))
        assertNotNull(s.voidInvoice(id, m, " "))
        assertNull(s.voidInvoice(id, m, "اتسجلت غلط"))
        assertEquals(10, s.db.items.first { it.id == item.id }.qty)
        assertEquals(10, layersOf(s, item.id, "shop"))
        assertEquals(1, s.db.voids.size)
        assertEquals("مدير", s.db.voids[0].byName)
        assertEquals(200.0, s.db.voids[0].amount, 0.001)
        assertNotNull(s.voidInvoice(id, m, "تاني"))
        assertEquals(10, s.db.items.first { it.id == item.id }.qty)
    }

    // التراجع عن استلام: بيرجّع المخزون والطبقات، ويتمنع لو اتباع حاجة منه
    @Test fun reverseReceiptRulesAndEffects() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        val item = s.addItem("سكر", "بقالة", 50.0, 10.0, "2026-01-01", 0, 1)
        val sp = Supplier("s1", "مورد"); s.upsertSupplier(sp)
        val o = s.createOrder(sp, listOf(OrderLine(item.id, item.name, 10, price = 10.0)))
        s.receiveOrder(o.id, mapOf(item.id to 10))
        val rec = s.lastReceiptOf(o.id); assertNotNull(rec)
        assertEquals(10, s.db.items.first { it.id == item.id }.qty)
        assertNotNull(s.reverseReceipt(rec!!.id, e, "غلط"))
        assertNull(s.reverseReceipt(rec.id, m, "اتسجل غلط"))
        assertEquals(0, s.db.items.first { it.id == item.id }.qty)
        assertEquals(0, layersOf(s, item.id, "shop"))
        assertNull(s.lastReceiptOf(o.id))
        assertNotNull(s.reverseReceipt(rec.id, m, "تاني"))
        // استلام تاني واتباع منه: التراجع ممنوع
        s.receiveOrder(o.id, mapOf(item.id to 10))
        val rec2 = s.lastReceiptOf(o.id)!!
        assertTrue(s.sell(listOf(SaleLine(item.id, item.name, 50.0, 1)), m, null, Pay.CASH, 50.0) > 0)
        assertNotNull(s.canReverseReceipt(rec2))
        assertEquals(9, s.db.items.first { it.id == item.id }.qty)
    }

    // رصيد العميل: زيادة التحصيل بتبقى رصيد، وباركود العميل 99xxxxxx وفريد
    @Test fun customerCreditAndBarcode() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        s.upsertCustomer(Customer("c1", "أحمد")); s.upsertCustomer(Customer("c2", "سعيد"))
        assertNotNull(s.addAdvance("c1", 100.0, Pay.CASH, e))
        assertNull(s.addAdvance("c1", 100.0, Pay.CASH, m))
        assertEquals(100.0, s.custCredit("c1"), 0.001)
        assertEquals(-100.0, s.balanceOf("c1"), 0.001)
        assertNull(s.adjustCredit("c1", 30.0, m, "صرف"))
        assertEquals(70.0, s.custCredit("c1"), 0.001)
        assertNotNull(s.adjustCredit("c1", 500.0, m, "x"))
        val a = s.ensureCustomerBarcode("c1"); val b = s.ensureCustomerBarcode("c2")
        assertTrue(a.length == 8 && a.startsWith("99") && a != b)
        assertEquals(a, s.ensureCustomerBarcode("c1"))
        assertEquals("c1", s.customerByBarcode(a)?.id)
        assertEquals(2, s.statement("c1").size)
    }

    @Test fun customerBarcodeImageIsValidCode128() {
        val p = CustomerBarcode.patterns("99123456")
        assertEquals(7, p.size)                               // start + 4 أزواج + checksum + stop

        val img = CustomerBarcode.render("أحمد", "99123456", "محل")
        assertEquals(1080, img.width)
        // الباركود أسود/أبيض بس في صف المنتصف، والهامش على الجوانب أبيض
        assertEquals(0xFFFFFF, img.getRGB(5, 200) and 0xFFFFFF)
        var dark = 0; for (x in 0 until img.width) if ((img.getRGB(x, 250) and 0xFFFFFF) == 0) dark++
        assertTrue(dark > 200)
    }

    // استخدام الرصيد وقت البيع: مابيدخلش الدرج، بيتخصم من رصيد العميل، والمرتجع بيرجّعه
    @Test fun spendBalanceAtSaleAndReturnAsCredit() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("سكر", "بقالة", 50.0, 10.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(item.id, 20, 1, 10.0)), "shop", "", Pay.CASH, m)
        s.upsertCustomer(Customer("c1", "أحمد"))
        assertNull(s.addAdvance("c1", 80.0, Pay.CASH, m))
        // أكتر من الرصيد: مرفوض
        assertEquals(0L, s.sell(listOf(SaleLine(item.id, item.name, 50.0, 4)), m, null, Pay.CASH, 0.0, customerId = "c1", owed = 200.0, balanceUsed = 200.0))
        // رصيد 80 + كاش 20 على فاتورة 100
        val id = s.sell(listOf(SaleLine(item.id, item.name, 50.0, 2)), m, null, Pay.CASH, 20.0, customerId = "c1", owed = 80.0, balanceUsed = 80.0)
        assertTrue(id > 0)
        val inv = s.db.invoices.first { it.id == id }
        assertEquals(80.0, inv.balanceUsed, 0.001)
        assertEquals(0.0, s.custCredit("c1"), 0.001)
        assertEquals(0.0, s.balanceOf("c1"), 0.001)
        assertEquals(20.0, s.db.txns.filter { it.invoiceId == id }.sumOf { it.amount }, 0.001)   // الكاش الداخل للدرج 20 بس
        assertEquals(80.0, s.collectedVia(Pay.CASH), 0.001)                                       // التحصيل النقدي = الدفعة المقدمة بس، الرصيد المستخدم مش داخل الدرج
        // مرتجع كرصيد: مفيش حاجة بتخرج من الدرج والرصيد يرجع
        assertNull(s.returnItems(id, listOf(SaleLine(item.id, item.name, 50.0, 2)), "balance", m))
        assertEquals(0.0, s.drawerRefunds(), 0.001)
        assertEquals(100.0, s.custCredit("c1"), 0.001)   // الرصيد 80 المستخدم + الـ20 كاش اللي كانوا مدفوعين، الفاتورة كلها اتحوّلت رصيد
    }

    @Test fun businessTypeAndSupplierImport() {
        val s = newStore()
        assertEquals("general", BusinessTypes.effective(s.db.settings))
        s.setBusinessType("mobile", true)
        assertEquals("mobile", s.db.settings.businessType); assertFalse(s.db.settings.looseItems)
        assertTrue(s.allGroups.contains("موبايلات"))
        assertFalse(s.setBusinessType("super", true))   // النوع اتحدد: مفيش تغيير
        assertEquals("mobile", s.db.settings.businessType); assertFalse(s.db.settings.looseItems)
        val a = s.importNewSupplier("u1", "مورد جديد", "01012345678", "")
        assertNotNull(a)
        assertEquals(a, s.importNewSupplier("u1", "مورد جديد", "01012345678", ""))          // نفس الـ uuid: مفيش تكرار
        assertEquals(a, s.importNewSupplier("u2", "مورد جديد", "0101 234 5678", ""))        // نفس الاسم والتليفون: بيتربط
        assertEquals(1, s.db.suppliers.count { it.name == "مورد جديد" })
    }

    @Test fun supplierFromPoThenNewSupplierFileLinksNoDup() {
        val s = newStore()
        val uuid = java.util.UUID.randomUUID().toString()
        // طلب وصل من الموبايل بمورد مش موجود محليًا: المورد بيتعمل بنفس uuid بتاع الموبايل
        val po = PurchaseOrder(id = 0, supplierId = uuid, supplierName = "انس حسن", supplierPhone = "01014389922",
            date = "2026-12-03", lines = emptyList(), status = "pending", uuid = "po-$uuid")
        s.importOrder(po)
        assertEquals(1, s.db.suppliers.count { it.id == uuid && it.name == "انس حسن" })
        assertEquals(uuid, s.db.orders.first().supplierId)
        // ملف المورد بيوصل بعدها بنفس الـ uuid: بيتربط بالموجود، مفيش تكرار
        val id = s.importNewSupplier(uuid, "انس حسن", "01014389922", "")
        assertEquals(uuid, id)
        assertEquals(1, s.db.suppliers.count { it.name == "انس حسن" })
        assertEquals(1, s.db.suppliers.size)
    }

    // سداد مورد من شاشة المصروفات: لازم مورد حقيقي، الدفعة بتنقص المستحق وبتتسجل في كشف حسابه + مصروف، وأكبر من المستحق مرفوض
    @Test fun supplierPaymentFromExpensesLowersOwed() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        val item = s.addItem("سكر", "بقالة", 100.0, 80.0, "2026-01-01", 0, 1)
        val sup = s.newSupplier("مورد السكر", "0100", "")
        s.startShift(m, 2000.0)   // السداد كاش بيمشي من الدرج
        // استلام آجل كامل: المستحق = 800
        assertNull(s.receiveGoods(listOf(GoodsLine(item.id, 10, 1, 80.0)), "shop", sup.name, Pay.CASH, m, sup.id, 0.0, 0L, 0.0))
        assertEquals(800.0, s.owedTo(sup.id), 0.0001)
        // الموظف يسدد جزء من شاشة المصروفات: دفعة سداد + مصروف بنفس المبلغ، والمستحق بينقص
        assertNull(s.paySupplierExpense(sup, 300.0, "", Pay.CASH, e))
        assertEquals(500.0, s.owedTo(sup.id), 0.0001)
        assertEquals(1, s.db.supPayments.size)
        val exp = s.db.expenses.last()
        assertEquals("سداد مورد", exp.type); assertEquals(sup.name, exp.paidTo); assertEquals(300.0, exp.amount, 0.0001)
        // أكبر من المستحق: بيتقبل، المستحق يتسدد والزيادة تتسجل رصيد لنا عند المورد
        assertNull(s.paySupplierExpense(sup, 600.0, "", Pay.CASH, e))
        assertEquals(0.0, s.owedTo(sup.id), 0.0001)
        assertEquals(100.0, s.creditOf(sup.id), 0.0001)
        assertEquals(2, s.db.supPayments.size)
        // مبلغ صفر: مرفوض
        assertNotNull(s.paySupplierExpense(sup, 0.0, "", Pay.VODAFONE, e))
    }

    // مسودة الفاتورة بتتحفظ على الديسك وبترجع بعد إعادة التشغيل (انقطاع كهربا)، وبتتمسح لما الفاتورة تتفرغ
    @Test fun cartDraftSurvivesRestart() {
        val dir = Files.createTempDirectory("postest").toFile()
        val s = Store(dir)
        val item = s.addItem("سكر", "بقالة", 30.0, 20.0, "2026-01-01", 10, 1)
        val e = employee(s)
        s.saveCartDraft(e.id, e.name, listOf(SaleLine(item.id, item.name, 30.0, 2)))
        val s2 = Store(dir)
        val d = s2.cartDraftOf(e.id)
        assertNotNull(d); assertEquals(2, d!!.lines.sumOf { it.qty })
        s2.saveCartDraft(e.id, e.name, emptyList())
        assertNull(s2.cartDraftOf(e.id))
    }

    // استلام إيراد: سحب المدير من الدرج بيتسجل وبينقص المتوقع في الشيفت
    @Test fun cashTakeRecordedAndAffectsDrawer() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 100.0)
        assertNotNull(s.addCashTake(-5.0, "", m))           // مبلغ سالب مرفوض
        assertNull(s.addCashTake(40.0, "إيصال 12", m))
        val takes = s.cashTakesOf()
        assertEquals(1, takes.size)
        assertEquals(m.name, takes[0].byName)               // مسجّلة بمين
        assertTrue(takes[0].ts.isNotBlank())                // وامتى
        assertEquals(40.0, s.drawerCashTakes())
        val f = s.shiftFigures(s.openShiftOf(m)!!.startTs, nowStamp(), 100.0)
        assertEquals(60.0, f.expected)                      // بينقص من المتوقع في الدرج
        val closed = s.closeShift(m, 60.0)!!
        assertEquals(40.0, closed.cashTakes)
        assertEquals(0.0, closed.variance)
    }

    // الأكواد بتتحفظ مجزّأة (SHA-256 بملح)؛ ملف قديم بأكواد نصية بيترحّل عند التحميل والدخول يفضل شغال
    @Test fun pinHashingMigrationAndLogin() {
        val dir = Files.createTempDirectory("postest").toFile()
        val legacy = Db(users = listOf(User(id = "u1", name = "مدير", role = "manager", pin = "ab12", username = "boss")))
        java.io.File(dir, "shop.json").writeText(json.encodeToString(Db.serializer(), legacy))
        val s = Store(dir)
        assertNull(s.login("boss", "zz99"))                          // كود غلط مرفوض
        assertNotNull(s.login("boss", "ab12"))                       // الكود القديم شغال بعد الترحيل
        assertTrue(Pins.isHashed(s.db.users.first().pin))              // بقى مجزّأ في الذاكرة
        assertFalse(java.io.File(dir, "shop.json").readText().contains("ab12"))   // والملف مفيهوش النص
        val backup = java.io.File(dir, "backups").listFiles()?.firstOrNull { it.name.startsWith("shop-") }
        assertNotNull(backup)                                          // النسخة الاحتياطية كمان
        assertFalse(backup!!.readText().contains("ab12"))
    }

    // وحدة المتر: التخزين بالسنتيمتر (scale=100)، والبيع الكسري 2.5 م = 250 سم بينقص المخزون صح وإجماليه صح
    @Test fun exitBlockedOnlyForEmployeeShift() {
        val s = newStore(); val m = manager(s)
        val emp = User("e1", "محمود", "mahmoud", "3333", "employee").also { s.upsertUser(it) }
        assertFalse(s.hasOpenEmployeeShift())   // مفيش ورديات أصلًا
        s.startShift(m, 100.0)
        assertFalse(s.hasOpenEmployeeShift())   // وردية مدير مابتقفلش البرنامج
        s.closeShift(m, 100.0)
        s.startShift(emp, 50.0)
        assertTrue(s.hasOpenEmployeeShift())    // وردية موظف بتقفل
        s.closeShift(emp, 50.0)
        assertFalse(s.hasOpenEmployeeShift())   // اتقفلت
        // ملحوظة العدّ الاختيارية بتتحفظ على الوردية
        s.startShift(emp, 50.0)
        val closed = s.closeShift(emp, 50.0, note = " ناقص 20 جنيه من المشتريات ")
        assertNotNull(closed)
        assertEquals("ناقص 20 جنيه من المشتريات", closed!!.note)
        assertEquals(closed.note, s.db.shifts.first { it.id == closed.id }.note)
        // موظف اتمسح وورديته مفتوحة: تعتبر موظف (تقفل)
        val ghost = User("e9", "سابق", "ghost", "9999", "employee")
        s.startShift(ghost, 10.0)
        assertTrue(s.hasOpenEmployeeShift())
    }

    @Test fun cmdVerifyAndApply() {
        // نفس قواعد canonical المتفق عليها مع الأندرويد + فيكتور الاختبار المنشور
        val key = "Y2FzaGVyay1kZW1vLXBhaXIta2V5"   // base64("casherk-demo-pair-key")
        val v1 = kotlinx.serialization.json.buildJsonObject {
            put("schemaVersion", "1"); put("cmdId", "cmd-001"); put("type", "price.set")
            put("ts", "2026-12-03T04:00:00+02:00"); put("by", "محمود")
            put("body", kotlinx.serialization.json.buildJsonObject { put("barcode", "6221001234567"); put("sellPrice", "12.50") })
            put("sig", "x")
        }
        val canon = CmdMap.canonical(v1)
        assertEquals("{\"body\":{\"barcode\":\"6221001234567\",\"sellPrice\":\"12.50\"},\"by\":\"محمود\",\"cmdId\":\"cmd-001\",\"schemaVersion\":\"1\",\"ts\":\"2026-12-03T04:00:00+02:00\",\"type\":\"price.set\"}", canon)
        assertEquals("2a413a1525a927373a69fd73b05215c14f028fe3d618d41c3211c2e476ebe298", CmdMap.hmacHex(key, canon))

        val s = newStore()
        s.rotatePairKey(); val pk = s.db.settings.pairKey; assertTrue(pk.isNotBlank())
        val now = java.time.OffsetDateTime.now()
        fun cmd(id: String, type: String, body: kotlinx.serialization.json.JsonObject, sigKey: String = pk, ts: String = now.toString()) = kotlinx.serialization.json.buildJsonObject {
            put("schemaVersion", "1"); put("cmdId", id); put("type", type); put("ts", ts); put("by", "أحمد"); put("body", body)
            put("sig", CmdMap.hmacHex(sigKey, CmdMap.canonical(kotlinx.serialization.json.buildJsonObject {
                put("schemaVersion", "1"); put("cmdId", id); put("type", type); put("ts", ts); put("by", "أحمد"); put("body", body)
            })))
        }
        val upsert = cmd("c-1", "item.upsert", kotlinx.serialization.json.buildJsonObject {
            put("barcode", "555"); put("name", "قماش قطن"); put("unitWord", "متر"); put("qty", "250"); put("sellPrice", "30"); put("buyPrice", "20")
        })
        assertEquals(null, CmdMap.verify(upsert, pk, emptySet(), now))
        assertEquals("applied", s.applyCmd("c-1", "item.upsert", CmdMap.bodyOf(upsert), "أحمد"))
        val it = s.db.items.first { x -> x.barcode == "555" }
        assertEquals("m", it.unitType); assertEquals(100, it.scale); assertEquals(250, it.qty); assertEquals(30.0, it.salePrice)
        // replay: نفس cmdId مرفوض ومابيتنفذش مرتين
        assertEquals("rejected: متنفذ قبل كده", s.applyCmd("c-1", "item.upsert", CmdMap.bodyOf(upsert), "أحمد"))
        assertEquals("متنفذ قبل كده", CmdMap.verify(upsert, pk, s.db.processedCmds.keys, now))
        // توقيع غلط مرفوع
        assertEquals("توقيع غلط", CmdMap.verify(cmd("c-2", "price.set", kotlinx.serialization.json.buildJsonObject { put("barcode", "555"); put("sellPrice", "35.00") }, sigKey = CmdMap.newPairKey()), pk, emptySet(), now))
        // ts قديم مرفوض
        assertEquals("توقيت قديم أو قدام", CmdMap.verify(cmd("c-3", "price.set", kotlinx.serialization.json.buildJsonObject { put("barcode", "555") }, ts = now.minusMinutes(11).toString()), pk, emptySet(), now))
        // price.set على صنف موجود (qty بتتجاهل في upsert للموجود)
        val ps = cmd("c-4", "price.set", kotlinx.serialization.json.buildJsonObject { put("barcode", "555"); put("sellPrice", "35.00") })
        assertEquals(null, CmdMap.verify(ps, pk, s.db.processedCmds.keys, now))
        assertEquals("applied", s.applyCmd("c-4", "price.set", CmdMap.bodyOf(ps), "أحمد"))
        assertEquals(35.0, s.db.items.first { x -> x.id == it.id }.salePrice)
        assertEquals("applied", s.applyCmd("c-5", "item.upsert", mapOf("barcode" to "555", "name" to "قماش", "qty" to "999"), "أحمد"))
        assertEquals(250, s.db.items.first { x -> x.id == it.id }.qty)   // qty للموجود مابتتطبقش
        // من غير اقتران: مرفوض
        s.revokePairKey()
        assertEquals("مفيش اقتران", CmdMap.verify(ps, "", emptySet(), now))
    }

    @Test fun asOfCountApply() {
        val s = newStore(); val m = manager(s)
        val it = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 100, 1, "555")
        s.sell(listOf(SaleLine(it.id, it.name, 100.0, 4)), m, null, Pay.CASH, 400.0)
        assertEquals(96, s.db.items.first { i -> i.id == it.id }.qty)
        // عدّ 100 قبل البيع بساعة → الرصيد الجديد = 100 + صافي الحركة بعد وقت العدّ (-4) = 96 (من غير فرق زائف)
        val past = java.time.LocalDateTime.now().minusHours(1).toString()
        val c = MobileCount(uuid = "c-asof", createdAt = nowStamp(), place = "shop", lines = listOf(MobileCountLine(lineId = "l1", name = "كفر", barcode = "555", countedQty = 100.0, countedAt = past)))
        s.importMobileCount(c)
        assertEquals(0, s.applyMobileCount("c-asof", m, mapOf("l1" to 100)))
        assertEquals(96, s.db.items.first { i -> i.id == it.id }.qty)
        assertEquals("applied", s.db.mobileCounts.first { x -> x.uuid == "c-asof" }.status)
        // countedAt فاضي = الرقم المطلق (السلوك القديم)
        val c2 = MobileCount(uuid = "c-abs", createdAt = nowStamp(), place = "shop", lines = listOf(MobileCountLine(lineId = "l2", name = "كفر", barcode = "555", countedQty = 100.0)))
        s.importMobileCount(c2)
        assertEquals(1, s.applyMobileCount("c-abs", m, mapOf("l2" to 100), reasons = mapOf(it.id to "جرد فعلي في المحل")))
        assertEquals(100, s.db.items.first { i -> i.id == it.id }.qty)
    }

    @Test fun meterUnitsScaleAndFractionalSale() {
        val s = newStore(); val m = manager(s)
        val base = s.addItem("قماش", "أقمشة", 50.0, 30.0, "2026-01-01", 1000, 1)
        val it = base.copy(unitType = "m").also { x -> s.upsertItem(x) }
        assertEquals(100, it.scale); assertEquals("متر", it.unitWord); assertTrue(it.loose)
        assertEquals("2.5", fmtQ(250, 100)); assertEquals("10", fmtQ(1000, 100))
        assertEquals(250, parseQ("2.5", 100)); assertEquals(50, parseQ("0.5", 100)); assertEquals(7, parseQ("0.07", 100))
        assertTrue(s.sell(listOf(SaleLine(it.id, it.name, 50.0, 250, 1, 100, "متر")), m, null, Pay.CASH, 125.0) > 0)
        assertEquals(750, s.db.items.first { i -> i.id == it.id }.qty)
    }

    // صنف جاي من الموبايل بيتعمل فورًا، من غير تكرار بالباركود، والطلبات القديمة pending بتتحول
    @Test fun phoneItemDraftAutoCreates() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("u1", "شاحن", "6221"))
        val it1 = s.db.items.first { it.barcode == "6221" }
        assertTrue(it1.needsCompletion); assertEquals(0.0, it1.salePrice, 0.0); assertEquals("أخرى", it1.group)
        assertEquals("approved", s.db.newItemDrafts.first { it.uuid == "u1" }.status)
        assertEquals(it1.id, s.db.newItemDrafts.first { it.uuid == "u1" }.createdItemId)
        s.importNewItemDraft(NewItemDraft("u2", "شاحن تاني", "6221"))   // نفس الباركود
        assertEquals(1, s.db.items.count { it.barcode == "6221" })
        assertEquals(it1.id, s.db.newItemDrafts.first { it.uuid == "u2" }.createdItemId)
    }

    // الصلاحيات: المدير معاه كله، الموظف معاه اللي اتفتحله بس، والمسح بيتفحص في الـStore
    @Test fun permissionsEnforced() {
        val s = newStore(); val m = manager(s)
        val emp = employee(s)
        assertTrue(m.allows("void")); assertFalse(emp.allows("void")); assertFalse(emp.allows("item.delete"))
        val e2 = emp.copy(perms = listOf("item.delete"))
        assertTrue(e2.allows("item.delete")); assertFalse(e2.allows("prices"))
        val item = s.addItem("سكر", "بقالة", 50.0, 10.0, "2026-01-01", 1, 1)
        s.deleteItem(item.id, emp)
        assertTrue(s.db.items.any { it.id == item.id })      // الموظف من غير صلاحية: مابيتمسحش
        s.deleteItem(item.id, e2)
        assertTrue(s.db.items.none { it.id == item.id })
    }

    // الفكة: الفاتورة بتتسجل عادي، والباقي رصيد للعميل، والدرج بيعد الكاش اللي دخل فعلًا، والموظف يقدر من غير صلاحية عملاء
    @Test fun changeLeftAsCredit() {
        val s = newStore(); val emp = employee(s)
        val item = s.addItem("سكر", "بقالة", 47.0, 10.0, "2026-01-01", 1, 1)
        val c = s.newCustomer("أحمد", "01012345678")
        val before = s.shiftFigures("", nowStamp(), 0.0).expected
        val id = s.sell(listOf(SaleLine(item.id, item.name, 47.0, 1)), emp, null, Pay.CASH, 50.0, customerId = c.id)
        assertTrue(id > 0)
        assertNull(s.addAdvance(c.id, 3.0, Pay.CASH, emp, "change", "فكة فاتورة #$id"))
        assertEquals(3.0, s.custCredit(c.id), 0.001)
        assertEquals(50.0, s.shiftFigures("", nowStamp(), 0.0).expected - before, 0.001)   // الدرج: 47 فاتورة + 3 فكة = الكاش المستلم
        assertNotNull(s.addAdvance(c.id, 5.0, Pay.CASH, emp, "advance", ""))                // رصيد مقدم عادي لسه محتاج صلاحية العملاء
    }

    // تحصيل عن فاتورة: لحد الدين "تحصيل فاتورة"، والزيادة "زيادة تحصيل فاتورة" على نفس الفاتورة؛ من غير فاتورة "تحصيل" عادي
    @Test fun collectAgainstInvoice() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("شاشة", "شاشات", 300.0, 200.0, "2026-01-01", 20, 1)
        s.upsertCustomer(Customer("c1", "عميل", "0100"))
        val inv = s.sell(listOf(SaleLine(item.id, item.name, 300.0, 2)), m, null, Pay.CREDIT, 0.0, customerId = "c1")
        assertEquals(600.0, s.invoiceDue(s.db.invoices.first { it.id == inv }), 0.001)
        assertNotNull(s.collect("c1", 100.0, Pay.CASH, m, 999L))
        assertNull(s.collect("c1", 700.0, Pay.CASH, m, inv))
        val st = s.statement("c1").map { it.text }
        // نص الكشف بيمشي على ltr() عشان علامة # ورقم الفاتورة في RTL — الاختبار لازم يقارن بنفس النص
        assertTrue(st.contains("تحصيل فاتورة ${ltr("#$inv")}")); assertTrue(st.contains("زيادة تحصيل فاتورة ${ltr("#$inv")}"))
        assertEquals(-100.0, s.balanceOf("c1"), 0.001)
        assertEquals(0, s.openInvoicesOf("c1").size)
        assertNull(s.collect("c1", 50.0, Pay.CASH, m))
        assertEquals("تحصيل", s.statement("c1").last().text)
    }

    // طاولات: طلب مفتوح بيتحفظ ويتنقل ويتضم ويتقفل، ومبيدخلش الفواتير ولا الدرج قبل ما يتقفل
    @Test fun tableOrdersLifecycle() {
        val s = newStore(); val m = manager(s)
        val tea = s.addItem("شاي", "مشروبات", 10.0, 3.0, "2026-01-01", 100, 1)
        val cola = s.addItem("كولا", "مشروبات", 15.0, 6.0, "2026-01-01", 100, 1)
        val drawerBefore = s.shiftFigures("", nowStamp(), 0.0).expected
        s.saveTableOrder(2, listOf(SaleLine(tea.id, tea.name, 10.0, 2), SaleLine(cola.id, cola.name, 15.0, 1)))
        assertEquals(35.0, s.orderOf(2)!!.total, 0.001)
        assertEquals(0, s.db.invoices.size)                                     // الطلب المفتوح مش فاتورة
        assertEquals(0, s.salesOf().size)
        assertEquals(drawerBefore, s.shiftFigures("", nowStamp(), 0.0).expected, 0.001)   // ولا في الدرج
        assertFalse(s.moveTable(2, 2))
        s.saveTableOrder(5, listOf(SaleLine(tea.id, tea.name, 10.0, 1)))
        assertFalse(s.moveTable(2, 5))                                          // مشغولة
        assertTrue(s.moveTable(2, 3))                                           // نقل لطاولة فاضية
        assertNull(s.orderOf(2))
        assertEquals(35.0, s.orderOf(3)!!.total, 0.001)
        val merged = s.mergeTables(3, 5, s.orderOf(3)!!.lines)                   // ضم 5 على 3
        assertNull(s.orderOf(5))
        assertEquals(2, merged.size)                                            // الشاي اتجمع في سطر واحد + الكولا
        assertEquals(3, s.orderOf(3)!!.lines.first { it.itemId == tea.id }.qty)
        assertEquals(45.0, s.orderOf(3)!!.total, 0.001)
        assertEquals(0, s.db.invoices.size)
        s.closeTable(3)
        assertNull(s.orderOf(3))
        assertEquals(0, s.db.invoices.size)
        val n0 = s.tablesN(); s.addTable(); assertEquals(n0 + 1, s.tablesN())
        assertEquals(8, n0)                                                      // الافتراضي 8 طاولات
    }

    // رسوم الخدمة: جوه الإجمالي ومخزنة على الفاتورة، والمرتجع بيرجع بنصيبه منها؛ ومن غيرها الفاتورة زي الأول
    @Test fun serviceChargeInTotal() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("شاي", "مشروبات", 10.0, 3.0, "2026-01-01", 100, 1)
        val id = s.sell(listOf(SaleLine(item.id, item.name, 10.0, 10)), m, null, Pay.CASH, 112.0, service = 12.0)
        assertTrue(id > 0)
        val inv = s.db.invoices.first { it.id == id }
        assertEquals(112.0, inv.total, 0.001)                                    // 100 + 12
        assertEquals(12.0, inv.service, 0.001)
        assertEquals(56.0, s.returnValue(inv, listOf(SaleLine(item.id, item.name, 10.0, 5))), 0.001)  // نص السعر + نص الرسوم
        val id2 = s.sell(listOf(SaleLine(item.id, item.name, 10.0, 5)), m, null, Pay.CASH, 50.0)
        val inv2 = s.db.invoices.first { it.id == id2 }
        assertEquals(0.0, inv2.service, 0.001)
        assertEquals(50.0, inv2.total, 0.001)
        assertEquals(50.0, s.returnValue(inv2, listOf(SaleLine(item.id, item.name, 10.0, 5))), 0.001) // من غير رسوم زي الأول
    }

    // المطبخ: الإرسال التاني ما يكررش، والزيادة بس اللي بتروح تاني؛ والفاتورة بتشيل رقم الطاولة
    @Test fun kitchenSendDoesNotDuplicate() {
        val s = newStore(); val m = manager(s)
        val tea = s.addItem("شاي", "مشروبات", 10.0, 3.0, "2026-01-01", 100, 1)
        s.saveTableOrder(2, listOf(SaleLine(tea.id, tea.name, 10.0, 2)))
        assertEquals(2, s.kitchenPending(2).single().qty)
        s.markKitchenSent(2)
        assertEquals(0, s.kitchenPending(2).size)                       // تاني مرة: مفيش جديد
        s.saveTableOrder(2, listOf(SaleLine(tea.id, tea.name, 10.0, 5)))
        assertEquals(3, s.kitchenPending(2).single().qty)               // اللي زاد بس
        s.markKitchenSent(2)
        assertEquals(0, s.kitchenPending(2).size)
        val id = s.sell(s.orderOf(2)!!.lines, m, null, Pay.CASH, 50.0, table = 2)
        assertEquals(2, s.db.invoices.first { it.id == id }.table)       // رقم الطاولة على الفاتورة
        val tk = s.sell(listOf(SaleLine(tea.id, tea.name, 10.0, 1)), m, null, Pay.CASH, 10.0, table = TAKE_FROM)
        assertEquals(TAKE_FROM, s.db.invoices.first { it.id == tk }.table)
    }

    // الإضافات: سعرها داخل في إجمالي السطر، وسطرين لنفس الصنف بإضافات مختلفة بيفضلوا منفصلين، والمطبخ بيفرّق بينهم
    @Test fun itemModsPricedAndSeparate() {
        val s = newStore(); val m = manager(s)
        val tea = s.addItem("شاي", "مشروبات", 10.0, 3.0, "2026-01-01", 100, 1)
        val milk = ItemMod("حليب", 5.0)
        val plain = SaleLine(tea.id, tea.name, 10.0, 2)
        val withMilk = SaleLine(tea.id, tea.name, 10.0, 1, mods = listOf(milk))
        assertEquals(20.0, plain.total, 0.001)
        assertEquals(15.0, withMilk.total, 0.001)                       // 10 + 5
        assertTrue(plain.lineKey != withMilk.lineKey)                   // سطرين مختلفين
        s.saveTableOrder(2, listOf(plain, withMilk))
        assertEquals(35.0, s.orderOf(2)!!.total, 0.001)
        assertEquals(2, s.kitchenPending(2).size)                       // المطبخ بيشوفهم سطرين
        s.markKitchenSent(2)
        s.saveTableOrder(2, listOf(plain.copy(qty = 3), withMilk))
        assertEquals(1, s.kitchenPending(2).size)                       // اللي زاد بس (شاي بدون إضافات)
        assertEquals(1, s.kitchenPending(2).single().qty)               // الزيادة بس (3 - 2 اللي اتبعتوا)
        val id = s.sell(listOf(withMilk), m, null, Pay.CASH, 15.0, table = 2)
        val inv = s.db.invoices.first { it.id == id }
        assertEquals(15.0, inv.total, 0.001)
        assertEquals("حليب", inv.lines.single().mods.single().name)
        assertEquals(15.0, s.returnValue(inv, listOf(withMilk)), 0.001)  // المرتجع بيرجع سعر الإضافة
    }

    // الميزان: الملصق اللي فيه كود بأصفار على الشمال يلاقي الصنف اللي كوده من غيرها (والعكس)
    @Test fun scaleLabelMatchesWithAndWithoutLeadingZeros() {
        val s = newStore()
        s.updateSettings { it.copy(looseItems = true) }
        val tomato = s.addItem("طماطم", "خضار", 15.0, 8.0, "2026-01-01", 0, 1, "01234")
        s.upsertItem(s.db.items.first { it.id == tomato.id }.copy(unitType = "kg"))
        val hit = s.parseScale("2101234007501")
        assertNotNull(hit)
        assertEquals(tomato.id, hit.first.id)
        assertEquals(750, hit.second)                                       // 750 جرام = 0.75 كيلو
        s.upsertItem(s.db.items.first { it.id == tomato.id }.copy(barcode = "1234"))
        assertEquals(tomato.id, s.parseScale("2101234007501")!!.first.id)    // الكود من غير أصفار برضه
    }

    // الميزان: البادئة الافتراضية رقم واحد ما تفشلش على ملصق بادئته رقمين (21/22/20)
    @Test fun scaleLabelWorksWithTwoDigitPrefixOnDefault() {
        val s = newStore()
        s.updateSettings { it.copy(looseItems = true) }
        val tomato = s.addItem("طماطم", "خضار", 15.0, 8.0, "2026-01-01", 0, 1, "01234")
        s.upsertItem(s.db.items.first { it.id == tomato.id }.copy(unitType = "kg"))
        assertEquals("2", s.db.settings.scalePrefix)                        // الافتراضي
        assertEquals(750, s.parseScale("2101234007501")!!.second)
        s.updateSettings { it.copy(scalePrefix = "21") }
        assertEquals(750, s.parseScale("2101234007501")!!.second)            // وبالبادئة الصح برضه
    }

    // الميزان: القراية الواحدة المطابقة للتقسيم المضبوط بتتقبل، ولو فيه قرايتين مختلفتين تحت تقسيمين
    // مسموحين بنرفض الملصق (عمره ما يدّي صنف غلط). التضييق هو اللي حلّ الغموض، مش خلق مشكلة.
    @Test fun scaleLabelRejectsAmbiguousReads() {
        val s = newStore()
        // شكلين مسموحين على نفس الملصق: (2 + 6 + 5 + تحقق) و(21 + 5 + 5 + تحقق)
        s.updateSettings { it.copy(looseItems = true, scalePrefix = "2", scaleCodeLen = 6, scaleValLen = 5) }
        val a = s.addItem("طماطم", "خضار", 15.0, 8.0, "2026-01-01", 0, 1, "01234")
        s.upsertItem(s.db.items.first { it.id == a.id }.copy(unitType = "kg"))
        // قراية واحدة بس: تتقبل
        assertEquals(a.id, s.parseScale("2101234007501")!!.first.id)
        // ضيفنا صنف تاني يخلي نفس الملصق ينفع يتقري بشكلين لصنفين → يترفض
        val b = s.addItem("خيار", "خضار", 10.0, 5.0, "2026-01-01", 0, 1, "101234")
        s.upsertItem(s.db.items.first { it.id == b.id }.copy(unitType = "kg"))
        assertNull(s.parseScale("2101234007501"))
    }

    // الميزان: سعر داخل الملصق (بالقرش) بيتحول لوزن بسعر الصنف
    @Test fun scaleLabelPriceMode() {
        val s = newStore()
        s.updateSettings { it.copy(looseItems = true, scaleMode = "price", scalePrefix = "21") }
        val tomato = s.addItem("طماطم", "خضار", 15.0, 8.0, "2026-01-01", 0, 1, "01234")
        s.upsertItem(s.db.items.first { it.id == tomato.id }.copy(unitType = "kg"))
        assertEquals(1500, s.parseScale("2101234022504")!!.second)            // 22.50 ج.م ÷ 15 = 1.5 كيلو
    }

    // الميزان: الملصق الحقيقي بيظبط شكل الملصق في الإعدادات لوحده
    @Test fun scaleLabelGuessFillsSettings() {
        val s = newStore()
        s.updateSettings { it.copy(looseItems = true) }
        val tomato = s.addItem("طماطم", "خضار", 15.0, 8.0, "2026-01-01", 0, 1, "01234")
        s.upsertItem(s.db.items.first { it.id == tomato.id }.copy(unitType = "kg"))
        val g = s.scaleLabelGuess("2101234007501")
        assertNotNull(g)
        assertEquals("21", g.prefix)
        assertEquals(5, g.codeLen)
        assertEquals(5, g.valLen)
        assertEquals(tomato.id, g.item.id)
        assertEquals(750, g.milli)
        assertNull(s.scaleLabelGuess("9999999999999"))                       // ملصق مش مطابق لأي صنف
    }

    // ٢٠) تغيير نوع النشاط بيفلتر الشاشات بس: نفس البيانات ونفس الأرقام ونفس التصدير قبل وبعد
    @Test fun businessTypeSwitchChangesViewsOnly() {
        val s = newStore(); val m = manager(s)
        assertTrue(s.setBusinessType("super", true))
        val item = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 0, 1)
        s.upsertCustomer(Customer("c1", "عميل", "0100"))
        s.upsertSupplier(Supplier("s1", "مورد", "0101"))
        s.startShift(m, 200.0)
        s.receiveGoods(listOf(GoodsLine(item.id, 100, 1, 10.0)), "shop", "مورد", Pay.CASH, m)
        s.sell(listOf(SaleLine(item.id, item.name, 20.0, 2)), m, null, Pay.CASH, 40.0)
        s.collect("c1", 25.0, Pay.CASH, m)
        s.addExpense("بوفيه", 12.0, "غدا", m)
        s.addCashTake(30.0, "سحب", m)
        s.paySupplierExpense(s.db.suppliers.first { it.id == "s1" }, 50.0, "", Pay.CASH, m)
        val before = shopSnapshot(s)
        // القسم مش قايمة مقفولة (قرار أستاذ عمرو): صنف «بقالة» في محل بلايستيشن مايمنعش التحويل،
        // والتحويل بيغيّر الشاشات بس والبيانات زي ما هي
        val why = s.switchBusinessTypeWhy("play")
        assertNull(why, "قسم من برّه النشاط مايقفلش التحويل: $why")
        assertEquals("play", s.db.settings.businessType, "التحويل ما اتمشيش")
        assertEquals(before, shopSnapshot(s))
        assertFalse(s.switchBusinessType("nope"))         // نوع مش موجود = مفيش تغيير
        assertEquals("play", s.db.settings.businessType)
    }

    /** كل رقم في المحل + محتوى التصدير كله (من غير سطر نوع النشاط نفسه) */
    private fun shopSnapshot(s: Store): String {
        val d = s.db
        val export = pos.data.ExcelExport.contentSignature(s).lineSequence().filterNot { it.contains("نوع النشاط") }.joinToString("\n")
        return listOf(
            "items=${d.items.size}:${s.liveItems.sumOf { it.qty }}:${s.liveItems.sumOf { it.wqty }}",
            "invoices=${d.invoices.size}:${s.revenueOf()}",
            "profit=${s.profitOf()}",
            "expenses=${s.expensesTotal()}:${d.expenses.size}",
            "collections=${d.collections.size}",
            "owed=${s.totalOwed()}",
            "suppliers=${d.suppliers.size}:${s.owedTo("s1")}",
            "shifts=${d.shifts.size}:${d.shifts.sumOf { it.expected }}",
            "takes=${d.cashTakes.size}:${d.drawerDeposits.size}",
            "export=$export"
        ).joinToString("\n")
    }

    // ١٦) تقرير اليوم بعد قفل الوردية بعد نص الليل: التحصيل والمصروف على يوم الوردية، والصافي في الدرج مضبوط
    @Test fun dayReportAfterMidnightCloseCountsTheShiftDay() {
        val dir = Files.createTempDirectory("postest").toFile()
        val s = Store(dir)
        val m = manager(s)
        s.upsertCustomer(Customer("c1", "عميل", "0100"))
        val item = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 0, 1)
        s.startShift(m, 100.0)
        // وردية بدأت ٥ عصر أمس (يعني عدّت نص الليل)
        val wd = LocalDate.now().minusDays(1).toString()
        val startedAt = s.db.shifts.last().startTs
        val f = java.io.File(dir, "shop.json")
        val raw = f.readText()
        val patched = Regex("\"startTs\"\\s*:\\s*\"${Regex.escape(startedAt)}\"").replaceFirst(raw, "\"startTs\":\"${wd}T17:00:00\"")
        assertTrue(patched != raw, "مش لاقي بداية الوردية في الملف")
        f.writeText(patched)
        val s2 = Store(dir)
        assertEquals(wd, s2.workDay())
        s2.receiveGoods(listOf(GoodsLine(item.id, 100, 1, 10.0)), "shop", "", Pay.VISA, m)   // الشراء بفيزا: مش من الدرج
        assertTrue(s2.sell(listOf(SaleLine(item.id, item.name, 20.0, 2)), m, null, Pay.CASH, 40.0) > 0)   // ٤٠ كاش
        assertNull(s2.collect("c1", 50.0, Pay.CASH, m))                                                     // تحصيل ٥٠ كاش
        s2.addExpense("بوفيه", 15.0, "عشاء", m)                                                           // مصروف ١٥ من الدرج
        s2.closeShift(m, 0.0, note = "عدّ الدرج آخر اليوم")
        // الوردية اتقفلت ومعندناش وردية مفتوحة — التقرير لسه على يوم الوردية
        assertNull(s2.anyOpenShift())
        assertEquals(wd, s2.reportDay())
        assertEquals(50.0, s2.collectedVia(Pay.CASH), 0.000001)
        assertEquals(15.0, s2.expensesVia(Pay.CASH), 0.000001)
        assertEquals(40.0, s2.revenueOf(), 0.000001)
        val rep = s2.buildDayReport()
        fun lineOf(needle: String) = rep.lineSequence().firstOrNull { it.contains(needle) } ?: ""
        fun numOf(t: String): Double = Regex("[0-9][0-9,]*(\\.[0-9]+)?").find(t.replace("\u200e", ""))?.value?.replace(",", "")?.toDouble() ?: -1.0
        val coll = numOf(lineOf("تحصيل ديون كاش دخل الدرج"))
        val exp = numOf(lineOf("مصروفات اليوم من الدرج"))
        val net = numOf(lineOf("الصافي في الدرج بعد المصروفات"))
        assertEquals(50.0, coll, 0.000001)                       // التحصيل داخل التقرير
        assertEquals(15.0, exp, 0.000001)                        // والمصروف كمان
        assertEquals(40.0 + coll - exp, net, 0.000001)            // صافي الدرج = مبيعات + تحصيل − مصروف
    }

    // ١٧) عكس مصروف من الدرج: الفلوس بترجع إيداع باسم المدير، مش حركة سالبة على الدرج
    @Test fun expenseReversalRecordsManagerDeposit() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 100.0)
        s.addExpense("نقل", 20.0, "توصيل", m)
        val e = s.db.expenses.first { it.type == "نقل" }
        s.closeShift(m, 0.0)
        assertNull(s.reverseExpense(e.id, "اتسجل بالغلط", m))
        assertEquals(1, s.db.drawerDeposits.size)
        val dep = s.db.drawerDeposits.first()
        assertEquals(20.0, dep.amount, 0.000001)
        assertEquals(m.name, dep.byName)                       // كل جنيه بيدخل الدرج له اسم
        assertEquals(e.id, dep.expenseId)
        val day = e.workDay.ifBlank { e.date }
        val moves = s.drawerMoves(day)
        assertEquals(1, moves.count { it.kind == "مصروف" })    // الأصل بس، القيد العكسي مش حركة درج
        assertEquals(1, moves.count { it.kind == "إيداع" })
        assertEquals(20.0, moves.first { it.kind == "إيداع" }.amount, 0.000001)
        assertEquals(0.0, moves.filter { it.kind != "فتح درج" }.sumOf { it.amount }, 0.000001)   // الدرج رجع زي ما كان
    }

    // ١٨) سداد المورد مايتعكش من شاشة المصروفات — الدفعة والرصيد لازم يتصلحوا مع بعض
    @Test fun supplierPaymentExpenseCannotBeReversedAlone() {
        val s = newStore(); val m = manager(s)
        s.upsertSupplier(Supplier("s1", "مورد", "0100"))
        s.startShift(m, 500.0)
        assertNull(s.paySupplierExpense(s.db.suppliers.first { it.id == "s1" }, 100.0, "", Pay.CASH, m))
        val e = s.db.expenses.first { it.type == "سداد مورد" }
        s.closeShift(m, 400.0)
        val msg = s.reverseExpense(e.id, "اتسجل بالغلط", m)
        assertNotNull(msg)
        assertTrue(msg!!.contains("سداد المورد"), msg)
        assertEquals(0, s.db.expenses.count { it.reversalOf == e.id })
        assertTrue(s.db.drawerDeposits.isEmpty())
    }

    // ١٩) كود الحضور: ٥ محاولات غلط = قفل دقيقة، محفوظ على القرص
    @Test fun attendanceCodeLocksAfterFiveAndPersists() {
        val dir = Files.createTempDirectory("postest").toFile()
        val s = Store(dir); manager(s); employee(s)
        repeat(4) { assertEquals("", s.userByCodeChecked("9999").second) }
        val (u5, msg5) = s.userByCodeChecked("9999")
        assertNull(u5)
        assertTrue(msg5.contains("استنى"), msg5)
        assertNull(s.userByCodeChecked("2222").first)          // الكود الصح مرفوض وقت القفل
        val s2 = Store(dir)
        assertTrue(s2.userByCodeChecked("2222").second.contains("استنى"))   // القفل عدّى إعادة التشغيل
        // القفل على الحضور كله: أي كود (حتى الصح) مرفوض لحد ما الدقيقة تخلص
        assertNull(s2.userByCodeChecked("1111").first)
        assertTrue(s2.userByCodeChecked("1111").second.contains("استنى"))
    }

}
