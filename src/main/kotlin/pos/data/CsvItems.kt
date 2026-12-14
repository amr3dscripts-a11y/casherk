package pos.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset

/** صف من ملف CSV للأصناف — زي ما اتقرا من الملف قبل أي تعديل */
data class CsvRow(
    val line: Int,
    val barcode: String = "",
    val name: String = "",
    val group: String = "",
    val unit: String = "",
    val sale: String = "",
    val buy: String = "",
    val qty: String = ""
)

/** فحص صف: اللي هيتسجل فعلًا، والتحذيرات، والقرار (add / update / skip) وليه */
data class CsvCheck(
    val row: CsvRow,
    val name: String,
    val group: String,
    val unit: String,
    val barcode: String,
    val sale: Double,
    val buy: Double,
    val qty: Int,
    val warnings: List<String> = emptyList(),
    val action: String = "add",          // add | update | skip
    val why: String = "",
    val existingId: String = "",
    val existingName: String = ""
)

/**
 * استيراد وتصدير الأصناف من ملف CSV.
 * بيقبل UTF-8 و Windows-1256 (ملفات Excel العربي بتطلع ANSI).
 * الأعمدة: الباركود (اختياري)، الاسم، القسم، الوحدة، سعر البيع، سعر الشراء، الكمية — وأي عمود زيادة بيتقرا ويتجاهل.
 */
object CsvItems {
    const val HEADER = "الباركود,الاسم,القسم,الوحدة,سعر البيع,سعر الشراء,الكمية"

