import pos.data.*
import java.io.File
fun main(args: Array<String>) {
    val s = Store(File(args[0]))
    val m = s.db.users.firstOrNull { it.role == "manager" } ?: User("k1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    val it0 = s.db.items.firstOrNull() ?: s.addItem("صنف قتل", "أخرى", 10.0, 5.0, "2026-01-01", 100000, 0)
    if (s.openShiftOf(m) == null) s.startShift(m, 0.0)
    var i = 0
    while (true) {
        i++
        val id = s.sell(listOf(SaleLine(it0.id, it0.name, 10.0, 1)), m, null, Pay.CASH, 10.0)
        println("wrote $i inv=$id")
        System.out.flush()
    }
}
