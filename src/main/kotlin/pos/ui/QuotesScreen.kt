package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import pos.data.*

/**
 * عروض الأسعار (كاميرات): عرض مشروع ببنوده وخصمه وصافيه، وبيتحول لأمر شغل لما العميل يوافق.
 * العرض مايحجزش مخزون ومايفتحش أمر شغل — التحويل هو اللي بيفتح الأمر.
 */
@Composable
fun QuotesScreen(store: Store, user: User, toast: (String) -> Unit) {
    var selId by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var converting by remember { mutableStateOf("") }
    val all = store.quotesLive()
    val drafts = all.filter { it.status == "draft" }
    val pending = drafts.filter { quoteState(it) == "معلق" }
    val sel = all.firstOrNull { it.id == selId } ?: all.firstOrNull()
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("عروض الأسعار", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text("كاميرات مراقبة · بند ٣.١٢", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.width(dp(10)))
            Text(pending.size.toString() + " عروض معلقة · صلاحية " + QUOTE_VALID_DAYS + " يوم",
                 color = if (pending.isEmpty()) Pal.ink2 else Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold,
                 fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            PrimaryBtn("عرض جديد +", { adding = true }, Modifier.width(dp(200)), height = 52)
        }
        Spacer(Modifier.height(dp(8)))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // ٩٠٠×٦٠٠: العرض فوق وقائمة المعلّق تحت بعرض الشاشة — عمود جانبي ضيّق كان بيقص اسم العميل
            val wide = maxWidth >= dp(1080)
            if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                CardBox(Modifier.weight(1f).fillMaxHeight()) {
                    QuoteSheet(store, sel, true, toast, { sendQuote(store, it, toast) }, { converting = it.id })
                }
                Column(Modifier.width(dp(470)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    CardBox(Modifier.fillMaxWidth().height(dp(218))) {
                        PendingQuotes(drafts, sel?.id ?: "", true) { selId = it }
                    }
                    CardBox(Modifier.fillMaxWidth().weight(1f)) { QuotePanels(sel) }
                }
            } else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                CardBox(Modifier.weight(1f).fillMaxHeight(), pad = 12) {
                    QuoteSheet(store, sel, false, toast, { sendQuote(store, it, toast) }, { converting = it.id })
                }
                CardBox(Modifier.width(dp(340)).fillMaxHeight(), pad = 12) {
                    PendingQuotes(drafts, sel?.id ?: "", false) { selId = it }
                }
            }
        }
    }
    if (adding) NewQuoteDialog(store, user, toast) { adding = false }
    if (converting.isNotBlank()) {
        val q = all.firstOrNull { it.id == converting }
        if (q == null) converting = "" else ConvertQuoteDialog(store, user, q, toast) { converting = "" }
    }
}

/** حالة العرض للعرض بس — «منتهي» معناها مسودة عدّت صلاحيتها، مش حالة متخزنة */
fun quoteState(q: ProjectQuote): String = when {
    q.status == "canceled" -> "ملغي"
    q.status == "installed" -> "اتحول"
    q.status == "accepted" -> "مقبول"
    quoteDaysLeft(q) < 0 -> "منتهي"
    else -> "معلق"
}

fun quoteExpiry(q: ProjectQuote): java.time.LocalDate? {
    val d = runCatching { java.time.LocalDate.parse(q.createdAt.take(10)) }.getOrNull() ?: return null
    return d.plusDays(QUOTE_VALID_DAYS.toLong())
}

fun quoteDaysLeft(q: ProjectQuote): Int {
    val e = quoteExpiry(q) ?: return QUOTE_VALID_DAYS
    return java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), e).toInt()
}