    /** فك الترميز: UTF-8 الأول، ولو الملف مش UTF-8 سليم نقراه Windows-1256 */
    fun decode(bytes: ByteArray): String {
        val utf8 = runCatching {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()
        if (utf8 != null && utf8.isNotBlank()) return utf8
        return runCatching { String(bytes, Charset.forName("windows-1256")) }.getOrElse { String(bytes, Charsets.UTF_8) }
    }

    /** تقسيم سطر CSV — بيحترم علامات التنصيص والفواصل اللي جوه النص */
    fun split(line: String, sep: Char = ','): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && q && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                ch == '"' -> q = !q
                ch == sep && !q -> { out.add(sb.toString()); sb.clear() }
                else -> sb.append(ch)
            }
            i++
        }
        out.add(sb.toString())
        return out.map { it.trim() }
    }

    private fun normHead(s: String): String = s.trim().trimStart('\uFEFF').lowercase()
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ة", "ه").replace("ى", "ي")

    /** قراءة الملف لصفوف: بيدور على صف عناوين، ولو مفيش بيمشي بترتيب الأعمدة المعتاد */
    fun parse(text: String): List<CsvRow> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n').filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sep = if (lines[0].count { it == ';' } > lines[0].count { it == ',' }) ';' else ','
        val head = split(lines[0], sep).map { normHead(it) }
        fun col(vararg keys: String): Int = head.indexOfFirst { h -> keys.any { k -> h.contains(k) } }
        val bI = col("باركود", "barcode", "كود")
        val nI = col("اسم", "name", "صنف")
        val gI = col("قسم", "مجموعه", "group", "category")
        val uI = col("وحده", "unit")
        val sI = col("سعر البيع", "بيع", "sale", "sell")
        val cI = col("سعر الشراء", "شراء", "buy", "cost")
        val qI = col("كميه", "qty", "quantity", "عدد")
        val hasHeader = nI >= 0 || bI >= 0 || sI >= 0
        val from = if (hasHeader) 1 else 0
        fun at(c: List<String>, i: Int): String = if (i >= 0 && i < c.size) c[i] else ""
        return lines.drop(from).mapIndexedNotNull { k, raw ->
            val c = split(raw, sep)
            if (c.all { it.isBlank() }) return@mapIndexedNotNull null
            val r = k + from + 1
            if (hasHeader) CsvRow(r, at(c, bI), at(c, nI), at(c, gI), at(c, uI), at(c, sI), at(c, cI), at(c, qI))
            else CsvRow(r, at(c, 0), at(c, 1), at(c, 2), at(c, 3), at(c, 4), at(c, 5), at(c, 6))
        }
    }

    private fun unitOf(s: String): String = when (normHead(s)) {
        "كيلو", "كجم", "kg", "kilo", "كيلوجرام" -> "kg"
        "لتر", "l", "liter", "litre" -> "l"
        "متر", "m", "meter" -> "m"
        else -> "piece"
    }

    private fun scaleOf(u: String): Int = when (u) { "kg", "l" -> 1000; "m" -> 100; else -> 1 }

    private fun num(s: String): Double? = s.trim().replace(",", ".").replace("٫", ".").takeIf { it.isNotBlank() }?.toDoubleOrNull()

    /** الفحص قبل الاستيراد: بنقول لكل صف إيه اللي هيحصل عليه وليه */
    fun check(store: Store, rows: List<CsvRow>, updateExisting: Boolean): List<CsvCheck> {
        val s = store.db.settings
        val seen = HashMap<String, Int>()
        return rows.map { r ->
            val w = mutableListOf<String>()
            val name = r.name.trim()
            val bc = r.barcode.trim()
            val group = r.group.trim().ifBlank { "أخرى" }
            var unit = unitOf(r.unit)
            if (r.unit.isNotBlank() && unit == "piece" && normHead(r.unit) !in listOf("قطعه", "قطعة", "حبه", "piece", "pcs")) {
                w.add("وحدة مش معروفة: «${r.unit}» — هتتسجل قطعة")
            }
            // الأقسام اقتراحات: أي قسم بيدخل زي ما هو، والجديد بيتقال كملاحظة مش كمنع
            if (group !in BizSchema.groupsOf(s)) {
                w.add("قسم جديد «" + group + "» — اتسجل زي ما هو")
            }
            if (unit != "piece" && BusinessTypes.pieceOnly(s, group, false)) {
                w.add("الوحدة «${unitAr(unit)}» مش مسموحة في نوع المحل ده — هتتسجل قطعة")
                unit = "piece"
            }
            val sale = num(r.sale)
            val buy = num(r.buy) ?: 0.0
            val qty = num(r.qty)?.let { Math.round(it * scaleOf(unit)).toInt() } ?: 0
            if (sale == null && r.sale.isNotBlank()) w.add("سعر البيع مش رقم: «${r.sale}»")
            if (bc.isNotBlank() && (bc.length < 8 || bc.length > 14 || !bc.all { it.isDigit() })) w.add("باركود مش صح: «$bc»")
            var action = "add"
            var why = ""
            var exId = ""
            var exName = ""
            when {
                name.isBlank() -> { action = "skip"; why = "اسم فاضي" }
                sale == null -> { action = "skip"; why = "سعر البيع مش رقم" }
                sale <= 0 -> { action = "skip"; why = "سعر البيع صفر" }
            }
            if (bc.isNotBlank()) {
                val first = seen[bc]
                if (first != null) {
                    action = "skip"; why = "باركود مكرر في الملف (نفس باركود السطر $first)"; w.add("باركود مكرر")
                } else seen[bc] = r.line
                val ex = store.db.items.firstOrNull { !it.archived && (it.barcode.trim() == bc || it.packBarcode.trim() == bc) }
                if (ex != null && first == null) {
                    exId = ex.id; exName = ex.name
                    if (updateExisting) { action = "update"; w.add("موجود بالفعل: ${ex.name} — هيتحدّث السعر والكمية") }
                    else { action = "skip"; why = "الصنف موجود بنفس الباركود (${ex.name})" }
                }
            }
            CsvCheck(r, name, group, unit, bc, sale ?: 0.0, buy, qty, w, action, why, exId, exName)
        }
    }

    private fun unitAr(u: String): String = when (u) { "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "قطعة" }

    /** التنفيذ من ملف على الديسك */
    fun run(store: Store, file: File, updateExisting: Boolean): ImportResult {
        val text = runCatching { decode(file.readBytes()) }.getOrElse {
            return ImportResult("items", file.name, issues = listOf(ImportIssue(0, "مقدرتش أقرا الملف — اتأكد إنه ملف نصي CSV")))
        }
        return runRows(store, file.name, parse(text), updateExisting)
    }

    /** التنفيذ من صفوف متقراة قبل كده (نفس اللي اتعرضت في المعاينة) */
    fun runRows(store: Store, fileName: String, rows: List<CsvRow>, updateExisting: Boolean): ImportResult {
        if (rows.isEmpty()) return ImportResult("items", fileName, issues = listOf(ImportIssue(0, "الملف فاضي — مفيش صفوف فيه")))
        val checks = check(store, rows, updateExisting)
        val toAdd = mutableListOf<Item>()
        val issues = mutableListOf<ImportIssue>()
        var updated = 0
        var skipped = 0
        checks.forEach { c ->
            when (c.action) {
                "add" -> {
                    if (c.warnings.isNotEmpty()) issues += ImportIssue(c.row.line, c.warnings.joinToString(" — ") + " (اتضاف)", "", c.name)
                    toAdd += Item(
                        id = java.util.UUID.randomUUID().toString().substring(0, 8),
                        name = c.name,
                        group = c.group,
                        salePrice = c.sale,
                        buyPrice = c.buy,
                        buyDate = today(),
                        qty = c.qty,
                        lowAt = 2,
                        barcode = c.barcode,
                        unitType = c.unit,
                        addedAt = today()
                    )
                }
                "update" -> {
                    val old = store.db.items.firstOrNull { it.id == c.existingId }
                    if (old == null) { skipped++; issues += ImportIssue(c.row.line, "الصنف اتغيّر قبل ما نحدّثه — اتخطى", "", c.name) }
                    else {
                        store.upsertItem(old.copy(salePrice = c.sale, buyPrice = c.buy, qty = c.qty, unitType = c.unit))
                        updated++
                    }
                }
                else -> { skipped++; issues += ImportIssue(c.row.line, "${c.why} — اتخطى", c.existingId, c.existingName.ifBlank { c.name }) }
            }
        }
        if (toAdd.isNotEmpty()) store.importAppend(items = toAdd)
        val notes = mutableListOf<String>()
        if (updated > 0) notes += "اتحدّث $updated صنف موجود (السعر والكمية)"
        val groups = checks.filter { it.action != "skip" }.map { it.group }.distinct()
        val addedGroups = groups.filter { g -> store.db.settings.groups.none { it == g } && store.db.items.none { it.group == g } }
        if (addedGroups.isNotEmpty()) notes += "أقسام جديدة اتضافت: " + addedGroups.joinToString("، ")
        return ImportResult("items", fileName, toAdd.size, skipped, issues, notes, updated)
    }

    /** قالب فاضي بنفس الأعمدة — المستخدم يملا ويرجع يرفع */
    fun template(store: Store): File {
        val f = File(ExcelExport.dir(store), "قالب-أصناف.csv")
        runCatching { f.writeText("\uFEFF" + HEADER + "\n" + "6221031234567,شاي سنجل,مشروبات,قطعة,10,0,50\n") }
        return f
    }

    /** تصدير الأصناف بنفس أعمدة القالب (UTF-8 مع BOM عشان Excel يفتح العربي صح) */
    fun exportItems(store: Store): File {
        val f = File(ExcelExport.dir(store), "casherk-items-${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.append("\uFEFF").append(HEADER).append("\n")
        store.db.items.filter { !it.archived }.forEach { i ->
            val q = i.qty.toDouble() / scaleOf(i.unitType)
            val qs = if (q == Math.floor(q)) q.toInt().toString() else String.format(java.util.Locale.ROOT, "%.3f", q).trimEnd('0').trimEnd('.')
            fun esc(s: String) = if (s.contains(',') || s.contains('"')) "\"" + s.replace("\"", "\"\"") + "\"" else s
            sb.append(esc(i.barcode)).append(',')
                .append(esc(i.name)).append(',')
                .append(esc(i.group)).append(',')
                .append(unitAr(i.unitType)).append(',')
                .append(if (i.salePrice == Math.floor(i.salePrice)) i.salePrice.toInt().toString() else i.salePrice.toString()).append(',')
                .append(if (i.buyPrice == Math.floor(i.buyPrice)) i.buyPrice.toInt().toString() else i.buyPrice.toString()).append(',')
                .append(qs).append('\n')
        }
        runCatching { f.writeText(sb.toString()) }
        return f
    }
}
