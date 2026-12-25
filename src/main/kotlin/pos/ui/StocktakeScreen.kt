@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import pos.data.*

@Composable
fun StocktakeScreen(store: Store, user: User, toast: (String) -> Unit) {
    val sc = store.db.stocktake
    var spot by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf("shop") }
    var reviewUuid by remember { mutableStateOf<String?>(null) }
    if (sc == null && spot) SpotCheck(store, user, place, toast) { spot = false }
    else if (sc == null) StartCount(store, user, place, { place = it }, toast, { reviewUuid = it }) { spot = true }
    else RunCount(store, user, sc, toast)
    val rc = store.db.mobileCounts.firstOrNull { it.uuid == reviewUuid && it.status == "submitted" }
    if (rc != null) MobileCountReview(store, rc, user, { reviewUuid = null }, toast)
}

/**
 * مراجعة جرد جاي من الموبايل: الفرق بيتحسب مقابل الرصيد الحي وقت الفتح وبيظهر للمدير بس.
 * كل سطر فيه فرق بيتحدد لوحده، والمحدد بس هو اللي بيتطبق — مفيش حاجة بتتطبق لوحدها.
 */
private fun countKindLabel(kind: String) = when (kind) { "random" -> "جرد عشوائي"; "full" -> "جرد كامل"; "group" -> "جرد مجموعة"; else -> kind }

