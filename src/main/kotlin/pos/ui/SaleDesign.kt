package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pos.data.Item
import pos.data.fmtQ
import pos.data.SaleLine
import pos.data.money
import pos.data.plainNum

/**
 * شكل «الكارت المقصوص»: نفس الزوايا المدوّرة، لكن زاوية واحدة مقصوصة بخط مايل ٤٥°.
 * الزاوية المقصوصة ثابتة في كل الشاشة: تحت-شمال في الكروت وخانة البحث والشرايط، وفوق-شمال في زرار الدفع.
 */
enum class CutAt { BottomLeft, TopLeft, BottomRight, TopRight }

fun cutShape(cut: Dp, corner: Dp = 14.dp, at: CutAt = CutAt.BottomLeft): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: androidx.compose.ui.unit.Density): Outline {
        val w = size.width
        val h = size.height
        val c = minOf(with(density) { corner.toPx() }, minOf(w, h) / 2f)
        val k = minOf(with(density) { cut.toPx() }, minOf(w, h) / 2f)
        val p = Path()
        // بنلف على الحدود مع عقارب الساعة، والزاوية المقصوصة خط مستقيم بدل القوس
        p.moveTo(c, 0f)
        if (at == CutAt.TopRight) { p.lineTo(w - k, 0f); p.lineTo(w, k) } else { p.lineTo(w - c, 0f); p.quadraticTo(w, 0f, w, c) }
        if (at == CutAt.BottomRight) { p.lineTo(w, h - k); p.lineTo(w - k, h) } else { p.lineTo(w, h - c); p.quadraticTo(w, h, w - c, h) }
        if (at == CutAt.BottomLeft) { p.lineTo(k, h); p.lineTo(0f, h - k) } else { p.lineTo(c, h); p.quadraticTo(0f, h, 0f, h - c) }
        if (at == CutAt.TopLeft) { p.lineTo(0f, k); p.lineTo(k, 0f) } else { p.lineTo(0f, c); p.quadraticTo(0f, 0f, c, 0f) }
        p.close()
        return Outline.Generic(p)
    }
}

/**
 * شكل سطر الرصيد في بلاطة البيع: الظهور **دايمًا** — الضيق بيصغّر الخط ويحوّله سطر واحد،
 * مش بيشيل السطر. (كان بيختفي خالص تحت ١٥٠dp، فالمستخدم قراها «خانات ناقصة».)
 */
internal data class StockLine(val tight: Boolean, val fontSize: Int)

internal fun stockLineStyle(heightDp: Int, compactTile: Boolean, baseFont: Int = 16): StockLine {
    val tight = heightDp < 150 || compactTile
    return StockLine(tight = tight, fontSize = if (tight) Math.max(12, baseFont - 3) else baseFont)
}

