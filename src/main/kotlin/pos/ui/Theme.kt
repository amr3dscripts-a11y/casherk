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
import androidx.compose.ui.graphics.SolidColor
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
    // لوحة «2050»: كحلي فضائي ونيون سماوي/بنفسجي في الداكن، وأبيض جليدي وأزرق كهربي في الفاتح
    val ink get() = c(0xFF0B1226, 0xFFEAF4FF)
    val ink2 get() = c(0xFF46536E, 0xFFA3B6D4)
    val white get() = c(0xFFFFFFFF, 0xFF0E172A)      // سطح الكروت والحقول
    val sand get() = c(0xFFEBF0FA, 0xFF050914)       // خلفية الشاشة
    val hair get() = c(0xFFC3D0E8, 0xFF243553)
    val fieldLine get() = c(0xFF5F7099, 0xFF6F8AB8)   // حدود الخانات: واضحة
    val header get() = c(0xFFFFFFFF, 0xFF0A1122)
    val chipBg get() = c(0xFFE1E9F8, 0xFF141F37)
    val accent get() = c(0xFF0A55D6, 0xFF2DE2FF)
    val accentDeep get() = c(0xFF5B27C9, 0xFF8C9BFF)
    val onPrimary get() = c(0xFFFFFFFF, 0xFF03101C)
    val teal get() = c(0xFF0A55D6, 0xFF2DE2FF)
    val tealDeep get() = c(0xFF083F9E, 0xFFC4F5FF)   // للنص والحدود
    val tealSoft get() = c(0xFFDCE8FF, 0xFF0F2C49)
    val red get() = c(0xFFC8143C, 0xFFFF6B8B)
    val redSoft get() = c(0xFFFDE7EC, 0xFF3B1526)
    val amber get() = c(0xFF855300, 0xFFFFC247)
    val amberSoft get() = c(0xFFFCF0D8, 0xFF3A2C0E)
    val green get() = c(0xFF08795A, 0xFF35F0B0)
    val onInk get() = c(0xFFFFFFFF, 0xFF050914)      // نص فوق زر لونه ink
    // ثابتة في الوضعين
    val tealBtn get() = c(0xFF0A55D6, 0xFF1C55D9)
    val amberBtn = Color(0xFF8F5C00)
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
        content()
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
            .clip(techShape(dp(radius)))
            .background(color)
            .border(BorderStroke(dp(1.5f), if (border == Pal.hair) edgeBrush() else SolidColor(border)), techShape(dp(radius)))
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
    val brush = if (enabled && color == Pal.accent) neonBrush() else SolidColor(if (enabled) color else Pal.hair)
    Tip(text, modifier.height(dp(height))) { Box(
        Modifier.fillMaxSize()
            .clip(techShape(dp(16)))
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
            .clip(techShape(dp(16)))
            .background(Pal.white)
            .border(BorderStroke(dp(1.5f), edgeBrush()), techShape(dp(16)))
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
            .clip(techShape(dp(12)))
            .background(if (selected) Pal.tealSoft else Pal.chipBg)
            .border(BorderStroke(dp(if (selected) 2f else 1.5f), if (selected) Pal.teal else Pal.hair), techShape(dp(12)))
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
    height: Int = 58,
    keyboardNumbers: Boolean = false,
    onEnter: (() -> Unit)? = null,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    password: Boolean = false,
    textSize: Int = 20,
    leading: (@Composable () -> Unit)? = null
) {
    val kbId = remember { Any() }
    val curValue by rememberUpdatedState(value)
    val curChange by rememberUpdatedState(onValueChange)
    val curEnter by rememberUpdatedState(onEnter)
    val target = remember { KbTarget(kbId, placeholder, keyboardNumbers, password, { curValue }, { curChange(it) }, { curEnter?.invoke() }) }
    var showPwd by remember { mutableStateOf(false) }
    if (Kb.enabled && Kb.active?.id == kbId) KeyboardHost(target)
    Box(
        modifier
            .height(dp(height))
            .clip(techShape(dp(14)))
            .background(Pal.white)
            .border(BorderStroke(dp(2f), Pal.fieldLine), techShape(dp(14)))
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
                // لو اللوحة مفتوحة وضغطت على الحقل ده: الكتابة تروحله مباشرة واللوحة تفضل مفتوحة
                .pointerInput(Unit) { awaitPointerEventScope { while (true) {
                    val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press) { Kb.lastFieldPress = System.nanoTime(); if (Kb.enabled && Kb.active != null) Kb.active = target }
                } } }
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (onEnter != null) Modifier.onPreviewKeyEvent { e ->
                    if (e.key == androidx.compose.ui.input.key.Key.Enter || e.key == androidx.compose.ui.input.key.Key.NumPadEnter) {
                        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) onEnter()
                        true
                    } else false
                } else Modifier),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, color = Pal.ink2, fontSize = fs(if (textSize > 20) 20 else 19), fontFamily = Body)
                }
                inner()
            }
        )
        if (password) {
            Text(if (showPwd) "إخفاء" else "إظهار", color = Pal.tealDeep, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body,
                modifier = Modifier.clip(RoundedCornerShape(dp(8))).clickable { showPwd = !showPwd }.padding(horizontal = dp(8), vertical = dp(6)))
        }
        if (Kb.enabled) {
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

@Composable
fun StatCard(label: String, value: String, hint: String = "", modifier: Modifier = Modifier, accent: Color = Pal.ink) {
    CardBox(modifier, pad = 7, radius = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
            Text(value, color = accent, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
        }
        if (hint.isNotEmpty()) Text(hint, color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
    }
}

