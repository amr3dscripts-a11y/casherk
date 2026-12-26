package pos.data

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * ملخص للموبايل (للمدير بس، قراءة فقط): اودي كاش هو اللي بيحسب كل الأرقام.
 * الملف: casherk-summary.json. المواصفات: schemaVersion 1، الفلوس جنيه (أرقام)، الكميات بالقطعة + perPack.
 */
object Summary {
    const val FILE = "casherk-summary.json"
    const val LOGO_FILE = "casherk-shop-logo.png"
    const val SCHEMA = 1

    private fun r2(d: Double) = Math.round(d * 100.0) / 100.0

    private fun off(): String = ZonedDateTime.now(ZoneId.systemDefault()).offset.id.let { if (it == "Z") "+00:00" else it }
    private fun iso(ts: String): String = if (ts.isBlank()) "" else if (ts.length > 19 && (ts.contains('+') || ts.endsWith("Z"))) ts else ts.take(19) + off()

    private fun dayFigures(store: Store, from: LocalDate, to: LocalDate): JsonObject {
        var sales = 0.0; var returns = 0.0; var cash = 0.0; var card = 0.0; var credit = 0.0; var inv = 0; var profit = 0.0
        var d = from
        while (!d.isAfter(to)) {
            val ds = d.toString()
            val sl = store.salesOf(ds)
            sales += sl.sumOf { it.total }
            returns += store.returnRecs(ds).sumOf { it.amount }
            sl.forEach { i ->
                credit += i.onCredit
                cash += i.viaMethod(Pay.CASH)
                card += i.paidNow - i.viaMethod(Pay.CASH)
            }
            inv += sl.size
            profit += store.profitOf(ds)
            d = d.plusDays(1)
        }
        return buildJsonObject {
            put("sales", r2(sales)); put("returns", r2(returns)); put("cash", r2(cash)); put("card", r2(card))
            put("credit", r2(credit)); put("invoices", inv); put("profit", r2(profit))
        }
    }

    private fun qtyOf(i: Item, n: Int): Double = if (i.scale > 1) n / i.scale.toDouble() else n.toDouble()

    /**
     * units.v1: الوحدات اللي المحل شغال بيها فعلًا، والمقياس اللي الكميات بتتبعت بيه.
     * المصدر نفس الشرط اللي الشاشات بتقراه: BizSchema.unitsOf (نشاط المحل) + settings.looseItems (الوزن/اللتر/المتر).
     * الموبايل بيوري بس اللي هنا، ولو الحقل مش موجود عنده يوري «حدّث كاشيرك» بدل ما يخمّن.
     */
    fun unitsBlock(store: Store) = buildJsonObject {
        val s = store.db.settings
        val enabled = pos.data.BizSchema.unitsOf(s).toMutableSet()
        if (!s.looseItems) { enabled.remove("kg"); enabled.remove("l"); enabled.remove("m") }
        put("enabled", buildJsonArray { listOf("piece", "kg", "l", "m").filter { it in enabled }.forEach { add(it) } })
        put("warehouse", store.showsWarehouse)
        put("scale", buildJsonObject { put("piece", 1); put("kg", 1000); put("l", 1000); put("m", 100) })
    }

