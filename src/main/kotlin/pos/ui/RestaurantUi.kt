package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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

/** البيع: في المطاعم والكافيهات بيبدأ من الطاولات، وفي غيرها شاشة البيع زي ما هي */
@Composable
fun SaleEntry(store: Store, cart: MutableList<SaleLine>, user: User, toast: (String) -> Unit) {
    if (store.db.settings.businessType != "restaurant") { SaleScreen(store, cart, user, toast); return }
    if (TableState.onTables) TablesScreen(store, cart, toast)
    else Column(Modifier.fillMaxSize()) {
        TableBar(store, cart, toast)
        Box(Modifier.weight(1f).fillMaxWidth()) { SaleScreen(store, cart, user, toast) }
    }
}

@Composable
private fun TablesScreen(store: Store, cart: MutableList<SaleLine>, toast: (String) -> Unit) {
    val n = store.tablesN()
    val takes = store.db.tableOrders.filter { it.table >= TableState.TAKE }
    fun open(t: Int, o: TableOrder?) {
        if (cart.isNotEmpty() && TableState.active == 0) { toast("في فاتورة مفتوحة، خلصها أو امسحها الأول"); return }
        cart.clear(); if (o != null) cart.addAll(o.lines)
        TableState.active = t; TableState.onTables = false
    }
    // الطاولات بتتمدد على طول الشاشة: مفيش فراغ كبير تحت، والأرقام تفضل كبيرة وواضحة
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val tRows = (n + 3) / 4
    val kRows = ((takes.size + 1) + 3) / 4
    val rows = tRows + kRows
    val tileH = ((maxHeight.value - 32f - rows * 14f - 60f) / rows).coerceIn(132f, 300f)
    Column(Modifier.fillMaxSize().padding(dp(16)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(14))) {
        // الطاولات: أرقام كبيرة، الفاضية بيضا والمشغولة ملونة وعليها الحساب الجاري
        (1..n).toList().chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                row.forEach { t ->
                    val m = Modifier.weight(1f)
                    val o = store.orderOf(t)
                    BigTile("$t", if (o == null) "فاضية" else money(o.total) + " ج.م", o != null, m, h = tileH) { open(t, o) }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // خط فاصل، وعلى شماله زر صغير لطاولة زيادة — مش مربع كبير في وسط الطاولات
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(14))) {
            Box(Modifier.weight(1f).height(dp(1)).background(Pal.hair))
            GhostBtn("طاولة +", { store.addTable() }, Modifier.width(dp(150)), height = 52)
        }
        // السفري: دايمًا ظاهر هنا، «سفري جديد» ثابت في أول الصف، وكل طلب سفري مفتوح له مربع بحسابه
        (listOf(-1) + takes.map { it.table }).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                row.forEach { t ->
                    val m = Modifier.weight(1f)
                    if (t == -1) BigTile("سفري جديد", "", false, m, take = true, h = tileH) {
                        open((maxOf(takes.maxOfOrNull { it.table } ?: (TableState.TAKE - 1), TableState.TAKE - 1)) + 1, null)
                    } else { val o = store.orderOf(t); BigTile(TableState.label(t), money(o?.total ?: 0.0) + " ج.م", true, m, take = true, h = tileH) { open(t, o) } }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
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
private fun TableBar(store: Store, cart: MutableList<SaleLine>, toast: (String) -> Unit) {
    val t = TableState.active
    var pick by remember { mutableStateOf("") }   // "" | move | merge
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
            GhostBtn("للمطبخ", {
                if (t > 0) {
                    store.saveTableOrder(t, cart.toList())
                    val pending = store.kitchenPending(t)
                    if (pending.isEmpty()) toast("مفيش جديد للمطبخ")
                    else {
                        val img = Kitchen.render(store.db.settings.shopName, t, pending)
                        Thread { val err = Kitchen.print(img, store.db.settings); if (err == null) store.markKitchenSent(t) else toast(err) }.start()
                        toast("راحت للمطبخ: " + pending.size + " سطر")
                    }
                }
            }, Modifier.width(dp(130)), height = 52)
        }
        Spacer(Modifier.weight(1f))
        Text(if (t >= TableState.TAKE) TableState.label(t) else if (t > 0) "طاولة $t" else "", color = Pal.tealDeep, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
    if (pick.isNotEmpty() && t > 0) {
        val move = pick == "move"
        val choices = if (move) (1..store.tablesN()).filter { it != t && store.orderOf(it) == null } else store.db.tableOrders.map { it.table }.filter { it != t }
        WideAlertDialog(width = 900, 
            onDismissRequest = { pick = "" }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pick = "" }) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
            title = { Text(if (move) "انقل ${TableState.label(t)} لأنهي طاولة؟" else "ضم أنهي طلب على ${TableState.label(t)}؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    if (choices.isEmpty()) Text(if (move) "مفيش طاولة فاضية" else "مفيش طلب تاني مفتوح", color = Pal.ink2, fontSize = fs(20), fontFamily = Body)
                    choices.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                            row.forEach { x ->
                                val o = store.orderOf(x)
                                BigTile(TableState.label(x), if (o == null) "فاضية" else money(o.total) + " ج.م", o != null, Modifier.weight(1f), take = x >= TableState.TAKE) {
                                    if (move) {
                                        store.saveTableOrder(t, cart.toList())
                                        if (store.moveTable(t, x)) { TableState.active = x; toast("اتنقلت لطاولة $x") } else toast("طاولة $x مشغولة")
                                    } else {
                                        val merged = store.mergeTables(t, x, cart.toList())
                                        cart.clear(); cart.addAll(merged)
                                        toast("اتضم ${TableState.label(x)} على ${TableState.label(t)}")
                                    }
                                    pick = ""
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        )
    }
}
