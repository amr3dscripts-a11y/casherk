package pos.data

import kotlinx.serialization.json.*

/**
 * صيغة ملف الجرد المشترك مع تطبيق الأندرويد (قسم 7 من لينك سبيك v0.2):
 * casherk-count-<uuid>.json في appDataFolder. الأندرويد بيكتبه مرة واحدة بحالة submitted
 * ومبيلمسوش تاني؛ ويندوز هو الكاتب الوحيد بعدها (status + result + rev أعلى)،
 * بنفس قاعدة ملفات الطلبات: قراءة قبل الكتابة، والملف كله بيتكتب، والحقول المجهولة بتتفضل (keep).
 *
 * عدّ أعمى: الملف مفيهوش رصيد النظام. الفرق بيتحسب على ويندوز مقابل الرصيد الحي وقت المراجعة،
 * وبيظهر للمدير بس. التطبيق بيخلي رصيد الصنف = العدّ الفعلي، والأصناف اللي ماتعدّتش مبتتغيرش.
 * countedQty بالقطع، وكسور الألف مسموحة للكيلو/اللتر (18000 = 18 كيلو).
 */
object CountMap {
    const val PREFIX = "casherk-count-"
    /** طلب اعتماد جرد من الموبايل: ملف منفصل بيكتبه الأندرويد مرة واحدة، وويندوز ينفذه على المخزون ويمسحه.
     *  الحالة النهائية بترجع في ملف الجرد نفسه (rev أعلى). البيلدات القديمة من الطرفين بتتجاهل البادئة دي. */
    const val APPLY_PREFIX = "casherk-countapply-"
    fun fileName(uuid: String) = "$PREFIX$uuid.json"
    fun uuidOf(name: String) = name.removePrefix(PREFIX).removeSuffix(".json")
    fun uuidOfApply(name: String) = name.removePrefix(APPLY_PREFIX).removeSuffix(".json")

    /** قايمة الاعتماد الجاية من الموبايل: lineId → الرصيد النهائي بالوحدة الأساسية. فاضية = مفيش تطبيق */
    fun applyMapOf(root: JsonObject): Map<String, Int> {
        val a = root["apply"] as? JsonObject ?: return emptyMap()
        return a.entries.mapNotNull { (k, v) ->
            val q = (v as? JsonPrimitive)?.intOrNull
            if (k.isBlank() || q == null || q < 0) null else k to q
        }.toMap()
    }

    /** سطور الاعتماد المرفوضة: قيمة مش رقم صحيح (كسر) أو سالبة — بتتسجل في نتيجة الجرد بدل التجاهل الصامت */
    fun rejectedOf(root: JsonObject): List<String> {
        val a = root["apply"] as? JsonObject ?: return emptyList()
        return a.entries.mapNotNull { (k, v) ->
            val q = (v as? JsonPrimitive)?.intOrNull
            if (k.isBlank() || q == null || q < 0) k else null
        }
    }

    private fun JsonObject.str(k: String) = this[k]?.let { if (it is JsonPrimitive) it.contentOrNull else null } ?: ""
    private fun JsonObject.int(k: String) = this[k]?.jsonPrimitive?.intOrNull ?: 0
    private fun JsonObject.dbl(k: String) = this[k]?.jsonPrimitive?.doubleOrNull ?: 0.0

