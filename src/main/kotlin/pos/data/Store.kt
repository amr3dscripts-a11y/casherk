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

val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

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
            withUsernames(d)
        } catch (t: Throwable) {
            // ملف تالف: نحتفظ بنسخة منه ونبدأ ببيانات جديدة
            try { file.copyTo(File(dir, "shop-broken-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
            seed()
        }
    }

    /** نسخة جديدة فاضية: مفيش أصناف ولا حسابات ولا عروض. التجربة بس لما CASHERK_DEMO=1 */
    private fun seed(): Db {
        if (System.getenv("CASHERK_DEMO") != "1") return Db(settings = Settings(shopName = ""))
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

    val backup: Backup by lazy { Backup(this) }

    @Volatile var onSaved: (() -> Unit)? = null

    fun rawJson(): String = json.encodeToString(Db.serializer(), db)

    /** استرجاع من نسخة: بنتأكد إنها سليمة، وبنحفظ نسخة من الحالي الأول. بيرجع null لو تمام */
    fun restoreFrom(text: String): String? {
        val d = try { withUsernames(json.decodeFromString(Db.serializer(), text)) } catch (t: Throwable) { return "النسخة دي تالفة" }
        try { if (file.exists()) file.copyTo(File(dir, "shop-before-restore-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
        db = d
        save(d)
        return null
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
        try { onSaved?.invoke() } catch (_: Throwable) {}
    }

    private fun mutate(f: (Db) -> Db) {
        val next = f(db)
        db = next
        save(next)
    }

    // ---------- مستخدمين وعروض ----------
    /** حسابات النسخ القديمة ملهاش اسم دخول: نديها واحد مميّز */
    private fun withUsernames(d: Db): Db {
        if (d.users.none { it.username.isBlank() }) return d
        val taken = d.users.map { it.username.trim().lowercase() }.filter { it.isNotBlank() }.toMutableSet()
        var n = 0
        val fixed = d.users.map { u ->
            if (u.username.isNotBlank()) u else {
                var cand = if (u.role == "manager") "manager" else "user"
                var i = 1
                var c = cand
                while (c in taken) { i++; c = cand + i }
                taken += c
                u.copy(username = c)
            }
        }
        return d.copy(users = fixed)
    }

    /** أول تشغيل: لسه مفيش حسابات */
    val needsSetup: Boolean get() = db.users.isEmpty()

    fun completeSetup(shopName: String, managerName: String, username: String, pin: String) = mutate { d ->
        d.copy(
            settings = d.settings.copy(shopName = shopName.trim()),
            users = listOf(User(id = "u-" + UUID.randomUUID().toString().substring(0, 6), name = managerName.trim(), role = "manager", pin = pin, username = username.trim()))
        )
    }

    fun usernameTaken(username: String, exceptUserId: String = ""): Boolean =
        db.users.any { it.username.trim().lowercase() == username.trim().lowercase() && it.id != exceptUserId }

    /** دخول بالاسم والكود. نفس النتيجة (null) لو الاسم أو الكود غلط */
    fun login(username: String, pin: String): User? =
        db.users.firstOrNull { it.username.trim().lowercase() == username.trim().lowercase() && it.pin == pin && username.isNotBlank() }

    private fun defaultUsers(): List<User> = listOf(
        User(id = "u-mgr", name = "أحمد", role = "manager", pin = "1111", username = "manager"),
        User(id = "u-mgr-emp", name = "أحمد (موظف)", role = "employee", pin = "2222", username = "ahmed"),
        User(id = "u-emp", name = "محمود", role = "employee", pin = "3333", username = "mahmoud")
    )

    private fun defaultOffers(): List<Offer> = listOf(
        Offer(id = "of-1", name = "عرض نهاية الأسبوع", kind = "percent", value = 10.0,
            startDate = LocalDate.now().minusDays(3).toString(), endDate = LocalDate.now().plusDays(4).toString()),
        Offer(id = "of-2", name = "خصم 50 جنيه", kind = "amount", value = 50.0,
            startDate = "", endDate = LocalDate.now().plusDays(10).toString())
    )

    fun defaultUser(): User = db.users.firstOrNull { it.role == "manager" } ?: db.users.first()

    // ---------- طرق الدفع ----------
    fun enabledMethods(): List<String> {
        val s = db.settings
        val list = Pay.all.filter {
            when (it) {
                Pay.CASH -> s.payCash
                Pay.VODAFONE -> s.payVodafone
                Pay.INSTAPAY -> s.payInstapay
                Pay.VISA -> s.payVisa
                else -> false
            }
        }
        return list.ifEmpty { listOf(Pay.CASH) }
    }

    fun isMethodOn(method: String): Boolean = enabledMethods().contains(method)

    fun setPayMethod(method: String, on: Boolean) = mutate { d ->
        val s = d.settings
        d.copy(settings = when (method) {
            Pay.CASH -> s.copy(payCash = on)
            Pay.VODAFONE -> s.copy(payVodafone = on)
            Pay.INSTAPAY -> s.copy(payInstapay = on)
            Pay.VISA -> s.copy(payVisa = on)
            else -> s
        })
    }

    fun methodTotals(date: String = today()): List<MethodTotal> {
        val sales = salesOf(date)
        val on = enabledMethods()
        return Pay.all.filter { m -> on.contains(m) || sales.any { it.payMethod == m } }.map { m ->
            val invs = sales.filter { it.payMethod == m }
            MethodTotal(m, invs.size, invs.sumOf { it.total }, invs.sumOf { it.commission })
        }
    }

    /** إجمالي العمولات المحصلة النهاردة (منفصلة عن المبيعات) */
    fun commissionOf(date: String = today()): Double = salesOf(date).sumOf { it.commission }

    /** المبلغ اللي المفروض يبان في المحفظة/البنك = التحويلات + العمولات */
    fun transfersTotal(date: String = today()): Double =
        salesOf(date).filterNot { Pay.isCash(it.payMethod) }.sumOf { it.chargeTotal }

    fun setCommDefault(method: String, value: Double) = mutate { d ->
        d.copy(settings = d.settings.copy(commDefault = d.settings.commDefault + (method to value)))
    }

    fun commDefault(method: String): Double = db.settings.commDefault[method] ?: 0.0

    /** حساب كل موظف: فواتير، مبيعات، كاش، تحويلات، عمولات */
    fun sellerTotals(date: String = today()): List<SellerTotal> =
        salesOf(date).groupBy { it.sellerName.ifBlank { "غير معروف" } }.map { (name, invs) ->
            SellerTotal(
                name = name,
                count = invs.size,
                total = invs.sumOf { it.total },
                cash = invs.filter { Pay.isCash(it.payMethod) }.sumOf { it.total },
                transfers = invs.filterNot { Pay.isCash(it.payMethod) }.sumOf { it.total },
                commission = invs.sumOf { it.commission }
            )
        }.sortedByDescending { it.total }

    fun methodTotal(method: String, date: String = today()): Double =
        salesOf(date).filter { it.payMethod == method }.sumOf { it.total }

    fun upsertUser(u: User) = mutate { d ->
        val exists = d.users.any { it.id == u.id }
        d.copy(users = if (exists) d.users.map { if (it.id == u.id) u else it } else d.users + u)
    }

    fun pinTaken(pin: String, exceptUserId: String = ""): Boolean =
        db.users.any { it.pin == pin && it.id != exceptUserId }

    fun managersCount(): Int = db.users.count { it.role == "manager" }

    fun checkPin(userId: String, pin: String): Boolean =
        db.users.firstOrNull { it.id == userId }?.pin == pin

    fun activeOffers(date: String = today()): List<Offer> = db.offers.filter {
        it.active && (it.startDate.isBlank() || it.startDate <= date) && (it.endDate.isBlank() || it.endDate >= date)
    }

    /** العروض اللي بتديك خصم على الفاتورة دي، الأكبر خصم الأول (الأحدث عند التعادل) */
    fun matchingOffers(lines: List<SaleLine>): List<Offer> =
        activeOffers().withIndex().map { (i, o) -> Triple(o, discountFor(o, lines), i) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Triple<Offer, Double, Int>> { it.second }.thenByDescending { it.third })
            .map { it.first }

    /** الأسطر اللي العرض بيسري عليها */
    fun offerLines(offer: Offer, lines: List<SaleLine>): List<SaleLine> {
        if (offer.scope == "all") return lines
        val byId = db.items.associateBy { it.id }
        return lines.filter { l ->
            when (offer.scope) {
                "items" -> offer.itemIds.contains(l.itemId)
                "groups" -> byId[l.itemId]?.let { offer.groups.contains(it.group) } ?: false
                else -> true
            }
        }
    }

    fun eligibleTotal(offer: Offer, lines: List<SaleLine>): Double = offerLines(offer, lines).sumOf { it.total }

    /** الخصم بيتحسب على الأسطر اللي في نطاق العرض بس */
    fun discountFor(offer: Offer?, lines: List<SaleLine>): Double {
        if (offer == null || lines.isEmpty()) return 0.0
        val base = eligibleTotal(offer, lines)
        if (base <= 0) return 0.0
        val d = if (offer.kind == "percent") base * offer.value / 100.0 else offer.value
        return Math.round(d.coerceIn(0.0, base) * 100.0) / 100.0
    }

    /** هل العرض هيخلي الفاتورة دي تحت تكلفة الشراء */
    fun offerBelowCost(offer: Offer?, lines: List<SaleLine>): Boolean {
        if (offer == null) return false
        val byId = db.items.associateBy { it.id }
        val elig = offerLines(offer, lines)
        if (elig.isEmpty()) return false
        val cost = elig.sumOf { l -> (byId[l.itemId]?.buyPrice ?: 0.0) * l.qty }
        if (cost <= 0) return false
        val total = elig.sumOf { it.total }
        return total - discountFor(offer, lines) < cost
    }

    /** أصناف العرض (حسب النطاق) */
    fun scopeItems(offer: Offer): List<Item> = when (offer.scope) {
        "items" -> liveItems.filter { offer.itemIds.contains(it.id) }
        "groups" -> liveItems.filter { offer.groups.contains(it.group) }
        else -> liveItems
    }

    /** أصناف هتتباع تحت التكلفة لو نسبة العرض اتطبقت على سعر البيع */
    fun offerBelowCostItems(offer: Offer): List<Item> {
        if (offer.kind != "percent") return emptyList()
        return scopeItems(offer).filter { it.buyPrice > 0 && it.salePrice * (1 - offer.value / 100.0) < it.buyPrice }
    }

    /**
     * أصناف راكدة: عليها مخزون وماباعتش خلال آخر (days) يوم.
     * الاقتراح بيختار أكبر نسبة (من مضاعفات 5، بحد أقصى 25%) تسيب هامش 5% فوق تكلفة الشراء على الأقل.
     */
    fun slowMovers(days: Int = 30): List<SlowItem> {
        val cutoff = LocalDate.now().minusDays(days.toLong()).toString()
        val sold = mutableMapOf<String, Int>()
        db.invoices.filter { it.status == "sale" && it.ts.take(10) >= cutoff }
            .flatMap { it.lines }
            .forEach { l -> sold[l.itemId] = (sold[l.itemId] ?: 0) + l.qty }
        return liveItems
            .filter { it.qty > 0 && (sold[it.id] ?: 0) <= 0 }
            .map { item ->
                var p = 0.0
                if (item.buyPrice > 0 && item.salePrice > 0) {
                    var cand = 25.0
                    while (cand >= 5.0) {
                        if (item.salePrice * (1 - cand / 100.0) >= item.buyPrice * 1.05) { p = cand; break }
                        cand -= 5.0
                    }
                }
                SlowItem(item, sold[item.id] ?: 0, days, p)
            }
            .sortedWith(compareByDescending<SlowItem> { it.item.qty }.thenBy { it.suggestedPercent })
    }

    fun upsertOffer(offer: Offer) = mutate { d ->
        val exists = d.offers.any { it.id == offer.id }
        d.copy(offers = if (exists) d.offers.map { if (it.id == offer.id) offer else it } else d.offers + offer)
    }

    fun deleteOffer(id: String) = mutate { d -> d.copy(offers = d.offers.filterNot { it.id == id }) }

    // ---------- أصناف ----------
    fun upsertItem(item: Item) = mutate { d0 ->
        val d = if (item.group.isNotBlank() && allGroups.none { it == item.group }) d0.copy(settings = d0.settings.copy(groups = allGroups + item.group)) else d0
        val exists = d.items.any { it.id == item.id }
        val items = if (exists) d.items.map { if (it.id == item.id) item else it } else d.items + item
        d.copy(items = items)
    }

    /** الأصناف الشغالة (من غير المؤرشفة) */
    val liveItems: List<Item> get() = db.items.filter { !it.archived }

    /** لو الصنف ليه فواتير قديمة بنخفيه بس (عشان الربح والتكلفة القديمة تفضل صح)، غير كده بنمسحه */
    fun deleteItem(id: String) = mutate { d ->
        val used = d.invoices.any { inv -> inv.lines.any { it.itemId == id } }
        if (used) d.copy(items = d.items.map { if (it.id == id) it.copy(archived = true) else it })
        else d.copy(items = d.items.filterNot { it.id == id })
    }

    // ---------- مجموعات الأصناف ----------
    /** المجموعات المعرّفة + أي مجموعة عليها أصناف (للنسخ القديمة) */
    val allGroups: List<String> get() = (db.settings.groups + liveItems.map { it.group }).filter { it.isNotBlank() }.distinct()

    fun groupCount(g: String) = liveItems.count { it.group == g }

    /** بيرجع رسالة خطأ أو null */
    fun addGroup(name: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return "اكتب اسم المجموعة"
        if (allGroups.any { it == n }) return "المجموعة دي موجودة"
        mutate { d -> d.copy(settings = d.settings.copy(groups = allGroups + n)) }
        return null
    }

    fun renameGroup(old: String, name: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return "اكتب اسم المجموعة"
        if (n == old) return null
        if (allGroups.any { it == n }) return "المجموعة دي موجودة"
        mutate { d ->
            d.copy(
                settings = d.settings.copy(groups = allGroups.map { if (it == old) n else it }),
                items = d.items.map { if (it.group == old) it.copy(group = n) else it },
                offers = d.offers.map { o -> if (old in o.groups) o.copy(groups = o.groups.map { if (it == old) n else it }) else o }
            )
        }
        return null
    }

    /** الأصناف اللي فيها بتتنقل لـ «أخرى» */
    fun deleteGroup(g: String) {
        if (g == "أخرى") return
        mutate { d ->
            val keep = (allGroups.filter { it != g } + "أخرى").distinct()
            d.copy(
                settings = d.settings.copy(groups = keep),
                items = d.items.map { if (it.group == g) it.copy(group = "أخرى") else it },
                offers = d.offers.map { o -> if (g in o.groups) o.copy(groups = (o.groups.filter { it != g } + "أخرى").distinct()) else o }
            )
        }
    }

    fun findByBarcode(code: String): Item? {
        val c = code.trim()
        return if (c.isEmpty()) null else liveItems.firstOrNull { it.barcode == c }
    }

    fun barcodeTaken(code: String, exceptId: String? = null) =
        code.isNotBlank() && db.items.any { it.barcode == code.trim() && it.id != exceptId }

    /** باركود EAN-13 داخلي (بادئة 200) مضمون إنه مش متكرر */
    fun generateBarcode(): String {
        while (true) {
            val body = "200" + (100000000..999999999).random().toString()
            val code = body + pos.print.Label.checkDigit(body)
            if (!barcodeTaken(code)) return code
        }
    }

    fun newItemCode(d: Db = db): String = "MS-%04d".format(d.nextCode)

    fun addItem(name: String, group: String, sale: Double, buy: Double, buyDate: String, qty: Int, lowAt: Int, barcode: String = ""): Item {
        val grp = group.trim().ifBlank { "أخرى" }
        if (allGroups.none { it == grp }) mutate { d -> d.copy(settings = d.settings.copy(groups = allGroups + grp)) }
        val item = Item(
            id = UUID.randomUUID().toString().substring(0, 8),
            name = name.trim(), group = group.ifBlank { "أخرى" }, salePrice = sale, buyPrice = buy,
            buyDate = buyDate, qty = qty, lowAt = lowAt, code = newItemCode(), barcode = barcode.trim()
        )
        mutate { d -> d.copy(items = d.items + item, nextCode = d.nextCode + 1) }
        return item
    }

    fun restock(id: String, add: Int) = mutate { d ->
        d.copy(items = d.items.map { if (it.id == id) it.copy(qty = it.qty + add) else it })
    }

    // ---------- بيع ----------
    fun sell(lines: List<SaleLine>, seller: User? = null, offer: Offer? = null, method: String = Pay.CASH, paid: Double = 0.0, commission: Double = 0.0): Long {
        if (lines.isEmpty()) return 0
        var invoiceId = 0L
        mutate { d ->
            val id = d.nextInvoice
            invoiceId = id
            val gross = lines.sumOf { it.total }
            val discount = discountFor(offer, lines)
            val total = gross - discount
            val comm = if (Pay.isCash(method)) 0.0 else Math.round(commission.coerceAtLeast(0.0) * 100.0) / 100.0
            val items = d.items.map { item ->
                val line = lines.firstOrNull { it.itemId == item.id }
                if (line == null) item else item.copy(qty = item.qty - line.qty, soldCount = item.soldCount + line.qty)
            }
            d.copy(
                nextInvoice = id + 1,
                nextTxn = d.nextTxn + 1,
                items = items,
                invoices = d.invoices + Invoice(
                    id = id, ts = nowStamp(), lines = lines, total = total,
                    sellerName = seller?.name ?: "", offerName = offer?.name ?: "", discount = discount,
                    payMethod = method, paid = paid, commission = comm
                ),
                txns = d.txns + Txn(
                    id = d.nextTxn, ts = nowStamp(), invoiceId = id, kind = "payment", method = method,
                    amount = total, commission = comm, total = total + comm,
                    seller = seller?.name ?: "", lines = 1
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
            nextTxn = d.nextTxn + 1,
            invoices = d.invoices.map { if (it.id == id) it.copy(status = "return") else it },
            txns = d.txns + Txn(
                id = d.nextTxn, ts = nowStamp(), invoiceId = inv.id, kind = "return", method = inv.payMethod,
                amount = -inv.total, commission = -inv.commission, total = -inv.chargeTotal,
                seller = inv.sellerName, lines = 1
            )
        )
    }

    // ---------- سجل العمليات ----------
    fun txnsOf(date: String = today()): List<Txn> = db.txns.filter { it.ts.startsWith(date) }

    /** سطور الشهر الحالي — دي اللي بتتحسب على حد السطور */
    fun monthLines(date: String = today()): Int =
        db.txns.filter { it.ts.startsWith(date.take(7)) }.sumOf { it.lines }

    fun monthCommission(date: String = today()): Double =
        db.txns.filter { it.ts.startsWith(date.take(7)) }.sumOf { it.commission }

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
        sb.appendLine("عمليات الكاش:")
        var cashInDrawer = 0.0
        var transfers = 0.0
        var cashCount = 0
        var transferCount = 0
        methodTotals().forEach { mt ->
            if (Pay.isCash(mt.method)) { cashInDrawer += mt.total; cashCount += mt.count }
            else { transfers += mt.total; transferCount += mt.count }
        }
        sb.appendLine(" - عدد الفواتير: $cashCount")
        sb.appendLine(" - الإجمالي: ${money(cashInDrawer)} ج.م")
        sb.appendLine(" - الكاش اللي في الدرج: ${money(cashInDrawer)} ج.م")
        sb.appendLine()
        sb.appendLine("عمليات التحويل:")
        if (transferCount == 0) sb.appendLine(" - مفيش تحويلات النهاردة")
        methodTotals().filterNot { Pay.isCash(it.method) }.forEach { mt ->
            sb.appendLine(" - ${Pay.label(mt.method)} (${mt.count} فاتورة): ${money(mt.total)} ج.م")
        }
        sb.appendLine(" - إجمالي التحويلات: ${money(transfers)} ج.م")
        val comm = commissionOf()
        sb.appendLine()
        sb.appendLine("العمولات (منفصلة عن المبيعات):")
        if (comm <= 0) {
            sb.appendLine(" - مفيش عمولات النهاردة")
        } else {
            methodTotals().filter { !Pay.isCash(it.method) && it.commission > 0 }.forEach { mt ->
                sb.appendLine(" - ${Pay.label(mt.method)}: ${money(mt.commission)} ج.م")
            }
            sb.appendLine(" - إجمالي العمولات: ${money(comm)} ج.م")
            sb.appendLine(" - المفروض في المحفظة/البنك: ${money(transfers + comm)} ج.م")
        }
        sb.appendLine()
        val txns = txnsOf()
        if (txns.isNotEmpty()) {
            sb.appendLine("سجل عمليات الدفع (${txns.size} عملية — سطور الشهر: ${monthLines()})")
            txns.forEach { t ->
                sb.appendLine(" - ${fmtTime(t.ts)} · فاتورة #${t.invoiceId} · ${Pay.label(t.method)}" +
                    " · ${money(t.amount)} ج.م" +
                    (if (t.commission != 0.0) " + عمولة ${money(t.commission)} = ${money(t.total)} ج.م" else "") +
                    (if (t.kind == "return") " (مرتجع)" else "") +
                    (if (t.seller.isNotBlank()) " · ${t.seller}" else ""))
            }
            sb.appendLine()
        }
        sb.appendLine("الأصناف المباعة:")
        val sold = sales.flatMap { it.lines }.groupBy { it.name }
        sold.forEach { (name, lines) ->
            val q = lines.sumOf { it.qty }
            val t = lines.sumOf { it.total }
            sb.appendLine(" - $name × $q = ${money(t)}")
        }
        sb.appendLine()
        sb.appendLine("أصناف خلصت أو قربت تخلص:")
        liveItems.filter { it.low }.forEach { sb.appendLine(" - ${it.name} (باقي ${it.qty})") }
        return sb.toString()
    }

    fun setDark(on: Boolean) = mutate { d -> d.copy(settings = d.settings.copy(darkMode = on)) }

    fun setScale(s: Float) = mutate { d -> d.copy(settings = d.settings.copy(uiScale = s)) }
    fun setRound5(b: Boolean) = mutate { d -> d.copy(settings = d.settings.copy(roundTo5 = b)) }
}
