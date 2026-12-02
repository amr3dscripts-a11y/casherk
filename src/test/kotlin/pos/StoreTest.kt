package pos

import pos.data.*
import java.nio.file.Files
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

    @Test fun moneyFormats() {
        assertEquals("0", money(0.0))
        assertEquals("1,234.50", money(1234.5))
        assertEquals("-250.25", money(-250.25))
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
        s.receiveGoods(listOf(GoodsLine(item.id, 20, 1, 60.0)), "shop", "", Pay.CASH, s.db.users.first { it.role == "manager" })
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
        assertNotNull(s.closeShift(m, 600.0))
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
        val n = s.applyMobileCount("c1", m, mapOf("l1" to 7))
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
        val n = s.applyMobileCount("c9", null, map, byName = "أحمد")
        assertEquals(1, n)
        val done = s.db.mobileCounts.first { it.uuid == "c9" }
        assertEquals("applied", done.status)
        assertEquals("أحمد", done.appliedBy)
        assertEquals(4, s.db.items.first { it.id == item.id }.qty)
        // idempotent: نفس الطلب تاني مابيغيرش حاجة
        assertEquals(0, s.applyMobileCount("c9", null, map, byName = "أحمد"))
        assertEquals(4, s.db.items.first { it.id == item.id }.qty)
        // ملف جرد جاي من الموبايل بحالة submitted بيقرأ submitted (إصلاح الاستيراد)
        val cntJson = CountMap.toJson(MobileCount(uuid = "c10", createdAt = nowStamp(), lines = listOf(MobileCountLine(lineId = "l1", name = "كفر", barcode = "555", countedQty = 1.0))))
        assertEquals("submitted", CountMap.fromJson(cntJson)?.status)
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
}
