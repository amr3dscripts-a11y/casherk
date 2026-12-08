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
import androidx.compose.runtime.*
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
    /** أرقام الطلبات من 100 وطالع هي طلبات سفري (من غير طاولة)؛ أقل من كده طاولات */
    const val TAKE = TAKE_FROM
    fun label(t: Int) = if (t >= TAKE) "سفري ${t - TAKE + 1}" else "$t"

    /** بعد ما فاتورة الطاولة تتقفل: الطلب يتشال والشاشة ترجع للطاولات */
    fun finishSale(store: Store) {
        if (active > 0) { store.closeTable(active); active = 0; onTables = true }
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
    if (store.db.settings.businessType != "restaurant") { SaleScreen(store, cart, user, toast); return }
    if (TableState.onTables) TablesScreen(store, cart, toast)
    else Column(Modifier.fillMaxSize()) {
        TableBar(store, cart, user, toast)
        Box(Modifier.weight(1f).fillMaxWidth()) { SaleScreen(store, cart, user, toast) }
    }
}

@Composable
private fun TablesScreen(store: Store, cart: MutableList<SaleLine>, toast: (String) -> Unit) {
    var kitchenOpen by remember { mutableStateOf(false) }
    if (kitchenOpen) { KitchenBoard(store, toast) { kitchenOpen = false }; return }
    val n = store.tablesN()
    val kt = store.kitchenTickets()
    val takes = store.db.tableOrders.filter { it.table >= TableState.TAKE }
    fun open(t: Int, o: TableOrder?) {
        if (cart.isNotEmpty() && TableState.active == 0) { toast("في فاتورة مفتوحة، خلصها أو امسحها الأول"); return }
        cart.clear(); if (o != null) cart.addAll(o.lines)
        TableState.active = t; TableState.onTables = false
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
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(14), vertical = dp(8)), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
        GhostBtn("الطاولات", {
            if (t > 0) store.saveTableOrder(t, cart.toList())
            TableState.active = 0
            if (t > 0) cart.clear()
            TableState.onTables = true
        }, Modifier.width(dp(150)), height = 52)
        if (t > 0) {
            GhostBtn("نقل", { pick = "move" }, Modifier.width(dp(110)), height = 52)
            GhostBtn("ضم", { pick = "merge" }, Modifier.width(dp(110)), height = 52, enabled = store.db.tableOrders.any { it.table != t })
            // تقسيم الفاتورة: تدفع أصناف مختارة لوحدها والباقي يفضل مفتوح على الطاولة
            GhostBtn("تقسيم", { splitOpen = true }, Modifier.width(dp(120)), height = 52, enabled = cart.isNotEmpty())
            GhostBtn("للمطبخ", {
                if (t > 0) {
                    store.saveTableOrder(t, cart.toList())
                    val pending = store.kitchenPending(t)
                    if (pending.isEmpty()) toast("مفيش جديد للمطبخ")
                    else {
                        // الطلب بيروح للمطبخ (الشاشة) على طول، والطباعة لوحة منفصلة — طابعة مش موصولة مابتوقفش الطلب
                        val img = Kitchen.render(store.db.settings.shopName, t, pending)
                        store.markKitchenSent(t)
                        Thread { val err = Kitchen.print(img, store.db.settings); if (err != null) toast("الطلب على شاشة المطبخ، بس الطباعة ما تمتش: " + err) }.start()
                        toast("راحت للمطبخ: " + pending.size + " سطر")
                    }
                }
            }, Modifier.width(dp(130)), height = 52)
        }
        Spacer(Modifier.weight(1f))
        Text(if (t >= TableState.TAKE) TableState.label(t) else if (t > 0) "طاولة $t" else "", color = Pal.tealDeep, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
    // مصدر الطلب: صالة/سفري/دليفري/تطبيق — بيتسجل على الفاتورة اللي بتتقفل من هنا
    if (t > 0) Row(Modifier.fillMaxWidth().padding(horizontal = dp(14)), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
        Text("مصدر الطلب:", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        OrderSource.all.forEach { (k, nm) -> Chip(nm, OrderSource.current == k, { OrderSource.current = k }) }
    }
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
        val rest = store.orderOf(table)?.lines ?: emptyList()
        cart.clear(); cart.addAll(rest)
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
 * شاشة المطبخ: كل طلب اتبعت للمطبخ بيظهر هنا بوقت وصوله والوقت اللي عدّى،
 * ووقت التحضير المتوقع من الإعدادات. الأصفر = عدّى الوقت المتوقع، الأحمر = اتأخر كتير.
 * «تم التحضير» بيشيل الطلب من الشاشة والطلب بيفضل مفتوح على الطاولة.
 */
@Composable
private fun KitchenBoard(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { tick = System.currentTimeMillis(); kotlinx.coroutines.delay(10000) } }
    // الساعة دي مقصودة: بتحرّك إعادة الرسم كل ١٠ ثواني عشان عدّاد الدقايق يتحدث لوحده
    val nowTxt = try { fmtTime(java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(tick), java.time.ZoneId.systemDefault()).toString()) } catch (e: Exception) { "" }
    val prep = store.db.settings.kitchenPrepMin.coerceAtLeast(1)
    val tickets = store.kitchenTickets()
    Column(Modifier.fillMaxSize().padding(dp(16)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(14))) {
            Text("المطبخ", color = Pal.tealDeep, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("وقت التحضير المتوقع: $prep دقيقة", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
            Text("دلوقتي $nowTxt", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("الطاولات", onClose, Modifier.width(dp(170)), height = 58)
        }
        if (tickets.isEmpty()) Text("مفيش طلبات عند المطبخ دلوقتي — أي طلب يتبعت من شريط الطاولة هيظهر هنا على طول.", color = Pal.ink2, fontSize = fs(20), fontFamily = Body)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(12))) {
            tickets.forEach { o ->
                val mins = store.minutesSince(o.sentAt)
                val late = mins >= prep
                val veryLate = mins >= prep + prep / 2
                val bg = if (veryLate) Pal.redSoft else if (late) Pal.amberSoft else Pal.white
                val edge = if (veryLate) Pal.red else if (late) Pal.amberBtn else Pal.hair
                val ready = try { fmtTime(java.time.LocalDateTime.parse(o.sentAt).plusMinutes(prep.toLong()).toString()) } catch (e: Exception) { "" }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(16))).background(bg)
                    .border(BorderStroke(dp(2f), edge), RoundedCornerShape(dp(16))).padding(dp(14)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                        Text(TableState.label(o.table), color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text("وصل " + fmtTime(o.sentAt), color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                        Text("عدّى $mins دقيقة", color = if (late) (if (veryLate) Pal.red else Pal.amber) else Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (ready.isNotBlank()) Text("المتوقع $ready", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                        if (veryLate) Text("متأخر", color = Pal.onAccent, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
                            modifier = Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.red).padding(horizontal = dp(10), vertical = dp(4)))
                        Spacer(Modifier.weight(1f))
                        PrimaryBtn("تم التحضير", { store.kitchenDone(o.table); toast("المطبخ خلّص " + TableState.label(o.table)) }, Modifier.width(dp(200)), height = 52)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        o.lines.forEach { l ->
                            Text("${l.name} × ${l.qty}" + (if (l.mods.isNotEmpty()) " · " + l.mods.joinToString("، ") { it.name } else ""),
                                color = Pal.ink, fontSize = fs(18), fontFamily = Body,
                                modifier = Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.white).padding(horizontal = dp(10), vertical = dp(6)))
                        }
                    }
                }
            }
        }
    }
}
