package pos

import pos.data.*
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** الموبايل بقى يبعت مع طلب الصنف: الكمية وسعر البيع وسعر الشراء والمكان.
 *  الاختبارات دي بتتأكد إن الكمبيوتر بيستخدمهم، وإن الطلبات القديمة من غيرهم سلوكها ما اتغيرش. */
class PhoneDraftFieldsTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("phonedraft").toFile())

    // ١) سعر وكمية ومكان «محل» → صنف كامل بالسعر والرصيد في المحل، ومش «محتاج إكمال»
    @Test fun pricesAndQtyFromPhoneBecomeARealItem() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("p1", "شاحن ٢٥ وات", "6221001", qty = 12.0, sellPrice = 250.0, buyPrice = 180.0, place = "shop"))
        val it = s.db.items.first { it.barcode == "6221001" }
        assertEquals(250.0, it.salePrice, 0.0)
        assertEquals(180.0, it.buyPrice, 0.0)
        assertEquals(12, it.qty)          // في المحل
        assertEquals(0, it.wqty)          // مفيش حاجة في المخزن
        assertFalse(it.needsCompletion)   // بقى صنف كامل
        assertEquals("approved", s.db.newItemDrafts.first { d -> d.uuid == "p1" }.status)
    }

    // ٢) مكان «مخزن» → الرصيد يروح للمخزن مش للمحل
    @Test fun warehousePlacePutsTheQtyInTheWarehouse() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("p2", "كابل", "6221002", qty = 7.0, sellPrice = 60.0, buyPrice = 40.0, place = "warehouse"))
        val it = s.db.items.first { it.barcode == "6221002" }
        assertEquals(0, it.qty)
        assertEquals(7, it.wqty)
    }

    // ٣) طلب قديم من غير الحقول (زي اللي على درايف من النسخ القديمة) = نفس السلوك القديم بالحرف
    @Test fun oldDraftWithoutFieldsKeepsTheOldBehaviour() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("p3", "شاحن قديم", "6221003"))
        val it = s.db.items.first { it.barcode == "6221003" }
        assertEquals(0.0, it.salePrice, 0.0)
        assertEquals(0.0, it.buyPrice, 0.0)
        assertEquals(0, it.qty)
        assertTrue(it.needsCompletion)
    }

    // ٤) سعر بيع صفر لكن سعر شراء موجود = لسه محتاج إكمال (السعر اللي بيوقف البيع)
    @Test fun buyPriceAloneStillNeedsCompletion() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("p4", "صنف نصّه", "6221004", qty = 3.0, buyPrice = 90.0))
        val it = s.db.items.first { it.barcode == "6221004" }
        assertEquals(90.0, it.buyPrice, 0.0)
        assertEquals(3, it.qty)
        assertTrue(it.needsCompletion)
    }

    // ٥) نفس ملف الموبايل بالحرف (المفاتيح اللي بيكتبها الأندرويد) بيتقرا صح
    @Test fun phoneJsonIsParsedWithAllFields() {
        val json = """
        {"schemaVersion":1,"id":"9f1c2d3e","number":"NI-20261226-0130-3E","name":"لمبة ليد",
         "barcode":"6221005","createdAt":"2026-12-26T01:30:00+02:00","updatedAt":"2026-12-26T01:30:00+02:00",
         "createdBy":"android","rev":1,"status":"submitted","note":"",
         "qty":4,"sellPrice":75.5,"buyPrice":50,"place":"shop"}
        """.trimIndent()
        val root = Json.parseToJsonElement(json).jsonObject
        val d = NewItemMap.fromJson(root)
        assertEquals("9f1c2d3e", d?.uuid)
        assertEquals("لمبة ليد", d?.name)
        assertEquals("6221005", d?.barcode)
        assertEquals("pending", d?.status)
        assertEquals(4.0, d?.qty ?: -1.0, 0.0)
        assertEquals(75.5, d?.sellPrice ?: -1.0, 0.0)
        assertEquals(50.0, d?.buyPrice ?: -1.0, 0.0)
        assertEquals("shop", d?.place)
    }

    // ٦) ملف قديم من غير مفاتيح الأسعار بيتقرا بأصفار (مش بيرمي استثناء ومش بيكسر المزامنة)
    @Test fun oldJsonWithoutNewKeysParsesToZeros() {
        val json = """{"schemaVersion":1,"id":"old1","name":"حاجة قديمة","barcode":"6221006","createdAt":"2026-12-01T10:00:00+02:00","status":"submitted"}"""
        val d = NewItemMap.fromJson(Json.parseToJsonElement(json).jsonObject)
        assertEquals(0.0, d?.qty ?: -1.0, 0.0)
        assertEquals(0.0, d?.sellPrice ?: -1.0, 0.0)
        assertEquals(0.0, d?.buyPrice ?: -1.0, 0.0)
        assertEquals("", d?.place)
    }
}