/** سطر بيانات العرض: العميل والتليفون والتاريخ والصلاحية والموقع — على ٩٠٠ بيتكتب سطر تحت العنوان */
private fun quoteDataLine(q: ProjectQuote): String {
    val days = quoteDaysLeft(q)
    val validity = if (days < 0) "منتهي" else "باقي " + days + " يوم"
    val site = listOf(q.address.area, q.address.governorate).filter { it.isNotBlank() }.joinToString(" — ")
    return listOf(
        if (q.phone.isBlank()) "من غير تليفون" else q.phone,
        "التاريخ " + contractShortDate(q.createdAt),
        "الصلاحية " + validity,
        site
    ).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun printQuote(store: Store, q: ProjectQuote, toast: (String) -> Unit) {
    val st = store.db.settings
    val img = pos.print.QuotePrint.sheet(q, st.shopName, pos.data.nowStamp(), true)
    val err = pos.print.Printers.print(img, st)
    toast(err ?: ("اتطبع عرض سعر Q-" + q.no))
}

/** إرسال للعميل: نفس بنود العرض على واتساب — مسار حقيقي (wa.me)، ومش بيبعت من غير رقم */
private fun sendQuote(store: Store, q: ProjectQuote, toast: (String) -> Unit) {
    val num = waNumber(q.phone)
    if (num.isBlank()) { toast("اكتب تليفون العميل في العرض الأول — الإرسال على واتساب"); return }
    val body = buildString {
        append("عرض سعر Q-" + q.no + " من " + store.db.settings.shopName + "\n")
        q.lines.forEach { ln ->
            val qty = if (ln.qty % 1.0 == 0.0) ln.qty.toLong().toString() else ln.qty.toString()
            append("- " + ln.name + ": " + qty + " " + ln.unit + " × " + money(ln.unitPrice) + " = " + money(ln.total) + "\n")
        }
        if (q.installFee > 0) append("تركيب: " + money(q.installFee) + " ج.م\n")
        if (q.servicesFee > 0) append("خدمات: " + money(q.servicesFee) + " ج.م\n")
        append("الإجمالي: " + money(q.total) + " ج.م\n")
        if (q.discount > 0) append("خصم: " + money(q.discount) + " ج.م\nالصافي: " + money(q.net) + " ج.م\n")
        append("العرض ساري " + QUOTE_VALID_DAYS + " يوم.")
    }
    val enc = java.net.URLEncoder.encode(body, "UTF-8").replace("+", "%20")
    try { java.awt.Desktop.getDesktop().browse(java.net.URI("https://wa.me/$num?text=$enc")) }
    catch (_: Throwable) { toast("معرفتش أفتح واتساب — اطبع العرض وابعته") }
}

@Composable
private fun QuoteSheet(store: Store, q: ProjectQuote?, wide: Boolean, toast: (String) -> Unit,
                       onSend: (ProjectQuote) -> Unit, onConvert: (ProjectQuote) -> Unit) {
    if (q == null) {
        Text("مفيش عروض أسعار لسه. اضغط «عرض جديد +» واكتب العميل والبنود.",
             color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
        return
    }
    // على ٩٠٠ العنوان بياخد سطره لوحده: مع التلات أزرار في سطر واحد كان بيتقص («عرض سـ...»)
    val title: @Composable () -> Unit = {
        Text("عرض سعر — " + q.customerName.ifBlank { "من غير عميل" } + " · Q-" + q.no,
             color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head,
             maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val buttons: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GhostBtn("إرسال للعميل", { onSend(q) }, Modifier.width(dp(if (wide) 165 else 140)), height = 42)
            Spacer(Modifier.width(dp(6)))
            GhostBtn("تحويل لأمر شغل", { onConvert(q) }, Modifier.width(dp(if (wide) 180 else 158)), height = 42, tint = Pal.tealDeep)
            Spacer(Modifier.width(dp(6)))
            GhostBtn("طباعة", { printQuote(store, q, toast) }, Modifier.width(dp(if (wide) 110 else 90)), height = 42)
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (wide) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { title() }
            Spacer(Modifier.width(dp(8)))
            buttons()
        } else Column {
            title()
            Spacer(Modifier.height(dp(4)))
            buttons()
        }
        Spacer(Modifier.height(dp(4)))
        if (!wide) {
            Text(quoteDataLine(q), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(dp(4)))
        }
        QuoteHeaderRow(wide)
        Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            if (q.lines.isEmpty()) Text("مفيش بنود في العرض ده.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.padding(dp(10)))
            q.lines.forEach { ln ->
                QuoteLineRow(ln, wide)
                Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
            }
        }
        QuoteTotals(q, wide)
    }
}

@Composable
private fun QuoteHeaderRow(wide: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(10), vertical = dp(5)),
        horizontalArrangement = Arrangement.spacedBy(dp(6)), verticalAlignment = Alignment.CenterVertically) {
        Text("البند", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("الكمية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.width(dp(if (wide) 76 else 62)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("السعر", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.width(dp(if (wide) 110 else 88)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("الإجمالي", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.width(dp(if (wide) 120 else 96)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuoteLineRow(ln: QuoteLine, wide: Boolean) {
    val qty = if (ln.qty % 1.0 == 0.0) ln.qty.toLong().toString() else ln.qty.toString()
    Row(Modifier.fillMaxWidth().height(dp(if (wide) 40 else 34)).padding(horizontal = dp(8)),
        horizontalArrangement = Arrangement.spacedBy(dp(6)), verticalAlignment = Alignment.CenterVertically) {
        Text(ln.name, color = Pal.ink, fontSize = fs(16), fontFamily = Body,
             modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(qty + " " + ln.unit, color = Pal.ink, fontSize = fs(16), fontFamily = Body,
             modifier = Modifier.width(dp(if (wide) 76 else 62)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(money(ln.unitPrice), color = Pal.ink, fontSize = fs(16), fontFamily = Body,
             modifier = Modifier.width(dp(if (wide) 110 else 88)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(money(ln.total), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.width(dp(if (wide) 120 else 96)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuoteTotals(q: ProjectQuote, wide: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(10), vertical = dp(6)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
        Text("الإجمالي", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Text(money(q.total) + " ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        Spacer(Modifier.width(dp(10)))
        Text("خصم", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Text(if (q.discount > 0) "−" + money(q.discount) + " ج.م" else "—",
             color = if (q.discount > 0) Pal.red else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        Spacer(Modifier.weight(1f))
        Text("الصافي", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
        Text(money(q.net) + " ج.م", color = Pal.tealDeep, fontSize = fs(if (wide) 22 else 20), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
private fun PendingQuotes(list: List<ProjectQuote>, selId: String, wide: Boolean, onOpen: (String) -> Unit) {
    // على ٩٠٠ عمود «الحالة» بيتشال: القايمة كلها عروض مفتوحة، والحالة بتظهر في عمود الصلاحية («منتهي»)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("عروض معلقة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.width(dp(8)))
            Text(list.size.toString() + " عرض", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            if (wide) Text("اضغط الصف تفتحه", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(dp(2)))
        Row(Modifier.fillMaxWidth().padding(horizontal = dp(6), vertical = dp(3)),
            horizontalArrangement = Arrangement.spacedBy(dp(5)), verticalAlignment = Alignment.CenterVertically) {
            Text("العرض", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 56 else 50)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("العميل", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("الإجمالي", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 84 else 72)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("الصلاحية", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wide) 66 else 60)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (wide) Text("الحالة", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(60)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            if (list.isEmpty()) Text("مفيش عروض معلقة دلوقتي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.padding(dp(8)))
            list.forEach { q ->
                val on = q.id == selId
                val days = quoteDaysLeft(q)
                val expired = days < 0
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(8)))
                        .background(if (on) Pal.tealSoft else Pal.white)
                        .clickable { onOpen(q.id) }
                        .padding(horizontal = dp(6), vertical = dp(7)),
                    horizontalArrangement = Arrangement.spacedBy(dp(5)), verticalAlignment = Alignment.CenterVertically) {
                    Text("Q-" + q.no, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                         modifier = Modifier.width(dp(if (wide) 56 else 50)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(q.customerName.ifBlank { "—" }, color = Pal.ink, fontSize = fs(15), fontFamily = Body,
                         modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(money(q.net), color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                         modifier = Modifier.width(dp(if (wide) 84 else 72)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (expired) "منتهي" else days.toString() + " يوم",
                         color = if (expired) Pal.red else if (days <= 3) Pal.amber else Pal.ink2, fontSize = fs(14), fontFamily = Body,
                         modifier = Modifier.width(dp(if (wide) 66 else 60)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (wide) Text(quoteState(q), color = if (expired) Pal.red else Pal.tealDeep, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body,
                         modifier = Modifier.width(dp(60)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
            }
        }
    }
}

@Composable
private fun QuotePanels(q: ProjectQuote?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(6))) {
        Text("بيانات العرض", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        if (q == null) Text("اختار عرض من القايمة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        else {
            val site = listOf(q.address.area, q.address.governorate).filter { it.isNotBlank() }.joinToString(" — ")
            val days = quoteDaysLeft(q)
            listOf(
                "العميل" to q.customerName.ifBlank { "—" },
                "التليفون" to q.phone.ifBlank { "—" },
                "التاريخ" to contractShortDate(q.createdAt),
                "الصلاحية" to (if (days < 0) "منتهي" else "باقي " + days + " من " + QUOTE_VALID_DAYS + " يوم"),
                "الموقع" to site.ifBlank { "مش مكتوب" }
            ).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(k, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(72)), maxLines = 1)
                    Text(v, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                         modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("العرض مايحجزش مخزون ولا يفتح أمر شغل.", color = Pal.amber, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2)
        }
        HLine()
        Text("لما يتحول", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        listOf("التحويل بيفتح أمر شغل بنفس البنود.",
               "التركيب بيتوزع على الفنيين بالمواعيد.",
               "السيريالات بتتسجل عند التركيب، مش عند العرض.").forEach { t ->
            Text("• " + t, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2)
        }
    }
}

/** تحويل العرض لأمر شغل: فني وميعاد، والبنود بتتنسخ على الأمر */
@Composable
private fun ConvertQuoteDialog(store: Store, user: User, q: ProjectQuote, toast: (String) -> Unit, onClose: () -> Unit) {
    var tech by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(java.time.LocalDate.now().plusDays(3).toString()) }
    val techs = store.workOrdersLive().map { it.technician }.filter { it.isNotBlank() }.distinct()
    WideAlertDialog(width = 700,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("حوّل لأمر شغل", {
                val d = runCatching { java.time.LocalDate.parse(due.trim()).toString() }.getOrNull()
                if (d == null) { toast("اكتب الميعاد بالشكل 2026-12-20"); return@PrimaryBtn }
                val (wo, err) = store.quoteToWorkOrder(q.id, tech.trim(), d, user)
                if (err != null) toast(err) else { toast("اتعمل أمر شغل رقم " + (wo?.no ?: 0) + " — البنود اتنسخت"); onClose() }
            }, Modifier.width(dp(230)), height = 52)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("تحويل Q-" + q.no + " لأمر شغل", fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("العميل " + q.customerName.ifBlank { "—" } + " · " + q.lines.size + " بند · الصافي " + money(q.net) + " ج.م",
                     color = Pal.ink, fontSize = fs(17), fontFamily = Body, maxLines = 2)
                if (techs.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    techs.take(4).forEach { t -> Chip(t, tech == t, { tech = if (tech == t) "" else t }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(tech, { v -> tech = v.take(25) }, "الفني", Modifier.weight(1f), height = 52)
                    BigField(due, { v -> due = v.take(10) }, "الميعاد 2026-12-20", Modifier.width(dp(210)), height = 52)
                }
                Text("الأمر بيفتح بالبنود بس — السيريالات بتتسجل وقت التركيب.",
                     color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2)
            }
        })
}

/** عرض جديد: عميل وبنود وتركيب وخدمات وخصم — بيحفظ عرض بس، مفيش خصم مخزون */
@Composable
private fun NewQuoteDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf<QuoteLine>()) }
    var lname by remember { mutableStateOf("") }
    var lqty by remember { mutableStateOf("1") }
    var lunit by remember { mutableStateOf("قطعة") }
    var lprice by remember { mutableStateOf("") }
    var install by remember { mutableStateOf("") }
    var services by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("") }
    val units = listOf("قطعة", "متر", "لفة")
    val total = Math.round((lines.sumOf { it.total } + (install.toDoubleOrNull() ?: 0.0) + (services.toDoubleOrNull() ?: 0.0)) * 100.0) / 100.0
    val net = Math.round((total - (discount.toDoubleOrNull() ?: 0.0)).coerceAtLeast(0.0) * 100.0) / 100.0
    WideAlertDialog(width = 860,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("عرض سعر جديد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(790)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(35) }, "اسم العميل", Modifier.weight(1f), height = 52)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.width(dp(180)), height = 52, keyboardNumbers = true)
                    BigField(site, { v -> site = v.take(30) }, "الموقع (المعمورة — الإسكندرية)", Modifier.width(dp(280)), height = 52)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(lname, { v -> lname = v.take(35) }, "البند (جهاز/كابل/تركيب)", Modifier.weight(1f), height = 52)
                    BigField(lqty, { v -> lqty = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "الكمية", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                    GhostBtn(lunit, { val i = units.indexOf(lunit); lunit = units[(i + 1) % units.size] }, Modifier.width(dp(90)), height = 52)
                    BigField(lprice, { v -> lprice = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر الوحدة", Modifier.width(dp(150)), height = 52, keyboardNumbers = true)
                    GhostBtn("أضف", {
                        if (lname.isNotBlank()) {
                            lines = lines + QuoteLine(name = lname.trim(), qty = lqty.toDoubleOrNull() ?: 1.0, unit = lunit, unitPrice = lprice.toDoubleOrNull() ?: 0.0)
                            lname = ""; lprice = ""
                        }
                    }, Modifier.width(dp(90)), height = 52)
                }
                Column(Modifier.heightIn(max = dp(150)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(4))) {
                    if (lines.isEmpty()) Text("مفيش بنود لسه — ضيف بند من فوق.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    lines.forEachIndexed { i, l ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Text(l.name + " × " + l.qty + " " + l.unit + " — " + money(l.total) + " ج.م",
                                color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            GhostBtn("✕", { lines = lines.toMutableList().also { it.removeAt(i) } }, Modifier.width(dp(44)), height = 40, tint = Pal.red)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(install, { v -> install = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "مصاريف التركيب", Modifier.width(dp(180)), height = 52, keyboardNumbers = true)
                    BigField(services, { v -> services = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "خدمات", Modifier.width(dp(140)), height = 52, keyboardNumbers = true)
                    BigField(discount, { v -> discount = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "خصم", Modifier.width(dp(130)), height = 52, keyboardNumbers = true)
                    Column(Modifier.weight(1f)) {
                        Text("الإجمالي " + money(total) + " ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
                        Text("الصافي " + money(net) + " ج.م", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                    }
                }
                PrimaryBtn("احفظ العرض", {
                    if (name.isBlank()) { toast("اكتب اسم العميل"); return@PrimaryBtn }
                    if (lines.isEmpty()) { toast("ضيف بند واحد على الأقل"); return@PrimaryBtn }
                    if ((discount.toDoubleOrNull() ?: 0.0) > total) { toast("الخصم أكبر من الإجمالي"); return@PrimaryBtn }
                    val made = store.addQuote(ProjectQuote(
                        customerName = name.trim(), phone = phone.trim(),
                        address = DeliveryAddress(area = site.trim()),
                        lines = lines,
                        installFee = install.toDoubleOrNull() ?: 0.0,
                        servicesFee = services.toDoubleOrNull() ?: 0.0,
                        discount = discount.toDoubleOrNull() ?: 0.0
                    ), user)
                    val why = store.writeBlockReason() ?: store.writeFailed()
                    if (made.no <= 0 || why != null) toast(why ?: "عرض السعر ماتحفظش — حاول تاني")
                    else { toast("اتحفظ عرض سعر Q-" + made.no + " · الصافي " + money(made.net) + " ج.م"); onClose() }
                }, Modifier.fillMaxWidth(), height = 52)
            }
        })
}
