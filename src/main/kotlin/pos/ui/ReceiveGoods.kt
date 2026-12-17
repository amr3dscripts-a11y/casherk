package pos.ui

import pos.ltr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.*

/** استلام بضاعة مباشر: المدير اشترى بنفسه، من غير مورد ولا طلب شراء. المخزون بيزيد فورًا. */
@Composable
fun ReceiveGoodsDialog(store: Store, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    val lines = remember { mutableStateListOf<GoodsLine>() }
    val restricted = user?.allows("suppliers") != true
    val canCost = !restricted
    val packFlags = remember { mutableStateMapOf<String, Boolean>() }
    val ns = remember { mutableStateMapOf<String, String>() }
    val costs = remember { mutableStateMapOf<String, String>() }
    val ppIn = remember { mutableStateMapOf<String, String>() }
    val exps = remember { mutableStateMapOf<String, String>() }   // صلاحية الدفعة (سنة-شهر-يوم) — FEFO بيمشي عليها
    val picked = remember { mutableStateListOf<Item>() }
    var q by remember { mutableStateOf("") }
    val dest = remember { mutableStateMapOf<String, String>() }   // وجهة كل سطر: shop | wh | split
    val whNs = remember { mutableStateMapOf<String, String>() }   // جزء المخزن لو تقسيم
    var pay by remember { mutableStateOf("") }
    var payNowRaw by remember { mutableStateOf<String?>(null) }   // المدفوع دلوقتي (فاضي = كامل)
    var supQ by remember { mutableStateOf("") }
    var newSale by remember { mutableStateOf("") }
    var newPer by remember { mutableStateOf("") }
    var useCredit by remember { mutableStateOf(false) }
    var exchId by remember { mutableStateOf(0L) }
    var mgrPin by remember { mutableStateOf("") }
    var mgrOk by remember { mutableStateOf<User?>(null) }
    var lockTick by remember { mutableStateOf(0) }
    // وسم «مشتريات كافيه/تصنيع»: أي نشاط فيه «معمول في المحل» (بلايستيشن/كافيه، مطعم، سوبر ماركت بساندوتشات، عام، حلويات).
    // هدوم أو موبايلات أو كهربا مابيشوفوهوش — ملهمش تصنيع داخل المحل.
    val cafeBiz = BusinessTypes.hasField(store.db.settings, "madeInShop")
    var cafeBuy by remember { mutableStateOf(false) }
    val lockedSec = remember(lockTick) { store.pinLockedSeconds() }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); lockTick++ } }
    val found = if (q.isBlank()) emptyList() else searchItems(store.liveItems, q, 6).filter { f -> picked.none { it.id == f.id } }
    val supMatches = if (supQ.isBlank()) emptyList() else store.db.suppliers.filter { pos.data.norm(it.name).contains(pos.data.norm(supQ)) }.take(4)

    fun build(): List<GoodsLine> = picked.map { it ->
        val pk = packFlags[it.id] ?: it.hasPack
        val per = if (it.hasPack) it.perPack else (ppIn[it.id]?.toIntOrNull() ?: 1)
        val exp0 = (exps[it.id] ?: "").trim()
        val base = if (it.loose) GoodsLine(it.id, parseQ(ns[it.id] ?: "", it.scale) ?: 0, 1, costs[it.id]?.replace(",", "")?.toDoubleOrNull() ?: 0.0, it.scale, expiry = exp0)
            else GoodsLine(it.id, ns[it.id]?.toIntOrNull() ?: 0, if (pk) per else 1, costs[it.id]?.replace(",", "")?.toDoubleOrNull() ?: 0.0, expiry = exp0)
        val d = dest[it.id] ?: "shop"
        val wh = when (d) {
            "wh" -> base.units
            "split" -> (if (it.loose) parseQ(whNs[it.id] ?: "", it.scale) else whNs[it.id]?.toIntOrNull())?.coerceIn(0, base.units) ?: 0
            else -> 0
        }
        base.copy(whUnits = wh)
    }
    // الموظف مبيكتبش سعر: التكلفة بتتحسب من آخر سعر شراء (زي ما الـ Store بيفرضها) عشان الإجمالي وخانات الدفع تظهر
    val built = build().map { l -> if (restricted) l.copy(cost = (store.db.items.firstOrNull { i -> i.id == l.itemId }?.buyPrice ?: 0.0) * l.unit) else l }
    val supObj = store.db.suppliers.firstOrNull { it.name == supQ.trim() }
    val credit = supObj?.let { store.creditOf(it.id) } ?: 0.0
    val exchs = supObj?.let { store.openExchanges(it.id) } ?: emptyList()
    val needPp = picked.any { (packFlags[it.id] ?: it.hasPack) && !it.hasPack && (ppIn[it.id]?.toIntOrNull() ?: 1) < 2 && (ns[it.id]?.toIntOrNull() ?: 0) > 0 }
    val total = built.sumOf { it.total }
    val creditUse = if (useCredit && credit > 0) minOf(credit, total) else 0.0
    val toPay = total - creditUse
    val paidNow = if (payNowRaw == null) toPay else (payNowRaw!!.replace(",", "").toDoubleOrNull() ?: 0.0).coerceIn(0.0, toPay)
    val rest = Math.round((toPay - paidNow) * 100.0) / 100.0

    WideAlertDialog(width = 748, 
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val whyNot = when {
                    picked.isEmpty() -> "مفيش صنف مختار. اكتب اسم الصنف فوق واختاره من القايمة" + (if (!restricted) "، أو أضفه جديد." else ".")
                    picked.any { val t = costs[it.id] ?: ""; t.isNotBlank() && t.replace(",", "").toDoubleOrNull() == null } -> "راجع سعر الشراء: فيه رقم مش مفهوم."
                    picked.any { it.loose && (ns[it.id] ?: "").isNotBlank() && parseQ(ns[it.id] ?: "", it.scale) == null } -> "راجع الكمية: فيه رقم مش مفهوم."
                    built.none { it.units > 0 } -> "اكتب الكمية المستلمة."
                    needPp -> "اكتب العلبة فيها كام قطعة."
                    restricted && supQ.isNotBlank() && supObj == null -> "اختار المورد من الموجودين."
                    restricted && mgrOk == null -> "استلام الموظف محتاج كود المدير للموافقة."
                    paidNow > 0 && pay.isBlank() -> "اختار اتدفع إزاي (من الدرج أو تحويل)."
                    rest > 0.004 && supObj == null -> "الدفع الجزئي محتاج مورد معروف عشان الباقي يتسجل آجل عليه."
                    else -> null
                }
                if (whyNot != null) { toast(whyNot); return@TextButton }
                val sup = supQ.trim()
                if (!restricted && sup.isNotBlank() && store.db.suppliers.none { it.name == sup }) store.newSupplier(sup, "", "")
                picked.forEach { it0 -> if (!it0.hasPack && packFlags[it0.id] == true) { val pp = ppIn[it0.id]?.toIntOrNull() ?: 1; if (pp > 1) store.upsertItem(it0.copy(perPack = pp)) } }
                val err = store.receiveGoods(built, "shop", sup, if (paidNow > 0) pay else Pay.CASH, user, supObj?.id ?: "", creditUse, if (supObj != null) exchId else 0L, paidNow, cafe = cafeBuy)
                if (err != null) toast(err) else { toast("اتسجل الاستلام والمخزون زاد" + (if (paidNow > 0) " · اتسجل مصروف ${money(paidNow)} ج.م" else "") + (if (rest > 0.004) " · الباقي ${money(rest)} ج.م آجل على المورد" else "")); onClose() }
            }) { Text("تأكيد الاستلام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام بضاعة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(700)).heightIn(max = dp(460)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("حدد لكل صنف رايح فين: المحل، المخزن، أو تقسيم بينهم.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                if (cafeBiz) Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = cafeBuy, onCheckedChange = { cafeBuy = it }, modifier = Modifier.graphicsLayer(scaleX = 1.3f, scaleY = 1.3f))
                    Column {
                        Text("مشتريات كافيه/تصنيع", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("الخامات اللي بتتصرف على الكافيه/التصنيع. بتتسجل في المشتريات عادي، وبتتحسب لوحدها في «حساب الكافيه».", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                }
                BigField(q, { q = it }, "ابحث عن صنف وضيفه، أو اقرا الباركود…", Modifier.fillMaxWidth(), height = 56, onEnter = {
                    val hit = store.scan(q.trim())
                    if (hit != null) {
                        val (item, isPack) = hit
                        if (picked.none { it.id == item.id }) { picked.add(item); ns[item.id] = "1"; if (!item.loose) packFlags[item.id] = isPack && item.hasPack }
                        else if (!item.loose && (packFlags[item.id] ?: item.hasPack) == (isPack && item.hasPack)) ns[item.id] = ((ns[item.id]?.toIntOrNull() ?: 0) + 1).toString()
                        else toast("الصنف ده مضاف بوحدة تانية (علبة/قطعة). عدّل الكمية يدويًا.")
                        q = ""
                    }
                })
                if (found.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    found.forEach { f -> Chip(f.name, false, { picked.add(f); ns[f.id] = "1"; q = "" }) }
                }
                if (q.isNotBlank() && found.isEmpty()) {
                    Text(if (restricted) "مفيش صنف بالاسم ده. الأصناف الجديدة بيضيفها المدير." else "مفيش صنف بالاسم ده. أضفه جديد من هنا:", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (!restricted) {
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            BigField(newSale, { v -> newSale = v.filter { c -> c.isDigit() || c == '.' } }, "سعر بيع القطعة", Modifier.weight(1f), height = 52, keyboardNumbers = true)
                            BigField(newPer, { v -> newPer = v.filter { c -> c.isDigit() } }, "القطع في العلبة (لو علب)", Modifier.weight(1f), height = 52, keyboardNumbers = true)
                            Chip("+ ضيف «${q.trim()}»", false, {
                                val sp = newSale.toDoubleOrNull() ?: 0.0
                                if (sp <= 0) toast("اكتب سعر البيع الأول.") else {
                                    val it2 = runCatching { store.addItem(q.trim(), "أخرى", sp, 0.0, "", 0, 2, "", (newPer.toIntOrNull() ?: 1).coerceAtLeast(1), 0.0) }.getOrNull()
                                    if (it2 == null) toast(store.lastGuard.ifBlank { "باركود مكرر" })
                                    else { picked.add(it2); ns[it2.id] = "1"; q = ""; newSale = ""; newPer = "" }
                                }
                            })
                        }
                    }
                }
                picked.toList().forEach { it0 ->
                    val pk = packFlags[it0.id] ?: it0.hasPack
                    val d0 = dest[it0.id] ?: "shop"
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Column(Modifier.weight(1f)) {
                            Text(it0.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("الموجود: المحل ${it0.stockText(it0.qty)} · المخزن ${it0.stockText(it0.wqty)}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                        GhostBtn("شيل", { picked.removeAll { it.id == it0.id } }, Modifier.width(dp(66)), height = 46, tint = Pal.red)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        if (!it0.loose && (!restricted || it0.hasPack)) { Chip("علبة", pk, { packFlags[it0.id] = true }); Chip("قطعة", !pk, { packFlags[it0.id] = false }) }
                        BigField(ns[it0.id] ?: "", { v -> ns[it0.id] = v.filter { c -> c.isDigit() || (it0.loose && (c == '.' || c == ',')) }.take(if (it0.loose) 8 else 5) }, if (it0.loose) "الكمية بال${it0.unitWord}" else "الكمية", Modifier.width(dp(90)), height = 50, keyboardNumbers = true)
                        if (canCost) BigField(costs[it0.id] ?: "", { v -> costs[it0.id] = v.filter { c -> c.isDigit() || c == '.' } }, if (it0.loose) "سعر ال${it0.unitWord}" else if (pk) "سعر العلبة" else "سعر القطعة", Modifier.width(dp(120)), height = 50, keyboardNumbers = true)
                        BigField(exps[it0.id] ?: "", { v -> exps[it0.id] = v.take(10) }, "الصلاحية yyyy-mm-dd (لو ليها)", Modifier.width(dp(210)), height = 50)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("رايح فين؟", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Chip("المحل", d0 == "shop", { dest[it0.id] = "shop" })
                        Chip("المخزن", d0 == "wh", { dest[it0.id] = "wh" })
                        Chip("تقسيم", d0 == "split", { dest[it0.id] = "split" })
                        if (d0 == "split") {
                            BigField(whNs[it0.id] ?: "", { v -> whNs[it0.id] = v.filter { c -> c.isDigit() || (it0.loose && (c == '.' || c == ',')) }.take(5) }, "للمخزن", Modifier.width(dp(100)), height = 46, keyboardNumbers = true)
                            val u0 = if (it0.loose) parseQ(ns[it0.id] ?: "", it0.scale) ?: 0 else ns[it0.id]?.toIntOrNull() ?: 0
                            val w0 = if (it0.loose) parseQ(whNs[it0.id] ?: "", it0.scale) ?: 0 else whNs[it0.id]?.toIntOrNull() ?: 0
                            Text("وللمحل ${(u0 - w0).coerceAtLeast(0)}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                    }
                    if (pk && !it0.hasPack && !it0.loose) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("العلبة فيها كام قطعة؟", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        BigField(ppIn[it0.id] ?: "", { v -> ppIn[it0.id] = v.filter { c -> c.isDigit() }.take(4) }, "مثلًا 10", Modifier.width(dp(100)), height = 46, keyboardNumbers = true)
                        val pn = ppIn[it0.id]?.toIntOrNull() ?: 0
                        if (pn > 1) Text("= ${(ns[it0.id]?.toIntOrNull() ?: 0) * pn} قطعة، وهتتحفظ على الصنف", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                }
                Text(if (restricted) "المورد أو المندوب (اختياري، اختار من الموجودين)" else "المورد (اختياري، اكتب للبحث أو لإضافة جديد)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(supQ, { supQ = it }, "من غير مورد", Modifier.fillMaxWidth(), height = 54)
                if (supMatches.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) { supMatches.forEach { s -> Chip(s.name, supQ.trim() == s.name, { supQ = s.name }) } }
                if (!restricted && credit > 0 && total > 0) Chip("خصم من رصيد المورد (${money(credit)} ج.م)", useCredit, { useCredit = !useCredit })
                exchs.forEach { e -> Chip("ده تبديل مرتجع ${ltr("#${e.id}")}: ${e.lines.joinToString("، ")}", exchId == e.id, { exchId = if (exchId == e.id) 0L else e.id }) }
                if (toPay > 0) {
                    Text(if (creditUse > 0) "إجمالي ${money(total)} ج.م، خصم ${money(creditUse)} من الرصيد، المطلوب ${money(toPay)}." else "إجمالي ${money(total)} ج.م.", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    // تقسيم المبلغ واضح على طول: المدفوع دلوقتي + الباقي آجل على المورد
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("المدفوع دلوقتي", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        BigField(payNowRaw ?: (if (toPay % 1.0 == 0.0) toPay.toInt().toString() else toPay.toString()), { payNowRaw = it.filter { c -> c.isDigit() || c == '.' } }, "0", Modifier.width(dp(130)), height = 52, keyboardNumbers = true)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("دفع كامل", rest <= 0.004, { payNowRaw = null })
                        Chip("نص دلوقتي", false, { val h = Math.round(toPay / 2.0 * 100.0) / 100.0; payNowRaw = if (h % 1.0 == 0.0) h.toInt().toString() else h.toString() })
                        Chip("بالآجل كله", rest > 0.004 && paidNow <= 0.004, { payNowRaw = "0" })
                    }
                    Text(if (rest > 0.004) "الباقي ${money(rest)} ج.م آجل على ${supObj?.name ?: "المورد"}" else "مفيش باقي — المبلغ متدفع كامل", color = if (rest > 0.004) Pal.amber else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (rest > 0.004 && supObj == null) Text("اختار المورد من فوق عشان الآجل يتسجل عليه", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (paidNow > 0) {
                        Text("اتدفع إزاي؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        PayMethodsRow(store, pay, { pay = it }, cashLabel = "من الدرج", extra = listOf(Pay.OUTSIDE to "اتدفع من بره الدرج"))
                        if (!restricted) Text("المدفوع بيتسجل مصروف «مشتريات بضاعة» وسعر الشراء بيتحدّث للصنف.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        else Text("المدفوع بيتسجل مصروف «مشتريات بضاعة»، والباقي (لو فيه) آجل على المورد.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                } else Text("لو مكتبتش سعر، المخزون بيزيد من غير مصروف.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                if (restricted) {
                    Spacer(Modifier.height(dp(4)))
                    Text("استلام الموظف محتاج موافقة المدير:", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    BigField(mgrPin, { v ->
                        mgrPin = v.filter { c -> c.isDigit() }.take(4)
                        mgrOk = store.tryManagerPin(mgrPin)
                    }, "كود المدير", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true, password = true)
                    if (lockedSec > 0) Text("محاولات كتير غلط. الكود اتقفل $lockedSec ثانية، استنى شوية.", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    else if (mgrOk != null) Text("تمام، المدير ${mgrOk!!.name} وافق على الاستلام", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    else if (mgrPin.length >= 4) Text("الكود مش صح", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                }
            }
        }
    )
}
