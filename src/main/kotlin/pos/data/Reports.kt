package pos.data

import java.time.LocalDate

/** أرقام تقرير فترة: كلها محسوبة من الداتا، مفيش حاجة بتتخزن */
data class Report(
    val from: LocalDate, val to: LocalDate,
    val sales: Double, val salesCount: Int, val returns: Double, val net: Double,
    val cogs: Double, val gross: Double, val purchases: Double,
    val expenses: List<Pair<String, Double>>, val expensesTotal: Double, val netProfit: Double,
    val byMethod: List<Triple<String, Int, Double>>,
    val creditIssued: Double, val creditCollected: Double,
    val topItems: List<Triple<String, Int, Double>>,
    val bySeller: List<Triple<String, Int, Double>>,
    val shifts: List<Shift>, val shiftVariance: Double,
    val waste: List<Pair<String, Double>> = emptyList(), val wasteTotal: Double = 0.0,
    val wasteFlags: List<String> = emptyList(),
    val deliveryCount: Int = 0, val deliveryFees: Double = 0.0, val failedCount: Int = 0, val failedLoss: Double = 0.0,
    val byGroup: List<Triple<String, Int, Double>> = emptyList(),
    val purchasesCafe: Double = 0.0,
    val psRevenue: Double = 0.0,
    val byHour: List<Triple<String, Int, Double>> = emptyList()   // مبيعات كل ساعة: (الساعة، عدد الفواتير، الإجمالي)
)

fun Store.reportFor(from: LocalDate, to: LocalDate): Report {
    val d = db
    fun inR(s: String): Boolean {
        val x = runCatching { LocalDate.parse(s.take(10)) }.getOrNull() ?: return false
        return !x.isBefore(from) && !x.isAfter(to)
    }
    val items = d.items.associateBy { it.id }
    fun cost(l: SaleLine) = lineCost(l)
    val sales = d.invoices.filter { it.status == "sale" && inR(it.ts) }
    val rets = d.returns.filter { inR(it.ts.ifBlank { it.date }) }
    val salesTotal = sales.sumOf { it.total - it.taxAdded }
    val retTotal = rets.sumOf { it.amount }
    val cogs = sales.sumOf { inv -> inv.lines.sumOf { cost(it) } } - rets.sumOf { r -> r.lines.sumOf { cost(it) } }
    val purchases = d.purchases.filter { inR(it.date.ifBlank { it.ts }) }.sumOf { it.total }
    val exps = d.expenses.filter { it.purchaseId == 0L && inR(it.date.ifBlank { it.ts }) }
        .groupBy { it.type.ifBlank { "غير مصنف" } }.map { it.key to it.value.sumOf { e -> e.amount } }.sortedByDescending { it.second }
    val expTotal = exps.sumOf { it.second }
    val ws = d.wastes.filter { inR(it.date.ifBlank { it.ts }) }
    val adjLoss = d.adjustments.filter { it.newQty < it.oldQty && inR(it.ts) }.sumOf { a -> (items[a.itemId]?.let { it.buyPrice * (a.oldQty - a.newQty) / it.scale } ?: 0.0) }
    val wasteBy = (ws.groupBy { it.reason }.map { it.key to it.value.sumOf { w -> w.cost } } + (if (adjLoss > 0) listOf("فرق جرد" to adjLoss) else emptyList())).sortedByDescending { it.second }
    val wasteTotal = wasteBy.sumOf { it.second }
    val flags = items.values.filter { it.loose && it.wastePct > 0 }.mapNotNull { it0 ->
        val wq = ws.filter { it.itemId == it0.id }.sumOf { it.qty }
        val sq = sales.sumOf { inv -> inv.lines.filter { it.itemId == it0.id }.sumOf { it.pieces } }
        val pct = if (sq > 0) wq * 100.0 / sq else 0.0
        if (pct > it0.wastePct * 1.0001 + 0.01) it0.name + ": هالك " + (Math.round(pct * 10) / 10.0) + "% (المتوقع " + it0.wastePct + "%)" else null
    }
    val gross = salesTotal - retTotal - cogs
    val byM = (Pay.all + Pay.CREDIT).mapNotNull { m ->
        val l = if (m == Pay.CREDIT) sales.filter { it.onCredit > 0.004 } else sales.filter { it.payMethod == m || it.viaMethod(m) > 0.004 }
        if (l.isEmpty()) null else Triple(m, l.size, if (m == Pay.CREDIT) l.sumOf { it.onCredit } else l.sumOf { it.viaMethod(m) })
    }
    val lineAgg = sales.flatMap { it.lines }.groupBy { it.itemId to it.name }
    val top = lineAgg.map { (k, v) -> Triple(k.second + (v.first().let { if (it.scale > 1) " (" + it.unitWord + ")" else "" }), v.sumOf { it.pieces } / (v.first().scale), v.sumOf { it.total }) }.sortedByDescending { it.third }.take(5)
    val sell = sales.groupBy { it.sellerName.ifBlank { "—" } }.map { Triple(it.key, it.value.size, it.value.sumOf { i -> i.total }) }.sortedByDescending { it.third }
    val sh = d.shifts.filter { it.closed && inR(it.endTs) }
    val byGroup = sales.flatMap { it.lines }.groupBy { items[it.itemId]?.group ?: "أخرى" }
        .map { (g, ls) -> Triple(g, ls.sumOf { it.pieces }, ls.sumOf { it.total }) }.sortedByDescending { it.third }
    // المبيعات بالساعة: الساعة من وقت الفاتورة نفسها، مرتبة من أول اليوم لآخره
    val byHour = sales.groupBy { runCatching { java.time.LocalDateTime.parse(it.ts).hour }.getOrDefault(0) }
        .toSortedMap().map { (h, v) -> Triple(String.format("%02d:00", h), v.size, v.sumOf { i -> i.total }) }
    val purchasesCafe = d.purchases.filter { inR(it.date.ifBlank { it.ts }) && it.cafe }.sumOf { it.total }
    val psRevenue = d.psSessions.filter { !it.open && inR(it.endTs) }.sumOf { it.timeTotal + it.wifiTotal }
    return Report(from, to, salesTotal, sales.size, retTotal, salesTotal - retTotal, cogs, gross, purchases, exps, expTotal, gross - expTotal - wasteTotal,
        byM, sales.sumOf { it.onCredit },
        d.collections.filter { it.kind != "applied" && it.kind != "returncredit" && inR(it.ts.ifBlank { it.date }) }.sumOf { it.amount }, top, sell, sh, sh.filterNot { it.auto }.sumOf { it.variance }, wasteBy, wasteTotal, flags,
        sales.count { it.delivery && !failedDelivery(it.id) }, sales.filter { it.delivery && !failedDelivery(it.id) }.sumOf { it.deliveryFee },
        rets.count { it.failedDelivery }, rets.filter { it.failedDelivery }.sumOf { it.deliveryLoss },
        byGroup = byGroup, purchasesCafe = purchasesCafe, psRevenue = psRevenue, byHour = byHour)
}
