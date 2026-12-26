package pos.data

import kotlinx.serialization.json.*

/**
 * صيغة ملف طلب الصنف الجديد المشترك مع تطبيق الأندرويد:
 * casherk-newitem-<uuid>.json في appDataFolder. الأندرويد بيكتبه مرة واحدة بحالة pending
 * (اسم + باركود بس) ومبيلمسوش تاني؛ ويندوز هو الكاتب الوحيد بعدها (status + decidedAt + createdItemId)،
 * بنفس قاعدة ملفات الجرد والطلبات: قراءة قبل الكتابة، والملف كله بيتكتب، والحقول المجهولة بتتفضل (keep).
 */
object NewItemMap {
    const val PREFIX = "casherk-newitem-"
    fun fileName(uuid: String) = "$PREFIX$uuid.json"
    fun uuidOf(name: String) = name.removePrefix(PREFIX).removeSuffix(".json")

    private fun JsonObject.str(k: String) = this[k]?.let { if (it is JsonPrimitive) it.contentOrNull else null } ?: ""

    /** رقم من الملف: بيقبل int أو double أو نص رقمي، وأي حاجة تانية = 0 (الطلب القديم من غير المفتاح = 0) */
    private fun JsonObject.num(k: String): Double =
        this[k]?.let { if (it is JsonPrimitive) it.contentOrNull?.trim()?.toDoubleOrNull() else null } ?: 0.0

    /** عدد صحيح من الملف: نفس القاعدة (int أو double أو نص رقمي)، وأي حاجة تانية = 0 */
    private fun JsonObject.int(k: String): Int = Math.round(num(k)).toInt()

    fun toJson(x: NewItemDraft, keep: JsonObject? = null): JsonObject {
        val m = LinkedHashMap<String, JsonElement>()
        keep?.forEach { (k, v) -> m[k] = v }
        m["schemaVersion"] = JsonPrimitive(1)
        m["id"] = JsonPrimitive(x.uuid)
        m["name"] = JsonPrimitive(x.name)
        m["barcode"] = JsonPrimitive(x.barcode)
        m["createdAt"] = JsonPrimitive(keep?.str("createdAt")?.takeIf { it.isNotBlank() } ?: x.ts)
        m["updatedAt"] = JsonPrimitive(nowStamp())
        m["createdBy"] = JsonPrimitive(keep?.str("createdBy")?.takeIf { it.isNotBlank() } ?: "android")
        m["status"] = JsonPrimitive(when (x.status) { "approved" -> "added"; "dismissed" -> "discarded"; else -> "submitted" })
        m["decidedAt"] = JsonPrimitive(x.decidedAt.ifBlank { null as String? })
        m["decidedBy"] = JsonPrimitive(x.decidedBy)
        if (x.createdItemId.isNotBlank()) m["createdItemId"] = JsonPrimitive(x.createdItemId)
        // الحقول اللي جاية من الموبايل بتفضل في الملف زي ما هي (keep فوق بيحفظها، وده بيضمنها لو الملف اتكتب من عندنا)
        if (x.qty != 0.0) m["qty"] = JsonPrimitive(x.qty)
        if (x.sellPrice != 0.0) m["sellPrice"] = JsonPrimitive(x.sellPrice)
        if (x.buyPrice != 0.0) m["buyPrice"] = JsonPrimitive(x.buyPrice)
        if (x.place.isNotBlank()) m["place"] = JsonPrimitive(x.place)
        // وحدة الكمية: بنكتبها بس لو ليها معنى، فالملفات القديمة والقطعة العادية مابيتضافش ليها مفاتيح جديدة
        if (x.unitWord.isNotBlank()) m["unitWord"] = JsonPrimitive(x.unitWord)
        if (x.scale > 1) m["scale"] = JsonPrimitive(x.scale)
        return JsonObject(m)
    }

    fun fromJson(root: JsonObject): NewItemDraft? {
        val uuid = root.str("id").takeIf { it.isNotBlank() } ?: return null
        val name = root.str("name")
        val barcode = root.str("barcode")
        if (name.isBlank() && barcode.isBlank()) return null
        val st = root.str("status")
        return NewItemDraft(
            uuid = uuid, name = name, barcode = barcode, ts = root.str("createdAt"),
            status = when (st) { "approved", "added" -> "approved"; "dismissed", "discarded" -> "dismissed"; else -> "pending" },
            decidedAt = root.str("decidedAt"), decidedBy = root.str("decidedBy"), createdItemId = root.str("createdItemId"),
            qty = root.num("qty"), sellPrice = root.num("sellPrice"), buyPrice = root.num("buyPrice"), place = root.str("place"),
            // الموبايل بقى يبعت وحدة الكمية ومعاملها. فاضي أو صفر أو أي حاجة مش رقم = قطعة × 1
            unitWord = root.str("unitWord").trim(), scale = root.int("scale").let { if (it > 0) it else 1 }
        )
    }
}
