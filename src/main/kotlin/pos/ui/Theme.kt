package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** الوضع الداكن/الفاتح: القيمة بتتغير فكل الشاشات بتتحدّث لوحدها */
object ThemeState {
    var dark by mutableStateOf(false)
}

object Pal {
    private fun c(light: Long, dark: Long) = Color(if (ThemeState.dark) dark else light)
    // لوحة ألوان الأندرويد: خلفية #121417 وبرتقالي #F07B26 في الداكن، وكريمي #F6F3EF وبرتقالي #B44300 في الفاتح
    val ink get() = c(0xFF1B1B1F, 0xFFEDEEF2)
    val ink2 get() = c(0xFF5A5A63, 0xFFB0B5BF)
    val white get() = c(0xFFFFFFFF, 0xFF1B1E22)      // سطح الكروت والحقول
    val sand get() = c(0xFFF6F3EF, 0xFF121417)       // خلفية الشاشة
    val hair get() = c(0xFFD3CBC1, 0xFF3A4048)
    val fieldLine get() = c(0xFF7A6F64, 0xFF8A93A0)   // حدود الخانات: واضحة
    val header get() = c(0xFFFFFFFF, 0xFF222529)
    val chipBg get() = c(0xFFF0EAE3, 0xFF24282D)
    val accent get() = c(0xFFB44300, 0xFFF07B26)
    val accentDeep get() = c(0xFF8A3300, 0xFFC4510A)
    val onPrimary get() = c(0xFFFFFFFF, 0xFF2A1200)
    val teal get() = c(0xFFB44300, 0xFFF07B26)
    val tealDeep get() = c(0xFF8A3300, 0xFFFFDCC2)   // للنص والحدود
    val tealSoft get() = c(0xFFFFE8D6, 0xFF3A2412)
    val red get() = c(0xFFD41F2D, 0xFFF87171)
    val redSoft get() = c(0xFFFCE9EA, 0xFF4D2427)
    val amber get() = c(0xFF8F5A05, 0xFFF59E0B)
    val amberSoft get() = c(0xFFFBF0DC, 0xFF4A3A18)
    val green get() = c(0xFF1E8A66, 0xFF2FBF8F)
    val onInk get() = c(0xFFFFFFFF, 0xFF121417)      // نص فوق زر لونه ink
    // ثابتة في الوضعين
    val tealBtn get() = c(0xFFB44300, 0xFFC4510A)
    val amberBtn = Color(0xFF9A6208)
    val onAccent = Color(0xFFFFFFFF)
    val sidebar get() = header
    val sidebarSoft get() = chipBg
    val sidebarText get() = ink2
}

private fun loadFont(path: String, weight: FontWeight) = try {
    Font(path, weight)
} catch (t: Throwable) { null }

val Body: FontFamily = run {
    val list = listOfNotNull(
        loadFont("/fonts/NotoSansArabic-Regular.ttf", FontWeight.Normal),
        loadFont("/fonts/NotoSansArabic-Bold.ttf", FontWeight.Bold)
    )
    if (list.isEmpty()) FontFamily.Default else FontFamily(list)
}

val Head: FontFamily = run {
    val list = listOfNotNull(
        loadFont("/fonts/NotoKufiArabic-Bold.ttf", FontWeight.Bold),
        loadFont("/fonts/NotoSansArabic-Bold.ttf", FontWeight.Normal)
    )
    if (list.isEmpty()) FontFamily.Default else FontFamily(list)
}

val LocalScale = compositionLocalOf { 1f }

@Composable
fun fs(base: Int): TextUnit = (base * LocalScale.current).sp

@Composable
fun dp(base: Int): Dp = (base * LocalScale.current).dp

@Composable
fun dp(base: Float): Dp = (base * LocalScale.current).dp

