package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import kotlinx.coroutines.launch
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pos.data.*
import pos.print.Kitchen

/** حالة شاشة الطاولات: active = رقم الطاولة المفتوحة (0 = مفيش، يعني بيع سفري عادي) */
object TableState {
    var active by mutableStateOf(0)
    var onTables by mutableStateOf(true)
    var bookingId by mutableStateOf(0L)        // حجز الطاولة اللي العميل وصل منه (0 = مفيش)
    var bookingDeposit by mutableStateOf(0.0)  // عربون الحجز اللي هيتخصم من فاتورة الطاولة
    /** أرقام الطلبات من 100 وطالع هي طلبات سفري (من غير طاولة)؛ أقل من كده طاولات */
    const val TAKE = TAKE_FROM
    fun label(t: Int) = if (t >= TAKE) "سفري ${t - TAKE + 1}" else "$t"

    /** فتح طاولة: لو عليها حجز النهاردة بعربون لسه مااتخصمش، العربون يتعلّق بالفاتورة الجاية لوحده —
     *  سواء فتحت الطاولة من الحجوزات أو من شاشة الطاولات، عشان العميل مايدفعش مرتين ولا حد يخصم بإيده. */
    fun attachBookingDeposit(store: Store, table: Int) {
        bookingId = 0L; bookingDeposit = 0.0
        if (table <= 0 || table >= TAKE) return
        val found = store.bookingDepositForTable(table) ?: return
        bookingId = found.first.id
        bookingDeposit = found.second
    }

    /** بعد ما فاتورة الطاولة تتقفل: الطلب يتشال والشاشة ترجع للطاولات */
    fun finishSale(store: Store) {
        if (active > 0) { store.closeTable(active); active = 0; onTables = true }
        bookingId = 0L; bookingDeposit = 0.0
    }
}

/** مصدر الطلب على الفاتورة (مطاعم): بيتسجل مع الفاتورة وبيطبع عليها، وبيبان في التقارير بعدين */
object OrderSource {
    val all = listOf("dine" to "صالة", "take" to "سفري", "delivery" to "دليفري", "app" to "تطبيق")
    var current by mutableStateOf("dine")
    fun label(k: String): String = all.firstOrNull { it.first == k }?.second ?: ""
    /** الفاتورة اللي مش على طاولة تبقى سفري مهما كان المختار */
    fun forTable(t: Int): String = if (t > 0) label(current) else label("take")
}

/** البيع: في المطاعم والكافيهات بيبدأ من الطاولات، وفي غيرها شاشة البيع زي ما هي */
@Composable
fun SaleEntry(store: Store, cart: MutableList<SaleLine>, user: User, toast: (String) -> Unit) {
    if (!BusinessTypes.hasTables(store.db.settings)) { SaleScreen(store, cart, user, toast); return }
    if (TableState.onTables) TablesScreen(store, cart, user, toast)
    else Column(Modifier.fillMaxSize()) {
        TableBar(store, cart, user, toast)
        Box(Modifier.weight(1f).fillMaxWidth()) { SaleScreen(store, cart, user, toast) }
    }
}

@Composable
private fun TablesScreen(store: Store, cart: MutableList<SaleLine>, user: User, toast: (String) -> Unit) {
    var kitchenOpen by remember { mutableStateOf(false) }
    var bookOpen by remember { mutableStateOf(false) }
    if (kitchenOpen) { KitchenBoard(store, toast) { kitchenOpen = false }; return }
    if (bookOpen) BookingDialog(store, user, toast) { bookOpen = false }
    val n = store.tablesN()
    val kt = store.kitchenTickets()
    val takes = store.db.tableOrders.filter { it.table >= TableState.TAKE }
    fun open(t: Int, o: TableOrder?) {
        if (cart.isNotEmpty() && TableState.active == 0) { toast("في فاتورة مفتوحة، خلصها أو امسحها الأول"); return }
        cart.clear(); if (o != null) cart.addAll(o.lines)
        TableState.active = t; TableState.onTables = false
        TableState.attachBookingDeposit(store, t)
        if (TableState.bookingDeposit > 0.004) toast("عربون حجز الطاولة " + money(TableState.bookingDeposit) + " ج.م هيتخصم من الفاتورة")
    }
    fun newTake(): Int = (maxOf(takes.maxOfOrNull { it.table } ?: (TableState.TAKE - 1), TableState.TAKE - 1)) + 1
    // الشاشة كلها مستغلة: الطاولات بتتمدد على الطول، والسفري شريط رفيع تحت — مش مربع كبير سايب نص الشاشة فاضي
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stripH = 96f
        val rows = ((n + 3) / 4).coerceAtLeast(1)
        val tileH = ((maxHeight.value - 32f - stripH - 12f - (rows - 1) * 14f) / rows).coerceIn(120f, 340f)
        Column(Modifier.fillMaxSize().padding(dp(16))) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(14))) {
                // الطاولات: أرقام كبيرة، الفاضية بيضا والمشغولة ملونة وعليها الحساب الجاري
                (1..n).toList().chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                        row.forEach { t ->
                            val o = store.orderOf(t)
                            BigTile("$t", if (o == null) "فاضية" else money(o.total) + " ج.م", o != null, Modifier.weight(1f), h = tileH) { open(t, o) }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(dp(12)))
            // شريط تحت: سفري جديد + طلبات السفري المفتوحة بحسابها + طاولة زيادة
            Row(Modifier.fillMaxWidth().height(dp(stripH)), horizontalArrangement = Arrangement.spacedBy(dp(12)), verticalAlignment = Alignment.CenterVertically) {
                TakeChip("سفري جديد", "", false, Modifier.width(dp(220))) { open(newTake(), null) }
                Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(12)), verticalAlignment = Alignment.CenterVertically) {
                    if (takes.isEmpty()) Text("مفيش طلبات سفري مفتوحة — أي طلب سفري جديد هيتفتح من هنا", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    takes.forEach { o -> TakeChip(TableState.label(o.table), money(o.total) + " ج.م", true, Modifier.width(dp(200))) { open(o.table, o) } }
                }
                GhostBtn("الحجز", { bookOpen = true }, Modifier.width(dp(140)), height = 64)
                GhostBtn(if (kt.isEmpty()) "المطبخ" else "المطبخ (" + kt.size + ")", { kitchenOpen = true }, Modifier.width(dp(170)), height = 64)
                GhostBtn("طاولة +", { store.addTable() }, Modifier.width(dp(140)), height = 64)
            }
        }
    }
}