    fun toJson(c: MobileCount, keep: JsonObject? = null): JsonObject {
        val m = LinkedHashMap<String, JsonElement>()
        keep?.forEach { (k, v) -> m[k] = v }
        m["schemaVersion"] = JsonPrimitive(1)
        m["id"] = JsonPrimitive(c.uuid)
        m["number"] = JsonPrimitive(c.number)
        m["name"] = JsonPrimitive(c.name)
        m["createdAt"] = JsonPrimitive(keep?.str("createdAt")?.takeIf { it.isNotBlank() } ?: c.createdAt)
        m["updatedAt"] = JsonPrimitive(nowStamp())
        m["submittedAt"] = JsonPrimitive(keep?.str("submittedAt")?.takeIf { it.isNotBlank() } ?: c.submittedAt)
        m["createdBy"] = JsonPrimitive(keep?.str("createdBy")?.takeIf { it.isNotBlank() } ?: "android")
        m["countedBy"] = JsonPrimitive(c.countedBy)
        m["place"] = JsonPrimitive(c.place)          // امتداد ويندوز: shop | wh (الافتراضي wh)
        if (c.kind.isNotBlank()) m["kind"] = JsonPrimitive(c.kind)   // random | full | group (اختياري من الأندرويد)
        m["rev"] = JsonPrimitive(c.rev)
        m["status"] = JsonPrimitive(c.status)
        m["note"] = JsonPrimitive(c.note)
        m["lines"] = JsonArray(c.lines.map { l ->
            buildJsonObject {
                put("lineId", l.lineId)
                if (l.itemId.isBlank()) put("itemId", JsonNull) else put("itemId", l.itemId)
                put("name", l.name); put("barcode", l.barcode)
                put("countedQty", l.countedQty); put("perPack", l.perPack); put("note", l.note)
                if (l.countedAt.isNotBlank()) put("countedAt", l.countedAt)
                if (l.unitWord.isNotBlank()) put("unitWord", l.unitWord)
                if (l.scale > 1) put("scale", l.scale)
                if (l.countedBase != 0.0) put("countedBase", l.countedBase)
            }
        })
        m["reviewedAt"] = JsonPrimitive(c.reviewedAt.ifBlank { null as String? })
        m["appliedAt"] = JsonPrimitive(c.appliedAt.ifBlank { null as String? })
        m["appliedBy"] = JsonPrimitive(c.appliedBy)
        m["result"] = buildJsonObject {
            put("matched", c.resMatched); put("unmatched", c.resUnmatched); put("diffLines", c.resDiff)
            if (c.resRejected.isNotEmpty()) put("rejectedLines", buildJsonArray { c.resRejected.forEach { add(it) } })
        }
        return JsonObject(m)
    }

    fun fromJson(root: JsonObject): MobileCount? {
        val uuid = root.str("id").takeIf { it.isNotBlank() } ?: return null
        val lines = (root["lines"] as? JsonArray)?.mapNotNull { el ->
            val l = el as? JsonObject ?: return@mapNotNull null
            val name = l.str("name")
            if (name.isBlank() && l.str("barcode").isBlank()) return@mapNotNull null
            MobileCountLine(
                lineId = l.str("lineId"), itemId = l.str("itemId"), name = name, barcode = l.str("barcode"),
                countedQty = l.dbl("countedQty"), perPack = l.int("perPack").coerceAtLeast(1), note = l.str("note"), countedAt = l.str("countedAt"),
                unitWord = l.str("unitWord"), scale = l.int("scale").coerceAtLeast(1), countedBase = l.dbl("countedBase")
            )
        } ?: emptyList()
        val st = root.str("status")
        val res = root["result"] as? JsonObject
        return MobileCount(
            uuid = uuid, number = root.str("number"), name = root.str("name"),
            createdAt = root.str("createdAt"), submittedAt = root.str("submittedAt"),
            countedBy = root.str("countedBy"), place = root.str("place").ifBlank { "wh" }, note = root.str("note"),
            kind = root.str("kind"),
            rev = root.int("rev"),
            status = if (st == "applied" || st == "discarded") st else "submitted",
            lines = lines,
            reviewedAt = root.str("reviewedAt"), appliedAt = root.str("appliedAt"), appliedBy = root.str("appliedBy"),
            resMatched = res?.int("matched") ?: 0, resUnmatched = res?.int("unmatched") ?: 0, resDiff = res?.int("diffLines") ?: 0,
            resRejected = (res?.get("rejectedLines") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        )
    }
}
