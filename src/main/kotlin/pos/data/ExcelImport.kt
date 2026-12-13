package pos.data

import org.w3c.dom.Element
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/** مشكلة في صف أثناء الاستيراد: بنقول الصف والسبب، ومابنخبيهاش */
data class ImportIssue(val row: Int, val text: String, val itemId: String = "", val itemName: String = "")

/** نتيجة الاستيراد: اتضاف كام، واتخطى كام (لأنه موجود)، والمشاكل بالتفصيل */
data class ImportResult(
    val section: String,
    val file: String,
    val added: Int = 0,
    val skipped: Int = 0,
    val issues: List<ImportIssue> = emptyList(),
    val notes: List<String> = emptyList(),  // تغييرات مش مشاكل: بنقولها بالكلام العادي (زي إعداد اتغيّر)
    val updated: Int = 0                    // أصناف موجودة اتحدّث سعرها وكميتها (استيراد CSV)
)

/**
 * قراءة ملف xlsx من غير مكتبات: الملف زيب، بنفك الشيتات بـ XML.
 * بيفهم النص المباشر (inlineStr) والنص المشترك (sharedStrings) لأن Excel بيحول بينهم لما الملف يتفتح ويتحفظ.
 */
class XlsxRead(file: File) {
    private val rowsBySheet = LinkedHashMap<String, List<Map<String, String>>>()

    init {
        ZipFile(file).use { z ->
            fun text(name: String): String? = z.getEntry(name)?.let { e -> z.getInputStream(e).readBytes().toString(Charsets.UTF_8) }
            val shared = mutableListOf<String>()
            text("xl/sharedStrings.xml")?.let { xml ->
                val list = parse(xml).getElementsByTagName("si")
                for (i in 0 until list.length) {
                    val el = list.item(i) as Element
                    val ts = el.getElementsByTagName("t")
                    val sb = StringBuilder()
                    for (j in 0 until ts.length) sb.append(ts.item(j).textContent)
                    shared += sb.toString()
                }
            }
            val wb = text("xl/workbook.xml") ?: return@use
            val relsXml = text("xl/_rels/workbook.xml.rels") ?: return@use
            val rels = HashMap<String, String>()
            val relList = parse(relsXml).getElementsByTagName("Relationship")
            for (i in 0 until relList.length) {
                val el = relList.item(i) as Element
                rels[el.getAttribute("Id")] = el.getAttribute("Target")
            }
            val sheets = parse(wb).getElementsByTagName("sheet")
            for (i in 0 until sheets.length) {
                val el = sheets.item(i) as Element
                val name = el.getAttribute("name")
                val rid = el.getAttribute("r:id").ifBlank { el.getAttribute("id") }
                val target = rels[rid] ?: continue
                val path = if (target.startsWith("/")) target.drop(1) else "xl/" + target.removePrefix("xl/")
                val xml = text(path) ?: continue
                rowsBySheet[name] = readSheet(xml, shared)
            }
        }
    }

    private fun parse(xml: String) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
    }.newDocumentBuilder().parse(xml.byteInputStream(Charsets.UTF_8))

    private fun readSheet(xml: String, shared: List<String>): List<Map<String, String>> {
        val doc = parse(xml)
        val out = mutableListOf<Map<String, String>>()
        val rows = doc.getElementsByTagName("row")
        var header: List<String>? = null
        for (r in 0 until rows.length) {
            val row = rows.item(r) as Element
            val cells = row.getElementsByTagName("c")
            val byCol = LinkedHashMap<Int, String>()
            for (c in 0 until cells.length) {
                val cell = cells.item(c) as Element
                val idx = colIndex(cell.getAttribute("r"))
                val t = cell.getAttribute("t")
                val v = when (t) {
                    "inlineStr" -> {
                        val ts = cell.getElementsByTagName("t")
                        val sb = StringBuilder(); for (k in 0 until ts.length) sb.append(ts.item(k).textContent); sb.toString()
                    }
                    "s" -> {
                        val vEls = cell.getElementsByTagName("v")
                        val n = if (vEls.length > 0) vEls.item(0).textContent.trim().toIntOrNull() ?: -1 else -1
                        if (n in shared.indices) shared[n] else ""
                    }
                    else -> {
                        val vEls = cell.getElementsByTagName("v")
                        if (vEls.length > 0) vEls.item(0).textContent else ""
                    }
                }
                byCol[idx] = v
            }
            if (byCol.isEmpty()) continue
            if (header == null) {
                header = (0..(byCol.keys.maxOrNull() ?: 0)).map { byCol[it]?.trim() ?: "" }
                continue
            }
            val map = LinkedHashMap<String, String>()
            header.forEachIndexed { i, h -> if (h.isNotBlank()) map[h] = (byCol[i] ?: "").trim() }
            if (map.values.any { it.isNotBlank() }) out += map
        }
        return out
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break }
        return n - 1
    }

    fun sheet(name: String): List<Map<String, String>> = rowsBySheet[name] ?: emptyList()

    /** أسماء الصفحات اللي في الملف — بنستخدمها نتأكد إن الملف بتاع القسم الصح */
    val sheetNames: List<String> get() = rowsBySheet.keys.toList()
}

/** استيراد من Excel: بيضيف الناقص بس. مابيعدّلش ومابيمسحش ومابيكررش حاجة موجودة */
object ExcelImport {

    /** صفحة كل قسم في ملف Excel */
    private val sheetBySection = mapOf(
        "items" to "الأصناف", "customers" to "العملاء", "invoices" to "الفواتير",
        "purchases" to "المشتريات", "returns" to "المرتجعات", "expenses" to "المصروفات", "debts" to "سداد الآجل",
        "wastes" to "الهالك", "shifts" to "الورديات", "cashtakes" to "سحب الإيراد",
        "suppliers" to "الموردين", "settings" to "الإعدادات"
    )

    /** اسم القسم بصيغة الملف: «ملف أصناف» */
    private val fileLabelBySheet = mapOf(
        "الأصناف" to "أصناف", "العملاء" to "عملاء", "الفواتير" to "فواتير",
        "المشتريات" to "مشتريات", "المرتجعات" to "مرتجعات", "المصروفات" to "مصروفات", "سداد الآجل" to "سداد آجل",
        "الهالك" to "هالك", "الورديات" to "ورديات", "سحب الإيراد" to "سحب إيراد",
        "الموردين" to "موردين", "الإعدادات" to "إعدادات"
    )

    fun sheetOf(section: String): String? = sheetBySection[section]

    fun sectionTitle(section: String): String = sheetBySection[section] ?: section

    /** صفحات الملف، أو فاضي لو الملف مش مقروء */
    fun sheetsOf(file: File): List<String> = runCatching { XlsxRead(file).sheetNames }.getOrDefault(emptyList())

    /** الملف ده بتاع القسم؟ null يعني مش عارفين نقراه */
    fun matchesSection(file: File, section: String): Boolean? {
        val want = sheetOf(section) ?: return true
        val names = sheetsOf(file)
        if (names.isEmpty()) return null
        return want in names
    }