private fun scheme() = (if (ThemeState.dark) androidx.compose.material3.darkColorScheme(
    primary = Pal.ink,
    onPrimary = Pal.onInk,
    secondary = Pal.tealBtn,
    onSecondary = Pal.white,
    background = Pal.sand,
    onBackground = Pal.ink,
    surface = Pal.white,
    onSurface = Pal.ink,
    surfaceVariant = Pal.sand,
    onSurfaceVariant = Pal.ink2,
    outline = Pal.hair,
    error = Pal.red
) else lightColorScheme(
    primary = Pal.ink, onPrimary = Pal.white, secondary = Pal.tealBtn, onSecondary = Pal.white,
    background = Pal.sand, onBackground = Pal.ink, surface = Pal.white, onSurface = Pal.ink,
    surfaceVariant = Pal.sand, onSurfaceVariant = Pal.ink2, outline = Pal.hair, error = Pal.red
))

@Composable
fun AppTheme(scale: Float, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme(), typography = Typography()) {
        // أي نص مش محدد ليه لون بياخد لون الثيم — عشان مايطلعش أسود على خلفية غامقة
        CompositionLocalProvider(
            LocalContentColor provides Pal.ink,
            LocalTextStyle provides LocalTextStyle.current.copy(color = Pal.ink)
        ) { content() }
    }
}

// ---------------- مكوّنات مشتركة ----------------

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    color: Color = Pal.white,
    border: Color = Pal.hair,
    radius: Int = 20,
    pad: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(dp(radius)))
            .background(color)
            .border(BorderStroke(dp(1.5f), border), RoundedCornerShape(dp(radius)))
            .padding(dp(pad)),
        content = content
    )
}

@Composable
fun PrimaryBtn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Pal.accent,
    textColor: Color = Pal.onPrimary,
    height: Int = 62,
    enabled: Boolean = true
) {
    val brush = if (enabled && color == Pal.accent) androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.accent, Pal.accentDeep)) else androidx.compose.ui.graphics.SolidColor(if (enabled) color else Pal.hair)
    Tip(text, modifier.height(dp(height))) { Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(dp(14)))
            .background(brush)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) textColor else Pal.ink2,
            fontSize = fs(21),
            fontWeight = FontWeight.Bold,
            fontFamily = Body,
            textAlign = TextAlign.Center
        )
    } }
}

