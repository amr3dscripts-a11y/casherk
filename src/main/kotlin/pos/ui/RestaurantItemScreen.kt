package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * شاشة ٧ — نموذج الصنف (مطعم): مقاسات المشروب والإضافات والمحطة، والباركود مش موجود في المطعم خالص.
 * الحفظ بيمشي على نفس upsertItem بتاع المخزون (بفحص BizSchema)، فمفيش مسار حفظ تاني.
 */
@Composable
fun RestaurantItemScreen(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val items = store.liveItems
    var selId by remember { mutableStateOf(items.firstOrNull()?.id ?: "") }
    var creating by remember { mutableStateOf(items.isEmpty()) }
    val src = items.firstOrNull { it.id == selId }

    var name by remember(selId, creating) { mutableStateOf(if (creating) "" else src?.name ?: "") }
    var group by remember(selId, creating) { mutableStateOf(if (creating) "" else src?.group ?: "") }
    var sale by remember(selId, creating) { mutableStateOf(if (creating) "" else src?.salePrice?.let { plainNum(it) } ?: "") }
    var buy by remember(selId, creating) { mutableStateOf(if (creating) "" else src?.buyPrice?.let { plainNum(it) } ?: "") }
    var qty by remember(selId, creating) { mutableStateOf(if (creating) "0" else (src?.qty ?: 0).toString()) }
    var lowAt by remember(selId, creating) { mutableStateOf(if (creating) "2" else (src?.lowAt ?: 2).toString()) }
    var single by remember(selId, creating) { mutableStateOf(src?.sizes?.firstOrNull { it.name == "سنجل" }?.price?.let { plainNum(it) } ?: "") }
    var double by remember(selId, creating) { mutableStateOf(src?.sizes?.firstOrNull { it.name == "دبل" }?.price?.let { plainNum(it) } ?: "") }
    var triple by remember(selId, creating) { mutableStateOf(src?.sizes?.firstOrNull { it.name == "تربل" }?.price?.let { plainNum(it) } ?: "") }
    var bar by remember(selId, creating) { mutableStateOf(src?.station == "bar") }
    var madeHere by remember(selId, creating) { mutableStateOf(src?.noStock ?: false) }
    var taxTxt by remember(selId, creating) { mutableStateOf(src?.taxPct?.takeIf { it >= 0 }?.let { plainNum(it) } ?: "") }
    var mods by remember(selId, creating) { mutableStateOf(src?.mods ?: emptyList()) }

    val presets = listOf("سكر زيادة", "لبن", "شوت إسبريسو", "بدون بصل")
    fun modPrice(n: String) = mods.firstOrNull { it.name == n }?.price

    fun save() {
        if (name.isBlank()) { toast("اكتب اسم الصنف"); return }
        val saleV = sale.toDoubleOrNull() ?: 0.0
        if (saleV <= 0.0) { toast("سعر البيع لازم يكون أكبر من صفر"); return }
        val sizes = listOf("سنجل" to single, "دبل" to double, "تربل" to triple)
            .mapNotNull { (n, v) -> v.toDoubleOrNull()?.takeIf { it > 0 }?.let { SizePrice(n, it) } }
        val tax = taxTxt.trim().let { if (it.isBlank()) -1.0 else (it.toDoubleOrNull() ?: -1.0) }
        val base = src
        if (base == null) {
            // صنف جديد: بنستخدم addItem عشان الكود والتاريخ والترقيم يفضلوا زي باقي البرنامج
            val created = runCatching {
                store.addItem(name.trim(), group.trim().ifBlank { "أخرى" }, saleV, buy.toDoubleOrNull() ?: 0.0, today(),
                    qty.toIntOrNull() ?: 0, lowAt.toIntOrNull() ?: 2, noStock = madeHere)
            }.getOrElse { toast(it.message ?: "باركود مكرر"); return }
            val e = store.upsertItem(created.copy(sizes = sizes, station = if (bar) "bar" else "", mods = mods, taxPct = tax, noStock = madeHere))
            if (e != null) toast(e) else { toast("الصنف اتضاف"); selId = created.id; creating = false }
        } else {
            val e = store.upsertItem(base.copy(name = name.trim(), group = group.trim().ifBlank { "أخرى" }, salePrice = saleV,
                buyPrice = buy.toDoubleOrNull() ?: base.buyPrice, qty = qty.toIntOrNull() ?: base.qty, lowAt = lowAt.toIntOrNull() ?: base.lowAt,
                sizes = sizes, station = if (bar) "bar" else "", mods = mods, taxPct = tax, noStock = madeHere))
            if (e != null) toast(e) else toast("اتحفظ")
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(14), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Text("نموذج الصنف — مطعم", color = Pal.tealDeep, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("· مقاسات المشروب والإضافات والمحطة — والباركود مش موجود في المطعم خالص", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("إلغاء", onClose, Modifier.width(dp(100)), height = 44)
            PrimaryBtn("حفظ", { save() }, Modifier.width(dp(110)), height = 44)
        }

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.Top) {
            // ---------- بيانات الصنف ----------
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                CardBox(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الأساسيات", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Spacer(Modifier.weight(1f))
                        GhostBtn(if (creating) "صنف جديد" else "صنف جديد", { creating = true; selId = "" }, Modifier.width(dp(120)), height = 38)
                    }
                    Spacer(Modifier.height(dp(4)))
                    BigField(name, { name = it.take(40) }, "الاسم", Modifier.fillMaxWidth(), height = 46)
                    Spacer(Modifier.height(dp(4)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        BigField(group, { group = it.take(24) }, "المجموعة", Modifier.width(dp(170)), height = 46)
                        BigField(sale, { sale = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر البيع", Modifier.width(dp(120)), height = 46, keyboardNumbers = true)
                        BigField(buy, { buy = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر الشراء", Modifier.width(dp(120)), height = 46, keyboardNumbers = true)
                    }
                    Spacer(Modifier.height(dp(4)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        BigField(qty, { qty = it.filter { c -> c.isDigit() }.take(5) }, "الكمية", Modifier.width(dp(110)), height = 46, keyboardNumbers = true)
                        BigField(lowAt, { lowAt = it.filter { c -> c.isDigit() }.take(4) }, "حد إعادة الطلب", Modifier.width(dp(150)), height = 46, keyboardNumbers = true)
                        Pill("وحدة البيع: قطعة", Pal.ink2, Pal.sand)
                    }
                }

                CardBox(Modifier.fillMaxWidth()) {
                    Text("مقاسات المشروب", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("المقاس على المشروب، مش على الصنف كله — سيبها فاضية لو مفيش مقاسات.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        BigField(single, { single = it.filter { c -> c.isDigit() || c == '.' }.take(6) }, "سنجل", Modifier.width(dp(100)), height = 44, keyboardNumbers = true)
                        BigField(double, { double = it.filter { c -> c.isDigit() || c == '.' }.take(6) }, "دبل", Modifier.width(dp(100)), height = 44, keyboardNumbers = true)
                        BigField(triple, { triple = it.filter { c -> c.isDigit() || c == '.' }.take(6) }, "تربل", Modifier.width(dp(100)), height = 44, keyboardNumbers = true)
                    }
                }

                CardBox(Modifier.fillMaxWidth()) {
                    Text("محطة التحضير", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        Chip("مطبخ", !bar, { bar = false })
                        Chip("بار", bar, { bar = true })
                    }
                    Text("التكت بيروح للمحطة اللي هنا، والويتر بيشوفه على الطاولة.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }

                CardBox(Modifier.fillMaxWidth()) {
                    Text("إضافات", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("الإضافة بسعر زيادة (٠ = ملاحظة بس على التكت).", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    presets.forEach { n ->
                        val p = modPrice(n)
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                            Chip(n, p != null, {
                                mods = if (p == null) mods + ItemMod(n, 0.0) else mods.filterNot { it.name == n }
                            })
                            BigField(p?.let { plainNum(it) } ?: "", { v ->
                                val val0 = v.filter { c -> c.isDigit() || c == '.' }.take(6)
                                val nv = val0.toDoubleOrNull() ?: 0.0
                                mods = mods.filterNot { it.name == n } + ItemMod(n, nv)
                            }, "السعر", Modifier.width(dp(100)), height = 40, keyboardNumbers = true)
                        }
                    }
                }

                CardBox(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("معمول في المحل", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Chip("معمول في المحل", madeHere, { madeHere = true })
                        Chip("مش معمول", !madeHere, { madeHere = false })
                    }
                    if (madeHere && src != null) {
                        Text("تكلفة الطبق " + money(store.recipeCost(src)) + " ج.م · الوصفة بتتعدل من شاشة الوصفات.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(4)))
                    BigField(taxTxt, { taxTxt = it.filter { c -> c.isDigit() || c == '.' }.take(5) }, "ضريبة الصنف % (فاضي = نسبة المحل)", Modifier.width(dp(260)), height = 44, keyboardNumbers = true)
                }
            }

            // ---------- معاينة الصنف ----------
            CardBox(Modifier.width(dp(280))) {
                Text("معاينة الصنف", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text("زي ما هيظهر في المنيو", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.sand).padding(dp(10))) {
                    Text(name.ifBlank { "(من غير اسم)" }, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                    Text(group.ifBlank { "أخرى" } + " · محطة " + (if (bar) "البار" else "المطبخ"), color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
                    Text(money(sale.toDoubleOrNull() ?: 0.0) + " ج.م", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    val sz = listOfNotNull(single.takeIf { it.isNotBlank() }?.let { "سنجل" }, double.takeIf { it.isNotBlank() }?.let { "دبل" }, triple.takeIf { it.isNotBlank() }?.let { "تربل" })
                    if (sz.isNotEmpty()) Text(sz.joinToString(" · "), color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    if (mods.isNotEmpty()) Text(mods.joinToString(" · ") { it.name + (if (it.price > 0) " +" + plainNum(it.price) else " +0") }, color = Pal.ink2, fontSize = fs(12), fontFamily = Body)
                }
                Spacer(Modifier.height(dp(8)))
                Text("الحقول اللي فوق هي كل حقول المطعم — مفيش باركود ولا كيلو ولا متر ولا ميزان.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                if (items.isNotEmpty()) {
                    Spacer(Modifier.height(dp(8)))
                    Text("أصناف المحل", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Column(Modifier.heightIn(max = dp(160)).verticalScroll(rememberScrollState())) {
                        items.take(30).forEach { it0 ->
                            Text(it0.name, color = if (it0.id == selId) Pal.tealDeep else Pal.ink, fontSize = fs(14),
                                fontWeight = if (it0.id == selId) FontWeight.Bold else FontWeight.Normal, fontFamily = Body,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(8)))
                                    .background(if (it0.id == selId) Pal.tealSoft else Pal.white)
                                    .clickable { selId = it0.id; creating = false }
                                    .padding(horizontal = dp(8), vertical = dp(4)), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
