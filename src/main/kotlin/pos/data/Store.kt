package pos.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pos.AppInfo
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

fun dataDir(): File {
    val base = System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home")
    return File(base, "MobileShopPOS").also { it.mkdirs() }
}

fun today(): String = LocalDate.now().toString()
fun nowStamp(): String = LocalDateTime.now().toString()
private val monthsAr = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

fun fmtDate(iso: String): String = try {
    val d = LocalDate.parse(iso)
    "${d.dayOfMonth} ${monthsAr[d.monthValue - 1]} ${d.year}"
} catch (t: Throwable) { iso }

fun fmtTime(iso: String): String = try {
    LocalDateTime.parse(iso).format(DateTimeFormatter.ofPattern("HH:mm"))
} catch (t: Throwable) { "" }

fun money(n: Double): String {
    val v = Math.round(n * 100.0) / 100.0
    val whole = Math.floor(v).toLong()
    val cents = Math.round((v - whole) * 100).toInt()
    val grouped = whole.toString().reversed().chunked(3).joinToString(",").reversed()
    return if (cents == 0) grouped else "$grouped.${cents.toString().padStart(2, '0')}"
}

class Store(val dir: File = dataDir()) {
    private val file = File(dir, "shop.json")

    var db: Db by mutableStateOf(load())
        private set

