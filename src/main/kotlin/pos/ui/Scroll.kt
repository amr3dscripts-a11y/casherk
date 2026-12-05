package pos.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Wide, always-visible side scrollbar (drag with mouse or touch), on the right edge.
@Composable
private fun wideStyle() = LocalScrollbarStyle.current.copy(
    thickness = 18.dp,
    minimalHeight = 70.dp,
    shape = RoundedCornerShape(9.dp),
    unhoverColor = Color(0xFF8FA39A),
    hoverColor = Color(0xFF3F6B5C)
)

@Composable
fun ScrollCol(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    tail: androidx.compose.ui.unit.Dp = 28.dp,   // مسافة تحت المحتوى؛ صفر جوه النوافذ اللي تحت المحتوى زراير
    content: @Composable ColumnScope.() -> Unit
) {
    val st = rememberScrollState()
    Box(modifier) {
        Column(Modifier.fillMaxWidth().padding(start = 26.dp).verticalScroll(st), verticalArrangement = verticalArrangement, content = { content(); if (tail > 0.dp) Spacer(Modifier.height(tail)) })
        if (st.maxValue > 0) {
            Box(Modifier.matchParentSize()) {
                VerticalScrollbar(rememberScrollbarAdapter(st), Modifier.align(Alignment.CenterStart).fillMaxHeight().background(Color(0x1A000000), RoundedCornerShape(9.dp)), style = wideStyle())
            }
        }
    }
}

@Composable
fun LazyCol(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit
) {
    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(start = 26.dp), state = state, verticalArrangement = verticalArrangement, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp), content = content)
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterStart).fillMaxHeight().background(Color(0x1A000000), RoundedCornerShape(9.dp)), style = wideStyle())
    }
}
