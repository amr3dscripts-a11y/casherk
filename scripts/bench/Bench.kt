import pos.data.*
import java.io.File
import kotlinx.serialization.json.*
import kotlin.system.measureTimeMillis

fun main(args: Array<String>) {
    val dir = File(args[0]); dir.deleteRecursively(); dir.mkdirs()
    val s = Store(dir)
    val m = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    s.startShift(m, 5000.0)
    val items = (1..120).map { s.addItem("صنف $it", "أخرى", 10.0 + (it % 50), 5.0, "2026-01-01", 5000000, 0) }
    // فاتورة قالب واحدة عشان ناخد شكلها
    val t = items[0]
    s.sell(listOf(SaleLine(t.id, t.name, t.salePrice, 1)), m, null, Pay.CASH, t.salePrice)
    val main = File(dir, "shop.json")
    val root = Json.parseToJsonElement(main.readText()).jsonObject
    val template = root["invoices"]!!.jsonArray.first()
    val N = (args.getOrNull(1) ?: "50000").toInt()
    val big = ArrayList<JsonElement>(N)
    val start = System.currentTimeMillis()
    for (i in 1..N) {
        val ts = java.time.LocalDateTime.of(2026, 1, 1, 9, 0).plusSeconds(i.toLong() * 30L).toString().take(16)
        val o = template.jsonObject.toMutableMap()
        o["id"] = JsonPrimitive(i.toLong())
        o["ts"] = JsonPrimitive(ts)
        o["sellerName"] = JsonPrimitive("مدير")
        o["customerName"] = JsonPrimitive("")
        big.add(JsonObject(o))
    }
    val out = root.toMutableMap()
    out["invoices"] = JsonArray(big)
    main.writeText(JsonObject(out).toString())
    println("built_invoices=$N build_ms=" + (System.currentTimeMillis() - start))
    println("file_mb=" + (main.length() / 1024 / 1024))

    // فتح المحل على ٥٠ ألف فاتورة
    var st: Store? = null
    val openMs = measureTimeMillis { st = Store(dir) }
    val s2 = st!!
    println("open_ms=$openMs loadFailed=" + s2.loadFailed + " invoices=" + s2.db.invoices.size)

    // آخر اليوم
    val dayMs = measureTimeMillis {
        val d = s2.reportDay()
        val sales = s2.salesOf(); val profit = s2.profitOf(); val methods = s2.methodTotals()
        println("day=" + d + " sales=" + sales.size + " total=" + sales.sumOf { it.total } + " profit=" + profit + " methods=" + methods.size)
    }
    println("day_report_ms=$dayMs")

    // بحث بالباركود/الاسم
    val searchMs = measureTimeMillis { val r = searchItems(s2.db.items, "صنف 5"); println("search_hits=" + r.size) }
    println("search_ms=$searchMs")

    // بيع جديد على الحجم ده: التكلفة الحقيقية للكاشير
    val sellMs = measureTimeMillis {
        val it0 = s2.db.items[1]
        val id = s2.sell(listOf(SaleLine(it0.id, it0.name, it0.salePrice, 1)), s2.db.users.first { it.role == "manager" }, null, Pay.CASH, it0.salePrice)
        println("new_invoice=" + id)
    }
    println("sell_ms=$sellMs file_mb_after=" + (main.length() / 1024 / 1024))

    // نسخة احتياطية على الحجم ده
    val bkMs = measureTimeMillis { println("backup=" + (s2.backupNowLocal() ?: "ok")) }
    println("backup_ms=$bkMs")
}