/** زر سفري في الشريط اللي تحت: أفقي وصغير بنفس ألوان السفري */
@Composable
private fun TakeChip(label: String, sub: String, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (busy) Pal.amberBtn else Pal.amberSoft
    val fg = if (busy) Pal.onAccent else Pal.amber
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(dp(16))).background(bg)
        .border(BorderStroke(dp(1.6f), Pal.hair), RoundedCornerShape(dp(16))).clickable(onClick = onClick).padding(horizontal = dp(10)),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = fg, fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, textAlign = TextAlign.Center)
        if (sub.isNotEmpty()) Text(sub, color = if (busy) Pal.onAccent else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
    }
}

@Composable
private fun BigTile(big: String, small: String, busy: Boolean, modifier: Modifier, take: Boolean = false, h: Float = 132f, onClick: () -> Unit) {
    val bg = if (busy) (if (take) Pal.amberBtn else Pal.tealBtn) else (if (take) Pal.amberSoft else Pal.white)
    val fg = if (busy) Pal.onAccent else (if (take) Pal.amber else Pal.ink)
    Column(
        modifier.height(dp(h)).clip(RoundedCornerShape(dp(18))).background(bg)
            .border(BorderStroke(dp(if (busy) 0f else 1.6f), Pal.hair), RoundedCornerShape(dp(18)))
            .clickable(onClick = onClick).padding(dp(8)),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(big, color = fg, fontSize = fs(if (big.length > 2) 34 else 46), fontWeight = FontWeight.Bold, fontFamily = Head, textAlign = TextAlign.Center)
        if (small.isNotEmpty()) Text(small, color = if (busy) Pal.onAccent else Pal.ink2, fontSize = fs(if (busy) 24 else 18), fontWeight = if (busy) FontWeight.Bold else FontWeight.Normal, fontFamily = Body, textAlign = TextAlign.Center)
    }
}

