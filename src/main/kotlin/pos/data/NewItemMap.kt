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
            decidedAt = root.str("decidedAt"), decidedBy = root.str("decidedBy"), createdItemId = root.str("createdItemId")
        )
    }
}