@Composable
private fun MobileCountReview(store: Store, c: MobileCount, user: User, onClose: () -> Unit, toast: (String) -> Unit) {
    class Row0(val l: MobileCountLine, val item: Item?, val cur: Int, val cnt: Int, val moved: Boolean) { val diff: Int get() = cnt - cur }
    val rows = c.lines.map { l ->
        val item = store.matchCountLine(l)
        Row0(l, item, item?.let { store.qtyAt(it, c.place) } ?: 0, item?.let { store.countedInt(it, l) } ?: 0,
            item?.let { store.movedAfter(it.id, c.createdAt) } == true)
    }
    val matched = rows.filter { it.item != null }
    val unmatched = rows.filter { it.item == null }
    val movedCount = matched.count { it.moved }
    // السطر اللي اتحرك بعد العدّ مش بيتحدد افتراضيًا (الفرق ممكن يكون من حركة بعد الجرد)، والمدير يحدده بإيده بعد المراجعة
    val included = remember(c.uuid) { mutableStateMapOf<String, Boolean>().also { m -> matched.filter { it.diff != 0 && !it.moved }.forEach { m[it.l.lineId] = true } } }
    // السطور المتحركة اللي المدير اختار يطبّقها بالفرق المعدّل (المعدود − الحركة) بدل القيمة المطلقة
    val adjusted = remember(c.uuid) { mutableStateMapOf<String, Int>() }
    val applyCount = matched.count { included[it.l.lineId] == true && (it.diff != 0 || adjusted.containsKey(it.l.lineId)) }
    var mgrPin by remember { mutableStateOf("") }   // موافقة المدير لو اللي بيطبّق مش مدير
    var applyError by remember(c.uuid) { mutableStateOf("") }
    val ageH = try { java.time.Duration.between(java.time.LocalDateTime.parse(c.createdAt.take(19)), java.time.LocalDateTime.now()).toHours() } catch (_: Throwable) { -1L }
    WideAlertDialog(width = 668, 
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تطبيق المحدد على المخزون", onClick = {
                val map = matched.filter { included[it.l.lineId] == true }.associate { it.l.lineId to (adjusted[it.l.lineId] ?: it.cnt) }
                val approver = if (user.role == "manager") user else store.userByCode(mgrPin)
                val prob = store.mobileCountApplyProblem(c.uuid, map, emptyMap(), approver, approver?.name ?: "")
                if (prob != null) {
                    applyError = prob
                } else {
                    val n = store.applyMobileCount(c.uuid, approver, map, approvedBy = approver?.name ?: "")
                    // n < 0 = التطبيق ماتسجّلش: الشاشة تفضل مفتوحة والسبب يبان
                    if (n < 0) applyError = store.lastWriteError() ?: "تطبيق الجرد ماتسجّلش. حاول تاني."
                    else {
                        onClose()
                        toast(if (n == 0) "مفيش فروق اتطبقت" else "اتطبقت $n تعديلات على المخزون واتسجلت")
                    }
                }
            }) { Text("تطبيق المحدد ($applyCount)", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = {
            Row {
                TextButton(tip = "تجاهل الجرد", onClick = { store.dismissMobileCount(c.uuid, user); onClose(); toast("اتجاهل الجرد، المخزون زي ما هو") }) {
                    Text("تجاهل", fontSize = fs(18), fontFamily = Body, color = Pal.red) }
                TextButton(tip = "رجوع", onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body) }
            }
        },
        title = { Text("جرد من الموبايل" + (if (c.number.isNotBlank()) " · ${c.number}" else "") + (if (c.kind.isNotBlank()) " · ${countKindLabel(c.kind)}" else ""), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(620)).heightIn(max = dp(440)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                if (applyError.isNotBlank()) Text(applyError, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text((if (c.place == "wh") "المخزن" else "المحل") + " · عدّه ${c.countedBy.ifBlank { "الموبايل" }}" + (if (c.name.isNotBlank()) " · ${c.name}" else "") + " · ${fmtDate(c.createdAt.take(10))} ${fmtTime(c.createdAt)}" + (if (ageH >= 24) " · من ${ageH / 24} يوم" else if (ageH >= 1) " · من $ageH ساعة" else ""),
                    color = if (ageH >= 6) Pal.amber else Pal.ink2, fontSize = fs(15), fontWeight = if (ageH >= 6) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
                if (user.role != "manager" && applyCount > 0) {
                    Text("تطبيق فروق جرد من الموبايل محتاج كود المدير:", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    BigField(mgrPin, { v -> mgrPin = v.filter { it.isDigit() }.take(8) }, "كود المدير", Modifier.width(dp(220)), height = 48, keyboardNumbers = true)
                }
                if (movedCount > 0) Text("تنبيه: $movedCount صنف اتحرك (بيع/نقل/استلام) بعد ما الجرد اتعمل — سطورهم مش محددة، راجعهم كويس قبل ما تحدد.", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                matched.forEach { r ->
                    val itm = r.item!!
                    val on = included[r.l.lineId] == true
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10)))
                        .background(if (r.diff != 0 && on) Pal.amberSoft else Pal.white)
                        .clickable { if (r.diff != 0) included[r.l.lineId] = !on }
                        .padding(horizontal = dp(10), vertical = dp(6)),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.l.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("الحالي ${itm.stockText(r.cur)} · المعدود ${itm.stockText(r.cnt)}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            if (r.moved) {
                                val mv = store.movesSince(itm.id, c.createdAt)
                                Text("الصنف اتحرك بعد العدّ — الفرق ممكن يكون من الحركة دي", color = Pal.amber, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("اتباع ${mv[0]} · اتستلم ${mv[1]} · اتنقل ${mv[2]}" + (if (mv[3] > 0) " · هالك ${mv[3]}" else "") + " بعد العدّ", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                val adjTarget = r.cnt - mv[0] - mv[3] + mv[1]
                                val isAdj = adjusted.containsKey(r.l.lineId)
                                Text((if (isAdj) "✓ " else "") + "طبّق بالفرق المعدّل (${itm.stockText(adjTarget)})", color = if (isAdj) Pal.tealDeep else Pal.ink, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body,
                                    modifier = Modifier.clip(RoundedCornerShape(dp(8))).clickable {
                                        if (isAdj) { adjusted.remove(r.l.lineId); if (r.diff != 0) included[r.l.lineId] = false }
                                        else { adjusted[r.l.lineId] = adjTarget; included[r.l.lineId] = true }
                                    }.padding(vertical = dp(2)))
                            }
                        }
                        Text(when { r.diff > 0 -> "+${itm.stockText(r.diff)}"; r.diff < 0 -> itm.stockText(r.diff); else -> "مطابق" },
                            color = when { r.diff > 0 -> Pal.tealDeep; r.diff < 0 -> Pal.red; else -> Pal.ink2 },
                            fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                        if (r.diff != 0) Text(if (on) " ✓" else " ✗", color = if (on) Pal.tealDeep else Pal.red, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
                unmatched.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = dp(10), vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.l.name.ifBlank { r.l.barcode }, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("مش في النظام — مبيتحسبش في التطبيق (صنف جديد أو باركود مختلف)", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                        Text(r.l.countedQty.toString().removeSuffix(".0"), color = Pal.ink2, fontSize = fs(18), fontFamily = Head)
                    }
                }
                Text("اللي اتباع بعد العدّ بيظهر في الفرق: راجع كل سطر قبل التطبيق.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}

@Composable
private fun StartCount(store: Store, user: User, place: String, setPlace: (String) -> Unit, toast: (String) -> Unit, onReview: (String) -> Unit, onSpot: () -> Unit) {
    val groups = store.allGroups
    var delUuid by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("الجرد", "عدّ المخزون الفعلي وقارنه بالنظام") {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("هتجرد فين؟", color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Chip("في المحل", place == "shop", { setPlace("shop") })
                Chip("في المخزن", place == "wh", { setPlace("wh") })
                if (store.db.items.any { it.vqty > 0 }) Chip("في العربية", place == "van", { setPlace("van") })
            }
        }
        Spacer(Modifier.height(dp(8)))
        ScrollCol(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        val pend = store.db.mobileCounts.filter { it.status == "submitted" }
        pend.forEach { c ->
            CardBox(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("جرد وصل من الموبايل" + (if (c.number.isNotBlank()) " · ${c.number}" else "") + (if (c.kind.isNotBlank()) " · ${countKindLabel(c.kind)}" else ""), color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text((if (c.place == "wh") "المخزن" else "المحل") + " · عدّه ${c.countedBy.ifBlank { "الموبايل" }} · ${fmtDate(c.createdAt.take(10))} ${fmtTime(c.createdAt)} · ${c.lines.size} صنف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    PrimaryBtn("راجع الفروقات", { onReview(c.uuid) }, Modifier.width(dp(190)), color = Pal.tealBtn, height = 54)
                    Spacer(Modifier.width(dp(8)))
                    PrimaryBtn("حذف", { delUuid = c.uuid }, Modifier.width(dp(110)), color = Pal.red, height = 54)
                }
            }
        }
        val history = store.db.mobileCounts.filter { it.status != "submitted" }.takeLast(10).reversed()
        if (history.isNotEmpty()) {
            Text("سجل أوراق الجرد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            history.forEach { c ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))).padding(horizontal = dp(14), vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("جرد من الموبايل" + (if (c.number.isNotBlank()) " · ${c.number}" else "") + (if (c.kind.isNotBlank()) " · ${countKindLabel(c.kind)}" else ""), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text((if (c.place == "wh") "المخزن" else "المحل") + " · عدّه ${c.countedBy.ifBlank { "الموبايل" }} · ${fmtDate(c.createdAt.take(10))} · ${c.lines.size} صنف" + (if (c.appliedBy.isNotBlank()) " · ${c.appliedBy}" else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Text(if (c.status == "applied") "اتطبق" else "اتجاهل", color = if (c.status == "applied") Pal.tealDeep else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.width(dp(10)))
                    PrimaryBtn("حذف", { delUuid = c.uuid }, Modifier.width(dp(100)), color = Pal.red, height = 46)
                }
            }
        }
        CardBox(Modifier.fillMaxWidth()) {
            Text("ابدأ جرد جديد", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("اختار تجرد كل الأصناف أو مجموعة واحدة. تقدر تحفظ وتكمّل بعدين، والبيع يفضل شغال عادي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            PrimaryBtn("جرد كل الأصناف (${store.liveItems.size})", { store.startCount(user, null, place) }, Modifier.fillMaxWidth(), color = Pal.tealBtn, height = 54, enabled = store.liveItems.isNotEmpty())
            if (groups.size > 1) {
                Spacer(Modifier.height(dp(8)))
                Text("أو مجموعة واحدة:", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(4)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    groups.filter { store.groupCount(it) > 0 }.forEach { g -> Chip(g, false, { store.startCount(user, g, place) }, badge = store.groupCount(g).toString()) }
                }
            }
        }
        CardBox(Modifier.fillMaxWidth()) {
            Text("جرد عشوائي", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("التطبيق يختار صنف عشوائي، تروح تعدّه على الرف وتكتب العدد، وبعدين يظهرلك الفرق.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(12)))
            PrimaryBtn("ابدأ جرد عشوائي", onSpot, Modifier.fillMaxWidth(), color = Pal.ink, height = 58, enabled = store.liveItems.isNotEmpty())
        }
        if (store.db.transfers.isNotEmpty()) {
            Text("آخر نقل من المخزن للمحل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            store.db.transfers.takeLast(5).reversed().forEach { t ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))).padding(horizontal = dp(14), vertical = dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.itemName, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("المخزن ← المحل · ${fmtDate(t.ts.substringBefore('T'))} ${fmtTime(t.ts)} · ${t.byName}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Text(if (t.unit > 1) "${t.units} علبة = ${t.qty}" else "${t.qty}", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
            }
        }
        }
        // آخر التعديلات بتظهر بس لو فيه تعديلات: لو مفيش، الجزء العلوي بياخد الشاشة كلها (مفيش شريط فاضي)
        if (store.db.adjustments.isNotEmpty()) {
        Spacer(Modifier.height(dp(8)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("آخر تعديلات الجرد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            Text("${store.db.adjustments.size} تعديل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(6)))
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
                LazyCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                    items(store.db.adjustments.takeLast(30).reversed()) { a ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.white)
                                .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))).padding(horizontal = dp(14), vertical = dp(10)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(a.itemName, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("${fmtDate(a.ts.substringBefore('T'))} ${fmtTime(a.ts)} · ${a.byName}" + (if (a.place == "wh") " · المخزن" else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text("${a.oldQty} ← ${a.newQty}", color = if (a.newQty >= a.oldQty) Pal.tealDeep else Pal.red, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                    }
                }
        }
        }
        else {
            // مفيش تعديلات لسه: المكان اللي فاضي بيتحول لأصناف محتاجة جرد فعلًا (اللي عمرها ما اتجردت أو أقدم جرد) بدل فراغ
            val lastCount = remember(store.db.adjustments.size, store.db.items.size) {
                store.db.adjustments.groupBy { it.itemId }.mapValues { e -> e.value.maxOf { a -> a.ts } }
            }
            val need = remember(lastCount, store.db.items.size) {
                store.liveItems.sortedWith(compareBy({ lastCount[it.id] ?: "" }, { it.name })).take(60)
            }
            Spacer(Modifier.height(dp(8)))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أصناف محتاجة جرد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.weight(1f))
                Text("${need.size} صنف · الأقدم جردًا الأول", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(6)))
            CardBox(Modifier.fillMaxWidth().weight(1f)) {
                LazyCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                    items(need) { it ->
                        val lc = lastCount[it.id]
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.white)
                                .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))).padding(horizontal = dp(14), vertical = dp(10)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(it.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(if (lc == null) "عمره ما اتجرد" else "آخر جرد: ${fmtDate(lc.substringBefore('T'))} ${fmtTime(lc)}", color = if (lc == null) Pal.amber else Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                        }
                    }
                }
            }
        }
    }
    if (delUuid != null) {
        val dc = store.db.mobileCounts.firstOrNull { it.uuid == delUuid }
        WideAlertDialog(
            width = 198,
            onDismissRequest = { delUuid = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "تأكيد المسح", onClick = {
                    val e = delUuid?.let { store.backup.deleteCount(it) }
                    delUuid = null
                    toast(e ?: "اتمسحت ورقة الجرد من السجل")
                }) {
                    Text("مسح نهائي", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { delUuid = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح ورقة الجرد؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("هتتمسح الورقة من السجل ومن جوجل درايف نهائيًا." + (if (dc?.status == "applied") " تعديلات المخزون اللي اتعملت بيها هتفضل زي ما هي." else " المخزون مابيتأثرش خالص."), color = Pal.ink, fontSize = fs(18), fontFamily = Body) }
        )
    }
}

@Composable
private fun RunCount(store: Store, user: User, sc: StockCount, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var review by remember { mutableStateOf(false) }
    var cancelAsk by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf<String?>(null) }
    val texts = remember(sc.id) { mutableStateMapOf<String, String>().also { m -> sc.entries.forEach { (k, v) -> m[k] = v.counted.toString() } } }
    val focus = remember(sc.id) { mutableMapOf<String, FocusRequester>() }
    val scope = store.countScope(sc)
    val shown = if (q.isBlank()) scope else searchItems(scope, q, 100)
    val done = scope.count { sc.entries.containsKey(it.id) }
    val listState = rememberLazyListState()

    LaunchedEffect(jump) {
        val id = jump ?: return@LaunchedEffect
        val idx = shown.indexOfFirst { it.id == id }
        if (idx >= 0) listState.scrollToItem(idx)
        kotlinx.coroutines.delay(120)
        try { focus[id]?.requestFocus() } catch (_: Throwable) {}
        jump = null
    }

    // على ٩٠٠×٦٠٠ (مقاس جهاز عمرو) الرأس وكروت الأرقام كانوا بياكلوا الشاشة، فصفوف الأصناف
    // كانت بتتقص والشريط السفلي يغطيها. الوضع المضغوط بيقصّر الرأس ويسيب مساحة للسكرول.
    val diffs = sc.entries.filter { (id, e) -> scope.any { it.id == id } && store.countDiff(e) != 0 }.size
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxHeight < dp(600)
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = if (compact) dp(4) else dp(8)), verticalArrangement = Arrangement.spacedBy(if (compact) dp(5) else dp(8))) {
        ScreenHeader("جرد شغّال", (if (sc.place == "wh") "المخزن · " else "المحل · ") + (if (sc.all) "كل الأصناف" else "مجموعة ${sc.group}") + " · بدأه ${sc.byName} ${fmtTime(sc.startedTs)}") {
            GhostBtn("إلغاء الجرد", { cancelAsk = true }, Modifier.width(dp(150)), height = 54, tint = Pal.red)
        }
        if (compact) {
            // سطر أرقام مضغوط بدل الكروت — نفس المعلومة في ربع المساحة
            Row(Modifier.fillMaxWidth().padding(horizontal = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                Text("اتعد $done من ${scope.size}", color = Pal.tealDeep, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.width(dp(16)))
                Text("الباقي ${scope.size - done}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.width(dp(16)))
                Text(if (diffs == 0) "مفيش فروق" else "فيه فرق $diffs", color = if (diffs > 0) Pal.red else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                StatCard("اتعد", "$done من ${scope.size}", "الباقي ${scope.size - done}", Modifier.weight(1f), Pal.tealDeep)
                StatCard("فيه فرق", "$diffs", if (diffs == 0) "لحد دلوقتي مفيش" else "هتتراجع قبل التأكيد", Modifier.weight(1f), if (diffs > 0) Pal.red else Pal.ink)
            }
        }
        BigField(q, { q = it }, "ابحث بالاسم، أو اقرا الباركود وهيروح للصنف…", Modifier.fillMaxWidth(), height = if (compact) 46 else 60, onEnter = {
            val hit = store.findByBarcode(q.trim())?.takeIf { b -> scope.any { it.id == b.id } }
            if (hit != null) { q = ""; jump = hit.id } else if (shown.size == 1) jump = shown[0].id
        })
        Spacer(Modifier.height(dp(12)))
        Row(Modifier.fillMaxWidth().padding(horizontal = dp(14))) {
            Text("الصنف", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
            Text("في النظام", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)), textAlign = TextAlign.Center)
            Text("العدّ الفعلي", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(190)), textAlign = TextAlign.Center)
            Text("الفرق", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)), textAlign = TextAlign.Center)
        }
        LazyCol(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(dp(7))) {
            items(shown, key = { it.id }) { item ->
                val e = sc.entries[item.id]
                val fr = focus.getOrPut(item.id) { FocusRequester() }
                val diff = e?.let { store.countDiff(it) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                        .background(if (diff != null && diff != 0) Pal.amberSoft else Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(horizontal = dp(14), vertical = dp(8)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (item.barcode.isNotBlank()) Text(item.barcode, color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                    Text(item.stockText(store.qtyAt(item, sc.place)), color = Pal.ink, fontSize = fs(if (item.hasPack) 16 else 21), fontFamily = Head, modifier = Modifier.width(dp(110)), textAlign = TextAlign.Center)
                    CountField(item, sc.entries[item.id]?.counted, { v ->
                        texts[item.id] = v?.toString() ?: ""
                        store.setCount(item.id, v)
                    }, Modifier.width(dp(if (item.hasPack) 300 else 190)), height = 50, focusRequester = fr)
                    Text(when { diff == null -> "—"; item.loose -> (if (diff > 0) "+" else if (diff < 0) "-" else "") + fmtQ(kotlin.math.abs(diff), item.scale); diff > 0 -> "+$diff"; else -> "$diff" },
                        color = when { diff == null || diff == 0 -> Pal.ink2; diff > 0 -> Pal.tealDeep; else -> Pal.red },
                        fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(90)), textAlign = TextAlign.Center)
                }
            }
        }
        // الشريط السفلي منفصل بخط عن منطقة الصفوف — مايغطيهاش ولا يتحرك مع السكرول
        HLine()
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            PrimaryBtn("إنهاء ومراجعة الفروق", { review = true }, Modifier.weight(1f), color = Pal.tealBtn, enabled = done > 0)
            GhostBtn("حفظ وكمّل بعدين", { store.db.stocktake?.let { toast("الجرد محفوظ، ارجع له من تبويب الجرد") } }, Modifier.width(dp(220)))
        }
    }
    }

    if (review) {
        val rows = scope.mapNotNull { i -> sc.entries[i.id]?.let { e -> Triple(i, e, store.countDiff(e)) } }.filter { it.third != 0 }
        // سبب مكتوب لكل فرق + موافقة مدير لو اللي بيعتمد مش مدير (قاعدة المخزن نفسها بترفض من غيرهم)
        var reasons by remember { mutableStateOf(mapOf<String, String>()) }
        var mgrPin by remember { mutableStateOf("") }
        var applyError by remember { mutableStateOf("") }
        val notCounted = scope.size - done
        WideAlertDialog(width = 608, 
            onDismissRequest = { review = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "تأكيد وتعديل المخزون", onClick = {
                    val approver = if (user.role == "manager") user else store.userByCode(mgrPin)
                    val prob = store.countApplyProblem(approver, reasons, approver?.name ?: "")
                    if (prob != null) {
                        applyError = prob
                    } else {
                        val n = store.confirmCount(approver, reasons, approver?.name ?: "")
                        // n < 0 = الاعتماد ماتسجّلش: مفيش «الجرد خلص» ومفيش قفل للمراجعة
                        if (n < 0) applyError = store.lastWriteError() ?: "اعتماد الجرد ماتسجّلش. حاول تاني."
                        else {
                            review = false
                            toast(if (n == 0) "الجرد خلص ومفيش فروق" else "اتعدّل المخزون لـ $n صنف واتسجل السبب والموافقة")
                        }
                    }
                }) { Text("تأكيد وتعديل المخزون", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع للعد", onClick = { review = false }) { Text("رجوع للعد", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مراجعة الفروق", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                ScrollCol(Modifier.width(dp(560)).heightIn(max = dp(420)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (applyError.isNotBlank()) Text(applyError, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (rows.isEmpty()) Text("مفيش أي فرق في اللي اتعد.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                    rows.forEach { (i, e, d) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(i.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text((sc.startQty[i.id]?.let { st -> "عند البداية ${i.stockText(st)}" + (if (st > e.sysAtCount) " · اتباع أثناء الجرد ${i.stockText(st - e.sysAtCount)}" else if (st < e.sysAtCount) " · اتزاد أثناء الجرد ${i.stockText(e.sysAtCount - st)}" else "") + " · " } ?: "") + "المتوقع ${i.stockText(e.sysAtCount)} · الفعلي ${i.stockText(e.counted)}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                                Spacer(Modifier.height(dp(6)))
                                BigField(reasons[i.id] ?: "", { v -> reasons = reasons + (i.id to v.take(120)) }, "سبب الفرق (مطلوب)", Modifier.fillMaxWidth(), height = 46)
                            }
                            Text(if (d > 0) "+$d" else "$d", color = if (d > 0) Pal.tealDeep else Pal.red, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                    }
                    if (user.role != "manager" && rows.isNotEmpty()) {
                        Spacer(Modifier.height(dp(6)))
                        Text("اعتماد جرد فيه فرق محتاج كود المدير:", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        BigField(mgrPin, { v -> mgrPin = v.filter { it.isDigit() }.take(8) }, "كود المدير", Modifier.width(dp(220)), height = 50, keyboardNumbers = true)
                    }
                    if (notCounted > 0) Text("$notCounted صنف لسه ماتعدّوش، مش هيتغيروا.", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("اللي اتباع بعد العدّ محسوب: الفرق بيتضاف على الكمية الحالية.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
        )
    }
    if (cancelAsk) WideAlertDialog(
        width = 178,
        onDismissRequest = { cancelAsk = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "إلغاء الجرد", onClick = { store.cancelCount(); cancelAsk = false; toast("اتلغى الجرد") }) {
            Text("إلغاء الجرد", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
        dismissButton = { TextButton(tip = "رجوع", onClick = { cancelAsk = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("إلغاء الجرد؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text("العدّ اللي اتسجل هيتمسح والمخزون مش هيتغير.", fontSize = fs(18), fontFamily = Body) }
    )
}

@Composable
private fun SpotCheck(store: Store, user: User, place: String, toast: (String) -> Unit, onExit: () -> Unit) {
    val skipped = remember { mutableStateListOf<String>() }
    var itemId by remember { mutableStateOf(store.spotPick(emptySet(), place)?.id) }
    var text by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf<Int?>(null) }   // الكمية في النظام بعد ما كتب عدّه
    var done by remember { mutableStateOf(0) }
    val item = store.liveItems.firstOrNull { it.id == itemId }
    fun next() {
        text = ""; revealed = null
        itemId = store.spotPick(skipped.toSet(), place)?.id
        if (itemId == null) { toast("مفيش أصناف تانية"); onExit() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        ScreenHeader("جرد عشوائي", (if (place == "wh") "في المخزن" else "في المحل") + " · اتجرد $done صنف في الجلسة دي") {
            GhostBtn("خروج", onExit, Modifier.width(dp(130)), height = 54)
        }
        if (item == null) { Text("مفيش أصناف.", fontSize = fs(20), fontFamily = Body); return@Column }
        CardBox(Modifier.fillMaxWidth()) {
            Text("روح عدّ الصنف ده على الرف", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Text(item.name, color = Pal.ink, fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text(listOf(item.group, item.barcode).filter { it.isNotBlank() }.joinToString(" · "), color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(16)))
            val r = revealed
            if (r == null) {
                CountField(item, text.toIntOrNull(), { text = it?.toString() ?: "" }, Modifier.fillMaxWidth(), height = 70, hint = "اكتب العدد اللي لقيته",
                    onEnter = { text.toIntOrNull()?.let { revealed = store.qtyAt(item, place) } })
                Spacer(Modifier.height(dp(8)))
                Text("كمية النظام مخفية لحد ما تكتب عدّك.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    PrimaryBtn("اعرض الفرق", { revealed = store.qtyAt(item, place) }, Modifier.weight(1f), color = Pal.tealBtn, enabled = text.toIntOrNull() != null)
                    GhostBtn("تخطي", { skipped.add(item.id); next() }, Modifier.width(dp(150)))
                }
            } else {
                val counted = text.toInt(); val diff = counted - r
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    StatCard("في النظام", item.stockText(r), "", Modifier.weight(1f), Pal.ink)
                    StatCard("عدّك", item.stockText(counted), "", Modifier.weight(1f), Pal.ink)
                    StatCard("الفرق", (if (diff > 0) "+$diff" else "$diff") + (if (item.hasPack) " قطعة" else ""), if (diff == 0) "مظبوط" else if (diff > 0) "زيادة" else "عجز", Modifier.weight(1f), if (diff == 0) Pal.tealDeep else Pal.red)
                }
                Spacer(Modifier.height(dp(14)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    // لو الكتابة اترفضت (ترخيص/ملف/مساحة) مانعديش للصنف اللي بعده:
                    // كده الجرد كان بيعدّي والصنف بيتسجل في الذاكرة بس.
                    val commit: (Boolean) -> Unit = { adj ->
                        store.spotFinish(item.id, counted, adj, user, place)
                        val we = store.lastWriteError()
                        if (we != null) toast(we) else { done++; if (adj) toast("اتعدّل المخزون واتسجل"); next() }
                    }
                    if (diff == 0) PrimaryBtn("التالي", { commit(false) }, Modifier.weight(1f), color = Pal.tealBtn)
                    else {
                        PrimaryBtn("عدّل المخزون لـ ${item.stockText(counted)}", { commit(true) }, Modifier.weight(1f), color = Pal.tealBtn)
                        GhostBtn("سيبه زي ما هو", { commit(false) }, Modifier.width(dp(220)))
                    }
                }
            }
        }
    }
}

/** خانة العدّ: قطع بس، أو علب وقطع لو الصنف بيتباع علب. القيمة دايمًا بالقطع. */
@Composable
fun CountField(item: Item, pieces: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, height: Int = 50,
               focusRequester: FocusRequester? = null, hint: String = "اكتب", onEnter: () -> Unit = {}) {
    if (item.loose) {
        // صنف بالوزن/اللتر: العدّ بالكيلو/اللتر بالكسور (7.5)، والقيمة بتتحوّل للوحدة الصغيرة (جرام/مللي)
        var t by remember(item.id) { mutableStateOf(pieces?.let { fmtQ(it, item.scale) } ?: "") }
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            BigField(t, { v ->
                val c = v.replace(',', '.').replace('٫', '.').filter { it.isDigit() || it == '.' }
                val one = if (c.count { it == '.' } > 1) c.substring(0, c.indexOf('.', c.indexOf('.') + 1)) else c
                t = (if (one.contains('.')) one.substringBefore('.') + "." + one.substringAfter('.').take(3) else one).take(10)   // 3 خانات عشرية بالظبط (جرام/مللي)
                onChange(t.toDoubleOrNull()?.let { Math.round(it * item.scale).toInt() })
            }, hint, Modifier.weight(1f), height = height, keyboardNumbers = true, focusRequester = focusRequester, onEnter = onEnter)
            Text(item.unitWord, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Pal.ink)
        }
    } else if (!item.hasPack) {
        var t by remember(item.id) { mutableStateOf(pieces?.toString() ?: "") }
        BigField(t, { v -> t = v.filter { it.isDigit() }.take(6); onChange(t.toIntOrNull()) }, hint, modifier, height = height, keyboardNumbers = true, focusRequester = focusRequester, onEnter = onEnter)
    } else {
        var pk by remember(item.id) { mutableStateOf(pieces?.let { (it / item.perPack).toString() } ?: "") }
        var pc by remember(item.id) { mutableStateOf(pieces?.let { (it % item.perPack).toString() } ?: "") }
        fun push() { onChange(if (pk.isBlank() && pc.isBlank()) null else (pk.toIntOrNull() ?: 0) * item.perPack + (pc.toIntOrNull() ?: 0)) }
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            BigField(pk, { v -> pk = v.filter { it.isDigit() }.take(5); push() }, "علب", Modifier.weight(1f), height = height, keyboardNumbers = true, focusRequester = focusRequester, onEnter = onEnter)
            BigField(pc, { v -> pc = v.filter { it.isDigit() }.take(5); push() }, "قطع", Modifier.weight(1f), height = height, keyboardNumbers = true, onEnter = onEnter)
        }
    }
}