    private fun load(): Db {
        return try {
            val d = if (file.exists()) json.decodeFromString(Db.serializer(), file.readText()) else seed()
            if (d.users.isEmpty()) d.copy(users = defaultUsers(), offers = if (d.offers.isEmpty()) defaultOffers() else d.offers) else d
        } catch (t: Throwable) {
            // ملف تالف: نحتفظ بنسخة منه ونبدأ ببيانات جديدة
            try { file.copyTo(File(dir, "shop-broken-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
            seed()
        }
    }

    private fun seed(): Db {
        fun it(name: String, group: String, sale: Double, buy: Double, qty: Int, code: Int) = Item(
            id = UUID.randomUUID().toString().substring(0, 8),
            name = name, group = group, salePrice = sale, buyPrice = buy,
            buyDate = today(), qty = qty, lowAt = 2, code = "MS-%04d".format(code), soldCount = 0
        )
        return Db(
            nextCode = 6,
            users = defaultUsers(),
            offers = defaultOffers(),
            items = listOf(
                it("كفر ريدمي نوت 13", "كفرات", 250.0, 180.0, 12, 1),
                it("شاحن 25 واط", "شواحن", 350.0, 240.0, 8, 2),
                it("سكرين A15", "شاشات", 450.0, 320.0, 3, 3),
                it("سماعة بلوتوث", "سماعات", 600.0, 430.0, 5, 4),
                it("كفر أيفون 15", "كفرات", 400.0, 300.0, 2, 5)
            )
        )
    }

    private fun save(next: Db) {
        try {
            val tmp = File(dir, "shop.tmp")
            tmp.writeText(json.encodeToString(Db.serializer(), next))
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (t: Throwable) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            val bdir = File(dir, "backups").also { it.mkdirs() }
            val dayFile = File(bdir, "shop-${today()}.json")
            if (!dayFile.exists()) dayFile.writeText(json.encodeToString(Db.serializer(), next))
        } catch (t: Throwable) {
            println("save failed: ${t.message}")
        }
    }

    private fun mutate(f: (Db) -> Db) {
        val next = f(db)
        db = next
        save(next)
    }

    // ---------- مستخدمين وعروض ----------
    private fun defaultUsers(): List<User> = listOf(
        User(id = "u-mgr", name = "أحمد", role = "manager", pin = "1111"),
        User(id = "u-mgr-emp", name = "أحمد (موظف)", role = "employee", pin = "2222"),
        User(id = "u-emp", name = "محمود", role = "employee", pin = "3333")
    )

    private fun defaultOffers(): List<Offer> = listOf(
        Offer(id = "of-1", name = "عرض نهاية الأسبوع", kind = "percent", value = 10.0,
            startDate = LocalDate.now().minusDays(3).toString(), endDate = LocalDate.now().plusDays(4).toString()),
        Offer(id = "of-2", name = "خصم 50 جنيه", kind = "amount", value = 50.0,
            startDate = "", endDate = LocalDate.now().plusDays(10).toString())
    )

    fun defaultUser(): User = db.users.firstOrNull { it.role == "manager" } ?: db.users.first()

    fun checkPin(userId: String, pin: String): Boolean =
        db.users.firstOrNull { it.id == userId }?.pin == pin

    fun activeOffers(date: String = today()): List<Offer> = db.offers.filter {
        it.active && (it.startDate.isBlank() || it.startDate <= date) && (it.endDate.isBlank() || it.endDate >= date)
    }

    fun discountFor(offer: Offer?, total: Double): Double {
        if (offer == null || total <= 0) return 0.0
        val d = if (offer.kind == "percent") total * offer.value / 100.0 else offer.value
        return Math.round(d.coerceIn(0.0, total) * 100.0) / 100.0
    }

    /** هل العرض هيخلي فاتورة بالأسطر دي تحت تكلفة الشراء */
    fun offerBelowCost(offer: Offer?, lines: List<SaleLine>): Boolean {
        if (offer == null) return false
        val byId = db.items.associateBy { it.id }
        val cost = lines.sumOf { l -> (byId[l.itemId]?.buyPrice ?: 0.0) * l.qty }
        if (cost <= 0) return false
        val total = lines.sumOf { it.total }
        return total - discountFor(offer, total) < cost
    }

    /** أصناف هتتباع تحت التكلفة لو نسبة العرض اتطبقت على سعر البيع */
    fun offerBelowCostItems(offer: Offer): List<Item> {
        if (offer.kind != "percent") return emptyList()
        return db.items.filter { it.buyPrice > 0 && it.salePrice * (1 - offer.value / 100.0) < it.buyPrice }
    }

    fun upsertOffer(offer: Offer) = mutate { d ->
        val exists = d.offers.any { it.id == offer.id }
        d.copy(offers = if (exists) d.offers.map { if (it.id == offer.id) offer else it } else d.offers + offer)
    }

    fun deleteOffer(id: String) = mutate { d -> d.copy(offers = d.offers.filterNot { it.id == id }) }

    // ---------- أصناف ----------
    fun upsertItem(item: Item) = mutate { d ->
        val exists = d.items.any { it.id == item.id }
        val items = if (exists) d.items.map { if (it.id == item.id) item else it } else d.items + item
        d.copy(items = items)
    }

    fun deleteItem(id: String) = mutate { d -> d.copy(items = d.items.filterNot { it.id == id }) }

    fun newItemCode(d: Db = db): String = "MS-%04d".format(d.nextCode)

    fun addItem(name: String, group: String, sale: Double, buy: Double, buyDate: String, qty: Int, lowAt: Int): Item {
        val item = Item(
            id = UUID.randomUUID().toString().substring(0, 8),
            name = name.trim(), group = group.ifBlank { "أخرى" }, salePrice = sale, buyPrice = buy,
            buyDate = buyDate, qty = qty, lowAt = lowAt, code = newItemCode()
        )
        mutate { d -> d.copy(items = d.items + item, nextCode = d.nextCode + 1) }
        return item
    }

    fun restock(id: String, add: Int) = mutate { d ->
        d.copy(items = d.items.map { if (it.id == id) it.copy(qty = it.qty + add) else it })
    }

    // ---------- بيع ----------
    fun sell(lines: List<SaleLine>, seller: User? = null, offer: Offer? = null): Long {
        if (lines.isEmpty()) return 0
        var invoiceId = 0L
        mutate { d ->
            val id = d.nextInvoice
            invoiceId = id
            val gross = lines.sumOf { it.total }
            val discount = discountFor(offer, gross)
            val items = d.items.map { item ->
                val line = lines.firstOrNull { it.itemId == item.id }
                if (line == null) item else item.copy(qty = item.qty - line.qty, soldCount = item.soldCount + line.qty)
            }
            d.copy(
                nextInvoice = id + 1,
                items = items,
                invoices = d.invoices + Invoice(
                    id = id, ts = nowStamp(), lines = lines, total = gross - discount,
                    sellerName = seller?.name ?: "", offerName = offer?.name ?: "", discount = discount
                )
            )
        }
        return invoiceId
    }

    fun hold(lines: List<SaleLine>) {
        if (lines.isEmpty()) return
        mutate { d ->
            d.copy(
                nextInvoice = d.nextInvoice + 1,
                invoices = d.invoices + Invoice(d.nextInvoice, nowStamp(), lines, lines.sumOf { it.total }, "held")
            )
        }
    }

    fun dropHeld(id: Long) = mutate { d -> d.copy(invoices = d.invoices.filterNot { it.id == id && it.status == "held" }) }

    fun returnInvoice(id: Long) = mutate { d ->
        val inv = d.invoices.firstOrNull { it.id == id && it.status == "sale" } ?: return@mutate d
        val items = d.items.map { item ->
            val line = inv.lines.firstOrNull { it.itemId == item.id }
            if (line == null) item else item.copy(qty = item.qty + line.qty, soldCount = (item.soldCount - line.qty).coerceAtLeast(0))
        }
        d.copy(
            items = items,
            invoices = d.invoices.map { if (it.id == id) it.copy(status = "return") else it }
        )
    }

    // ---------- أسعار ----------
    fun applyRaise(groups: Set<String>, percent: Double, round5: Boolean = db.settings.roundTo5): Int {
        var changed = 0
        mutate { d ->
            val items = d.items.map { item ->
                if (item.group !in groups) item else {
                    var np = item.salePrice * (1 + percent / 100.0)
                    if (round5) np = Math.round(np / 5.0) * 5.0
                    np = Math.round(np * 100.0) / 100.0
                    if (np != item.salePrice) changed++
                    item.copy(salePrice = np)
                }
            }
            d.copy(items = items)
        }
        return changed
    }

    // ---------- اليوم ----------
    fun dayInvoices(date: String = today()): List<Invoice> =
        db.invoices.filter { it.ts.startsWith(date) }

    fun salesOf(date: String = today()): List<Invoice> =
        dayInvoices(date).filter { it.status == "sale" }

    fun returnsOf(date: String = today()): List<Invoice> =
        dayInvoices(date).filter { it.status == "return" }

    fun revenueOf(date: String = today()): Double = salesOf(date).sumOf { it.total }

    fun profitOf(date: String = today()): Double {
        val byId = db.items.associateBy { it.id }
        return salesOf(date).sumOf { inv ->
            inv.lines.sumOf { l -> (l.price - (byId[l.itemId]?.buyPrice ?: 0.0)) * l.qty }
        }
    }

    fun closeDay(): File? = try {
        val report = buildDayReport()
        val f = File(dir, "day-${today()}.txt")
        f.writeText(report)
        mutate { d -> d.copy(settings = d.settings.copy(lastDayClose = today())) }
        f
    } catch (t: Throwable) { null }

    fun buildDayReport(): String {
        val sb = StringBuilder()
        val sales = salesOf()
        val returns = returnsOf()
        sb.appendLine("${AppInfo.NAME} — تقرير يوم ${fmtDate(today())}")
        sb.appendLine("========================")
        sb.appendLine("عدد الفواتير: ${sales.size}")
        sb.appendLine("إجمالي المبيعات: ${money(revenueOf())} ج.م")
        sb.appendLine("الربح التقديري: ${money(profitOf())} ج.م")
        sb.appendLine("مرتجعات: ${returns.size}")
        val disc = sales.sumOf { it.discount }
        if (disc > 0) sb.appendLine("إجمالي الخصومات: ${money(disc)} ج.م")
        sb.appendLine()
        sb.appendLine("الأصناف المباعة:")
        val sold = sales.flatMap { it.lines }.groupBy { it.name }
        sold.forEach { (name, lines) ->
            val q = lines.sumOf { it.qty }
            val t = lines.sumOf { it.total }
            sb.appendLine(" - $name × $q = ${money(t)}")
        }
        sb.appendLine()
        sb.appendLine("أصناف خلصت أو قربت تخلص:")
        db.items.filter { it.low }.forEach { sb.appendLine(" - ${it.name} (باقي ${it.qty})") }
        return sb.toString()
    }

    fun setScale(s: Float) = mutate { d -> d.copy(settings = d.settings.copy(uiScale = s)) }
    fun setRound5(b: Boolean) = mutate { d -> d.copy(settings = d.settings.copy(roundTo5 = b)) }
}