/** شريط فوق البيع لما طاولة مفتوحة: رجوع للطاولات، نقل، ضم */
@Composable
private fun TableBar(store: Store, cart: MutableList<SaleLine>, user: User?, toast: (String) -> Unit) {
    val t = TableState.active
    var pick by remember { mutableStateOf("") }   // "" | move | merge
    var splitOpen by remember { mutableStateOf(false) }
    var confirmMove by remember { mutableStateOf(0) }   // نقل على طاولة مشغولة: رقم الطاولة اللي مستنية تأكيد
    var srcOpen by remember { mutableStateOf(false) }    // ديالوج مصدر الطلب (صالة/سفري/دليفري/تطبيق)
    var kitchenOpen by remember { mutableStateOf(false) } // ديالوج إرسال الطلب للمطبخ + ملاحظات المطبخ
    var kNote by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(10), vertical = dp(8)), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
        GhostBtn("الطاولات", {
            if (t > 0) store.saveTableOrder(t, cart.toList())
            TableState.active = 0
            if (t > 0) cart.clear()
            TableState.onTables = true
        }, Modifier.width(dp(100)), height = 52)
        if (t > 0) {
            GhostBtn("نقل", { pick = "move" }, Modifier.width(dp(96)), height = 52)
            GhostBtn("ضم", { pick = "merge" }, Modifier.width(dp(96)), height = 52, enabled = store.db.tableOrders.any { it.table != t })
            // الحساب: الطاولة بتتحول «في الحساب» على لوحة الصالة لحد ما تتحصّل أو يتضاف صنف جديد
            GhostBtn("الحساب", {
                if (t > 0) {
                    store.saveTableOrder(t, cart.toList())
                    store.markTableBill(t)
                    toast("الحساب اتطلب على " + TableState.label(t) + " — " + money(cart.sumOf { it.total }) + " ج.م")
                }
            }, Modifier.width(dp(104)), height = 52, enabled = cart.isNotEmpty())
            // تقسيم الفاتورة: تدفع أصناف مختارة لوحدها والباقي يفضل مفتوح على الطاولة
            GhostBtn("تقسيم", { splitOpen = true }, Modifier.width(dp(104)), height = 52, enabled = cart.isNotEmpty())
            GhostBtn("للمطبخ", {
                if (t > 0) { store.saveTableOrder(t, cart.toList()); kNote = store.orderOf(t)?.note ?: ""; kitchenOpen = true }
            }, Modifier.width(dp(96)), height = 52)
        }
        // مصدر الطلب: كنترول واحد مضغوط في نفس صف الأدوات — الوظيفة زي ما هي، والسطر الكامل بيروح للبلاطات
        if (t > 0) GhostBtn(OrderSource.label(OrderSource.current) + " ▾", { srcOpen = true }, Modifier.width(dp(96)), height = 52)
        Spacer(Modifier.weight(1f))
        Text(if (t >= TableState.TAKE) TableState.label(t) else if (t > 0) "طاولة $t" else "", color = Pal.tealDeep, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(min = dp(96)))
    }
    if (kitchenOpen && t > 0) {
        val pending = store.kitchenPending(t)
        WideAlertDialog(width = 640,
            onDismissRequest = { kitchenOpen = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                // الزرارين اللي بيكتبوا في الفوتر المثبت — المحتوى بيسكرول تحتهم
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    PrimaryBtn("احفظ وابعت للمطبخ", {
                        store.setTableNote(t, kNote)
                        val send = store.kitchenPending(t)
                        if (send.isEmpty()) { toast("الملاحظات اتحفظت — مفيش جديد للمطبخ"); kitchenOpen = false }
                        else {
                            val img = Kitchen.render(store.db.settings.shopName, t, send, note = kNote)
                            store.markKitchenSent(t)
                            Thread { val err = Kitchen.print(img, store.db.settings); val wr = store.writeFailed(); if (err != null) toast((if (wr != null) "⚠ الطلب مش محفوظ على القرص: " + wr + " — " else "") + "الطلب على شاشة المطبخ، بس الطباعة ما تمتش: " + err) }.start()
                            toast("راحت للمطبخ: " + send.size + " سطر" + (if (kNote.isBlank()) "" else " · مع ملاحظات"))
                            kitchenOpen = false
                        }
                    }, Modifier.width(dp(300)), height = 56)
                    GhostBtn("حفظ الملاحظات بس", {
                        store.setTableNote(t, kNote); toast("الملاحظات اتحفظت"); kitchenOpen = false
                    }, Modifier.width(dp(220)), height = 56)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { kitchenOpen = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("للمطبخ — " + (if (t >= TableState.TAKE) TableState.label(t) else "طاولة $t"), fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(580)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text(if (pending.isEmpty()) "مفيش جديد للمطبخ — الملاحظات هتتحفظ وتطبع مع أول إرسال."
                         else "هيروح للمطبخ " + pending.size + " سطر.",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(kNote, { v -> kNote = v.take(120) }, "ملاحظات للمطبخ (اختياري — نص واحد على الطلب)", Modifier.fillMaxWidth(), height = 56)
                }
            })
    }
    if (srcOpen && t > 0) WideAlertDialog(width = 520,
        onDismissRequest = { srcOpen = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = { srcOpen = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("مصدر الطلب", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("بيتسجل على الفاتورة وبيطبع عليها وبيبان في التقارير.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                OrderSource.all.forEach { (k, nm) ->
                    GhostBtn(nm + if (OrderSource.current == k) " ✓" else "", { OrderSource.current = k; srcOpen = false },
                        Modifier.fillMaxWidth(), height = 54)
                }
            }
        })
    if (splitOpen && t > 0) {
        SplitDialog(store, cart, t, user, toast) { splitOpen = false }
    }
    if (confirmMove > 0) {
        val x = confirmMove
        val busyTotal = store.orderOf(x)?.total ?: 0.0
        WideAlertDialog(width = 640,
            onDismissRequest = { confirmMove = 0 }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                PrimaryBtn("اضم على طاولة $x", {
                    store.saveTableOrder(t, cart.toList())
                    val merged = store.mergeTables(x, t, store.orderOf(x)?.lines ?: emptyList())
                    cart.clear(); cart.addAll(merged)
                    TableState.active = x
                    confirmMove = 0
                    toast("طلب " + TableState.label(t) + " اتنقل على طاولة $x واتضم — فاتورة واحدة")
                }, Modifier.width(dp(300)), height = 56)
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmMove = 0 }) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
            title = { Text("طاولة $x مشغولة", fontSize = fs(25), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Text("عليها طلب بـ " + money(busyTotal) + " ج.م. لو نقلت طلب " + TableState.label(t) + " عليها، الطلبين هيتضموا في فاتورة واحدة على طاولة $x. مفيش فصل تلقائي بعد كده — الفصل بيبقى بالتقسيم.",
                    color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
            }
        )
    }
    if (pick.isNotEmpty() && t > 0) {
        val move = pick == "move"
        // النقل بيعرض كل الطاولات: الفاضية بتنقل، والمشغولة بتطلب تأكيد لأن النقل عليها = ضم الطلبين
        val choices = if (move) (1..store.tablesN()).filter { it != t } else store.db.tableOrders.map { it.table }.filter { it != t }
        WideAlertDialog(width = 568, 
            onDismissRequest = { pick = "" }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pick = "" }) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
            title = { Text(if (move) "انقل ${TableState.label(t)} لأنهي طاولة؟" else "ضم أنهي طلب على ${TableState.label(t)}؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(520)).heightIn(max = dp(420)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    if (choices.isEmpty()) Text(if (move) "مفيش طاولة تانية" else "مفيش طلب تاني مفتوح", color = Pal.ink2, fontSize = fs(20), fontFamily = Body)
                    // اختيار على شكل سطر واضح: الرقم على الشمال والحساب على اليمين — مايتقصش زي المربعات الصغيرة
                    choices.forEach { x ->
                        val o = store.orderOf(x)
                        val busy = o != null
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                            .background(if (busy) Pal.tealBtn else Pal.white)
                            .border(BorderStroke(dp(1.4f), Pal.hair), RoundedCornerShape(dp(12)))
                            .clickable {
                                if (move) {
                                    if (o != null) { pick = ""; confirmMove = x; return@clickable }
                                    store.saveTableOrder(t, cart.toList())
                                    if (store.moveTable(t, x)) { TableState.active = x; toast("اتنقلت لطاولة $x") } else toast("طاولة $x مشغولة")
                                } else {
                                    val merged = store.mergeTables(t, x, cart.toList())
                                    cart.clear(); cart.addAll(merged)
                                    toast("اتضم ${TableState.label(x)} على ${TableState.label(t)}")
                                }
                                pick = ""
                            }.padding(horizontal = dp(16), vertical = dp(12)),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(TableState.label(x), color = if (busy) Pal.onAccent else Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                            Spacer(Modifier.weight(1f))
                            Text(if (o == null) "فاضية" else money(o.total) + " ج.م", color = if (busy) Pal.onAccent else Pal.ink2, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
        )
    }
}
/**
 * تقسيم فاتورة الطاولة بطريقتين:
 * - بالأصناف: تختار أصناف أو كميات وتدفعها لوحدها كفاتورة، والباقي يفضل مفتوح.
 * - بالأفراد: كل صنف بيتنسب لشخص، وكل شخص بيتدفع نصيبه لوحده.
 * لو مفيش باقي، الطاولة بتتقفل والشاشة ترجع للطاولات.
 */
@Composable
private fun SplitDialog(store: Store, cart: MutableList<SaleLine>, table: Int, user: User?, toast: (String) -> Unit, onClose: () -> Unit) {
    val lines = cart.toList()
    var mode by remember { mutableStateOf("items") }
    val picked = remember { mutableStateMapOf<Int, Int>() }
    val people = remember { mutableStateListOf("شخص ١", "شخص ٢") }
    var person by remember { mutableStateOf(0) }
    val assign = remember { mutableStateMapOf<Int, Int>() }
    var method by remember { mutableStateOf(Pay.CASH) }
    var err by remember { mutableStateOf("") }
    val chosen: List<SaleLine> =
        if (mode == "items") lines.indices.mapNotNull { i -> val q = picked[i] ?: 0; if (q > 0) lines[i].copy(qty = q) else null }
        else lines.indices.mapNotNull { i -> if ((assign[i] ?: -1) == person) lines[i] else null }
    val chosenTotal = chosen.sumOf { it.total }
    val allTotal = lines.sumOf { it.total }
    fun payNow() {
        if (chosen.isEmpty()) { err = if (mode == "items") "اختار صنف واحد على الأقل" else "مفيش أصناف على " + people.getOrElse(person) { "الشخص ده" }; return }
        val id = store.tableSplitByItems(table, chosen, user, method, chosenTotal, source = OrderSource.forTable(table))
        if (id == 0L) { err = "التقسيم ما اتمش — راجع الأصناف والكميات"; return }
        val saveWarn = store.writeFailed()
        val rest = store.orderOf(table)?.lines ?: emptyList()
        cart.clear(); cart.addAll(rest)
        if (saveWarn != null) {
            // الفاتورة اتسجلت بس الطاولة ماتحدّثتش: لو الكاشير دفع تاني هيبقى تحصيل مزدوج
            err = "⚠ فاتورة $id اتسجلت، بس الطاولة ماتحدّثتش: $saveWarn — ماتعيدش الدفع، ظبط الطاولة يدوي"
            return
        }
        toast(if (rest.isEmpty()) "فاتورة $id اتدفعت — الطاولة اتقفلت"
        else "فاتورة $id اتدفعت — فاضل " + money(rest.sumOf { it.total }) + " ج.م على الطاولة")
        if (rest.isEmpty()) { TableState.active = 0; TableState.onTables = true }
        onClose()
    }
    WideAlertDialog(width = 940, maxHeight = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { PrimaryBtn(if (mode == "items") "ادفع المختار" else "ادفع نصيب " + people.getOrElse(person) { "" }, { payNow() }, Modifier.width(dp(340)), height = 58) },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تقسيم " + TableState.label(table), fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(880)).heightIn(max = dp(560)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Chip("بالأصناف", mode == "items", { mode = "items" })
                    Chip("بالأفراد", mode == "people", { mode = "people" })
                }
                if (mode == "items") {
                    Text("اختار اللي هيتدفع دلوقتي — الباقي يفضل مفتوح على الطاولة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    lines.forEachIndexed { i, l ->
                        val q = picked[i] ?: 0
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (q > 0) Pal.tealSoft else Pal.white)
                            .border(BorderStroke(dp(1.4f), if (q > 0) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(14), vertical = dp(10)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name + (if (l.mods.isNotEmpty()) " · " + l.mods.joinToString("، ") { it.name } else ""), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(money(l.price) + " ج.م × " + l.qty, color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.width(dp(170)))
                            GhostBtn("−", { picked[i] = (q - 1).coerceAtLeast(0) }, Modifier.width(dp(58)), height = 44, enabled = q > 0)
                            Text("$q", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(46)), textAlign = TextAlign.Center)
                            GhostBtn("+", { picked[i] = (q + 1).coerceAtMost(l.qty) }, Modifier.width(dp(58)), height = 44, enabled = q < l.qty)
                            Text(if (q > 0) money(l.copy(qty = q).total) + " ج.م" else "—", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(140)), textAlign = TextAlign.End)
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        people.forEachIndexed { i, nm -> Chip(nm, person == i, { person = i }) }
                        GhostBtn("شخص +", { if (people.size < 12) { people.add("شخص " + (people.size + 1)); person = people.size - 1 } }, Modifier.width(dp(120)), height = 44, enabled = people.size < 12)
                    }
                    Text("دوس على الصنف عشان تحطه على " + people.getOrElse(person) { "" } + " — وكل شخص بيتدفع نصيبه لوحده.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    lines.forEachIndexed { i, l ->
                        val who = assign[i] ?: -1
                        val mine = who == person
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (mine) Pal.tealSoft else Pal.white)
                            .border(BorderStroke(dp(1.4f), if (mine) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
                            .clickable { assign[i] = person }
                            .padding(horizontal = dp(14), vertical = dp(12)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name + (if (l.mods.isNotEmpty()) " · " + l.mods.joinToString("، ") { it.name } else ""), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(money(l.price) + " ج.م × " + l.qty, color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.width(dp(150)))
                            Text(if (who >= 0) people.getOrElse(who) { "" } else "لسه مش متوزع", color = if (who >= 0) Pal.tealDeep else Pal.ink2, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(180)))
                            Text(money(l.total) + " ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(130)), textAlign = TextAlign.End)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Pay.all.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                }
                Text((if (mode == "items") "المختار: " else "نصيب " + people.getOrElse(person) { "" } + ": ") + money(chosenTotal) + " ج.م · إجمالي الفاتورة: " + money(allTotal) + " ج.م", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}

/**
 * شاشة المطبخ (٣): التكتات بمحطتها (مطبخ / بار) وحالتها.
 * فلتر المحطة وفلتر الحالة · التكت بيقفل لما الويتر يستلمه · اللي فات وقته بيتعلم متأخر ·
 * وبانل معدل التحضير النهاردة لكل محطة.
 */
@Composable
private fun KitchenBoard(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { tick = System.currentTimeMillis(); kotlinx.coroutines.delay(10000) } }
    val prep = store.db.settings.kitchenPrepMin.coerceAtLeast(1)
    val lateAfter = 12                       // «اللي فات ١٢ دقيقة بيتعلم متأخر»
    var station by remember { mutableStateOf("all") }    // all | kitchen | bar
    var status by remember { mutableStateOf("all") }     // all | ready | late | started | served
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    val all = store.kitchenTickets()          // اللي اتبعت ومحدش قال خلص (بما فيهم اللي اتقدم)
    val live = all.filter { it.servedAt.isBlank() }
    val ready = live.filter { it.readyAt.isNotBlank() }
    val servedToday = all.filter { it.servedAt.isNotBlank() }
    val lateCount = live.count { store.minutesSince(it.sentAt) >= lateAfter }
    val kitchenCount = live.count { o -> o.lines.any { store.stationOfLine(it) == "" } }
    val barCount = live.count { o -> o.lines.any { store.stationOfLine(it) == "bar" } }

    fun stationOf(o: pos.data.TableOrder) = if (o.lines.any { store.stationOfLine(it) == "bar" } && o.lines.none { store.stationOfLine(it) == "" }) "bar" else ""
    fun passes(o: pos.data.TableOrder): Boolean {
        if (station != "all" && stationOf(o) != station) return false
        return when (status) {
            "ready" -> o.readyAt.isNotBlank() && o.servedAt.isBlank()
            "late" -> o.servedAt.isBlank() && store.minutesSince(o.sentAt) >= lateAfter
            "started" -> o.startedAt.isNotBlank() && o.servedAt.isBlank()
            "served" -> o.servedAt.isNotBlank()
            else -> true
        }
    }
    val shown = all.filter { passes(it) }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(14), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
        // ---------- الرأس ----------
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            Text("شاشة المطبخ", color = Pal.tealDeep, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
            // الرأس بيعدّ المحطات بس — «متأخر» مكانه الفلتر والملخص، عشان مفيش سطرين بأرقام مختلفة
            val filtered = station != "all" || status != "all"
            Text(if (filtered) "· معروض ${shown.size}" else "· $kitchenCount مطبخ · $barCount بار", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("↑ فوق", { scope.launch { scroll.animateScrollTo(0) } }, Modifier.width(dp(110)), height = 46)
            GhostBtn("الطاولات", onClose, Modifier.width(dp(150)), height = 46)
        }
        Text("الأوردرات بمحطتها: مطبخ وبار — كل تكت بوقته وحالته", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

        // ---------- الفلاتر ----------
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            Text("المحطات", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            Chip("الكل", station == "all", { station = "all" })
            Chip("مطبخ", station == "", { station = "" })
            Chip("بار", station == "bar", { station = "bar" })
            Spacer(Modifier.width(dp(14)))
            Chip("جاهز", status == "ready", { status = if (status == "ready") "all" else "ready" })
            Chip("تأخير", status == "late", { status = if (status == "late") "all" else "late" })
            Chip("جاري", status == "started", { status = if (status == "started") "all" else "started" })
            Chip("اتقدم", status == "served", { status = if (status == "served") "all" else "served" })
            Spacer(Modifier.weight(1f))
            Text("$kitchenCount مطبخ · $barCount بار · ${ready.size} جاهز", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }

        // ---------- التكتات ----------
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(dp(10))) {
            if (shown.isEmpty()) Text("مفيش تكتات بالفلتر ده — أي طلب يتبعت من شريط الطاولة هيظهر هنا على طول.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            Row(Modifier.fillMaxWidth().padding(end = dp(4)), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.Top) {
                val cols = if (station == "all") listOf("" to "مطبخ", "bar" to "بار") else listOf(station to (if (station == "bar") "بار" else "مطبخ"))
                // العمود اللي مفيش فيه تكت بيبقى شريط رفيع، والتاني بياخد العرض كله —
                // نص الشاشة مايفضلش فاضي في مطبخ شغال (قرار أمر ١٥/١٢).
                val kitchenShown = shown.count { o -> stationOf(o) != "bar" && o.servedAt.isBlank() }
                val barShown = shown.count { o -> stationOf(o) == "bar" && o.servedAt.isBlank() }
                val thin = if (station == "all") stationColumnThin(kitchenShown, barShown) else Pair(false, false)
                cols.forEach { (st, label) ->
                    val mine = shown.filter { o -> (st == "bar") == (stationOf(o) == "bar") && o.servedAt.isBlank() }
                    val isThin = if (st == "bar") thin.second else thin.first
                    Column(if (isThin) Modifier.width(dp(132)) else Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                            Spacer(Modifier.width(dp(8)))
                            Pill("${mine.size} تكت", Pal.tealDeep, Pal.tealSoft)
                            Spacer(Modifier.weight(1f))
                        }
                        mine.forEach { o -> TicketCard(store, o, lateAfter, toast) }
                    }
                }
            }

            // ---------- جاهز للتقديم ----------
            if (station == "all" && status == "all" || status == "ready") {
                val readyShown = shown.filter { it.readyAt.isNotBlank() && it.servedAt.isBlank() }
                if (readyShown.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(Pal.tealSoft).padding(dp(12)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("جاهز للتقديم · ${readyShown.size} تكت", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                        readyShown.forEach { o ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                                Text(TableState.label(o.table), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("جاهز · ${o.lines.joinToString("، ") { it.name + " ×" + it.qty }}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                                GhostBtn("اتقدم", {
                                    store.markTicketServed(o.table)
                                    val e = store.lastWriteError()
                                    toast(e ?: ("الويتر استلم " + TableState.label(o.table)))
                                }, Modifier.width(dp(110)), height = 42)
                            }
                        }
                    }
                }
            }

            // ---------- سطر الشرح ----------
            Text("التكت بيقفل لما الويتر يستلمه، والوقت بيتحسب من لحظة الإرسال · اللي فات $lateAfter دقيقة بيتعلم متأخر.",
                color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

            // ---------- معدل التحضير ----------
            CardBox(Modifier.fillMaxWidth()) {
                Text("معدل التحضير النهاردة", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text("من أول تكت لآخره", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    listOf("" to "مطبخ", "bar" to "بار").forEach { (st, label) ->
                        val p = store.prepStatToday(st)
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(dp(10))).background(Pal.sand).padding(dp(10))) {
                            Text(label, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text(if (p.count == 0) "مفيش تكتات النهاردة" else "${p.avgMin} دقيقة متوسط · أطول ${p.maxMin}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                    }
                    val served = store.prepStatToday("")
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(dp(10))).background(Pal.sand).padding(dp(10))) {
                        Text("من التكت للويتر", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text(if (served.servedAvgMin == 0) "لسه مفيش تكت اتقدم النهاردة" else "${served.servedAvgMin} دقيقة متوسط", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                }
                Spacer(Modifier.height(dp(4)))
                Text("المعدل بيتحسب من لحظة الإرسال لحد ما الويتر يستلم التكت · ${servedToday.size} أوردر النهاردة.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    }
}

/** تكت واحد: المحطة · الوقت اللي عدّى · السطور والملاحظات · أزرار بدء/جاهز */
@Composable
private fun TicketCard(store: Store, o: pos.data.TableOrder, lateAfter: Int, toast: (String) -> Unit) {
    val mins = store.minutesSince(o.sentAt)
    val late = mins >= lateAfter
    val st = if (o.lines.any { store.stationOfLine(it) == "bar" }) "بار" else "مطبخ"
    val readyNow = o.readyAt.isNotBlank() && o.servedAt.isBlank()
    val bg = when {
        o.servedAt.isNotBlank() -> Pal.sand
        readyNow -> Pal.white          // الجاهز أبيض بحد أخضر وشارة خضراء — مش لون دافي زي المتأخر
        late -> Pal.amberSoft
        else -> Pal.white
    }
    val edge = when {
        o.servedAt.isNotBlank() -> Pal.hair
        readyNow -> Pal.green
        late -> Pal.amberBtn
        else -> Pal.hair
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(bg)
        .border(BorderStroke(dp(1.6f), edge), RoundedCornerShape(dp(12))).padding(horizontal = dp(9), vertical = dp(7)), verticalArrangement = Arrangement.spacedBy(dp(2))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            Text(TableState.label(o.table), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("$mins دقيقة", color = if (late) Pal.amber else Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            if (readyNow) Text("جاهز ✓", color = Pal.onAccent, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body,
                modifier = Modifier.clip(RoundedCornerShape(dp(8))).background(Pal.green).padding(horizontal = dp(7), vertical = dp(2)))
            if (late && !readyNow) Text("متأخر", color = Pal.onAccent, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body,
                modifier = Modifier.clip(RoundedCornerShape(dp(8))).background(Pal.amber).padding(horizontal = dp(7), vertical = dp(2)))
            Spacer(Modifier.weight(1f))
            Pill(st, Pal.ink2, Pal.sand)
        }
        o.lines.forEach { l ->
            Text(l.name + " ×" + l.qty + (if (l.mods.isNotEmpty()) " · " + l.mods.joinToString("، ") { it.name } else "") + (if (l.size.isNotBlank()) " · " + l.size else ""),
                color = Pal.ink, fontSize = fs(15), fontFamily = Body, maxLines = 1)
        }
        if (o.note.isNotBlank()) Text("ملاحظة: " + o.note, color = Pal.amber, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
        if (o.servedAt.isBlank()) {
            Spacer(Modifier.height(dp(2)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                if (o.startedAt.isBlank()) GhostBtn("جاري", { store.markTicketStarted(o.table); toast(store.lastWriteError() ?: ("بدأ تحضير " + TableState.label(o.table))) }, Modifier.weight(1f), height = 38)
                if (o.readyAt.isBlank()) PrimaryBtn("جاهز", { store.markTicketReady(o.table); toast(store.lastWriteError() ?: ("جاهز " + TableState.label(o.table))) }, Modifier.weight(1f), height = 38)
                else GhostBtn("اتقدم", { store.markTicketServed(o.table); toast(store.lastWriteError() ?: ("اتقدم " + TableState.label(o.table))) }, Modifier.weight(1f), height = 38)
            }
        }
    }
}

/**
 * حجز طاولة: تاريخ ووقت وعدد ضيوف واسم وتليفون وعربون اختياري.
 * العربون الكاش بيدخل الدرج بإيداع مسمّى، والإلغاء بيطلب سبب إلزامي ويرجّع العربون بمصروف.
 * «وصل» بيعلّم الحجز ويفتح الطاولة على طول.
 */
@Composable
fun BookingDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var table by remember { mutableStateOf("1") }
    var date by remember { mutableStateOf(today()) }
    var time by remember { mutableStateOf("") }
    var guests by remember { mutableStateOf("2") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dep by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var err by remember { mutableStateOf("") }
    var cancelId by remember { mutableStateOf(0L) }
    var reason by remember { mutableStateOf("") }
    val list = store.tableBookingsOn(date)
    WideAlertDialog(width = 960, maxHeight = 760,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("احجز الطاولة", {
                val e = store.bookTable(table.toIntOrNull() ?: 0, date, time, guests.toIntOrNull() ?: 0, name, phone, note, dep.toDoubleOrNull() ?: 0.0, method, user)
                if (e != null) err = e else { err = ""; time = ""; name = ""; phone = ""; note = ""; dep = ""; toast("الحجز اتسجل — طاولة $table") }
            }, Modifier.width(dp(300)), height = 56)
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("حجز طاولة", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(900)).heightIn(max = dp(620)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(table, { v -> table = v.filter { it.isDigit() }.take(2) }, "الطاولة", Modifier.width(dp(120)), height = 54, keyboardNumbers = true)
                    BigField(fmtDate(date), { v -> date = toIsoDate(v.take(10)) }, "التاريخ (يوم-شهر-سنة)", Modifier.width(dp(250)), height = 54)
                    BigField(time, { v -> time = v.take(5) }, "الوقت (مثل 20:30)", Modifier.width(dp(210)), height = 54)
                    BigField(guests, { v -> guests = v.filter { it.isDigit() }.take(2) }, "عدد الضيوف", Modifier.width(dp(140)), height = 54, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(40) }, "اسم العميل", Modifier.width(dp(320)), height = 54)
                    BigField(phone, { v -> phone = v.take(15) }, "التليفون", Modifier.width(dp(220)), height = 54)
                    BigField(dep, { v -> dep = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "عربون", Modifier.width(dp(160)), height = 54, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    Text("العربون:", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Pay.all.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                }
                BigField(note, { v -> note = v.take(60) }, "ملاحظة (اختياري)", Modifier.width(dp(520)), height = 54)
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text("حجوزات " + date, color = Pal.tealDeep, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (list.isEmpty()) Text("مفيش حجوزات في اليوم ده", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                list.forEach { b ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (b.status == "booked") Pal.white else Pal.chipBg)
                        .border(BorderStroke(dp(1.4f), Pal.hair), RoundedCornerShape(dp(12))).padding(horizontal = dp(14), vertical = dp(10)),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        Text("طاولة ${b.table}", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text(b.time + " · " + b.name + (if (b.guests > 0) " · ${b.guests} ضيف" else "") + (if (b.note.isNotBlank()) " · " + b.note else ""),
                            color = Pal.ink, fontSize = fs(18), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                        if (b.deposit > 0.004) Text("عربون " + money(b.deposit) + " ج.م", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        // «متبقي للعميل» معناها عربون اتخصم من فاتورة وفضل منه — مش عربون لسه مااتخصمش أصلًا
                        val restDep = Math.round((b.deposit - b.depositUsed).coerceAtLeast(0.0) * 100.0) / 100.0
                        if (restDep > 0.004 && b.invoiceId > 0L && b.status != "cancelled")
                            Text("متبقي للعميل " + money(restDep) + " ج.م", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text(when (b.status) { "booked" -> "محجوز"; "arrived" -> "وصل"; "cancelled" -> "ملغي"; else -> b.status },
                            color = if (b.status == "cancelled") Pal.red else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (b.status == "booked") {
                            GhostBtn("وصل", {
                                val t = store.arriveTableBooking(b.id)
                                if (t > 0) {
                                    TableState.active = t; TableState.onTables = false
                                    val open = if (b.invoiceId == 0L) Math.round((b.deposit - b.depositUsed).coerceAtLeast(0.0) * 100.0) / 100.0 else 0.0
                                    TableState.bookingId = b.id
                                    TableState.bookingDeposit = open
                                    if (open > 0.004) toast("عربون الحجز " + money(open) + " ج.م هيتخصم من فاتورة الطاولة")
                                    onClose()
                                }
                            }, Modifier.width(dp(90)), height = 44)
                            GhostBtn("إلغاء", { cancelId = b.id; reason = "" }, Modifier.width(dp(100)), height = 44)
                        }
                        if (restDep > 0.004 && b.invoiceId > 0L && b.status != "cancelled") {
                            GhostBtn("رد الباقي", {
                                val e = store.refundBookingDepositRest(b.id, user)
                                toast(e ?: ("رجع للعميل " + money(restDep) + " ج.م — اتسجل مصروف على الحجز"))
                            }, Modifier.width(dp(130)), height = 44)
                        }
                        if (b.status == "cancelled" && b.cancelReason.isNotBlank())
                            Text("· " + b.cancelReason, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
                    }
                }
            }
        }
    )
    if (cancelId > 0L) {
        WideAlertDialog(width = 580, onDismissRequest = { cancelId = 0L }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                PrimaryBtn("الغي الحجز", {
                    val e = store.cancelTableBooking(cancelId, reason, user)
                    if (e != null) toast(e) else { toast("الحجز اتلغى"); cancelId = 0L }
                }, Modifier.width(dp(240)), height = 52)
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { cancelId = 0L }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("سبب إلغاء الحجز", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { BigField(reason, { reason = it.take(60) }, "السبب (إلزامي)", Modifier.fillMaxWidth(), height = 54) }
        )
    }
}

/**
 * عرض عمود المحطة في شاشة المطبخ: (مطبخ رفيع؟, بار رفيع؟).
 * محطة معاها صفر تكت = شريط رفيع، والمحطة التانية تاخد العرض كله.
 * الاتنين فيهم تكتات = متساويين زي التصميم. الاتنين فاضيين = زي التصميم برضه (مفيش تكتات تاخد العرض).
 */
internal fun stationColumnThin(kitchen: Int, bar: Int): Pair<Boolean, Boolean> =
    Pair(kitchen == 0 && bar > 0, bar == 0 && kitchen > 0)