/** كارت صنف: اسم واضح، سعر كبير، والمخزون تحته (علامة حمرا واضحة لو قرب يخلص) */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ProductCard(item: Item, modifier: Modifier = Modifier, selected: Boolean = false, heightDp: Int = 138, spread: Boolean = false, onClick: (Int) -> Unit) {
    val shape = cutShape(dp(22), dp(14), CutAt.BottomLeft)
    val have = item.qty
    // المقاسات الفعلية بتاعة الصنف بترتيبها اللي اتسجلت بيه — مش S/M/L/XL ثابتة (الأحذية أرقام بأنصاف)
    // المقاسات الرقمية بتترتب تصاعدي (30 32 34 36) — عرض بس، المحفوظ مايتغيرش. المجموعة المخلوطة تفضل بترتيب الإدخال
    val sizeList = run {
        val raw = item.variants.map { it.size }.filter { it.isNotBlank() }.distinct()
        val nums = raw.map { it.trim().replace(',', '.').toDoubleOrNull() }
        if (raw.isNotEmpty() && nums.all { it != null }) raw.sortedBy { it.trim().replace(',', '.').toDouble() } else raw
    }
    val sizeQty = item.variants.groupBy { it.size }.mapValues { e -> e.value.sumOf { it.qty } }
    // مقياس المرجع 1440×900 هو الأساس: اسم ٢٥ / سعر ٣٤ / «ج.م» ١٨ / سطر ١٦ عند كارت ٢٤٢.
    // ولما الكارت يقصر (نافذة أصغر) الخط بيكبر وينقص مع الكارت، بس **ماينزلش تحت** المقاس اللي كان قبل كده
    // (١٨/٣٠/١٥/١٤)، عشان الشاشة الصغيرة ماتبقاش أسوأ من الأول.
    val k = (heightDp / 242f).coerceIn(0f, 1f)
    val nameFs = Math.max(18, Math.round(25 * k))
    val priceFs = Math.max(30, Math.round(34 * k))
    val unitFs = Math.max(15, Math.round(18 * k))
    val subFs = Math.max(14, Math.round(16 * k))
    // البلاطة القصيرة (110–150): نسخة مدمجة — سعر أصغر وصف مقاسات في سطر واحد، وسطر الرصيد هو الوحيد اللي بيتشال
    val compactTile = heightDp in 110 until 150
    // معطّل = مفيش حاجة تتباع فعلًا (الكارت اللي فيه علب ليه أزراره لوحده). الصنف اللي مابيتتبعش مخزون (مطعم/كافيه) مابيتقفلش بالكمية
    // صنف اتعمل من الكاشير (tillCreated) مابيتعلمش «خلص» — الكاشير لسه عامله بإيده ورصيده صفر بحكم الإنشاء
    val dead = have <= 0 && !item.hasPack && !item.noStock && !item.tillCreated
    // ثلاث حالات مختلفة الشكل، مش لون واحد لكل حاجة:
    //   hover = حدود برتقالية واضحة (مفيش تعبئة رمادية)
    //   focus الكيبورد = حدود غامقة أتخن، عشان تبان مختلفة عن الـhover
    //   معطّل = سطح chipBg ونص باهت، وبيظهر لما يكون معطّل فعلًا بس
    val inter = remember { MutableInteractionSource() }
    var hovered by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val ringW = when {
        selected -> 2.5f
        focused -> 3f
        hovered && !dead -> 2.5f
        else -> 1.5f
    }
    val ringC = when {
        selected -> Pal.teal
        focused -> Pal.ink
        hovered && !dead -> Pal.teal
        else -> Pal.hair
    }
    // اسم الصنف بيلتف على سطرين، وعدد الأعمدة بيتقلّل لو المكان ضاق عشان الاسم ما يتقصّش بنقط
    val bg = when {
        selected -> Pal.tealSoft
        dead -> Pal.chipBg
        else -> Pal.white
    }
    // السعر مايختفيش أبدًا: البلاطة القصيرة بتقصّر الاسم والحشو، والسعر بيتحسب قبل أي حاجة تانية.
    val shortTile = heightDp < 96
    Box(
        modifier
            .heightIn(min = dp(heightDp))
            .then(if (selected) Modifier.shadow(dp(10), shape, ambientColor = Pal.teal.copy(alpha = 0.45f), spotColor = Pal.teal.copy(alpha = 0.45f)) else Modifier)
            .clip(shape)
            .background(bg)
            .border(androidx.compose.foundation.BorderStroke(dp(ringW), ringC), shape)
            .onPointerEvent(PointerEventType.Enter) { if (!dead) hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .onFocusChanged { focused = it.isFocused }
            .focusable(!dead)
            .clickable(enabled = !item.hasPack, interactionSource = inter, indication = null) { onClick(1) }
            .padding(start = dp(16), end = dp(16), top = dp(if (shortTile) 7 else 12), bottom = dp(if (shortTile) 7 else 14))
    ) {
        // البلاطة الطويلة (شاشة كبيرة): الاسم والسعر فوق على سطر واحد، والباقي تحته — مفيش فراغ ميت في النص
        val tallTile = heightDp >= 190
        // سطر المواصفات: موديل/سيريال + الضمان — بيفرّق بين موديلين شكلهم واحد (قرار الوالد)
        val specTxt = buildList {
            if (item.modelName.isNotBlank()) add(item.modelName.trim())
            if (item.warrantyMonths > 0) add(if (item.warrantyMonths % 12 == 0) "ضمان ${item.warrantyMonths / 12} سنة" else "ضمان ${item.warrantyMonths} شهر")
        }.joinToString(" · ")
        // البلاطة الطويلة (١٩٢٠): الاسم فوق، السعر في النص، والرصيد في القاع — التلاتة موزّعين على
        // ارتفاع المربع بدل ما يتكدسوا فوق ويسيبوا نص المربع فاضي. البلاطة القصيرة زي ما هي.
        Column(
            Modifier.align(Alignment.TopStart).then(if (spread) Modifier.fillMaxSize() else Modifier.fillMaxWidth()),
            verticalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.Top
        ) {
        Text(
            nbName(item.name), color = if (dead) Pal.ink2 else Pal.ink, fontSize = fs(if (compactTile) 14 else nameFs), fontWeight = FontWeight.Bold, fontFamily = Body,
            maxLines = when { tallTile -> 2; heightDp >= 150 -> 3; compactTile -> 2; heightDp >= 110 -> 2; else -> 1 },
            overflow = TextOverflow.Ellipsis, lineHeight = fs(if (compactTile) 17 else nameFs + 4),
            modifier = Modifier.fillMaxWidth()
        )
        if (specTxt.isNotBlank() && heightDp >= 150) {
            Spacer(Modifier.height(dp(3)))
            Text(
                specTxt, color = Pal.ink2, fontSize = fs(subFs), fontFamily = Body, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()
            )
        }
        if (item.hasPack) {
            Spacer(Modifier.height(dp(8)))
            PackBtns(item, onClick)
        } else {
                Spacer(Modifier.height(dp(if (tallTile) 8 else 4)))
                // السعر والوحدة على نفس الخط (baseline) — مش متحاذيين من تحت، عشان «ج.م / كيلو» ما تطلع فوق الرقم
                Row {
                    Text(money(item.salePrice), color = if (dead) Pal.ink2 else Pal.accent, fontSize = fs(if (compactTile) 24 else priceFs), lineHeight = fs(if (compactTile) 26 else (if (shortTile) priceFs else priceFs + 4)), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.alignByBaseline())
                    Spacer(Modifier.width(dp(5)))
                    // الوحدة بتترفع ٤ نقط عن حرف الكارت في البلاطة القصيرة: الصناديق متحاذية من تحت،
                    // وخط السعر الكبير نازل بمسافة أكبر، فالوحدة كانت بتتقص من تحت. الرفع ده مايلمسش المقاس العادي
                    Text(if (item.loose) "ج.م / ${item.unitWord}" else "ج.م", color = Pal.ink2, fontSize = fs(if (compactTile) 14 else unitFs), fontFamily = Body,
                        modifier = Modifier.alignByBaseline())
                }
                if (sizeList.isNotEmpty() && (heightDp >= 150 || compactTile)) {
                    // صف المقاسات: شيب صغير لكل مقاس بترتيبه، والخلصان شيب أحمر. بيلتف على أكتر من سطر بدل ما يتقص
                    Spacer(Modifier.height(dp(if (compactTile) 2 else 4)))
                    Column(verticalArrangement = Arrangement.spacedBy(dp(2))) {
                        sizeList.chunked(if (compactTile) 8 else 6).forEach { chunk ->
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(2))) {
                                chunk.forEach { sz ->
                                    val left = sizeQty[sz] ?: 0
                                    val out = left <= 0
                                    Box(
                                        Modifier.clip(RoundedCornerShape(dp(6)))
                                            .background(if (out) Pal.redSoft else Pal.chipBg)
                                            .padding(horizontal = dp(if (compactTile) 4 else 5), vertical = dp(if (compactTile) 1 else 2))
                                    ) {
                                        Text(
                                            sz, color = if (out) Pal.red else Pal.ink2, fontSize = fs(14),
                                            fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(dp(3)))
                // الصنف اللي مابيتتبعش مخزون (معمول في المحل) مابيتكتبش تحته رصيد خالص — الكاشير مايقراهاش «خلص»
                // البلاطة القصيرة أوي: سطر الرصيد بيتشال بدل ما يتقص، ويرجع أول ما الارتفاع يكفي
                // سطر الرصيد/الشارة بيحتاج ٣٠dp زيادة على السعر: الكارت القصير بيشيله خالص
                // بدل ما يتراكب مع السعر (كان بيحصل على 900×600)
                // قرار الوالد: سطر «متاح/باقي/خلص» **مايختفيش أبدًا** لما المساحة تضيق — بيتصغّر
                // وبيتحوّل لسطر واحد. قبل كده كان بيختفي خالص تحت ١٥٠dp، والمستخدم كان بيقراها
                // «الخانات ناقصة» بدل «البلاطة قصيرة».
                val stockLine = stockLineStyle(heightDp, compactTile)
                if (!item.noStock && !item.tillCreated) {
                    if (have <= 0 && !item.hasPack) {
                        if (stockLine.tight) {
                            Text("خلص", color = Pal.red, fontSize = fs(stockLine.fontSize), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                        } else {
                            Box(
                                Modifier.height(dp(30)).widthIn(min = dp(55)).clip(RoundedCornerShape(dp(9)))
                                    .background(Pal.redSoft)
                                    .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(9))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("خلص", color = Pal.red, fontSize = fs(Math.max(15, subFs)), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                            }
                        }
                    } else if (item.low) {
                        Text(
                            "باقي ${item.stockText(have)}",
                            color = Pal.red, fontSize = fs(stockLine.fontSize), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1
                        )
                    } else {
                        Text("متاح ${item.stockText(have)}", color = Pal.ink2, fontSize = fs(stockLine.fontSize), fontFamily = Body, maxLines = 1)
                    }
                }
        }
        }
    }
}

/** علامة الزرار اللي على الكيبورد: صغيرة وهاديـة، وبتتحط جنب اسم الزرار */
@Composable
fun KeyHint(key: String, onDark: Boolean = false) {
    Box(
        Modifier.clip(RoundedCornerShape(dp(7)))
            .background(if (onDark) Pal.onPrimary.copy(alpha = 0.18f) else Pal.chipBg)
            .padding(horizontal = dp(7), vertical = dp(3)),
        contentAlignment = Alignment.Center
    ) {
        Text(key, color = if (onDark) Pal.onPrimary else Pal.ink2, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
    }
}

/**
 * سطر إجماليات واحد مضغوط للشاشات اللي الپانل فيها أقل من ٥٤٠dp:
 * المجموع · خصم · خدمة · إجمالي — كله في سطر واحد بدل ما التفصيل يختفي ويسيب مكانه فاضي.
 */
@Composable
fun CompactTotals(subtotal: Double, discount: Double, total: Double, service: Double = 0.0, servicePct: Double = 0.0, tax: Double = 0.0) {
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(4)), verticalAlignment = Alignment.CenterVertically) {
        Text("المجموع " + money(subtotal), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, softWrap = false)
        if (discount > 0.004) {
            Text("  ·  خصم " + money(discount), color = Pal.red, fontSize = fs(14), fontFamily = Body, maxLines = 1, softWrap = false)
        }
        if (service > 0.004) {
            Text("  ·  خدمة " + plainNum(servicePct) + "% " + money(service), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, softWrap = false)
        }
        if (tax > 0.004) {
            Text("  ·  ضريبة " + money(tax), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.weight(1f))
        Text("الإجمالي " + money(total) + " ج.م", color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
    }
}

/** المجموع / الخصم / الإجمالي — قبل زرار الدفع، بأرقام كبيرة تقراها من بعيد */
@Composable
fun TotalsBlock(subtotal: Double, discount: Double, total: Double, tax: Double = 0.0, compact: Boolean = false, taxPct: Double = 0.0,
                 service: Double = 0.0, servicePct: Double = 0.0) {
    val f1 = if (compact) 15 else 18
    val f2 = if (compact) 17 else 21
    val ft = if (compact) 17 else 20
    val fT = if (compact) 22 else 28
    Column(Modifier.fillMaxWidth().padding(horizontal = dp(4))) {
        // على الشاشة القصيرة: المجموع والخصم الصفري بيتشالوا، والإجمالي هو اللي يفضل — عشان سطور الفاتورة تفضل ظاهرة
        if (!compact) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("المجموع", color = Pal.ink2, fontSize = fs(f1), fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text("${money(subtotal)} ج.م", color = Pal.ink, fontSize = fs(f2), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
            Spacer(Modifier.height(dp(3)))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("الخصم", color = if (discount > 0.004) Pal.red else Pal.ink2, fontSize = fs(f1), fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text(
                    if (discount > 0.004) "− ${money(discount)} ج.م" else "0 ج.م",
                    color = if (discount > 0.004) Pal.red else Pal.ink2, fontSize = fs(f2), fontWeight = FontWeight.Bold, fontFamily = Head
                )
            }
        } else if (discount > 0.004) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("الخصم", color = Pal.red, fontSize = fs(f1), fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text("− ${money(discount)} ج.م", color = Pal.red, fontSize = fs(f2), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
        }
        // رسوم الخدمة سطر مستقل ظاهر قبل الدفع — مش مخبية جوه الإجمالي (مطاعم: للأكل في الصالة بس)
        if (service > 0.004) {
            Spacer(Modifier.height(dp(3)))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("رسوم الخدمة (" + plainNum(servicePct) + "%)", color = Pal.ink2, fontSize = fs(f1), fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text("${money(service)} ج.م", color = Pal.ink, fontSize = fs(f2), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
        }
        Spacer(Modifier.height(dp(if (compact) 2 else 5)))
        HLine()
        Spacer(Modifier.height(dp(if (compact) 2 else 5)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("الإجمالي", color = Pal.ink, fontSize = fs(ft), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.weight(1f))
            // قرار الوالد: الضريبة جوه سطر الإجمالي نفسه، نص صغير على شمال الرقم — صفر سطر زيادة
            if (tax > 0.004) {
                val pct = if (taxPct > 0.004) plainNum(taxPct) + "%" else ""
                Text("شامل ضريبة" + (if (pct.isNotEmpty()) " $pct" else "") + " · ${money(tax)} ج.م",
                    color = Pal.ink2, fontSize = fs(if (compact) 12 else 14), fontFamily = Body, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(dp(8)))
            }
            Text("${money(total)} ج.م", color = Pal.ink, fontSize = fs(fT), fontWeight = FontWeight.Bold, fontFamily = Head)
        }
    }
}

/** سطر في الفاتورة: الاسم، الكمية × السعر مقروءة، الإجمالي، و − الكمية + والشيل — كله في سطر واحد */
@Composable
fun SaleLineRow(
    line: SaleLine,
    scale: Float,
    selected: Boolean,
    onSelect: () -> Unit,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    onDelete: () -> Unit,
    nameSuffix: String = "",
    qtyText: String,
    unitWord: String,
    modsText: String = "",
    onDiscount: (() -> Unit)? = null,  // خصم على السطر نفسه — بيظهر لما السطر يتحدد
    offerShare: Double = 0.0           // نصيب السطر من خصم العرض (بالجنيه) — بيتعرض «قبل/بعد» على السطر
) {
    val shownTotal = Math.round((line.total - offerShare).coerceAtLeast(0.0) * 100.0) / 100.0
    // سطر الخلطة اسمه طويل («خلطة بطاطس فحص + عسل فحص (70/30)») وكان بيتقص في السلة —
    // الكاشير محتاج يعرف هو بيبيع إيه: اسم مختصر + النسبة، وتفصيل المكوّنين في سطر تحته
    val mixTxt = line.mix?.takeIf { it.isNotEmpty() }?.let { ps -> ps.joinToString(" + ") { it.name.substringBefore(' ') + " " + fmtQ(it.qty, it.scale) } + " " + ps.first().unitWord } ?: ""
    val mixRatio = if (mixTxt.isNotEmpty()) Regex("\\((\\d+/\\d+)\\)").find(line.name)?.groupValues?.get(1) ?: "" else ""
    val dispName = if (mixTxt.isNotEmpty()) "خلطة" + (if (mixRatio.isNotEmpty()) " (" + mixRatio + ")" else "") else line.name
    val rowShape = RoundedCornerShape(dp(12))
    Row(
        Modifier.fillMaxWidth()
            .clip(rowShape)
            .background(if (selected) Pal.tealSoft else androidx.compose.ui.graphics.Color.Transparent)
            .clickable { onSelect() }
            .padding(horizontal = dp(8), vertical = dp(4)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                dispName + nameSuffix, color = Pal.ink, fontSize = fs(18),
                fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (mixTxt.isNotEmpty()) Text(mixTxt, color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.specText.isNotBlank()) Text(line.specText, color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (modsText.isNotEmpty()) Text(modsText, color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // سطر السعر × الكمية للأصناف اللي بتتجزأ بس (كيلو/لتر/متر) — القطعة بتظهر بإجماليها بس
            // سطر الخلطة مستثنى: الكمية والسعر ظاهرين في سطر السلة نفسه، والسطر ده كان بيتقص «...»
            if (line.scale > 1 && mixTxt.isEmpty()) {
                Text(
                    "$qtyText × ${money(line.price)} / ${unitWord}" + (if (line.mods.any { it.price > 0 }) " + إضافات" else ""),
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            } else if (line.mods.any { it.price > 0 }) {
                Text("+ إضافات", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (line.discount > 0.004) Text("خصم ${money(line.discount)} ج.م", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
            // K11: «قبل/بعد» على السطر — السعر قبل العرض مشطوب جنب اللي اتحاسب بيه
            if (line.priceBefore > line.price + 0.004) Text(
                "قبل ${money(line.priceBefore)} ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough, maxLines = 1
            )
        }
        Spacer(Modifier.width(dp(6)))
        Column(horizontalAlignment = Alignment.End) {
            if (offerShare > 0.004) Text(
                "قبل ${money(line.total)}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough, maxLines = 1
            )
            Text(
                money(shownTotal), color = Pal.ink, fontSize = fs(24),
                fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1
            )
        }
        Spacer(Modifier.width(dp(8)))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(5))) {
            if (selected && onDiscount != null) {
                Box(
                    Modifier.height(dp(38)).clip(RoundedCornerShape(dp(10))).background(Pal.amberSoft)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.amber), RoundedCornerShape(dp(10)))
                        .clickable { onDiscount() }.padding(horizontal = dp(10)),
                    contentAlignment = Alignment.Center
                ) { Text("خصم", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
            }
            RoundStep("+", onPlus)
            // الكمية بين + و− : الكاشير لازم يشوفها، مش يستنتجها من الإجمالي
            Text(qtyText, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body,
                maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = dp(30)))
            RoundStep("−", onMinus)
            Box(
                Modifier.size(dp(38)).clip(RoundedCornerShape(dp(10))).background(Pal.redSoft)
                    .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(10)))
                    .clickable { onDelete() },
                contentAlignment = Alignment.Center
            ) { Text("✕", color = Pal.red, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
        }
    }
}

@Composable
private fun RoundStep(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(dp(38)).clip(RoundedCornerShape(dp(10))).background(Pal.chipBg)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(10)))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = Pal.ink, fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Body) }
}

/** كل الاختصارات في مكان واحد — يتفتح من شاشة البيع */
@Composable
fun ShortcutsDialog(onDismiss: () -> Unit) {
    val rows = listOf(
        "F1" to "شاشة الاختصارات دي",
        "Ctrl+F" to "يروح لخانة البحث والباركود",
        "F2" to "دفع",
        "F3" to "تعليق الفاتورة",
        "F4" to "الخصم على الفاتورة",
        "F8" to "مسح الفاتورة",
        "F9" to "استعلام عن سعر صنف (من أي شاشة)",
        "Shift+F9" to "استعلام عن حساب عميل",
        "Enter" to "في خانة البحث: يضيف أول نتيجة",
        "↑ ↓" to "ينقل بين سطور الفاتورة (بعد ما تختار سطر)",
        "+  −" to "يزوّد أو يقلل كمية السطر المختار",
        "Delete" to "يشيل السطر المختار",
        "Esc" to "يقفل النافذة المفتوحة، أو يرجّعك من البحث"
    )
    WideAlertDialog(
        width = 668,
        maxHeight = 720,
        onDismissRequest = onDismiss,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onDismiss) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("اختصارات الكيبورد", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(620))) {
                Text("الاختصارات دي شغالة في شاشة البيع. لو بتكتب في خانة بحث، الحروف بتروح للكتابة والـ F والـ Esc بس اللي بيشتغل.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2)
                Spacer(Modifier.height(dp(6)))
                rows.forEach { (k, d) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(1)), verticalAlignment = Alignment.CenterVertically) {
                        // عرض أدنى مش عرض ثابت: «Shift+F9» أطول من غيره، والخانة بتوسع على قد الكلمة عشان ماتتقصش ولا تتكسر على سطرين
                        Box(Modifier.widthIn(min = dp(96)).clip(RoundedCornerShape(dp(9))).background(Pal.chipBg).padding(horizontal = dp(9), vertical = dp(5)), contentAlignment = Alignment.Center) {
                            Text(k, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, softWrap = false)
                        }
                        Spacer(Modifier.width(dp(12)))
                        Text(d, color = Pal.ink, fontSize = fs(15), fontFamily = Body, maxLines = 1, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    )
}

/** شريط المجموعة في شاشة البيع: المختار بيتقص كرفه زي الكروت */
@Composable
fun SaleChip(text: String, selected: Boolean, onClick: () -> Unit, wide: Boolean = false, nav: Boolean = false) {
    val shape = when {
        nav -> RoundedCornerShape(dp(24))
        selected -> cutShape(dp(14), dp(13), CutAt.BottomLeft)
        else -> RoundedCornerShape(dp(13))
    }
    Row(
        (if (wide) Modifier.fillMaxWidth().height(dp(38)) else Modifier).clip(shape)
            .background(if (nav) Pal.white else if (selected) Pal.accent else Pal.chipBg)
            .border(androidx.compose.foundation.BorderStroke(dp(if (nav) 2f else if (selected) 0f else 1.5f), if (nav) Pal.ink2 else Pal.hair), shape)
            .clickable { onClick() }
            .padding(horizontal = if (wide) dp(4) else dp(18), vertical = if (wide) dp(0) else dp(13)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text, color = if (nav) Pal.ink2 else if (selected) Pal.onAccent else Pal.ink, fontSize = fs(if (nav) 15 else if (wide) 15 else 17),
            fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = if (wide) 2 else 1,
            softWrap = wide, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = fs(17),
            modifier = if (wide) Modifier.fillMaxWidth() else Modifier
        )
    }
}

/** اسم عرض قصير للقسم: كلمتين بالكتير وبنسيب آخر كلمة لو بادئة بـ«و».
 *  ده بيمنع أي قطع نص في الشريحة — واسم القسم المحفوظ في البيانات مايتلمسش. */
fun shortGroup(name: String): String {
    val words = name.trim().split(" ").filter { it.isNotBlank() }
    if (words.size <= 1) return name.trim()
    val kept = words.take(2).filterIndexed { i, w -> !(i > 0 && w.startsWith("و") && w.length <= 12) }
    return if (kept.isEmpty()) words.first() else kept.joinToString(" ")
}

/** «١ ك» و«٥٠٠ جم» تفضل كلمة واحدة: مسافة غير قابلة للكسر بين الرقم والوحدة، عشان الاسم مايتقسمش في نص الوحدة */
private val UNIT_PAIR = Regex("([0-9\u0660-\u0669])\\s+(كجم|كيلو|جرام|جم|لتر|مل|ل|ك|سم|مم|م)(?=\\s|$)")
fun nbName(s: String): String = s.replace(UNIT_PAIR) { m -> m.groupValues[1] + "\u00A0" + m.groupValues[2] }

/** زرار بأمر مكتوب عليه اختصار الكيبورد */
@Composable
fun KeyBtn(text: String, key: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, height: Int = 56, danger: Boolean = false) {
    val shape = RoundedCornerShape(dp(13))
    val col = if (!enabled) Pal.ink2 else if (danger) Pal.red else Pal.ink
    Row(
        modifier.height(dp(height)).clip(shape)
            .background(if (danger && enabled) Pal.redSoft else Pal.chipBg)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), if (!enabled) Pal.hair else if (danger) Pal.red else Pal.hair), shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = dp(12)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(text, color = col, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        // الشيب بيظهر بس لما يكون فيه مساحة للكلمة كاملة — الكلمة أهم من الشيب
        if (key.isNotBlank()) {
            Spacer(Modifier.width(dp(6)))
            KeyHint(key)
        }
    }
}
