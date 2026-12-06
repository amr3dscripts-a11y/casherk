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
    val issues: List<ImportIssue> = emptyList()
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
        "purchases" to "المشتريات", "returns" to "المرتجعات"
    )

    /** اسم القسم بصيغة الملف: «ملف أصناف» */
    private val fileLabelBySheet = mapOf(
        "الأصناف" to "أصناف", "العملاء" to "عملاء", "الفواتير" to "فواتير",
        "المشتريات" to "مشتريات", "المرتجعات" to "مرتجعات"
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
            toAdd += Item(
                id = java.util.UUID.randomUUID().toString().substring(0, 8),
                name = name,
                group = r["المجموعة"]?.trim().takeUnless { it.isNullOrBlank() } ?: "أخرى",
                salePrice = sale, buyPrice = buy,
                buyDate = r["تاريخ الشراء"]?.trim().orEmpty(),
                qty = int(r["كمية المحل"]) ?: 0,
                wqty = int(r["كمية المخزن"]) ?: 0,
                lowAt = int(r["الحد الأدنى"]) ?: 2,
                code = code,
                soldCount = int(r["اتبيع (عدد)"]) ?: 0,
                barcode = bc,
                perPack = (int(r["في العلبة"]) ?: 1).coerceAtLeast(1),
                wholePrice = num(r["سعر الجملة"]) ?: 0.0,
                unitType = unitOf(r["الوحدة"]),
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
                SaleLine(
                    itemId = item?.id ?: "", name = nm,
                    price = num(lr["سعر الوحدة"]) ?: 0.0,
                    qty = int(lr["الكمية"]) ?: 1, unit = 1, scale = 1,
                    unitWord = when (item?.unitType) { "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "" },
                    cost = item?.buyPrice ?: -1.0
                )
            }
            val credit = num(r["الآجل"]) ?: 0.0
            toAdd += Invoice(
                id = id, ts = ts, lines = lines, total = total, status = "sale",
                sellerName = r["الكاشير"]?.trim().orEmpty(),
                discount = num(r["الخصم"]) ?: 0.0,
                payMethod = if (credit > 0.004) "credit" else ExcelExport.methodOf(r["طريقة الدفع"] ?: ""),
                paid = num(r["المدفوع"]) ?: 0.0,
                customerName = r["العميل"]?.trim().orEmpty(),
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
            toAdd += Purchase(
                id = id, ts = if (date.isNotBlank()) date + "T00:00:00" else nowStamp(),
                date = date, place = if (r["المكان"]?.trim() == "المخزن") "wh" else "shop",
                supplier = r["المورد"]?.trim().orEmpty(), lines = emptyList(), total = total,
                payMethod = ExcelExport.methodOf(r["طريقة الدفع"] ?: ""), byName = r["الموظف"]?.trim().orEmpty(),
                kind = if (r["النوع"]?.trim() == "مرتجع") "return" else ""
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(purchases = toAdd)
        return ImportResult("purchases", file.name, toAdd.size, skipped, issues)
    }

    fun returns(store: Store, file: File): ImportResult {
        val rows = XlsxRead(file).sheet("المرتجعات")
        if (rows.isEmpty()) return ImportResult("returns", file.name, issues = listOf(ImportIssue(0, "الصفحة «المرتجعات» مش موجودة في الملف أو فاضية")))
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
            toAdd += ReturnRec(
                id = id, ts = if (date.isNotBlank()) date + "T00:00:00" else nowStamp(), date = date,
                invoiceId = int(r["الفاتورة"])?.toLong() ?: 0L, lines = emptyList(), amount = amount,
                origMethod = Pay.CASH, refund = num(r["اتردّ كاش"]) ?: 0.0,
                creditReduced = num(r["اتخصم من الآجل"]) ?: 0.0,
                byName = r["الكاشير"]?.trim().orEmpty(), reason = r["السبب"]?.trim().orEmpty()
            )
        }
        if (toAdd.isNotEmpty()) store.importAppend(returns = toAdd)
        return ImportResult("returns", file.name, toAdd.size, skipped, issues)
    }

    fun run(store: Store, section: String, file: File): ImportResult = try {
        // الأول: نتأكد إن الملف بتاع القسم ده، ونرفض بكلام واضح بدل ما نستورد الغلط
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
            else -> ImportResult(section, file.name, issues = listOf(ImportIssue(0, "القسم ده مش بيتستورد")))
        }
    } catch (t: Throwable) {
        ImportResult(section, file.name, issues = listOf(ImportIssue(0, "الملف مش مقروء: " + (t.message ?: t.javaClass.simpleName))))
    }
}
