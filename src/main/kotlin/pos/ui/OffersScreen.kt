package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import pos.data.*
import java.time.LocalDate
import java.util.UUID

/** بيانات جاهزة تفتح بيها نافذة العرض */
private data class OfferPreset(
    val name: String,
    val kind: String = "percent",
    val value: Double = 10.0,
    val scope: String = "all",
    val itemIds: List<String> = emptyList()
)

@Composable
fun OffersScreen(store: Store, toast: (String) -> Unit) {
    val offers = store.db.offers
    var showAdd by remember { mutableStateOf(false) }
    var preset by remember { mutableStateOf<OfferPreset?>(null) }
    var confirmDelete by remember { mutableStateOf<Offer?>(null) }
    val slow = remember(store.db.invoices.size, store.db.items) { store.slowMovers() }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("العروض", "الخصم بييجي من عرض جاهز: على الفاتورة كلها، على أصناف، أو على مجموعات") {
            PrimaryBtn("عرض جديد +", { preset = null; showAdd = true }, Modifier.width(dp(200)), height = 56)
        }
        Spacer(Modifier.height(dp(16)))
        if (slow.isNotEmpty()) {
            SuggestionsCard(slow) {
                val withSug = slow.filter { it.suggestedPercent > 0 }
                preset = OfferPreset(
                    name = "تصفية الأصناف الراكدة",
                    value = withSug.minOfOrNull { it.suggestedPercent } ?: 10.0,
                    scope = "items",
                    itemIds = slow.map { it.item.id }
                )
                showAdd = true
            }
            Spacer(Modifier.height(dp(12)))
        }
        if (offers.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("مفيش عروض لسه. اعمل أول عرض من زرار «عرض جديد».", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else {
            LazyCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                items(offers, key = { it.id }) { o ->
                    OfferCard(o, store,
                        onToggle = { store.upsertOffer(o.copy(active = !o.active)); toast(if (o.active) "العرض اتوقف" else "العرض شغال تاني") },
                        onDelete = { confirmDelete = o })
                }
            }
        }
    }

    if (showAdd) {
        AddOfferDialog(store, preset, onDismiss = { showAdd = false; preset = null }) { name ->
            showAdd = false; preset = null
            toast(store.lastWriteError() ?: ("العرض «$name» اتحفظ وشغال دلوقتي"))
        }
    }

    confirmDelete?.let { o ->
        WideAlertDialog(
            width = 298,
            onDismissRequest = { confirmDelete = null },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "امسح", onClick = { store.deleteOffer(o.id); confirmDelete = null; toast(store.lastWriteError() ?: ("العرض اتمسح")) }) {
                    Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { confirmDelete = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح العرض", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("هتمسح عرض «${o.name}». الفواتير القديمة اللي اتطبق عليها هيفضل مسجل فيها اسمه.", fontSize = fs(17), fontFamily = Body) }
        )
    }
}

@Composable
private fun SuggestionsCard(slow: List<SlowItem>, onCreate: () -> Unit) {
    val shown = slow.take(4)
    CardBox(Modifier.fillMaxWidth(), color = Pal.tealSoft, border = Pal.teal) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("أصناف راكدة — مقترح لعرض", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text(
                    "عليها مخزون وماباعتش في آخر ${shown.firstOrNull()?.days ?: 30} يوم. النسبة المقترحة بتسيب هامش 5% فوق تكلفة الشراء على الأقل.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body
                )
            }
            GhostBtn("اعمل عرض على الأصناف دي", onCreate, Modifier.width(dp(250)), height = 52)
        }
        Spacer(Modifier.height(dp(12)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            shown.forEach { s ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(dp(12))).background(Pal.white).padding(dp(12))
                ) {
                    Text(s.item.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2)
                    Spacer(Modifier.height(dp(4)))
                    Text("باقي ${s.item.stockText(s.item.qty)} · مباع ${s.soldInWindow}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${money(s.item.salePrice)} ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (s.suggestedPercent > 0) "−${money(s.suggestedPercent)}%" else "هامش ضعيف",
                            color = if (s.suggestedPercent > 0) Pal.tealDeep else Pal.amber,
                            fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Head
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfferCard(o: Offer, store: Store, onToggle: () -> Unit, onDelete: () -> Unit) {
    val today = today()
    val running = o.active && (o.startDate.isBlank() || o.startDate <= today) && (o.endDate.isBlank() || o.endDate >= today)
    val below = store.offerBelowCostItems(o)
    val scopeText = when (o.scope) {
        "items" -> "على ${o.itemIds.size} صنف: " + store.scopeItems(o).take(3).joinToString("، ") { it.name } +
            (if (o.itemIds.size > 3) "…" else "")
        "groups" -> "على مجموعات: " + o.groups.joinToString("، ")
        "ps" -> "باكدج: ${money(o.psHours)} ساعة + " + (store.liveItems.firstOrNull { it.id == o.psItemId }?.name ?: "صنف") +
            " بـ ${money(o.psPrice)} ج.م — بيظهر في نافذة بدء الجلسة"
        else -> "على كل الفاتورة"
    }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(o.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.width(dp(12)))
                    Pill(if (o.scope == "ps") "${money(o.psPrice)} ج.م" else if (o.kind == "percent") "${money(o.value)}%" else "${money(o.value)} ج.م", Pal.tealDeep, Pal.tealSoft)
                    Spacer(Modifier.width(dp(8)))
                    Pill(o.scopeLabel, Pal.ink2, Pal.sand)
                    if (!running) {
                        Spacer(Modifier.width(dp(8)))
                        Pill(if (o.active) "خارج المدة" else "متوقف", Pal.ink2, Pal.hair)
                    }
                }
                Spacer(Modifier.height(dp(4)))
                Text(scopeText, color = Pal.ink, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(2)))
                Text(
                    (if (o.startDate.isBlank()) "من أي وقت" else "من ${fmtDate(o.startDate)}") +
                        (if (o.endDate.isBlank()) " — مفتوح" else " — لحد ${fmtDate(o.endDate)}"),
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                if (below.isNotEmpty()) {
                    Spacer(Modifier.height(dp(6)))
                    Text("تحذير: ${below.size} صنف هيتباع تحت تكلفة الاستبدال مع العرض ده (${below.take(3).joinToString("، ") { it.name }})",
                        color = Pal.red, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
            Spacer(Modifier.width(dp(12)))
            GhostBtn(if (o.active) "إيقاف" else "تشغيل", onToggle, Modifier.width(dp(120)), height = 50)
            Spacer(Modifier.width(dp(8)))
            GhostBtn("مسح", onDelete, Modifier.width(dp(100)), height = 50)
        }
    }
}

@Composable
private fun AddOfferDialog(store: Store, preset: OfferPreset?, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(preset?.name ?: "") }
    var kind by remember { mutableStateOf(preset?.kind ?: "percent") }
    var value by remember {
        mutableStateOf(
            preset?.value?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "10"
        )
    }
    var scope by remember { mutableStateOf(preset?.scope ?: "all") }
    var pickedItems by remember { mutableStateOf(preset?.itemIds?.toSet() ?: emptySet<String>()) }
    var pickedGroups by remember { mutableStateOf(emptySet<String>()) }
    var start by remember { mutableStateOf(today()) }
    var end by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
    // باكدج البلايستيشن: عدد الساعات + الصنف اللي معاه + سعر الباكدج كله
    var psHours by remember { mutableStateOf("2") }
    var psPrice by remember { mutableStateOf("") }
    var psItemId by remember { mutableStateOf("") }
    val v = value.toDoubleOrNull() ?: 0.0
    val psH = psHours.toDoubleOrNull() ?: 0.0
    val psP = psPrice.toDoubleOrNull() ?: 0.0
    val groups = remember(store.db.items) { store.liveItems.map { it.group }.distinct().sorted() }
    val preview = Offer(
        id = "preview", name = name, kind = kind, value = v,
        startDate = start, endDate = end, scope = scope,
        itemIds = pickedItems.toList(), groups = pickedGroups.toList(),
        psHours = psH, psItemId = psItemId, psPrice = psP
    )
    val below = store.offerBelowCostItems(preview)
    val clash: List<Pair<Item, Offer>> = if (scope == "all") emptyList() else {
        val mine = store.scopeItems(preview).map { it.id }.toSet()
        store.db.offers.filter { it.active && it.scope != "all" && (it.endDate.isBlank() || it.endDate >= start) && (end.isBlank() || it.startDate.isBlank() || it.startDate <= end) }
            .flatMap { o -> store.scopeItems(o).filter { it.id in mine }.map { it to o } }
    }
    var armed by remember(scope, pickedItems, pickedGroups, v, start, end) { mutableStateOf(false) }
    val hasWarn = clash.isNotEmpty() || below.isNotEmpty()
    val scopeOk = scope == "all" || (scope == "items" && pickedItems.isNotEmpty()) || (scope == "groups" && pickedGroups.isNotEmpty()) ||
        (scope == "ps" && psH > 0 && psP > 0 && psItemId.isNotBlank())
    val valid = name.isNotBlank() && scopeOk && (scope == "ps" || (v > 0 && (kind == "amount" || v <= 90)))

    WideAlertDialog(width = 568, 
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (!valid) return@TextButton
                if (hasWarn && !armed) { armed = true; return@TextButton }
                store.upsertOffer(Offer(
                    id = UUID.randomUUID().toString().substring(0, 8),
                    name = name.trim(), kind = kind, value = v,
                    startDate = start, endDate = end, active = true,
                    scope = scope, itemIds = pickedItems.toList(), groups = pickedGroups.toList(),
                    psHours = if (scope == "ps") psH else 0.0,
                    psItemId = if (scope == "ps") psItemId else "",
                    psPrice = if (scope == "ps") psP else 0.0
                ))
                onDone(name.trim())
            }) { Text(if (hasWarn && armed) "احفظ برضو" else "احفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (valid) Pal.tealDeep else Pal.ink2) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("عرض جديد", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520))) {
                Text("اسم العرض", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(name, { name = it }, "مثال: عرض نهاية الأسبوع", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(12)))
                if (scope != "ps") {
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("نسبة %", kind == "percent", { kind = "percent" }, Modifier.weight(1f))
                        Chip("مبلغ ثابت ج.م", kind == "amount", { kind = "amount" }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(10)))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        BigField(value, { value = it.filter { c -> c.isDigit() || c == '.' } }, "10", Modifier.weight(1f), height = 58, keyboardNumbers = true)
                        Text(if (kind == "percent") "%" else "ج.م", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
                Spacer(Modifier.height(dp(14)))
                Text("العرض على إيه؟", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("كل الفاتورة", scope == "all", { scope = "all" }, Modifier.weight(1f), stretch = true)
                    Chip("أصناف", scope == "items", { scope = "items" }, Modifier.weight(1f), stretch = true)
                }
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("مجموعات", scope == "groups", { scope = "groups" }, Modifier.weight(1f), stretch = true)
                    Chip("بلايستيشن", scope == "ps", { scope = "ps" }, Modifier.weight(1f), stretch = true)
                }
                if (scope == "ps") {
                    Spacer(Modifier.height(dp(10)))
                    Text("باكدج بلايستيشن: ساعات + صنف بسعر واحد. الباكدج بيظهر في نافذة بدء الجلسة كزرار بسعره، والوقت الزيادة بعد الساعات دي بيتحسب بسعر ساعة الجهاز.",
                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Column(Modifier.weight(1f)) {
                            Text("عدد الساعات", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            Spacer(Modifier.height(dp(4)))
                            BigField(psHours, { psHours = it.filter { c -> c.isDigit() || c == '.' } }, "2", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("سعر الباكدج ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            Spacer(Modifier.height(dp(4)))
                            BigField(psPrice, { psPrice = it.filter { c -> c.isDigit() || c == '.' } }, "60", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    Text(if (psItemId.isBlank()) "اختار الصنف اللي مع الباكدج" else "الصنف: " + (store.liveItems.firstOrNull { it.id == psItemId }?.name ?: ""),
                        color = if (psItemId.isBlank()) Pal.ink2 else Pal.tealDeep, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    ScrollCol(Modifier.heightIn(max = dp(170))) {
                        store.liveItems.forEach { item ->
                            val on = psItemId == item.id
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = dp(6))
                                    .clip(RoundedCornerShape(dp(10)))
                                    .background(if (on) Pal.tealSoft else Pal.sand)
                                    .clickable { psItemId = if (on) "" else item.id }
                                    .padding(horizontal = dp(12), vertical = dp(9)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold,
                                    fontFamily = Body, modifier = Modifier.weight(1f))
                                Text("باقي ${item.stockText(item.qty)} · ${money(item.salePrice)} ج.م", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                                Spacer(Modifier.width(dp(10)))
                                Text(if (on) "✓" else "+", color = if (on) Pal.tealDeep else Pal.ink2,
                                    fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                    }
                }
                if (scope == "items") {
                    Spacer(Modifier.height(dp(10)))
                    Text("اختار الأصناف (${pickedItems.size})", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    ScrollCol(Modifier.heightIn(max = dp(190))) {
                        store.liveItems.forEach { item ->
                            val on = pickedItems.contains(item.id)
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = dp(6))
                                    .clip(RoundedCornerShape(dp(10)))
                                    .background(if (on) Pal.tealSoft else Pal.sand)
                                    .clickable { pickedItems = if (on) pickedItems - item.id else pickedItems + item.id }
                                    .padding(horizontal = dp(12), vertical = dp(9)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold,
                                    fontFamily = Body, modifier = Modifier.weight(1f))
                                Text("باقي ${item.stockText(item.qty)} · ${money(item.salePrice)} ج.م", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                                Spacer(Modifier.width(dp(10)))
                                Text(if (on) "✓" else "+", color = if (on) Pal.tealDeep else Pal.ink2,
                                    fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                    }
                }
                if (scope == "groups") {
                    Spacer(Modifier.height(dp(10)))
                    Text("اختار المجموعات (${pickedGroups.size})", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    groups.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = dp(6)), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { g ->
                                Chip(g, pickedGroups.contains(g), {
                                    pickedGroups = if (pickedGroups.contains(g)) pickedGroups - g else pickedGroups + g
                                }, Modifier.weight(1f))
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(dp(12)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Column(Modifier.weight(1f)) {
                        Text("من يوم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(fmtDate(start), { start = toIsoDate(it) }, "28-11-2026", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("لحد يوم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(fmtDate(end), { end = toIsoDate(it) }, "05-12-2026", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                    }
                }
                if (clash.isNotEmpty()) {
                    Spacer(Modifier.height(dp(12)))
                    Text("تنبيه: ${clash.map { it.first.name }.distinct().take(3).joinToString("، ")} عليه عرض شغال بالفعل (${clash.map { it.second.name }.distinct().take(2).joinToString("، ")}). لو العرضين اتنين اتطابقوا، بيتطبق الأكبر خصم للعميل.",
                        color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (below.isNotEmpty()) {
                    Spacer(Modifier.height(dp(12)))
                    Text("تحذير: النسبة دي هتخلي ${below.size} صنف يتباع تحت تكلفة الاستبدال",
                        color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
        }
    )
}
