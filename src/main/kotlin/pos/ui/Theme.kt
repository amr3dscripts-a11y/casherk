package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** الوضع الداكن/الفاتح: القيمة بتتغير فكل الشاشات بتتحدّث لوحدها */
object ThemeState {
    var dark by mutableStateOf(false)
    var type by mutableStateOf("general")   // نوع النشاط: بيغيّر لون التمييز بس (هادي، ومقروء في الوضعين)
}

object Pal {
    private fun c(light: Long, dark: Long) = Color(if (ThemeState.dark) dark else light)
    val ink get() = c(0xFF251F21, 0xFFF4F0EE)
    val ink2 get() = c(0xFF453F43, 0xFFC4BBBF)
    val white get() = c(0xFFFFFFFF, 0xFF2A2427)      // سطح الكروت والحقول
    val sand get() = c(0xFFECE3DC, 0xFF1A1618)       // خلفية الشاشة
    val hair get() = c(0xFFC9BFB8, 0xFF5B5157)
    val teal get() = when (ThemeState.type) { "super" -> Color(0xFF77A97F); "mobile" -> Color(0xFF76A0C6); "wholesale" -> Color(0xFFB59868); else -> Color(0xFF73A89A) }
    val tealDeep get() = when (ThemeState.type) {   // للنص والحدود
        "super" -> c(0xFF2F6B3A, 0xFF8FD69B); "mobile" -> c(0xFF2F5F8F, 0xFF8DBDF0); "wholesale" -> c(0xFF7A5A2E, 0xFFE0BC85); else -> c(0xFF3E6B60, 0xFF84D4BF) }
    val tealSoft get() = when (ThemeState.type) {
        "super" -> c(0xFFE2F0E4, 0xFF1F3F25); "mobile" -> c(0xFFE1ECF6, 0xFF1F3550); "wholesale" -> c(0xFFF2EADD, 0xFF40331F); else -> c(0xFFE3EFEB, 0xFF21403A) }
    val red get() = c(0xFFD41F2D, 0xFFFF7B84)
    val redSoft get() = c(0xFFFCE9EA, 0xFF4D2427)
    val amber get() = c(0xFF8F5A05, 0xFFF2B655)
    val amberSoft get() = c(0xFFFBF0DC, 0xFF4A3A18)
    val onInk get() = c(0xFFFFFFFF, 0xFF1A1618)      // نص فوق زر لونه ink
    // ثابتة في الوضعين
    val tealBtn get() = when (ThemeState.type) { "super" -> Color(0xFF2F6B3A); "mobile" -> Color(0xFF2F5F8F); "wholesale" -> Color(0xFF7A5A2E); else -> Color(0xFF3E6B60) }
    val amberBtn = Color(0xFF9A6208)
    val onAccent = Color(0xFFFFFFFF)
    val sidebar get() = c(0xFF251F21, 0xFF100D0E)
    val sidebarSoft get() = c(0xFF332C2F, 0xFF2A2427)
    val sidebarText = Color(0xFFD9D2D4)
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
        content()
    }
}

// ---------------- مكوّنات مشتركة ----------------

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    color: Color = Pal.white,
    border: Color = Pal.hair,
    radius: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(dp(radius)))
            .background(color)
            .border(BorderStroke(dp(1.5f), border), RoundedCornerShape(dp(radius)))
            .padding(dp(18)),
        content = content
    )
}

@Composable
fun PrimaryBtn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Pal.ink,
    textColor: Color = Pal.onInk,
    height: Int = 62,
    enabled: Boolean = true
) {
    Tip(text, modifier.height(dp(height))) { Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(dp(14)))
            .background(if (enabled) color else Pal.hair)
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
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, badge: String = "") {
    Tip(text, modifier) { Row(
        Modifier
            .clip(RoundedCornerShape(dp(12)))
            .background(if (selected) Pal.tealSoft else Pal.white)
            .border(BorderStroke(dp(1.5f), if (selected) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
            .clickable { onClick() }
            .padding(horizontal = dp(16), vertical = dp(12)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dp(8))
    ) {
        Text(text, color = if (selected) Pal.tealDeep else Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold,
            fontFamily = Body, maxLines = 1, softWrap = false)
        if (badge.isNotEmpty()) {
            Text(badge, color = if (selected) Pal.tealDeep else Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
    } }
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

@Composable
fun BigField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Int = 66,
    keyboardNumbers: Boolean = false,
    onEnter: (() -> Unit)? = null,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    password: Boolean = false
) {
    val kbId = remember { Any() }
    val curValue by rememberUpdatedState(value)
    val curChange by rememberUpdatedState(onValueChange)
    val curEnter by rememberUpdatedState(onEnter)
    val target = remember { KbTarget(kbId, placeholder, keyboardNumbers, password, { curValue }, { curChange(it) }, { curEnter?.invoke() }) }
    if (Kb.enabled && Kb.active?.id == kbId) KeyboardHost(target)
    Box(
        modifier
            .height(dp(height))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .padding(horizontal = dp(16)),
        contentAlignment = Alignment.CenterStart
    ) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = TextStyle(
                color = Pal.ink,
                fontSize = fs(20),
                fontFamily = if (keyboardNumbers) Head else Body,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.weight(1f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (onEnter != null) Modifier.onPreviewKeyEvent { e ->
                    if (e.key == androidx.compose.ui.input.key.Key.Enter || e.key == androidx.compose.ui.input.key.Key.NumPadEnter) {
                        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) onEnter()
                        true
                    } else false
                } else Modifier),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
                }
                inner()
            }
        )
        if (Kb.enabled) {
            val on = Kb.active?.id == kbId
            Box(
                Modifier.padding(start = dp(8)).size(dp(40)).clip(RoundedCornerShape(dp(9)))
                    .background(if (on) Pal.tealBtn else Pal.sand)
                    .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(9)))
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

@Composable
fun StatCard(label: String, value: String, hint: String = "", modifier: Modifier = Modifier, accent: Color = Pal.ink) {
    CardBox(modifier) {
        Text(label, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        Spacer(Modifier.height(dp(6)))
        Text(value, color = accent, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
        if (hint.isNotEmpty()) {
            Spacer(Modifier.height(dp(4)))
            Text(hint, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
    }
}