@Composable
fun GhostBtn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Int = 62,
    tint: Color = Pal.ink,
    enabled: Boolean = true
) {
    Tip(text, modifier.height(dp(height))) { Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) tint else Pal.ink2, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
    } }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, badge: String = "", stretch: Boolean = false) {
    Tip(text, modifier) { Row(
        (if (stretch) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(dp(14)))
            .background(if (selected) Pal.tealSoft else Pal.chipBg)
            .border(BorderStroke(dp(2f), if (selected) Pal.teal else Pal.hair), RoundedCornerShape(dp(14)))
            .clickable { onClick() }
            .padding(horizontal = dp(18), vertical = dp(15)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dp(8))
    ) {
        Text(text, color = if (selected) Pal.tealDeep else Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold,
            fontFamily = Body, maxLines = 2, softWrap = true,
            // نص طويل في شيب محصور كان بيبان منه آخره بس («ذهب ومجوهرات» كانت بتظهر «رات»)،
            // وبعد كده بقى يتقص لـ«...» لما الشيب يبقى جنبه شيب تاني. القاعدة: الخيار يبان بنصه
            // الكامل على أصغر مقاس، فالشيب بيكسر سطرين قبل ما يفكر يقص.
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (badge.isNotEmpty()) {
            Text(badge, color = if (selected) Pal.tealDeep else Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
    } }
}

/**
 * صف أزرار مصدر الدفع: شبكة عمودين بعرض متساوي.
 * الشيبس في سطر واحد كانت بتطلع بره إطار المودال (أو تنزل سطر وتتقص)، فالطريقة دي مضمونة مع أي عدد طرق دفع.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PayMethodsRow(
    store: pos.data.Store,
    selected: String,
    onPick: (String) -> Unit,
    cashLabel: String = "الدرج (كاش)",
    extra: List<Pair<String, String>> = emptyList(),
    columns: Int = 2,
    modifier: Modifier = Modifier
) {
    val opts = buildList {
        add(pos.data.Pay.CASH to cashLabel)
        // الشيك بييجي من صاحب الشاشة في extra بعد فحص صلاحية الكاشير — مايتكررش هنا
        store.enabledMethods().filterNot { pos.data.Pay.isCash(it) || it == pos.data.Pay.CHEQUE }.forEach { add(it to pos.data.Pay.label(it)) }
        addAll(extra)
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        val cols = columns.coerceAtLeast(1)
        opts.chunked(cols).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                pair.forEach { (k, label) -> Chip(label, selected == k, { onPick(k) }, Modifier.weight(1f), stretch = true) }
                repeat(cols - pair.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** كارت اختيار كبير: عنوان واضح، شرح صغير تحته، وتكة وحدود تقيلة لما يكون مختار */
@Composable
fun ChoiceCard(label: String, hint: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(dp(14)))
            .background(if (selected) Pal.tealSoft else Pal.chipBg)
            .border(BorderStroke(dp(2f), if (selected) Pal.teal else Pal.hair), RoundedCornerShape(dp(14)))
            .clickable { onClick() }
            .padding(horizontal = dp(18), vertical = dp(16)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dp(10))
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (selected) Pal.tealDeep else Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
            if (hint.isNotBlank()) {
                Spacer(Modifier.height(dp(3)))
                Text(hint, color = if (selected) Pal.tealDeep else Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1, softWrap = false)
            }
        }
        if (selected) Text("✓", color = Pal.tealDeep, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

/** عدّاد الديالوجات المفتوحة: النافذة الرئيسية بترسم ستارة تعتيم واحدة لما يكون فيه ديالوج مفتوح،
 *  والكارت بيفضل في نافذته فوقها. كده شريط التجربة وكل الشاشة تحت الستارة، والكارت فوقها. */
object DialogLayer {
    var depth by mutableStateOf(0)
}

/** إطار النوافذ: طبقة فوق الشاشة بعرض المحتوى (بحد أقصى عرض الشاشة) وطول المحتوى (بحد أقصى طول الشاشة) */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun AutoDialog(
    onDismissRequest: () -> Unit,
    width: Int,
    maxHeight: Int,
    body: @Composable (Dp) -> Unit
) {
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val winPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val maxW = with(dens) { winPx.width.toDp() } - dp(24)
    // هامش واضح فوق وتحت: على شاشة كبيرة الكارت مايلزقش في حرف الشاشة، والحقل اللي فوق مايبانش مقطوع
    val maxH = with(dens) { winPx.height.toDp() } - dp(80)
    val w = minOf(dp(width), maxW)
    // عمق النافذة دي وقت ما اتفتحت. أي نافذة بتفتح بعدها بتبقى فوقها، والنافذة اللي بقت تحت بتتشال من الرسم
    // (مكانها في الشجرة بيفضل زي ما هو فمفيش حقل بيضيع قيمته) — عشان مفيش عنصر من اللي تحت يبان فوق اللي فوق.
    val myDepth = androidx.compose.runtime.remember { DialogLayer.depth + 1 }
    val onTop = DialogLayer.depth <= myDepth
    androidx.compose.runtime.DisposableEffect(Unit) {
        DialogLayer.depth += 1
        // النافذة وهي بتتشال: لو لوحة الأرقام كانت مفتوحة على حقل جواها، الحقل ده بيختفي معاها.
        // من غير التصفير ده اللوحة بتفضل شغالة على حقل ميت وبتترسم فوق النافذة اللي بعدها (شوفناها فوق تقرير الاسترجاع).
        onDispose {
            DialogLayer.depth = (DialogLayer.depth - 1).coerceAtLeast(0)
            if (Kb.active != null) Kb.active = null
        }
    }
    androidx.compose.ui.window.Popup(
        alignment = Alignment.Center,
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true, dismissOnClickOutside = true)
    ) {
        val winW = with(dens) { winPx.width.toDp() }
        val winH = with(dens) { winPx.height.toDp() }
        // لوحة الأرقام بتترسم جوه الكارت نفسه: ضغطة على رقم مابتقفلش النافذة ومابتعديش للشاشة اللي وراها.
        // وضغطة بره الكارت وهي فاتحة بتقفل اللوحة بس — النافذة تفضل مفتوحة.
        val kbOpen = Kb.active != null
        // الستارة نفسها بترسم في النافذة الرئيسية (DialogLayer) عشان تغطي شريط التجربة كمان؛
        // هنا بس مساحة شفافة بتستقبل الضغط بره الكارت.
        Box(
            Modifier.width(winW).height(winH).pointerInput(kbOpen) {
                detectTapGestures { outsideCardTap(kbOpen, { Kb.active = null }, onDismissRequest) }
            },
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalKbInline provides true) {
                Column(Modifier.widthIn(max = maxW).heightIn(max = maxH).alpha(if (onTop) 1f else 0f)) {
                    // اللوحة فاتحة = المحتوى بياخد اللي فاضل بعد اللوحة، عشان مفاتيحها كلها تفضل جوه الكارت
                    val k = Kb.active
                    Box(Modifier.weight(1f, fill = k != null).pointerInput(Unit) { detectTapGestures { } }) { body(w) }
                    if (k != null) {
                        Spacer(Modifier.height(dp(8)))
                        KeyboardInlineHost(k)
                    }
                }
            }
        }
    }
}

/** نافذة واسعة: بتاخد عرض المحتوى اللي محتاجاه بدل ما تتزنق في عرض ثابت */
@Composable
fun BigDialog(
    onDismiss: () -> Unit,
    title: String,
    width: Int = 900,
    maxHeight: Int = 560,
    confirmLabel: String = "حفظ",
    onConfirm: (() -> Unit)? = null,
    dismissLabel: String = "إلغاء",
    content: @Composable () -> Unit
) {
    AutoDialog(onDismissRequest = onDismiss, width = width, maxHeight = maxHeight + 170) { w ->
        CompositionLocalProvider(LocalContentColor provides Pal.ink, LocalTextStyle provides LocalTextStyle.current.copy(color = Pal.ink)) {
            Box(Modifier.clip(RoundedCornerShape(dp(20))).background(Pal.white).padding(dp(22))) {
                Column(Modifier.width(w)) {
                    Text(title, color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(14)))
                    Box(Modifier.weight(1f, fill = false)) { ScrollCol(Modifier.fillMaxWidth(), keys = true) { content() } }
                    Spacer(Modifier.height(dp(12)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        if (onConfirm != null) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(dp(14))).background(Pal.tealBtn).clickable { onConfirm() }.padding(vertical = dp(15)), contentAlignment = Alignment.Center) {
                                Text(confirmLabel, color = Pal.onAccent, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(dp(14))).background(Pal.chipBg).border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14))).clickable { onDismiss() }.padding(vertical = dp(15)), contentAlignment = Alignment.Center) {
                            Text(dismissLabel, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NumBadge(n: Int, modifier: Modifier = Modifier) {
    if (n <= 0) return
    Box(
        modifier.clip(RoundedCornerShape(dp(50))).background(Pal.red)
            .padding(horizontal = dp(7), vertical = dp(2)),
        contentAlignment = Alignment.Center
    ) {
        Text(if (n > 99) "99+" else n.toString(), color = Pal.white, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

@Composable
fun Pill(text: String, color: Color, bg: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(dp(10)))
            .background(bg)
            .padding(horizontal = dp(12), vertical = dp(7))
    ) {
        Text(text, color = color, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

/**
 * خانات الكتابة اللي عليها فوكس دلوقتي. شاشة البيع بتسحب الفوكس لخانة الباركود كل ٤٠٠ مللي عشان السكانر
 * يكتب فيها على طول — بس لو فيه خانة كتابة تانية شايلة الفوكس (نافذة فيها حقل مثلًا) السحب بيلغي الكتابة.
 * العدد بيتحدث من BigField نفسه، فكل الحقول مشمولة مرة واحدة بدل ما نعدّد النوافذ نافذة نافذة.
 */
object FieldFocus {
    private val holders = androidx.compose.runtime.mutableStateListOf<Any>()
    val any: Boolean get() = holders.isNotEmpty()
    fun set(id: Any, on: Boolean) {
        if (on) { if (!holders.contains(id)) holders.add(id) } else holders.remove(id)
    }
}

@Composable
fun BigField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Int = 58,
    keyboardNumbers: Boolean = false,
    onEnter: (() -> Unit)? = null,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    password: Boolean = false,
    textSize: Int = 20,
    leading: (@Composable () -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape? = null,
    onFocus: ((Boolean) -> Unit)? = null,
    kbIcon: Boolean = true,
    kbOnPress: Boolean = false,
    phSize: Int = 0
) {
    val kbId = remember { Any() }
    val curValue by rememberUpdatedState(value)
    val curChange by rememberUpdatedState(onValueChange)
    val curEnter by rememberUpdatedState(onEnter)
    val target = remember { KbTarget(kbId, placeholder, keyboardNumbers, password, { curValue }, { curChange(it) }, { curEnter?.invoke() }) }
    var showPwd by remember { mutableStateOf(false) }
    // كل حقل بيقدر ياخد الفوكس بنفسه لما تدوس عليه — قبل كده كان فيه حالات الدوسة مش بتنقل الفوكس
    // (خصوصًا خانة الكود في تسجيل الدخول) فالكتابة تروح لحقل تاني أو تضيع خالص
    val ownFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.DisposableEffect(kbId) { onDispose {
        FieldFocus.set(kbId, false)
        // الحقل اختفى من الشاشة (نافذة اتقفلت أو تاب اتغيّر): لوحة الأرقام بتاعته تتقفل معاه،
        // وإلا تفضل مفتوحة على حقل مش موجود وتترسم فوق اللي بعده
        if (Kb.active?.id == kbId) Kb.active = null
    } }
    val focusTarget = focusRequester ?: ownFocus
    if (Kb.enabled && Kb.active?.id == kbId) KeyboardHost(target)
    val fieldShape = shape ?: RoundedCornerShape(dp(14))
    Box(
        modifier
            .height(dp(height))
            .clip(fieldShape)
            .background(Pal.white)
            .border(BorderStroke(dp(2f), Pal.fieldLine), fieldShape)
            // الدوسة في أي حتة في الحقل (الحواف أو المسافة الفاضية حوالين الكتابة) بتنقل الفوكس للحقل،
            // مش بس الدوسة على النص نفسه — كانت خانة الكود في تسجيل الدخول بتسيب الفوكس على خانة الاسم
            .pointerInput(Unit) { awaitPointerEventScope { while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press) {
                    Kb.lastFieldPress = System.nanoTime()
                    if (Kb.enabled && (kbOnPress || Kb.active != null)) Kb.active = target
                    runCatching { focusTarget.requestFocus() }
                }
            } } }
            .padding(horizontal = dp(16)),
        contentAlignment = Alignment.CenterStart
    ) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(dp(12))) }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (password && !showPwd) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = TextStyle(
                color = Pal.ink,
                fontSize = fs(textSize),
                fontFamily = if (keyboardNumbers) Head else Body,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.weight(1f)
                .focusRequester(focusTarget)
                .onFocusChanged { st -> FieldFocus.set(kbId, st.isFocused); onFocus?.invoke(st.isFocused) }
                .then(if (onEnter != null) Modifier.onPreviewKeyEvent { e ->
                    if (e.key == androidx.compose.ui.input.key.Key.Enter || e.key == androidx.compose.ui.input.key.Key.NumPadEnter) {
                        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) onEnter()
                        true
                    } else false
                } else Modifier),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    // النص الإرشادي بيتصغّر لحد ما يدخل كامل — ممنوع يتقص بنقط (قاعدة الوالد: مفيش نص بيتقص)
                    androidx.compose.foundation.layout.BoxWithConstraints {
                        val meas0 = androidx.compose.ui.text.rememberTextMeasurer()
                        val dens0 = androidx.compose.ui.platform.LocalDensity.current
                        val wpx = with(dens0) { maxWidth.toPx() }
                        val start = if (phSize > 0) phSize else if (textSize > 20) 20 else 19
                        var sz = start
                        while (sz > 11 && wpx > 0) {
                            val r0 = meas0.measure(placeholder, androidx.compose.ui.text.TextStyle(fontFamily = Body, fontSize = fs(sz)), maxLines = 1)
                            if (r0.size.width <= wpx) break
                            sz--
                        }
                        Text(placeholder, color = Pal.ink2, fontSize = fs(sz), fontFamily = Body, maxLines = 1, softWrap = false)
                    }
                }
                inner()
            }
        )
        if (password) {
            Text(if (showPwd) "إخفاء" else "إظهار", color = Pal.tealDeep, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body,
                modifier = Modifier.clip(RoundedCornerShape(dp(8))).clickable { showPwd = !showPwd }.padding(horizontal = dp(8), vertical = dp(6)))
        }
        if (Kb.enabled && kbIcon) {
            val on = Kb.active?.id == kbId
            Box(
                Modifier.padding(start = dp(8)).size(dp(40)).clip(RoundedCornerShape(dp(9)))
                    .background(if (on) Pal.tealBtn else Pal.sand)
                    .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(9)))
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) {
                        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press) Kb.lastFieldPress = System.nanoTime()
                    } } }
                    .clickable { Kb.active = if (on) null else target },
                contentAlignment = Alignment.Center
            ) { Text("⌨", color = if (on) Pal.onAccent else Pal.ink, fontSize = fs(22)) }
        }
      }
    }
}

