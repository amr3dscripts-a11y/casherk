package pos.data

import kotlinx.serialization.json.*

/**
 * تحويل طلب التوريد لصيغة الملف المشترك casherk-po-<uuid>.json (نفس صيغة تطبيق الأندرويد).
 * الملف بيتكتب في appDataFolder في درايف بتاع البرنامج.
 * أي حقل جاي من الموبايل ومش عارفينه بيفضل زي ما هو (keep).
 */
object PoMap {
    const val PREFIX = "casherk-po-"
    fun fileName(uuid: String) = "$PREFIX$uuid.json"
    fun uuidOf(name: String) = name.removePrefix(PREFIX).removeSuffix(".json")

    /** حالة عندنا ← حالة في الملف (المسودة تفضل مسودة، والمتبعت بيبقى sent) */
    fun remoteStatus(s: String) = when (s) {
        "draft" -> "draft"; "pending" -> "sent"; "partial" -> "partial"; "received" -> "received"
        "canceled", "cancelled" -> "canceled"; else -> "sent"
    }

    /** حالة في الملف ← حالتنا */
    fun localStatus(s: String) = when (s) {
        "draft" -> "draft"; "sent" -> "pending"; "partial" -> "partial"; "received" -> "received"
        "canceled", "cancelled" -> "canceled"; else -> "pending"
    }

    private fun JsonObject.str(k: String) = this[k]?.let { if (it is JsonPrimitive) it.contentOrNull else null } ?: ""
    private fun JsonObject.int(k: String) = this[k]?.jsonPrimitive?.intOrNull ?: 0
    private fun JsonObject.dbl(k: String) = this[k]?.jsonPrimitive?.doubleOrNull ?: 0.0

    fun toJson(o: PurchaseOrder, items: List<Item>, keep: JsonObject? = null): JsonObject {
        val m = LinkedHashMap<String, JsonElement>()
        keep?.forEach { (k, v) -> m[k] = v }
        val created = keep?.str("createdAt")?.takeIf { it.isNotBlank() } ?: o.updatedAt.ifBlank { nowStamp() }
        m["schemaVersion"] = JsonPrimitive(1)
        m["id"] = JsonPrimitive(o.uuid)
        m["number"] = JsonPrimitive(o.number)
        m["createdAt"] = JsonPrimitive(created)
        m["updatedAt"] = JsonPrimitive(o.updatedAt.ifBlank { nowStamp() })
        m["createdBy"] = JsonPrimitive(o.createdBy.ifBlank { "windows" })
        m["rev"] = JsonPrimitive(o.rev)
        m["supplier"] = buildJsonObject {
            put("id", o.supplierId); put("name", o.supplierName); put("phone", o.supplierPhone)
        }
        m["status"] = JsonPrimitive(remoteStatus(o.status))
        m["note"] = JsonPrimitive(o.note)
        m["lines"] = JsonArray(o.lines.map { l ->
            val it = items.firstOrNull { i -> i.id == l.itemId }
            buildJsonObject {
                put("lineId", l.lineId)
                put("itemId", l.itemId)
                put("name", l.name)
                put("barcode", it?.barcode ?: "")
                put("unit", if (l.isPack) "pack" else "piece")
                put("orderedQty", l.qty)
                put("expectedPackBuyPrice", l.price)
                put("perPack", if (l.isPack) l.unit else 1)
                put("receivedQty", l.receivedQty)
                put("actualPackBuyPrice", l.actualPrice)
                put("appliedQty", l.applied)
            }
        })
        m["sentAt"] = JsonPrimitive(o.sentAt)
        m["receivedAt"] = JsonPrimitive(o.receivedDate)
        return JsonObject(m)
    }

    fun fromJson(root: JsonObject, items: List<Item>, suppliers: List<Supplier>): PurchaseOrder? {
        val uuid = root.str("id").takeIf { it.isNotBlank() } ?: return null
        val sup = root["supplier"] as? JsonObject
        val supName = sup?.str("name") ?: ""
        val supPhone = sup?.str("phone") ?: ""
        val supId = sup?.str("id") ?: ""
        val supLocal = suppliers.firstOrNull { it.id == supId }
            ?: suppliers.firstOrNull { supName.isNotBlank() && it.name.trim() == supName.trim() }
        val lines = (root["lines"] as? JsonArray)?.mapNotNull { el ->
            val l = el as? JsonObject ?: return@mapNotNull null
            val name = l.str("name")
            val barcode = l.str("barcode")
            val itemId = l.str("itemId")
            val match = items.firstOrNull { it.id == itemId }
                ?: items.firstOrNull { barcode.isNotBlank() && (it.barcode == barcode || it.packBarcode == barcode) }
                ?: items.firstOrNull { name.isNotBlank() && it.name.trim() == name.trim() }
            val perPack = l.int("perPack").coerceAtLeast(1)
            val unit = if (l.str("unit") == "pack") (if (perPack > 1) perPack else (match?.perPack?.takeIf { p -> p > 1 } ?: 1)) else 1
            val qty = l.int("orderedQty")
            if (qty <= 0 && l.int("receivedQty") <= 0) return@mapNotNull null
            OrderLine(
                itemId = match?.id ?: itemId, name = match?.name ?: name, qty = qty, receivedQty = l.int("receivedQty"),
                unit = unit, price = l.dbl("expectedPackBuyPrice"),
                lineId = l.str("lineId").ifBlank { java.util.UUID.randomUUID().toString().take(8) },
                applied = 0, actualPrice = l.dbl("actualPackBuyPrice")
            )
        } ?: emptyList()
        val date = root.str("createdAt").take(10).ifBlank { today() }
        return PurchaseOrder(
            id = 0, supplierId = supLocal?.id ?: supId, supplierName = supLocal?.name ?: supName,
            supplierPhone = supPhone.ifBlank { supLocal?.phone ?: "" }, date = date, lines = lines,
            status = localStatus(root.str("status")), receivedDate = root.str("receivedAt").take(10),
            place = "shop", uuid = uuid, number = root.str("number"), note = root.str("note"),
            createdBy = root.str("createdBy").ifBlank { "android" }, rev = root.int("rev"),
            updatedAt = root.str("updatedAt"), sentAt = root.str("sentAt")
        )
    }
}
