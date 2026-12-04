package pos.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// شكل «2050»: كله رسم ثابت (من غير blur ولا حركة) عشان يفضل خفيف على الأجهزة الضعيفة

/** ركنين مقصوصين بالعكس: توقيع الشكل المستقبلي */
fun techShape(cut: Dp): Shape = CutCornerShape(topStart = cut, topEnd = 3.dp, bottomEnd = cut, bottomStart = 3.dp)

/** تدرّج الأزرار والتبويبات المختارة */
fun neonBrush(): Brush = Brush.linearGradient(listOf(Pal.accent, Pal.accentDeep))

/** حد الكروت: بيلمع من ناحية ويهدى من التانية */
fun edgeBrush(base: Color = Pal.hair): Brush = Brush.linearGradient(listOf(Pal.accent.copy(alpha = 0.75f), base, base, Pal.accentDeep.copy(alpha = 0.6f)))

/** خلفية الشاشة: شبكة هادية وهالتين نور. بتتحسب مرة لكل مقاس */
fun Modifier.futureBackground(): Modifier {
    val bg = Pal.sand
    val line = Pal.accent.copy(alpha = if (ThemeState.dark) 0.045f else 0.05f)
    val glowA = Pal.accent.copy(alpha = if (ThemeState.dark) 0.16f else 0.12f)
    val glowB = Pal.accentDeep.copy(alpha = if (ThemeState.dark) 0.18f else 0.10f)
    return drawWithCache {
        val r = size.maxDimension * 0.55f
        val a = Brush.radialGradient(listOf(glowA, Color.Transparent), center = Offset(size.width, 0f), radius = r)
        val b = Brush.radialGradient(listOf(glowB, Color.Transparent), center = Offset(0f, size.height), radius = r)
        val step = 48.dp.toPx()
        onDrawBehind {
            drawRect(bg)
            drawRect(a)
            drawRect(b)
            var x = step
            while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = step
            while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step }
        }
    }
}

private const val BASE_W = 1366f
private const val BASE_H = 768f

/** معامل تكبير الواجهة حسب مساحة الشباك (بالـ dp) */
fun screenFactor(widthDp: Float, heightDp: Float): Float =
    minOf(widthDp / BASE_W, heightDp / BASE_H).coerceIn(0.78f, 3f)

/** بيكبّر أو يصغّر كل الواجهة (خطوط ومسافات وأزرار) مع بعض: من 10 بوصة لحد 43 بوصة */
@Composable
fun ResponsiveRoot(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val f = screenFactor(maxWidth.value, maxHeight.value)
        CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale)) { content() }
    }
}