    fun build(store: Store, version: String): String {
        val db = store.db
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val today = now.toLocalDate()
        val root = buildJsonObject {
            put("schemaVersion", SCHEMA)
            put("generatedAt", now.withNano(0).toOffsetDateTime().toString())
            put("shopName", db.settings.shopName)
            put("logoMode", db.settings.brandMode)   // both | image | name. الصورة نفسها في ملف casherk-shop-logo.png
            put("caps", buildJsonArray {
                add("scale.v1")   // الأصناف الموزونة: unitWord عربي + scale int + الكميات بالوحدة الكبيرة في الملخص، وبالوحدة الأساسية في الأوامر/الجرد
                add("units.v1")   // كتلة «units» تحت: الوحدات المفعّلة للمحل + المخزن + المقاييس. الموبايل ما يخمّنش
                if (store.showsWarehouse) add("warehouse")
            })
            put("units", unitsBlock(store))
            put("appVersion", version)
            put("today", dayFigures(store, today, today))
            put("period", buildJsonObject {
                val from = today.withDayOfMonth(1)
                put("from", from.toString()); put("to", today.toString())
                dayFigures(store, from, today).forEach { (k, v) -> put(k, v) }
            })
            put("daily", buildJsonArray {
                for (k in 89 downTo 0) {
                    val d = today.minusDays(k.toLong()); val ds = d.toString()
                    val sl = store.salesOf(ds)
                    if (k > 0 && sl.isEmpty()) continue
                    add(buildJsonObject { put("date", ds); put("sales", r2(sl.sumOf { it.total } - store.returnRecs(ds).sumOf { it.amount })); put("profit", r2(store.profitOf(ds))); put("invoices", sl.size) })
                }
            })
            put("stock", buildJsonArray {
                store.liveItems.forEach { i ->
                    add(buildJsonObject {
                        put("id", i.id); put("name", i.name); put("barcode", i.barcode); put("packBarcode", i.packBarcode)
                        put("qty", qtyOf(i, i.qty + i.wqty)); put("shopQty", qtyOf(i, i.qty)); put("warehouseQty", qtyOf(i, i.wqty))
                        put("unit", if (i.loose) i.unitType else if (i.perPack > 1) "pack" else "piece")
                        put("unitWord", if (i.loose) i.unitWord else if (i.perPack > 1) "علبة" else "قطعة")
                        put("scale", i.scale)   // scale.v1: الوحدة الأساسية للأوامر والجرد (جرام/مللي/سم) — integer فقط هناك
                        put("perPack", i.perPack.coerceAtLeast(1))
                        // وحدات الصنف بمعاملاتها (قطعة/علبة/كرتونة...) — بس لما المحل يكون عرّفها بنفسه،
                        // غير كده الموبايل بيستنتجها من unit/perPack فوق. مفيش سعر ولا باركود للوحدة هنا.
                        if (i.units.isNotEmpty()) put("units", buildJsonArray {
                            i.units.forEach { u -> add(buildJsonObject { put("name", u.name); put("factor", u.factor) }) }
                        })
                        put("minQty", qtyOf(i, i.lowAt)); put("lowStock", i.qty + i.wqty <= i.lowAt)
                        put("sellPrice", r2(i.salePrice))
                        put("packSellPrice", r2(if (i.perPack > 1) (if (i.packPrice > 0) i.packPrice else i.salePrice * i.perPack) else i.salePrice))
                        put("packBuyPrice", r2(if (i.perPack > 1) i.buyPrice * i.perPack else 0.0))
                    })
                }
            })
            // أرصدة الموردين: owed = لهم علينا (مستحق)، credit = رصيدنا عندهم
            put("customers", buildJsonArray {   // إضافة (schema 1): balance صافي، موجب = عليه، سالب = له رصيد
                db.customers.forEach { c ->
                    val b = store.balanceOf(c.id)
                    add(buildJsonObject {
                        put("id", c.id); put("name", c.name); put("phone", c.phone); put("barcode", c.barcode)
                        put("balance", r2(b)); put("debt", r2(b.coerceAtLeast(0.0))); put("credit", r2((-b).coerceAtLeast(0.0)))
                    })
                }
            })
            put("suppliers", buildJsonArray {
                db.suppliers.forEach { s ->
                    add(buildJsonObject {
                        put("id", s.id); put("name", s.name); put("phone", s.phone)
                        put("owed", r2(store.owedTo(s.id)))
                        put("credit", r2(store.creditOf(s.id)))
                    })
                }
            })
            put("shifts", buildJsonArray {
                db.shifts.sortedByDescending { it.startTs }.take(60).forEach { s ->
                    add(buildJsonObject {
                        put("id", s.id.toString()); put("employee", s.userName); put("start", iso(s.startTs))
                        if (s.closed && s.endTs.isNotBlank()) put("end", iso(s.endTs)) else put("end", JsonNull)
                        put("sales", r2(s.cashSales + s.byMethod.filterKeys { !Pay.isCash(it) }.values.sum()))
                        put("cashExpected", r2(s.expected)); put("cashCounted", r2(if (s.closed && !s.auto) s.counted else 0.0)); put("diff", r2(if (s.closed && !s.auto) s.variance else 0.0))
                    })
                }
            })
            put("expenses", buildJsonArray {
                val cut = today.minusDays(60).toString()
                db.expenses.filter { it.purchaseId == 0L && it.date >= cut }.sortedByDescending { it.id }.forEach { e ->
                    add(buildJsonObject { put("id", e.id.toString()); put("date", e.date); put("category", e.type); put("amount", r2(e.amount)); put("note", e.note) })
                }
            })
            put("deliveries", buildJsonArray {
                val cut = today.minusDays(30).toString()
                db.invoices.filter { it.status == "sale" && it.delivery && it.ts.take(10) >= cut }.sortedByDescending { it.id }.forEach { i ->
                    val failed = db.returns.firstOrNull { it.invoiceId == i.id && it.failedDelivery }
                    add(buildJsonObject {
                        put("invoiceNo", i.id.toString()); put("date", i.ts.take(10)); put("customer", i.deliveryName)
                        put("phone", i.deliveryPhone); put("amount", r2(i.total)); put("fee", r2(i.deliveryFee))
                        put("status", if (failed != null) "failed" else "delivered"); put("lossAmount", r2(failed?.deliveryLoss ?: 0.0))
                    })
                }
            })
            put("invoices", buildJsonArray {
                // آخر 30 يوم بس (قرار عمرو 42780749)؛ الأقدم بيفضل متخزن على الويندوز نفسه
                val invCut = today.minusDays(30).toString()
                // المتبقي من الآجل لكل فاتورة: تحصيلات العميل (ومرتجعاته) بتقفل فواتيره من الأقدم للأحدث
                val creditPool = HashMap<String, Double>()
                db.customers.forEach { c ->
                    creditPool[c.id] = db.collections.filter { it.customerId == c.id }.sumOf { it.amount } +
                        db.returns.filter { it.customerId == c.id }.sumOf { it.creditReduced }
                }
                val invRemaining = HashMap<Long, Double>()
                db.invoices.filter { it.status == "sale" && it.customerId.isNotBlank() }.sortedBy { it.id }.forEach { i ->
                    val pool = creditPool[i.customerId] ?: 0.0
                    val use = minOf(i.onCredit, pool)
                    invRemaining[i.id] = i.onCredit - use
                    creditPool[i.customerId] = pool - use
                }
                db.invoices.filter { it.status == "sale" && it.ts.take(10) >= invCut }.sortedByDescending { it.id }.forEach { i ->
                    add(buildJsonObject {
                        put("invoiceNo", i.id.toString()); put("date", iso(i.ts)); put("total", r2(i.total))
                        put("payment", when { Pay.isCash(i.payMethod) -> "cash"; i.payMethod == Pay.CREDIT -> "credit"; else -> "card" })
                        put("method", i.payMethod); put("owed", i.owed); put("employee", i.sellerName); put("delivery", i.delivery)
                        put("discount", r2(i.discount)); put("paid", r2(i.paid)); put("deliveryFee", r2(i.deliveryFee))
                        put("offerName", i.offerName); put("deliveryName", i.deliveryName); put("deliveryPhone", i.deliveryPhone); put("commission", r2(i.commission))
                        if (i.parts.size > 1) put("parts", buildJsonArray { i.parts.forEach { p -> add(buildJsonObject { put("method", p.method); put("amount", r2(p.amount)); put("commission", r2(p.commission)) }) } })
                        put("customer", i.customerName.ifBlank { i.deliveryName })
                        if (i.onCredit > 0.004) {
                            val rem = invRemaining[i.id] ?: i.onCredit
                            put("settled", rem <= 0.004); put("remaining", r2(rem))
                        }
                        put("lines", buildJsonArray { i.lines.forEach { l ->
                            add(buildJsonObject { put("name", l.name); put("qty", if (l.scale > 1) l.qty / l.scale.toDouble() else l.qty.toDouble()); put("unit", if (l.unit > 1) "pack" else if (l.scale > 1) l.unitWord else "piece"); put("price", r2(l.price))
                                put("unitKind", if (l.unit > 1) "pack" else if (l.scale > 1) "scale" else "piece"); put("unitWord", l.unitWord) })
                        } })
                    })
                }
            })
            put("suppliers", buildJsonArray {
                db.suppliers.forEach { s -> add(buildJsonObject { put("id", s.id); put("name", s.name); put("phone", s.phone) }) }
            })
        }
        return Json.encodeToString(JsonObject.serializer(), root)
    }
}
