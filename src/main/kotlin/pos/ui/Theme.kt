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
import androidx.compose.runtime.compositionLocalOf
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

object Pal {
    val ink = Color(0xFF251F21)
    val ink2 = Color(0xFF6A6266)
    val white = Color(0xFFFFFFFF)
    val sand = Color(0xFFF4EFEC)
    val hair = Color(0xFFEAE9EA)
    val teal = Color(0xFF73A89A)
    val tealDeep = Color(0xFF3E6B60)
    val tealSoft = Color(0xFFE3EFEB)
    val red = Color(0xFFED313E)
    val redSoft = Color(0xFFFCE9EA)
    val amber = Color(0xFFB0720F)
    val amberSoft = Color(0xFFFBF0DC)
    val sidebar = Color(0xFF251F21)
    val sidebarSoft = Color(0xFF332C2F)
    val sidebarText = Color(0xFFCFC7C9)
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

private val scheme = lightColorScheme(
    primary = Pal.ink,
    onPrimary = Pal.white,
    secondary = Pal.tealDeep,
    onSecondary = Pal.white,
    background = Pal.sand,
    onBackground = Pal.ink,
    surface = Pal.white,
    onSurface = Pal.ink,
    surfaceVariant = Pal.sand,
    onSurfaceVariant = Pal.ink2,
    outline = Pal.hair,
    error = Pal.red
)

@Composable
fun AppTheme(scale: Float, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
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
            .border(BorderStroke(dp(1), border), RoundedCornerShape(dp(radius)))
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
    textColor: Color = Pal.white,
    height: Int = 62,
    enabled: Boolean = true
) {
    Box(
        modifier
            .height(dp(height))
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
    }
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
    Box(
        modifier
            .height(dp(height))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) tint else Pal.ink2, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, badge: String = "") {
    Row(
        modifier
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
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null
) {
    Box(
        modifier
            .height(dp(height))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .padding(horizontal = dp(16)),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = Pal.ink,
                fontSize = fs(20),
                fontFamily = if (keyboardNumbers) Head else Body,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.fillMaxWidth()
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
            Text(hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
    }
}