@Composable
fun HLine(color: Color = Pal.hair) {
    Box(Modifier.fillMaxWidth().height(dp(1)).background(color))
}

/**
 * كارت رقم: الليبل **مايتكسرش جوه الكلمة** — سطر واحد بيتقص بنقط لو المساحة ضيقة
 * (كان بينكسر على ٤ سطور والحروف متفرقة في كارت «إجمالي الفروقات» على ٩٠٠×٦٠٠)،
 * والدوس على الكارت بيفتح الليبل كامل مع الرقم.
 */
@Composable
fun StatCard(label: String, value: String, hint: String = "", modifier: Modifier = Modifier, accent: Color = Pal.ink) {
    var full by remember { mutableStateOf(false) }
    CardBox(modifier.clickable { full = true }, pad = 7, radius = 14) {
        // كارت ضيق (زي ٣ كروت على ٩٠٠): الليبل فوق والرقم تحته. جنب بعض كان الليبل بيتزنق
        // في كسر جوّه الكلمة نفسها. كارت واسع: الرقم جنب الليبل زي ما هو.
        BoxWithConstraints {
            if (maxWidth < dp(360)) {
                Column {
                    Text(label, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(value, color = accent, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(value, color = accent, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                }
            }
        }
        if (hint.isNotEmpty()) Text(hint, color = Pal.ink2, fontSize = fs(18), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (full) WideAlertDialog(
        onDismissRequest = { full = false }, width = 520,
        dismissButton = { TextButton(onClick = { full = false }) { Text("تمام", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text(label, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text(value + (if (hint.isNotBlank()) "\n" + hint else ""), fontSize = fs(19), fontFamily = Body, color = Pal.ink2) }
    )
}

/** بديل AlertDialog بعرض محتواه: نفس أزرار التأكيد والإلغاء، بس المودال بيوسّع بدل ما يزنق المحتوى */
@Composable
fun WideAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit = {},
    dismissButton: @Composable () -> Unit = {},
    title: @Composable () -> Unit = {},
    text: @Composable () -> Unit = {},
    width: Int = 760,
    maxHeight: Int = 560,
    containerColor: androidx.compose.ui.graphics.Color = Pal.white,
    titleContentColor: androidx.compose.ui.graphics.Color = Pal.ink,
    textContentColor: androidx.compose.ui.graphics.Color = Pal.ink
) {
    AutoDialog(onDismissRequest = onDismissRequest, width = width, maxHeight = maxHeight + 150) { w ->
        CompositionLocalProvider(LocalContentColor provides Pal.ink, LocalTextStyle provides LocalTextStyle.current.copy(color = Pal.ink)) {
            Box(Modifier.clip(RoundedCornerShape(dp(20))).background(Pal.white).padding(start = dp(18), end = dp(18), top = dp(18), bottom = dp(22))) {
                Column(Modifier.width(w)) {
                    title()
                    Spacer(Modifier.height(dp(10)))
                    // مساحة السكرول بتاخد اللي فاضل بعد العنوان والزراير بس — عشان مفيش حاجة تتقطع في أي طول شاشة أو أكبر خط
                    Box(Modifier.weight(1f, fill = false)) { ScrollColFade(Modifier.fillMaxWidth(), tail = 34.dp, keys = true, edgeFade = true) { text() } }
                    Spacer(Modifier.height(dp(14)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        dismissButton()
                        Spacer(Modifier.weight(1f))
                        confirmButton()
                    }
                }
            }
        }
    }
}
