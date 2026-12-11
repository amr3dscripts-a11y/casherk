import pos.data.*
import java.io.File
fun main(args: Array<String>) {
    val d = File(args[0])
    val main = File(d, "shop.json")
    println("main_exists=" + main.isFile + " size=" + main.length())
    println("prev=" + File(d, "shop.prev.json").isFile + " tmp=" + File(d, "shop.tmp").isFile + " backups=" + (File(d, "backups").listFiles()?.size ?: 0))
    val s = Store(d)
    println("loadFailed=" + s.loadFailed + " recoveredFrom=" + (s.recoveredFrom.ifBlank { "-" }))
    println("invoices=" + s.db.invoices.size + " last_invoice=" + (s.db.invoices.maxOfOrNull { it.id } ?: 0))
    println("items=" + s.db.items.size + " users=" + s.db.users.size + " shifts=" + s.db.shifts.size)
    println("sales_total=" + s.db.invoices.filter { it.status == "sale" }.sumOf { it.total })
}
