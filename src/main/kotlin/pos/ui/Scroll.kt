package pos.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import kotlinx.coroutines.launch

// Wide, always-visible side scrollbar (drag with mouse or touch), on the right edge.
@Composable
private fun wideStyle() = LocalScrollbarStyle.current.copy(
    thickness = 18.dp,
    minimalHeight = 70.dp,
    shape = RoundedCornerShape(9.dp),
    // شريط السكرول بلون البراند (برتقالي): التيل القديم كان بيبان زي حاجة معطلة
    unhoverColor = Pal.accent.copy(alpha = 0.40f),
    hoverColor = Pal.accent
)

@Composable
fun ScrollCol(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    tail: androidx.compose.ui.unit.Dp = 32.dp,   // مسافة تحت المحتوى؛ صفر جوه النوافذ اللي تحت المحتوى زراير
    keys: Boolean = false,                       // أسهم/PageUp/PageDown من الكيبورد للنافذة اللي مالهاش سكرول غيرها
    content: @Composable ColumnScope.() -> Unit
) { ScrollColFade(modifier, verticalArrangement, tail, keys, false, content) }

/** نفس ScrollCol + تلاشي أبيض تحت منطقة السكرول، عشان السطر اللي على الحد مايبانش مقطوع في نصه */
@Composable
fun ScrollColFade(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    tail: androidx.compose.ui.unit.Dp = 32.dp,
    keys: Boolean = false,
    edgeFade: Boolean = false,                   // تلاشي فوق وتحت منطقة السكرول: السطر اللي على الحد مايبانش مقطوع في نصه
    content: @Composable ColumnScope.() -> Unit
) {
    val page = with(androidx.compose.ui.platform.LocalDensity.current) { 400.dp.roundToPx() }
    val st = rememberScrollState()
    // derivedStateOf: إعادة الرسم بتحصل لما الحالة تتغيّر بس (فوق/تحت)، مش مع كل بكسل سكرول
    val showTop = remember(st) { androidx.compose.runtime.derivedStateOf { st.value > 4 } }
    val showBottom = remember(st) { androidx.compose.runtime.derivedStateOf { st.maxValue > 0 && st.value < st.maxValue - 2 } }
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    if (keys) LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    val outer = if (!keys) modifier else modifier.focusRequester(fr).focusable().onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) false else when (e.key) {
            Key.PageDown, Key.DirectionDown -> { scope.launch { st.animateScrollTo((st.value + page).coerceAtMost(st.maxValue)) }; true }
            Key.PageUp, Key.DirectionUp -> { scope.launch { st.animateScrollTo((st.value - page).coerceAtLeast(0)) }; true }
            Key.MoveEnd -> { scope.launch { st.animateScrollTo(st.maxValue) }; true }
            Key.MoveHome -> { scope.launch { st.animateScrollTo(0) }; true }
            else -> false
        }
    }
    // القصّ عند حدود الصندوق: مفيش سطر يطلع فوق الهيدر ولا يرسم برة اللوحة
    BoxWithConstraints(outer.clipToBounds()) {
        Column(Modifier.fillMaxWidth().padding(start = 26.dp).verticalScroll(st), verticalArrangement = verticalArrangement, content = { content(); if (tail > 0.dp) Spacer(Modifier.height(tail)) })
        // الشريط بيترسم بس لما فيه ارتفاع يكفي: أقل من كده Compose بيرمي empty-range
        if (st.maxValue > 0 && maxHeight >= 110.dp) {
            Box(Modifier.matchParentSize()) {
                VerticalScrollbar(rememberScrollbarAdapter(st), Modifier.align(Alignment.CenterStart).fillMaxHeight().background(Color(0x1A000000), RoundedCornerShape(9.dp)), style = wideStyle())
            }
        }
        // المحتوى بيسكرول تحت الحد، فالسطر اللي في النص عند الحد بيتقص نصّين. التلاشي ده بيقول «فيه كمان» بدل ما يبان الكلام مقطوع
        if (edgeFade) {
            if (showTop.value) {
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(22.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Pal.white, Pal.white.copy(alpha = 0.97f), Pal.white.copy(alpha = 0f)))))
            }
            if (showBottom.value) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Pal.white.copy(alpha = 0f), Pal.white.copy(alpha = 0.97f), Pal.white))))
            }
        }
    }
}

@Composable
fun LazyCol(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    padBottom: androidx.compose.ui.unit.Dp = 28.dp,
    content: LazyListScope.() -> Unit
) {
    BoxWithConstraints(modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(start = 26.dp), state = state, verticalArrangement = verticalArrangement, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = padBottom), content = content)
        if (maxHeight >= 110.dp) {
            VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterStart).fillMaxHeight().background(Color(0x1A000000), RoundedCornerShape(9.dp)), style = wideStyle())
        }
    }
}