    private fun num(s: String?): Double? = s?.trim()?.replace(",", "")?.takeIf { it.isNotBlank() }?.toDoubleOrNull()
    private fun int(s: String?): Int? = num(s)?.toInt()

    private fun scaleOf(u: String): Int = when (u) { "kg", "l" -> 1000; "m" -> 100; else -> 1 }

    /** الكمية في الملف بالوحدة اللي الناس بتشوفها (1.5 كيلو) — بنحولها للوحدة الصغرى (1500) */
    private fun baseQty(s: String?, scale: Int): Int = Math.round((num(s) ?: 0.0) * scale).toInt()

    private fun unitOf(s: String?): String = when (s?.trim()) {
        "كيلو", "kg" -> "kg"; "لتر", "l" -> "l"; "متر", "m" -> "m"; else -> "piece"
    }

    fun items(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("الأصناف")
        if (rows.isEmpty()) return ImportResult("items", file.name, issues = listOf(ImportIssue(0, "الصفحة «الأصناف» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Item>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val name = r["الاسم"]?.trim().orEmpty()
            val code = r["الكود"]?.trim().orEmpty()
            val bc = r["الباركود"]?.trim().orEmpty()
            if (name.isBlank()) { issues += ImportIssue(rowNo, "الصف مالوش اسم صنف"); return@forEachIndexed }
            val sale = num(r["سعر البيع"])
            val buy = num(r["سعر الشراء"])
            if (sale == null || buy == null) {
                issues += ImportIssue(rowNo, "سعر البيع أو الشراء مش رقم في صف «$name»")
                return@forEachIndexed
            }
            if (code.isNotBlank() && (db.items.any { it.code.equals(code, true) } || toAdd.any { it.code.equals(code, true) })) {
                // الكود بيتولّد لكل محل لوحده، فاسترجاع محل في محل فيه أصناف بيصطدم.
                // قبل كده كان بيتخطى في صمت — والمحل لازم يعرف الصنف اللي اتنط وليه.
                issues += ImportIssue(rowNo, "الكود $code مستخدم بالفعل لصنف تاني، فالصف «$name» اتخطى")
                skipped++; return@forEachIndexed
            }
            if (bc.isNotBlank()) {
                val owner = db.items.firstOrNull { it.barcode.trim() == bc || it.packBarcode.trim() == bc }
                    ?: toAdd.firstOrNull { it.barcode.trim() == bc }
                if (owner != null) {
                    if (owner.name.trim() == name) { skipped++; return@forEachIndexed }
                    issues += ImportIssue(rowNo, "الصنف ده متسجل قبل كده باسم «${owner.name}» — الباركود $bc مستخدم عنده، فالصف ده اتخطى", owner.id, owner.name)
                    skipped++
                    return@forEachIndexed
                }
            }
            if (db.items.any { it.name.trim() == name && it.group.trim() == (r["المجموعة"]?.trim() ?: "أخرى") }) {
                skipped++; return@forEachIndexed
            }
            val ut = unitOf(r["الوحدة"])
            // المخطط: صف بوحدة من نشاط تاني مايتسجلش، وبيتقال للمدير في تقرير الاستيراد.
            // القسم مش قايمة مقفولة: أي قسم بيدخل زي ما هو، والقسم الغريب عن النشاط بيتقال كملاحظة بس.
            val rowGroup = r["المجموعة"]?.trim().takeUnless { it.isNullOrBlank() } ?: "أخرى"
            val schemaWhy = run {
                val sch = BizSchema.of(db.settings)
                val tLabel = BusinessTypes.of(BusinessTypes.effective(db.settings)).label
                if (ut !in sch.units) "الوحدة «" + BizSchema.unitAr(ut) + "» مش من نشاط «" + tLabel + "» — المسموح: " + sch.units.joinToString("، ") { BizSchema.unitAr(it) } else null
            }
            if (schemaWhy != null) { issues += ImportIssue(rowNo, schemaWhy); skipped++; return@forEachIndexed }
            if (rowGroup !in BizSchema.of(db.settings).groups) issues += ImportIssue(rowNo, "قسم جديد «" + rowGroup + "» اتسجل زي ما هو — الأقسام الجاهزة للنشاط: " + BizSchema.of(db.settings).groups.joinToString("، "))
            val sc = scaleOf(ut)
            toAdd += Item(
                id = java.util.UUID.randomUUID().toString().substring(0, 8),
                name = name,
                group = r["المجموعة"]?.trim().takeUnless { it.isNullOrBlank() } ?: "أخرى",
                salePrice = sale, buyPrice = buy,
                buyDate = r["تاريخ الشراء"]?.trim().orEmpty(),
                qty = baseQty(r["كمية المحل"], sc),
                wqty = baseQty(r["كمية المخزن"], sc),
                lowAt = int(r["الحد الأدنى"]) ?: 2,
                code = code,
                soldCount = int(r["اتبيع (عدد)"]) ?: 0,
                barcode = bc,
                perPack = (int(r["في العلبة"]) ?: 1).coerceAtLeast(1),
                wholePrice = num(r["سعر الجملة"]) ?: 0.0,
                unitType = ut,
                models = (r["موديلات"] ?: "").split("،", ",").map { it.trim() }.filter { it.isNotBlank() },
                addedAt = today()
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(items = toAdd)
        return ImportResult("items", file.name, toAdd.size, skipped, issues)
    }

    fun customers(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("العملاء")
        if (rows.isEmpty()) return ImportResult("customers", file.name, issues = listOf(ImportIssue(0, "الصفحة «العملاء» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Customer>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val name = r["الاسم"]?.trim().orEmpty()
            val phone = r["التليفون"]?.trim().orEmpty()
            if (name.isBlank()) { issues += ImportIssue(rowNo, "الصف مالوش اسم عميل"); return@forEachIndexed }
            val dup = (phone.isNotBlank() && (db.customers.any { it.phone.trim() == phone } || toAdd.any { it.phone == phone })) ||
                db.customers.any { it.name.trim() == name } || toAdd.any { it.name.trim() == name }
            if (dup) { skipped++; return@forEachIndexed }
            toAdd += Customer(
                id = java.util.UUID.randomUUID().toString().substring(0, 8),
                name = name, phone = phone,
                limit = num(r["الحد الأقصى"]) ?: 0.0,
                barcode = r["الباركود"]?.trim().orEmpty()
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(customers = toAdd)
        return ImportResult("customers", file.name, toAdd.size, skipped, issues)
    }

    fun invoices(store: Store, file: File): ImportResult {
        val read = XlsxRead(file)
        val rows = read.sheet("الفواتير")
        if (rows.isEmpty()) return ImportResult("invoices", file.name, issues = listOf(ImportIssue(0, "الصفحة «الفواتير» مش موجودة في الملف أو فاضية")))
        val linesByInv = read.sheet("بنود الفواتير").groupBy { int(it["رقم الفاتورة"]) ?: -1 }
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Invoice>()
        var skipped = 0
        val db = store.db
        // الفاتورة على صنف مش موجود = فاتورة ناقصة. بنرفض الملف كله قبل ما نكتب أي حاجة
        val missingItems = linkedSetOf<String>()
        val missingCusts = linkedSetOf<String>()
        rows.forEach { r ->
            val no = int(r["رقم الفاتورة"]) ?: -1
            (linesByInv[no] ?: emptyList()).forEach { lr ->
                val nm = lr["الصنف"]?.trim().orEmpty()
                if (nm.isNotBlank() && db.items.none { it.name.trim() == nm }) missingItems += nm
            }
            val cn = r["العميل"]?.trim().orEmpty()
            if ((num(r["الآجل"]) ?: 0.0) > 0.004 && cn.isNotBlank() && db.customers.none { it.name.trim() == cn }) missingCusts += cn
        }
        if (missingItems.isNotEmpty()) return ImportResult("invoices", file.name, issues = listOf(ImportIssue(0,
            "الملف ده فيه فواتير على أصناف مش موجودة عندك (زي «${missingItems.first()}») — استورد الأصناف الأول، وماتغيرش أي حاجة.")))
        if (missingCusts.isNotEmpty()) return ImportResult("invoices", file.name, issues = listOf(ImportIssue(0,
            "الملف ده فيه آجل على عملاء مش موجودين عندك (زي «${missingCusts.first()}») — استورد العملاء الأول، وماتغيرش أي حاجة.")))
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم الفاتورة"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم الفاتورة مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.invoices.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val total = num(r["الإجمالي"])
            if (total == null) { issues += ImportIssue(rowNo, "إجمالي الفاتورة مش رقم"); return@forEachIndexed }
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            val ts = if (date.isNotBlank()) (date + "T" + time.ifBlank { "00:00" } + ":00") else nowStamp()
            val lines = (linesByInv[idNum] ?: emptyList()).mapNotNull { lr ->
                val nm = lr["الصنف"]?.trim().orEmpty()
                if (nm.isBlank()) return@mapNotNull null
                val item = db.items.firstOrNull { it.name.trim() == nm }
                val uCell = lr["الوحدة"]?.trim().orEmpty()
                // سطر علبة: الكمية عدد علب، والوحدة عدد القطع اللي في العلبة
                val pack = if (uCell.startsWith("علبة")) Regex("\\d+").find(uCell)?.value?.toIntOrNull()?.coerceAtLeast(1) ?: 1 else 0
                val ut = item?.unitType ?: unitOf(uCell)
                val sc = if (pack > 0) 1 else scaleOf(ut)
                val rawQty = num(lr["الكمية"]) ?: 1.0
                SaleLine(
                    itemId = item?.id ?: "", name = nm,
                    price = num(lr["سعر الوحدة"]) ?: 0.0,
                    qty = if (pack > 0) Math.round(rawQty).toInt() else Math.round(rawQty * sc).toInt(),
                    unit = if (pack > 0) pack else 1, scale = sc,
                    unitWord = when (ut) { "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "" },
                    cost = (num(lr["التكلفة"]) ?: -1.0).let { if (it < 0) (item?.buyPrice ?: -1.0) else it }
                )
            }
            val credit = num(r["الآجل"]) ?: 0.0
            val custName = r["العميل"]?.trim().orEmpty()
            val cust = if (custName.isNotBlank()) db.customers.firstOrNull { it.name.trim() == custName } else null
            toAdd += Invoice(
                id = id, ts = ts, lines = lines, total = total, status = "sale",
                sellerName = r["الكاشير"]?.trim().orEmpty(),
                discount = num(r["الخصم"]) ?: 0.0,
                payMethod = if (credit > 0.004) "credit" else ExcelExport.methodOf(r["طريقة الدفع"] ?: ""),
                paid = num(r["المدفوع"]) ?: 0.0,
                customerName = custName,
                customerId = cust?.id ?: "",
                delivery = r["توصيل"]?.trim() == "نعم",
                owed = credit
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(invoices = toAdd, nextInvoice = toAdd.maxOf { it.id } + 1)
        return ImportResult("invoices", file.name, toAdd.size, skipped, issues)
    }

    fun purchases(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("المشتريات")
        if (rows.isEmpty()) return ImportResult("purchases", file.name, issues = listOf(ImportIssue(0, "الصفحة «المشتريات» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Purchase>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم العملية"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم العملية مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.purchases.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val total = num(r["الإجمالي"])
            if (total == null) { issues += ImportIssue(rowNo, "إجمالي العملية مش رقم"); return@forEachIndexed }
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            toAdd += Purchase(
                id = id, ts = if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(),
                date = date, place = if (r["المكان"]?.trim() == "المخزن") "wh" else "shop",
                supplier = r["المورد"]?.trim().orEmpty(),
                lines = (r["الوصف"] ?: "").split("،", ",").map { it.trim() }.filter { it.isNotBlank() },
                total = total,
                payMethod = ExcelExport.methodOf(r["طريقة الدفع"] ?: ""), byName = r["الموظف"]?.trim().orEmpty(),
                kind = if (r["النوع"]?.trim() == "مرتجع") "return" else "",
                returnId = int(r["المرتجع"])?.toLong() ?: 0L,
                supplierId = r["كود المورد"]?.trim().orEmpty()
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(purchases = toAdd)
        return ImportResult("purchases", file.name, toAdd.size, skipped, issues)
    }

    fun returns(store: Store, file: File): ImportResult {
        val read = XlsxRead(file)
        val rows = read.sheet("المرتجعات")
        if (rows.isEmpty()) return ImportResult("returns", file.name, issues = listOf(ImportIssue(0, "الصفحة «المرتجعات» مش موجودة في الملف أو فاضية")))
        val linesByRet = read.sheet("بنود المرتجعات").groupBy { int(it["رقم المرتجع"]) ?: -1 }
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<ReturnRec>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم المرتجع"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم المرتجع مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.returns.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["القيمة"])
            if (amount == null) { issues += ImportIssue(rowNo, "قيمة المرتجع مش رقم"); return@forEachIndexed }
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            val lines = (linesByRet[idNum] ?: emptyList()).mapNotNull { lr ->
                val nm = lr["الصنف"]?.trim().orEmpty()
                if (nm.isBlank()) return@mapNotNull null
                val item = db.items.firstOrNull { it.name.trim() == nm }
                val uCell = lr["الوحدة"]?.trim().orEmpty()
                val pack = if (uCell.startsWith("علبة")) Regex("\\d+").find(uCell)?.value?.toIntOrNull()?.coerceAtLeast(1) ?: 1 else 0
                val ut = item?.unitType ?: unitOf(uCell)
                val sc = if (pack > 0) 1 else scaleOf(ut)
                val rawQty = num(lr["الكمية"]) ?: 1.0
                SaleLine(
                    itemId = item?.id ?: "", name = nm,
                    price = num(lr["سعر الوحدة"]) ?: 0.0,
                    qty = if (pack > 0) Math.round(rawQty).toInt() else Math.round(rawQty * sc).toInt(),
                    unit = if (pack > 0) pack else 1, scale = sc,
                    unitWord = when (ut) { "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "" },
                    cost = (num(lr["التكلفة"]) ?: -1.0).let { if (it < 0) (item?.buyPrice ?: -1.0) else it }
                )
            }
            toAdd += ReturnRec(
                id = id, ts = if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(), date = date,
                invoiceId = int(r["الفاتورة"])?.toLong() ?: 0L, lines = lines, amount = amount,
                origMethod = ExcelExport.methodOf(r["طريقة الدفع"] ?: ""), refund = num(r["اتردّ كاش"]) ?: 0.0,
                creditReduced = num(r["اتخصم من الآجل"]) ?: 0.0,
                byName = r["الكاشير"]?.trim().orEmpty(), reason = r["السبب"]?.trim().orEmpty(),
                damaged = r["تالف"]?.trim() == "نعم",
                customerId = db.customers.firstOrNull { it.name.trim() == (r["العميل"]?.trim() ?: "") }?.id ?: ""
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(returns = toAdd)
        return ImportResult("returns", file.name, toAdd.size, skipped, issues)
    }

    fun expenses(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("المصروفات")
        if (rows.isEmpty()) return ImportResult("expenses", file.name, issues = listOf(ImportIssue(0, "الصفحة «المصروفات» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Expense>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم المصروف"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم المصروف مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.expenses.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["المبلغ"])
            if (amount == null) { issues += ImportIssue(rowNo, "مبلغ المصروف مش رقم"); return@forEachIndexed }
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            toAdd += Expense(
                id = id, date = date, type = r["النوع"]?.trim().orEmpty(), amount = amount,
                note = r["ملاحظة"]?.trim().orEmpty(), by = r["الموظف"]?.trim().orEmpty(),
                paidFrom = ExcelExport.methodOf(r["اتدفع من"] ?: ""), paidTo = r["اتدفع لمين"]?.trim().orEmpty(),
                ts = if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(),
                purchaseId = int(r["مرتبط بمشتريات"])?.toLong() ?: 0L
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(expenses = toAdd)
        return ImportResult("expenses", file.name, toAdd.size, skipped, issues)
    }

    /** تحصيلات وسداد الآجل — بتحتاج العملاء موجودين قبلها، وإلا الرصيد يطلع غلط فبنرفض الملف كله */
    fun debts(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("سداد الآجل")
        if (rows.isEmpty()) return ImportResult("debts", file.name, issues = listOf(ImportIssue(0, "الصفحة «سداد الآجل» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<DebtPayment>()
        var skipped = 0
        val db = store.db
        val missing = linkedSetOf<String>()
        rows.forEach { r ->
            val cn = r["العميل"]?.trim().orEmpty()
            if (cn.isNotBlank() && db.customers.none { it.name.trim() == cn }) missing += cn
        }
        if (missing.isNotEmpty()) return ImportResult("debts", file.name, issues = listOf(ImportIssue(0,
            "الملف ده فيه سداد على عملاء مش موجودين عندك (زي «${missing.first()}») — استورد العملاء الأول، وماتغيرش أي حاجة.")))
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم السداد"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم السداد مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.collections.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["المبلغ"])
            if (amount == null) { issues += ImportIssue(rowNo, "مبلغ السداد مش رقم"); return@forEachIndexed }
            val cn = r["العميل"]?.trim().orEmpty()
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            toAdd += DebtPayment(
                id = id, customerId = db.customers.firstOrNull { it.name.trim() == cn }?.id ?: "", customerName = cn,
                ts = if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(), date = date,
                amount = amount, method = ExcelExport.methodOf(r["الطريقة"] ?: ""), by = r["الموظف"]?.trim().orEmpty(),
                kind = kindOf(r["النوع"] ?: ""), note = r["ملاحظة"]?.trim().orEmpty(), invoiceId = int(r["الفاتورة"])?.toLong() ?: 0L
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(collections = toAdd)
        return ImportResult("debts", file.name, toAdd.size, skipped, issues)
    }


    /** الهالك: بيتسجل بتاريخه وبسببه. المخزون مابيتلمسش — الهالك اتخصم وقت ما اتسجل في الأصل */
    fun wastes(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("الهالك")
        if (rows.isEmpty()) return ImportResult("wastes", file.name, issues = listOf(ImportIssue(0, "الصفحة «الهالك» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Waste>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم الهالك"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم الهالك مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.wastes.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val name = r["الصنف"]?.trim().orEmpty()
            if (name.isBlank()) { issues += ImportIssue(rowNo, "الصف مالوش صنف"); return@forEachIndexed }
            val item = db.items.firstOrNull { it.name.trim() == name }
            val ut = unitOf(r["الوحدة"])
            val sc = if (item != null) item.scale else scaleOf(ut)
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            toAdd += Waste(
                id = id, ts = if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(), date = date,
                itemId = item?.id ?: "", itemName = name,
                qty = baseQty(r["الكمية"], sc), scale = sc,
                unitWord = r["الوحدة"]?.trim().orEmpty().takeIf { it.isNotBlank() && it != "قطعة" } ?: "",
                reason = r["السبب"]?.trim().orEmpty(),
                cost = num(r["التكلفة"]) ?: (item?.buyPrice ?: 0.0),
                byName = r["الموظف"]?.trim().orEmpty()
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(wastes = toAdd)
        return ImportResult("wastes", file.name, toAdd.size, skipped, issues)
    }

    /** الورديات: بتتسجل بأرقامها وعدّها وفرقها زي الأصل — مابتعيدش حساب حاجة ومابتلمسش الدرج */
    fun shifts(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("الورديات")
        if (rows.isEmpty()) return ImportResult("shifts", file.name, issues = listOf(ImportIssue(0, "الصفحة «الورديات» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<Shift>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم الوردية"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم الوردية مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.shifts.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val name = r["الموظف"]?.trim().orEmpty()
            toAdd += Shift(
                id = id, userId = db.users.firstOrNull { it.name.trim() == name }?.id ?: "", userName = name,
                startTs = r["البداية"]?.trim().orEmpty(), openFloat = num(r["بداية الدرج"]) ?: 0.0,
                endTs = r["النهاية"]?.trim().orEmpty(), counted = num(r["المعدود"]) ?: 0.0,
                expected = num(r["المتوقع"]) ?: 0.0, variance = num(r["الفرق"]) ?: 0.0,
                closed = r["مقفولة"]?.trim() == "نعم", auto = r["تلقائي"]?.trim() == "نعم",
                cashSales = num(r["مبيعات كاش"]) ?: 0.0, cashRefunds = num(r["مرتجعات كاش"]) ?: 0.0,
                collected = num(r["تحصيل"]) ?: 0.0, drawerExp = num(r["مصروفات من الدرج"]) ?: 0.0,
                cashTakes = num(r["سحب إيراد"]) ?: 0.0, deliveryLoss = num(r["توصيل فاشل"]) ?: 0.0,
                salesCount = int(r["عدد الفواتير"]) ?: 0, closedBy = r["قفلها"]?.trim().orEmpty(),
                note = r["ملاحظة"]?.trim().orEmpty(), openDiff = num(r["فرق الافتتاح"]) ?: 0.0
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(shifts = toAdd)
        return ImportResult("shifts", file.name, toAdd.size, skipped, issues)
    }

    /** سحب الإيراد: بيتسجل بمين وامتى وبكام */
    fun cashTakes(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("سحب الإيراد")
        if (rows.isEmpty()) return ImportResult("cashtakes", file.name, issues = listOf(ImportIssue(0, "الصفحة «سحب الإيراد» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        val toAdd = mutableListOf<CashTake>()
        var skipped = 0
        val db = store.db
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم السحب"])
            if (idNum == null) { issues += ImportIssue(rowNo, "رقم السحب مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.cashTakes.any { it.id == id } || toAdd.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["المبلغ"])
            if (amount == null) { issues += ImportIssue(rowNo, "المبلغ مش رقم"); return@forEachIndexed }
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            val name = r["الموظف"]?.trim().orEmpty()
            toAdd += CashTake(
                id = id, ts = if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(),
                amount = amount, note = r["ملاحظة"]?.trim().orEmpty(),
                byId = db.users.firstOrNull { it.name.trim() == name }?.id ?: "", byName = name
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(cashTakes = toAdd)
        return ImportResult("cashtakes", file.name, toAdd.size, skipped, issues)
    }


    /** الموردين: القايمة والدفعات والأرصدة والمرتجعات. بتضيف الناقص بس ومابتمسحش ومابتعيدش حساب */
    fun suppliers(store: Store, file: File): ImportResult {
        val read = XlsxRead(file)
        val rows = read.sheet("الموردين")
        if (rows.isEmpty()) return ImportResult("suppliers", file.name, issues = listOf(ImportIssue(0, "الصفحة «الموردين» مش موجودة في الملف أو فاضية")))
        val issues = mutableListOf<ImportIssue>()
        var added = 0
        var skipped = 0
        val db = store.db
        val newSup = mutableListOf<Supplier>()
        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val name = r["الاسم"]?.trim().orEmpty()
            if (name.isBlank()) { issues += ImportIssue(rowNo, "الصف مالوش اسم مورد"); return@forEachIndexed }
            val id = r["كود المورد"]?.trim().orEmpty()
            if ((id.isNotBlank() && (db.suppliers.any { it.id == id } || newSup.any { it.id == id })) ||
                db.suppliers.any { it.name.trim() == name } || newSup.any { it.name.trim() == name }) { skipped++; return@forEachIndexed }
            newSup += Supplier(id.ifBlank { java.util.UUID.randomUUID().toString().substring(0, 8) }, name,
                r["التليفون"]?.trim().orEmpty(), r["ملاحظات"]?.trim().orEmpty())
        }
        if (newSup.isNotEmpty()) store.importAppend(suppliers = newSup)
        added += newSup.size

        val pays = mutableListOf<SupPayment>()
        read.sheet("دفعات الموردين").forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم الدفعة"]) ?: run { issues += ImportIssue(rowNo, "رقم الدفعة مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.supPayments.any { it.id == id } || pays.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["المبلغ"]) ?: run { issues += ImportIssue(rowNo, "مبلغ الدفعة مش رقم"); return@forEachIndexed }
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            pays += SupPayment(id, if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(), date,
                r["كود المورد"]?.trim().orEmpty(), r["المورد"]?.trim().orEmpty(),
                int(r["فاتورة الشراء"])?.toLong() ?: 0L, amount, ExcelExport.methodOf(r["الطريقة"] ?: ""), r["الموظف"]?.trim().orEmpty(), "")
        }
        if (pays.isNotEmpty()) store.importAppend(supPayments = pays)
        added += pays.size

        val credits = mutableListOf<SupCredit>()
        read.sheet("أرصدة الموردين").forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم الحركة"]) ?: run { issues += ImportIssue(rowNo, "رقم الحركة مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.supCredits.any { it.id == id } || credits.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["المبلغ"]) ?: run { issues += ImportIssue(rowNo, "مبلغ الحركة مش رقم"); return@forEachIndexed }
            credits += SupCredit(id, r["التاريخ"]?.trim().orEmpty(), r["كود المورد"]?.trim().orEmpty(), amount, r["ملاحظة"]?.trim().orEmpty())
        }
        if (credits.isNotEmpty()) store.importAppend(supCredits = credits)
        added += credits.size

        val rets = mutableListOf<SupplierReturn>()
        read.sheet("مرتجعات الموردين").forEachIndexed { i, r ->
            val rowNo = i + 2
            val idNum = int(r["رقم المرتجع"]) ?: run { issues += ImportIssue(rowNo, "رقم مرتجع المورد مش رقم"); return@forEachIndexed }
            val id = idNum.toLong()
            if (db.supplierReturns.any { it.id == id } || rets.any { it.id == id }) { skipped++; return@forEachIndexed }
            val amount = num(r["المبلغ"]) ?: 0.0
            val date = r["التاريخ"]?.trim().orEmpty()
            val time = r["الوقت"]?.trim().orEmpty()
            rets += SupplierReturn(id, if (date.isNotBlank()) date + "T" + time.ifBlank { "00:00" } + ":00" else nowStamp(), date,
                r["كود المورد"]?.trim().orEmpty(), r["المورد"]?.trim().orEmpty(),
                if (r["المكان"]?.trim() == "المخزن") "wh" else "shop",
                (r["البنود"] ?: "").split("،", ",").map { it.trim() }.filter { it.isNotBlank() },
                r["السبب"]?.trim().orEmpty(),
                when (r["التسوية"]?.trim()) { "كاش" -> "cash"; "تبديل" -> "exchange"; "رصيد" -> "credit"; else -> "cash" },
                amount, ExcelExport.methodOf(r["الطريقة"] ?: ""),
                if (r["الحالة"]?.trim() == "مستني البضاعة") "open" else "done", r["الموظف"]?.trim().orEmpty())
        }
        if (rets.isNotEmpty()) store.importAppend(supplierReturns = rets)
        added += rets.size

        return ImportResult("suppliers", file.name, added, skipped, issues)
    }


    /**
     * الإعدادات: بتتغيّر بس اللي مختلف، وكل إعداد بيتغيّر بيتكتب بالكلام العادي في تقرير الاستيراد
     * (زي ««تقريب الفكة»: كان لا، بقى نعم») — عشان محدش يلاقي حسابات الفلوس اتغيّرت من غير ما يعرف.
     */
    fun settings(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("الإعدادات")
        if (rows.isEmpty()) return ImportResult("settings", file.name, issues = listOf(ImportIssue(0, "الصفحة «الإعدادات» مش موجودة في الملف أو فاضية")))
        val cur = store.db.settings
        var s = cur
        val notes = mutableListOf<String>()
        val issues = mutableListOf<ImportIssue>()
        var changed = 0
        var same = 0
        var impTrial = 0L
        var impGrace = 0L
        fun yes(v: String) = v.trim() == "نعم"
        fun onOff(b: Boolean) = if (b) "نعم" else "لا"
        fun note(label: String, before: String, after: String) { notes += "«$label»: كان $before، بقى $after" }

        rows.forEachIndexed { i, r ->
            val rowNo = i + 2
            val label = r["الإعداد"]?.trim().orEmpty()
            val v = r["القيمة"]?.trim().orEmpty()
            if (label.isBlank()) return@forEachIndexed
            var hit = true
            when (label) {
                "اسم المحل" -> { if (s.shopName != v) { note(label, s.shopName.ifBlank { "فاضي" }, v); s = s.copy(shopName = v) } else hit = false }
                // أنكور التجربة/السماح: بيتاخد الأقدم بس، ولو الملف فيه أنكور أحدث بيتجاهل (ده باب التجاوز)
                "بداية التجربة (ثانية)" -> { val n = v.toLongOrNull() ?: 0L; if (n > 0) { impTrial = n; hit = true } else hit = false }
                "بداية السماح (ثانية)" -> { val n = v.toLongOrNull() ?: 0L; if (n > 0) { impGrace = n; hit = true } else hit = false }
                "نوع النشاط" -> {
                    val t = when (v) { "سوبر ماركت" -> "supermarket"; "مطعم" -> "restaurant"; "محل موبايلات" -> "phone"; "بلايستيشن" -> "ps"; "عام" -> "general"; else -> v }
                    if (s.businessType != t) { note(label, s.businessType.ifBlank { "عام" }, v); s = s.copy(businessType = t) } else hit = false
                }
                "تقريب الفكة" -> { if (s.roundTo5 != yes(v)) { note(label, onOff(s.roundTo5), onOff(yes(v))); s = s.copy(roundTo5 = yes(v)) } else hit = false }
                "أصناف بالوزن مسموحة" -> { if (s.looseItems != yes(v)) { note(label, onOff(s.looseItems), onOff(yes(v))); s = s.copy(looseItems = yes(v)) } else hit = false }
                "بادئة باركود الميزان" -> { if (s.scalePrefix != v) { note(label, s.scalePrefix, v); s = s.copy(scalePrefix = v) } else hit = false }
                "طول كود الميزان" -> { val n = v.toIntOrNull(); if (n != null && s.scaleCodeLen != n) { note(label, s.scaleCodeLen.toString(), n.toString()); s = s.copy(scaleCodeLen = n) } else hit = false }
                "طول رقم الوزن" -> { val n = v.toIntOrNull(); if (n != null && s.scaleValLen != n) { note(label, s.scaleValLen.toString(), n.toString()); s = s.copy(scaleValLen = n) } else hit = false }
                "معنى رقم الميزان" -> { val m = if (v == "سعر") "price" else "weight"; if (s.scaleMode != m) { note(label, if (s.scaleMode == "price") "سعر" else "وزن", v); s = s.copy(scaleMode = m) } else hit = false }
                "دفع كاش" -> { if (s.payCash != yes(v)) { note(label, onOff(s.payCash), onOff(yes(v))); s = s.copy(payCash = yes(v)) } else hit = false }
                "دفع فودافون كاش" -> { if (s.payVodafone != yes(v)) { note(label, onOff(s.payVodafone), onOff(yes(v))); s = s.copy(payVodafone = yes(v)) } else hit = false }
                "دفع إنستاباي" -> { if (s.payInstapay != yes(v)) { note(label, onOff(s.payInstapay), onOff(yes(v))); s = s.copy(payInstapay = yes(v)) } else hit = false }
                "دفع فيزا" -> { if (s.payVisa != yes(v)) { note(label, onOff(s.payVisa), onOff(yes(v))); s = s.copy(payVisa = yes(v)) } else hit = false }
                "عمولة فودافون الافتراضية" -> { val n = num(v); if (n != null && (s.commDefault["vodafone"] ?: 0.0) != n) { note(label, (s.commDefault["vodafone"] ?: 0.0).toString(), n.toString()); s = s.copy(commDefault = s.commDefault + ("vodafone" to n)) } else hit = false }
                "عمولة إنستاباي الافتراضية" -> { val n = num(v); if (n != null && (s.commDefault["instapay"] ?: 0.0) != n) { note(label, (s.commDefault["instapay"] ?: 0.0).toString(), n.toString()); s = s.copy(commDefault = s.commDefault + ("instapay" to n)) } else hit = false }
                "عمولة فيزا الافتراضية" -> { val n = num(v); if (n != null && (s.commDefault["visa"] ?: 0.0) != n) { note(label, (s.commDefault["visa"] ?: 0.0).toString(), n.toString()); s = s.copy(commDefault = s.commDefault + ("visa" to n)) } else hit = false }
                "حد المرتجع من غير مدير" -> { val n = num(v); if (n != null && s.returnPinLimit != n) { note(label, s.returnPinLimit.toString(), n.toString()); s = s.copy(returnPinLimit = n) } else hit = false }
                "نسبة رسوم الخدمة" -> { val n = num(v); if (n != null && s.servicePct != n) { note(label, s.servicePct.toString(), n.toString()); s = s.copy(servicePct = n) } else hit = false }
                "سعر ساعة الواي فاي" -> { val n = num(v); if (n != null && s.wifiRate != n) { note(label, s.wifiRate.toString(), n.toString()); s = s.copy(wifiRate = n) } else hit = false }
                "عدد الطاولات" -> { val n = v.toIntOrNull(); if (n != null && s.tableCount != n) { note(label, s.tableCount.toString(), n.toString()); s = s.copy(tableCount = n) } else hit = false }
                "طباعة تلقائية" -> { if (s.autoPrint != yes(v)) { note(label, onOff(s.autoPrint), onOff(yes(v))); s = s.copy(autoPrint = yes(v)) } else hit = false }
                "وضع الطباعة" -> { val m = when (v) { "شبكة" -> "net"; "منفذ COM" -> "com"; else -> "driver" }; if (s.printMode != m) { note(label, s.printMode, m); s = s.copy(printMode = m) } else hit = false }
                "طابعة الشبكة (IP)" -> { if (s.printHost != v) { note(label, s.printHost.ifBlank { "فاضي" }, v); s = s.copy(printHost = v) } else hit = false }
                "منفذ طابعة الشبكة" -> { val n = v.toIntOrNull(); if (n != null && s.printPort != n) { note(label, s.printPort.toString(), n.toString()); s = s.copy(printPort = n) } else hit = false }
                "منفذ COM" -> { if (s.printCom != v) { note(label, s.printCom.ifBlank { "فاضي" }, v); s = s.copy(printCom = v) } else hit = false }
                "توافق الطابعات القديمة" -> { if (s.printLegacy != yes(v)) { note(label, onOff(s.printLegacy), onOff(yes(v))); s = s.copy(printLegacy = yes(v)) } else hit = false }
                "مدة اعتبار الصنف راكد (يوم)" -> { val n = v.toIntOrNull(); if (n != null && s.deadStockWindow != n) { note(label, s.deadStockWindow.toString(), n.toString()); s = s.copy(deadStockWindow = n) } else hit = false }
                "تنبيه قيمة الراكد" -> { val n = num(v); if (n != null && s.deadStockValueAlert != n) { note(label, s.deadStockValueAlert.toString(), n.toString()); s = s.copy(deadStockValueAlert = n) } else hit = false }
                "تنبيه عدد الأصناف الراكدة" -> { val n = v.toIntOrNull(); if (n != null && s.deadStockCountAlert != n) { note(label, s.deadStockCountAlert.toString(), n.toString()); s = s.copy(deadStockCountAlert = n) } else hit = false }
                "شكل الهوية" -> { val m = when (v) { "صورة بس" -> "image"; "اسم بس" -> "name"; else -> "both" }; if (s.brandMode != m) { note(label, s.brandMode, m); s = s.copy(brandMode = m) } else hit = false }
                "آخر يوم تقفيل" -> { if (s.lastDayClose != v) { note(label, s.lastDayClose.ifBlank { "فاضي" }, v); s = s.copy(lastDayClose = v) } else hit = false }
                "مجموعات الأصناف" -> {
                    val g = v.split("،", ",").map { it.trim() }.filter { it.isNotBlank() }
                    if (g.isNotEmpty() && s.groups != g) { note(label, s.groups.joinToString("، "), g.joinToString("، ")); s = s.copy(groups = g) } else hit = false
                }
                // حجم الواجهة: المدى المعروض ٠٫٩ لـ ١٫٤ بس (نفس مدى أزرار A+/A−، ونفس قصّ القراءة في App.kt).
                // ملف إعدادات جاي من جهاز بشاشة أكبر ممكن يكون فيه ٢٫٥ — كان بيتخزن ويتصدّر زي ما هو
                // والبرنامج بيعرض ١٫٤، فبنقصّه هنا والقص بيتسجل في الملاحظات.
                // NaN/لا نهاية (شيت متبوظ أو معادلة غلط) بنرفضها: coerceIn بتمرّر NaN زي ما هي،
                // وتخزينها معناه شاشة مش قابلة للاستخدام.
                // ملاحظة مهمة: العمود ده مش بيدعم الفاصلة العشرية — num() بتشيل «,» فـ«1,2» تتحوّل 12.
                // الملفات الجاية بإعداد أوروبي/عربي لازم تكتب 1.2 بنقطة.
                "حجم الواجهة" -> {
                    val n = num(v)?.toFloat()
                    when {
                        n == null || !n.isFinite() -> {
                            if (n != null) note(label, s.uiScale.toString(), "مرفوض: الرقم الجاي $n مش رقم صالح")
                            hit = false
                        }
                        else -> {
                            val c = n.coerceIn(0.9f, 1.4f)
                            val clamped = c != n
                            val storedChanged = s.uiScale != c
                            if (clamped) note(label, n.toString(), "$c (اتقصّت للمدى المعروض)")
                            if (storedChanged) s = s.copy(uiScale = c)
                            // القص نفسه تغيير مسجّل، حتى لو المخزّن هو نفسه المقصوص — المستخدم لازم يشوف أثر
                            hit = clamped || storedChanged
                        }
                    }
                }
                "الوضع الداكن" -> { if (s.darkMode != yes(v)) { note(label, onOff(s.darkMode), onOff(yes(v))); s = s.copy(darkMode = yes(v)) } else hit = false }
                else -> { issues += ImportIssue(rowNo, "إعداد مش معروف في النسخة دي: «$label» — اتخطى"); hit = false }
            }
            if (hit) changed++ else same++
        }
        if (changed > 0) store.importSettings { s }
        // الأقدم بيفوز: noteLicence* بترفض أي قيمة أحدث من اللي متسجلة
        if (impTrial > 0) store.noteLicenceTrialStart(impTrial)
        if (impGrace > 0) store.noteLicenceGraceStart(impGrace)
        return ImportResult("settings", file.name, changed, same, issues, notes)
    }

    private fun kindOf(s: String): String = when (s.trim()) {
        "تحصيل" -> "collect"; "دفعة مقدمة" -> "advance"; "باقي محتفظ بيه" -> "change"
        "تطبيق رصيد" -> "applied"; "رصيد مرتجع" -> "returncredit"; "رد رصيد" -> "refund"
        else -> "collect"
    }

    /** استيراد قسم. محتاج كود مدير — والمراجعة قبل ما الملف يتقرأ خالص. كود غلط = مفيش حاجة بتحصل. */
    /** الملف ده نسخة كاملة (فيه أكتر من قسم) ولا ملف قسم واحد؟ */
    fun isFullBackup(file: File): Boolean {
        val names = sheetsOf(file)
        val known = sheetBySection.values.filter { it in names }
        return known.size >= 3
    }

    /**
     * استرجاع كامل من نسخة واحدة: الإعدادات (ونوع النشاط) بتتطبق **الأول** قبل أي فلترة لأي قسم تاني،
     * مهما كان ترتيب الأقسام. والاسترجاع **كامل أو مرفوض**: كل حاجة بتتنفّذ الأول على نسخة تجريبية من
     * shop.json في مجلد مؤقت، ولو أي قسم اترفض (صف ٠) المتجر الحقيقي مابيتلمسش خالص.
     * شبكة الأمان: لو الملف نشاطه مختلف عن محل **فيه بيانات بالفعل**، بنرفض قبل أي كتابة.
     */
    /**
     * الاستبدال الفعلي لملف المحل في الاسترجاع — ATOMIC_MOVE بس.
     * `mover` مش إعداد للمستخدم: ده خطّاف للتست عشان يحاكي جهاز بيرفض الاستبدال الذري
     * ويتأكد إن الملف الأصلي مااتلمسش. الإنتاج بيستخدم القيمة الافتراضية.
     */
    internal var atomicMover: (java.nio.file.Path, java.nio.file.Path) -> Unit = { from, to ->
        java.nio.file.Files.move(from, to,
            java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    fun restoreAll(store: Store, file: File, managerPin: String): ImportResult {
        val gate = store.managerGate(managerPin)
        if (gate != null) return ImportResult("all", file.name, issues = listOf(ImportIssue(0, gate + " — مفيش حاجة اتستوردت، والملف ماتقريش.")))
        val names = sheetsOf(file)
        if (names.isEmpty()) return ImportResult("all", file.name, issues = listOf(ImportIssue(0, "الملف مش مقروء أو مفيش فيه صفحات — مفيش حاجة اتستوردت")))
        if ("الإعدادات" !in names) return ImportResult("all", file.name, issues = listOf(ImportIssue(0,
            "الملف ده مش نسخة كاملة (مفيش صفحة «الإعدادات») — استورد الأقسام واحد واحد، أو استخدم ملف النسخة الكاملة")))
        // ترتيب الاسترجاع: الهوية الأول، وبعدها البيانات
        val order = listOf("settings", "items", "customers", "suppliers", "invoices", "purchases", "returns",
            "expenses", "debts", "wastes", "shifts", "cashtakes")
        val sections = order.filter { sec -> sheetBySection[sec]?.let { it in names } ?: false }
        if (sections.isEmpty()) return ImportResult("all", file.name, issues = listOf(ImportIssue(0, "الملف فيه الإعدادات بس — مفيش أقسام بيانات")))
        // نسخة تجريبية: نفس shop.json في مجلد مؤقت، فالمتجر الحقيقي مايتلمسش لو حاجة وقعت
        val tmp = runCatching { java.nio.file.Files.createTempDirectory("restore-trial").toFile() }.getOrNull()
            ?: return ImportResult("all", file.name, issues = listOf(ImportIssue(0, "معرفتش أجهّز نسخة تجريبية للاسترجاع")))
        try {
            File(store.dir, "shop.json").takeIf { it.exists() }?.copyTo(File(tmp, "shop.json"), overwrite = true)
            val trial = Store(tmp)
            val results = sections.map { sec -> run(trial, sec, file, managerPin) }
            // صفحة موجودة وفاضية = مفيش بيانات، مش فشل. أي رفض تاني = فشل
            fun isEmptySheet(r: ImportResult) = r.issues.size == 1 && r.issues[0].row == 0 && r.issues[0].text.contains("فاضية")
            val refused = results.filter { r -> r.issues.any { it.row == 0 } && !isEmptySheet(r) }
            if (refused.isNotEmpty()) {
                // المتجر الحقيقي زي ما هو — بنرجع الأسباب كلها
                return ImportResult("all", file.name, added = 0, skipped = 0,
                    issues = refused.flatMap { r -> r.issues.map { i -> if (i.row == 0) ImportIssue(0, "قسم ${sectionTitle(r.section)}: ${i.text}") else i } },
                    notes = listOf("مفيش حاجة اتستوردت — الاسترجاع كامل أو مرفوض."))
            }
            val activityFile = BusinessTypes.effective(trial.db.settings)
            val activityNow = BusinessTypes.effective(store.db.settings)
            val shopHasData = store.db.items.isNotEmpty() || store.db.invoices.isNotEmpty() || store.db.customers.isNotEmpty()
            if (shopHasData && activityFile != activityNow) {
                return ImportResult("all", file.name, issues = listOf(ImportIssue(0,
                    "النسخة دي لنشاط «${BusinessTypes.of(activityFile).label}» والمحل نشاطه «${BusinessTypes.of(activityNow).label}» وفيه بيانات بالفعل — " +
                        "الاسترجاع مرفوض قبل أي كتابة. رجّع النسخة على محل فاضي، أو استخدم نسخة من نفس النشاط.")))
            }
            // كله عدّى على النسخة التجريبية: نطبّقه على الحقيقي مرة واحدة — **كتابة ذرّية**.
            // الكتابة المباشرة فوق shop.json كانت بتخلي أي قطع في نصها يضيّع بيانات المحل
            // في نفس اللحظة اللي هو بيرجّع فيها نسخة احتياطية. الترتيب:
            // نسخة من القديم (shop.json.bak) → كتابة الملف الجديد في ملف مؤقت + fsync → ATOMIC_MOVE.
            val target = File(store.dir, "shop.json")
            val backup = File(store.dir, "shop.json.bak")
            if (target.exists()) target.copyTo(backup, overwrite = true)
            val staging = File(store.dir, "shop.json.restore")
            File(tmp, "shop.json").copyTo(staging, overwrite = true)
            java.io.FileOutputStream(staging, true).use { it.fd.sync() }
            // استبدال ذري بس، ومفيش بديل. البديل العادي (REPLACE_EXISTING من غير ATOMIC) كان بيقطع
            // shop.json في النص لو الجهاز قطع في اللحظة دي — والاسترجاع هو اللحظة اللي فيها المحل أصغر
            // بياناته، فالقطع هنا أسوأ من العيب اللي بنصلحه. النظام رفض الاستبدال الذري = مفيش كتابة خالص.
            if (!runCatching { atomicMover(staging.toPath(), target.toPath()) }.isSuccess) {
                runCatching { staging.delete() }
                return ImportResult("all", file.name, issues = listOf(ImportIssue(0,
                    "مش قادر أستبدل ملف المحل بأمان على الجهاز ده — مفيش حاجة اتغيرت. " +
                        "الملف القديم زي ما هو، والنسخة الاحتياطية (shop.json.bak) محفوظة.")),
                    notes = listOf("الاسترجاع اتوقف قبل أي كتابة على shop.json."))
            }
            store.reloadFromDisk()
            return ImportResult("all", file.name,
                added = results.sumOf { it.added }, skipped = results.sumOf { it.skipped },
                issues = results.flatMap { r -> r.issues.filter { it.row != 0 }.map { i -> ImportIssue(i.row, "قسم ${sectionTitle(r.section)}: ${i.text}", i.itemId, i.itemName) } },
                notes = results.flatMap { it.notes } + listOf("الاسترجاع خلص كامل: ${results.size} قسم، والإعدادات اتطبقت الأول."),
                updated = results.sumOf { it.updated })
        } finally {
            runCatching { File(tmp, "shop.json").delete(); tmp.delete() }
        }
    }

    fun run(store: Store, section: String, file: File, managerPin: String): ImportResult {
        val gate = store.managerGate(managerPin)
        if (gate != null) return ImportResult(section, file.name, issues = listOf(ImportIssue(0, gate + " — مفيش حاجة اتستوردت، والملف ماتقريش.")))
        return runChecked(store, section, file)
    }

    private fun runChecked(store: Store, section: String, file: File): ImportResult = try {        // الأول: نتأكد إن الملف بتاع القسم ده، ونرفض بكلام واضح بدل ما نستورد الغلط
        val refusal = run {
            val want = sheetOf(section)
            val names = if (want != null) sheetsOf(file) else emptyList()
            if (want != null && names.isNotEmpty() && want !in names) {
                val other = names.firstOrNull { fileLabelBySheet.containsKey(it) }
                val why = if (other != null) "الملف ده ملف ${fileLabelBySheet[other]}، وانت في استيراد ${sectionTitle(section)}"
                else "الملف ده مفيهوش صفحة «$want» — وانت في استيراد ${sectionTitle(section)}"
                ImportResult(section, file.name, issues = listOf(ImportIssue(0, why + " — ماتستوردش حاجة، اختار الملف الصح.")))
            } else null
        }
        refusal ?: when (section) {
            "items" -> items(store, file)
            "customers" -> customers(store, file)
            "invoices" -> invoices(store, file)
            "purchases" -> purchases(store, file)
            "returns" -> returns(store, file)
            "expenses" -> expenses(store, file)
            "debts" -> debts(store, file)
            "wastes" -> wastes(store, file)
            "shifts" -> shifts(store, file)
            "cashtakes" -> cashTakes(store, file)
            "suppliers" -> suppliers(store, file)
            "settings" -> settings(store, file)
            else -> ImportResult(section, file.name, issues = listOf(ImportIssue(0, "القسم ده مش بيتستورد")))
        }
    } catch (t: Throwable) {
        ImportResult(section, file.name, issues = listOf(ImportIssue(0, "الملف مش مقروء: " + (t.message ?: t.javaClass.simpleName))))
    }
}
