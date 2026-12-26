package pos

import pos.data.*
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** الموبايل بقى يبعت وحدة الكمية (unitWord) ومعاملها (scale) مع طلب الصنف الجديد.
 *  الاختبارات دي بتتأكد إن الكمية بتتخزن بالوحدة الأساسية والوحدة بتتحط على الصنف،
 *  وإن الطلبات القديمة (من غير المفتاحين) لسه قطعة × 1 بنفس السلوك القديم. */
class PhoneDraftUnitTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("phoneunit").toFile())

    // ١) صنف بالكيلو: الموبايل بعت ٢٥٠٠ جرام بوحدة كيلو → الصنف كيلو والرصيد ٢٥٠٠ جرام = ٢.٥ كجم
    @Test fun kiloDraftStoresBaseGramsWithKiloUnit() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("u1", "سكر", "7001001", qty = 2500.0, sellPrice = 40.0, buyPrice = 32.0,
            place = "shop", unitWord = "kg", scale = 1000))
        val it = s.db.items.first { it.barcode == "7001001" }
        assertEquals("kg", it.unitType)
        assertEquals(1000, it.scale)
        assertEquals("كيلو", it.unitWord)
        assertEquals(2500, it.qty)                  // جرام، مش قطع
        assertEquals("2.5 كيلو", fmtQty(it.qty, it.scale, it.unitWord))
        assertFalse(it.needsCompletion)
    }

    // ٢) صنف بالقطعة: الوحدة قطعة والمعامل ١ والكمية زي ما هي
    @Test fun pieceDraftStaysPieces() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("u2", "شاحن", "7001002", qty = 12.0, sellPrice = 250.0, buyPrice = 180.0,
            place = "shop", unitWord = "piece", scale = 1))
        val it = s.db.items.first { it.barcode == "7001002" }
        assertEquals("piece", it.unitType)
        assertEquals(1, it.scale)
        assertEquals(12, it.qty)
    }

    // ٣) طلب قديم من غير unitWord/scale (زي اللي على درايف من النسخ القديمة) = قطعة × ١ بالحرف
    @Test fun oldDraftWithoutUnitIsAPiece() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("u3", "شاحن قديم", "7001003"))
        val it = s.db.items.first { it.barcode == "7001003" }
        assertEquals("piece", it.unitType)
        assertEquals(1, it.scale)
        assertEquals(0, it.qty)
        assertTrue(it.needsCompletion)
    }

    // ٤) ملف JSON من غير المفتاحين بيتقرا قطعة × ١ (ومش بيرمي استثناء)
    @Test fun oldJsonWithoutUnitKeysParsesAsPiece() {
        val json = """{"schemaVersion":1,"id":"old2","name":"حاجة قديمة","barcode":"7001004","createdAt":"2026-12-01T10:00:00+02:00","status":"submitted","qty":5}"""
        val d = NewItemMap.fromJson(Json.parseToJsonElement(json).jsonObject)
        assertEquals("", d?.unitWord)
        assertEquals(1, d?.scale)
        assertEquals("piece", unitTypeFromPhone(d?.unitWord ?: ""))
    }

    // ٥) ملف الموبايل بالمفاتيح الجديدة بيتقرا صح، والكتابة بتحافظ عليهم
    @Test fun phoneJsonParsesUnitFieldsAndKeepsThem() {
        val json = """
        {"schemaVersion":1,"id":"u5","name":"سكر","barcode":"7001005","createdAt":"2026-12-26T02:00:00+02:00",
         "status":"submitted","qty":2500,"sellPrice":40,"buyPrice":32,"place":"shop","unitWord":"kg","scale":1000}
        """.trimIndent()
        val d = NewItemMap.fromJson(Json.parseToJsonElement(json).jsonObject)!!
        assertEquals("kg", d.unitWord)
        assertEquals(1000, d.scale)
        assertEquals(2500.0, d.qty, 0.0)
        val back = NewItemMap.toJson(d)
        assertEquals("kg", back["unitWord"]?.toString()?.trim('"'))
        assertEquals("1000", back["scale"]?.toString())
    }

    // ٦) صنف قطعة عادي: ملفه مابيتضافش ليه مفاتيح وحدة جديدة (شكل الملف القديم زي ما هو)
    @Test fun pieceDraftJsonHasNoUnitKeys() {
        val back = NewItemMap.toJson(NewItemDraft("u6", "كابل", "7001006", qty = 3.0, sellPrice = 60.0))
        assertNull(back["unitWord"])
        assertNull(back["scale"])
    }

    // ٧) scale غلط أو صفر → يرجع لـ ١، والوحدة تفضل من unitWord
    @Test fun badScaleFallsBackToOne() {
        val zero = NewItemMap.fromJson(Json.parseToJsonElement(
            """{"id":"u7","name":"سكر","barcode":"7001007","status":"submitted","qty":2500,"unitWord":"kg","scale":0}""").jsonObject)!!
        assertEquals(1, zero.scale)
        val neg = NewItemMap.fromJson(Json.parseToJsonElement(
            """{"id":"u8","name":"سكر","barcode":"7001008","status":"submitted","qty":2500,"unitWord":"kg","scale":-5}""").jsonObject)!!
        assertEquals(1, neg.scale)
        val junk = NewItemMap.fromJson(Json.parseToJsonElement(
            """{"id":"u9","name":"سكر","barcode":"7001009","status":"submitted","qty":2500,"unitWord":"kg","scale":"مش رقم"}""").jsonObject)!!
        assertEquals(1, junk.scale)
        // الوحدة نفسها بتفضل كيلو، والكمية بتفضل بالوحدة الأساسية
        val s = newStore()
        s.importNewItemDraft(junk)
        val it = s.db.items.first { it.barcode == "7001009" }
        assertEquals("kg", it.unitType)
        assertEquals(1000, it.scale)
        assertEquals(2500, it.qty)
    }

    // ٨) كيلو + مكان «مخزن»: الرصيد في المخزن بالجرام والوحدة كيلو
    @Test fun kiloDraftGoesToWarehouseInGrams() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("u10", "سكر", "7001010", qty = 2500.0, sellPrice = 40.0, buyPrice = 32.0,
            place = "warehouse", unitWord = "kg", scale = 1000))
        val it = s.db.items.first { it.barcode == "7001010" }
        assertEquals(0, it.qty)
        assertEquals(2500, it.wqty)
        assertEquals("kg", it.unitType)
    }

    // ٩) صنف بالمتر: المعامل ١٠٠ (٢.٥ متر = ٢٥٠ سم)
    @Test fun meterDraftUsesCentimeters() {
        val s = newStore()
        s.importNewItemDraft(NewItemDraft("u11", "سلك", "7001011", qty = 250.0, sellPrice = 30.0, buyPrice = 20.0,
            place = "shop", unitWord = "m", scale = 100))
        val it = s.db.items.first { it.barcode == "7001011" }
        assertEquals("m", it.unitType)
        assertEquals(100, it.scale)
        assertEquals(250, it.qty)
        assertEquals("2.5 متر", fmtQty(it.qty, it.scale, it.unitWord))
    }

    // ١٠) كلمة عربي جاية مكان الوحدة (كيلو) بتتفهم زي kg
    @Test fun arabicUnitWordIsUnderstood() {
        assertEquals("kg", unitTypeFromPhone("كيلو"))
        assertEquals("l", unitTypeFromPhone("لتر"))
        assertEquals("m", unitTypeFromPhone("متر"))
        assertEquals("piece", unitTypeFromPhone(""))
        assertEquals("piece", unitTypeFromPhone("علبة"))
    }

    // ١١) المحل اللي نشاطه مابيسمحش بالكيلو: مانسجلش ٢٥٠٠ «قطعة» — الصنف يتعمل من غير رصيد ومحتاج إكمال
    @Test fun refusedUnitDoesNotFakePieces() {
        val s = newStore()
        s.setBusinessType("play", true)
        s.importNewItemDraft(NewItemDraft("u12", "سكر", "7001012", qty = 2500.0, sellPrice = 40.0, buyPrice = 32.0,
            place = "shop", unitWord = "kg", scale = 1000))
        val it = s.db.items.first { it.barcode == "7001012" }
        assertEquals("piece", it.unitType)
        assertEquals(0, it.qty)
        assertEquals(0, it.wqty)
        assertTrue(it.needsCompletion)
        // الكمية والوحدة لسه محفوظين في الطلب نفسه
        val d = s.db.newItemDrafts.first { it.uuid == "u12" }
        assertEquals("kg", d.unitWord)
        assertEquals(2500.0, d.qty, 0.0)
    }

    // ١٢) نفس الطلب في سوبر ماركت (الكيلو مسموح) بيتعمل بالوحدة والرصيد
    @Test fun supermarketAcceptsKiloDraft() {
        val s = newStore()
        s.setBusinessType("super", true)
        s.importNewItemDraft(NewItemDraft("u13", "سكر", "7001013", qty = 2500.0, sellPrice = 40.0, buyPrice = 32.0,
            place = "shop", unitWord = "kg", scale = 1000))
        val it = s.db.items.first { it.barcode == "7001013" }
        assertEquals("kg", it.unitType)
        assertEquals(2500, it.qty)
        assertEquals("2.5 كيلو", fmtQty(it.qty, it.scale, it.unitWord))
    }
}
