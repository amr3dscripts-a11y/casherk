package pos

import kotlinx.serialization.json.*
import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * الصلاحية الإجبارية (ملف ٠٤ §٢.١): تاريخ الصلاحية إجباري على بند الاستلام في الأقسام اللي بتفسد بس.
 * القايمة في ملف المخطط (types.super.perishable) مش في الكود. قسم مش في القايمة، أو صنف من غير قسم = اختياري.
 */
class ExpiryRequiredTest {
    private fun store(): Store {
        val s = Store(Files.createTempDirectory("expiry").toFile())
        s.updateSettings { it.copy(businessType = "super") }
        return s
    }
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun qtyOf(s: Store, id: String) = s.db.items.first { i -> i.id == id }.qty

    /** يفتح المخزن من نفس المجلد بعد ما يغيّر قسم الصنف في الملف — الأصناف القديمة اللي من غير قسم */
    private fun reopenWithGroupCleared(dir: File, itemId: String): Store {
        val f = File(dir, "shop.json")
        val root = Json.parseToJsonElement(f.readText()).jsonObject
        val items = root["items"]!!.jsonArray.map { el ->
            val o = el.jsonObject
            if (o["id"]!!.jsonPrimitive.content == itemId) JsonObject(o + ("group" to JsonPrimitive(""))) else o
        }
        f.writeText(JsonObject(root + ("items" to JsonArray(items))).toString())
        return Store(dir)
    }

    @Test fun perishableGroupNeedsAnExpiryDate() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 0, 2)
        // بند من غير تاريخ في قسم بيفسد: مرفوض، والرسالة بتسمّي القسم والصنف
        val err = s.receiveGoods(listOf(GoodsLine(milk.id, 10, 1, 15.0)), "مورد", "", Pay.OUTSIDE, m)
        assertNotNull(err, "لازم يترفض بند من غير تاريخ في قسم بيفسد")
        assertTrue(err.contains("ألبان وأجبان"), "الرسالة لازم تسمّي القسم — كانت: $err")
        assertTrue(err.contains("لبن"), "الرسالة لازم تسمّي البند — كانت: $err")
        assertEquals(0, qtyOf(s, milk.id), "البند المرفوض مايدخلش المخزون")

        // ونفس البند بتاريخ صلاحية: يعدّي ويتسجل على الطبقة
        assertNull(s.receiveGoods(listOf(GoodsLine(milk.id, 10, 1, 15.0, expiry = "2027-03-01")), "مورد", "", Pay.OUTSIDE, m))
        assertEquals(10, qtyOf(s, milk.id))
    }

    @Test fun aGroupOutsideTheListStaysOptional() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val rice = s.addItem("رز", "بقالة جافة", 30.0, 25.0, "", 0, 2)
        assertNull(s.receiveGoods(listOf(GoodsLine(rice.id, 10, 1, 25.0)), "مورد", "", Pay.OUTSIDE, m), "قسم مش في قايمة اللي بيفسد: التاريخ اختياري")
        assertEquals(10, qtyOf(s, rice.id))
    }

    @Test fun anItemWithNoGroupStaysOptional() {
        val dir = Files.createTempDirectory("expiry").toFile()
        val s0 = Store(dir)
        s0.updateSettings { it.copy(businessType = "super") }
        val m0 = manager(s0)
        val thing = s0.addItem("حاجة", "بقالة جافة", 10.0, 8.0, "", 0, 2)
        // صنف من غير قسم خالص (زي الأصناف القديمة): مايتطلبش تاريخ
        val s = reopenWithGroupCleared(dir, thing.id)
        s.startShift(s.db.users.first { u -> u.role == "manager" }, 5000.0)
        val m = s.db.users.first { u -> u.role == "manager" }
        assertEquals("", s.db.items.first { i -> i.id == thing.id }.group)
        assertNull(s.receiveGoods(listOf(GoodsLine(thing.id, 5, 1, 8.0)), "مورد", "", Pay.OUTSIDE, m), "صنف من غير قسم: التاريخ اختياري")
        assertEquals(5, qtyOf(s, thing.id))
    }
}
