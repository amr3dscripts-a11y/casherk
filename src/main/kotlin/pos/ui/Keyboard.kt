package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.util.prefs.Preferences

/** هدف الكتابة الحالي: الحقل اللي المستخدم ضغط عليه */
class KbTarget(
    val id: Any, val label: String, val numeric: Boolean, val password: Boolean,
    val get: () -> String, val set: (String) -> Unit, val enter: (() -> Unit)?
)

/** لوحة المفاتيح على الشاشة: بتفتح لما تضغط على أي حقل، وبتشتغل جوه النوافذ كمان. الإعداد محفوظ لكل جهاز. */
object Kb {
    private val prefs = Preferences.userRoot().node("casherk")
    var enabled by mutableStateOf(prefs.getBoolean("onscreenKb", true))
        private set
    /** حجم الكيبورد: 0 صغير، 1 وسط، 2 كبير */
    var size by mutableStateOf(prefs.getInt("onscreenKbSize", 0).coerceIn(0, 2))
        private set
    fun pickSize(v: Int) { size = v; prefs.putInt("onscreenKbSize", v) }
    fun turn(v: Boolean) { enabled = v; prefs.putBoolean("onscreenKb", v); if (!v) active = null }
    var active by mutableStateOf<KbTarget?>(null)
    /** آخر ضغطة على حقل أو أيقونة كيبورد (بالنانو). بتمنع الإخفاء لما الضغطة دي نفسها بتنقل الكتابة لحقل تاني */
    @Volatile var lastFieldPress = 0L
    /** ضغطة برا الحقل واللوحة: نخفي اللوحة، إلا لو الضغطة كانت على حقل تاني (بيتحقق بعد لحظة) */
    fun outsideTap() {
        val at = System.nanoTime()
        Thread {
            try { Thread.sleep(90) } catch (_: InterruptedException) { return@Thread }
            if (lastFieldPress < at - 90_000_000L) active = null
        }.also { it.isDaemon = true }.start()
    }
}

val LocalKeyH = compositionLocalOf { 40.dp }

private val AR1 = "ضصثقفغعهخحجد".toList()
private val AR2 = "شسيبلاتنمكط".toList()
private val AR3 = "ذئءؤرىةوزظ".toList()
private val EN1 = "qwertyuiop".toList()
private val EN2 = "asdfghjkl".toList()
private val EN3 = "zxcvbnm".toList()

@Composable
private fun Key(t: String, w: Float = 1f, bg: Color = Pal.white, fg: Color = Pal.ink, size: Int = 24, mod: Modifier = Modifier, on: () -> Unit) {
    val kh = LocalKeyH.current
    val k = kh.value / 58f
    Box(
        mod.height(kh).clip(RoundedCornerShape(dp(10))).background(bg)
            .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10)))
            .clickable { on() },
        contentAlignment = Alignment.Center
    ) { Text(t, color = fg, fontSize = fs((size * k.coerceIn(0.6f, 1f)).toInt().coerceAtLeast(13)), fontWeight = FontWeight.Bold, fontFamily = Body, textAlign = TextAlign.Center) }
}

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun KeyboardPanel(t: KbTarget) {
    var mode by remember(t.id) { mutableStateOf(if (t.numeric) "num" else "ar") }
    val cur = t.get()
    fun add(c: String) = t.set(cur + c)
    fun back() { if (cur.isNotEmpty()) t.set(cur.dropLast(1)) }
    val winPx = LocalWindowInfo.current.containerSize
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val frac = when (Kb.size) { 0 -> 0.27f; 1 -> 0.33f; else -> 0.40f }
    val keyH = with(dens) { ((winPx.height.toDp().value * frac - 26f) / 5f).coerceIn(30f, 64f).dp }
    val numPad = mode == "num"
    val wf = when (Kb.size) { 0 -> 0.40f; 1 -> 0.52f; else -> 0.66f }
    val panelW = with(dens) { (winPx.width.toDp().value * (if (numPad) wf * 0.55f else wf)).coerceIn(if (numPad) 250f else 440f, 900f).dp }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalKeyH provides keyH) {
      Box {
        Column(
            Modifier.width(panelW)
                .clip(RoundedCornerShape(dp(14))).background(Pal.sand).border(BorderStroke(dp(2f), Pal.hair)).padding(dp(6)),
            verticalArrangement = Arrangement.spacedBy(dp(4))
        ) {
            // سطر عرض اللي بتكتبه، عشان الحقل ما يتغطاش
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                Key("تم", bg = Pal.tealBtn, fg = Pal.onAccent, size = 22, mod = Modifier.width(dp(84))) { val e = t.enter; Kb.active = null; e?.invoke() }
                Box(
                    Modifier.weight(1f).height(keyH).clip(RoundedCornerShape(dp(10))).background(Pal.white)
                        .border(BorderStroke(dp(1.5f), Pal.tealBtn), RoundedCornerShape(dp(10))).padding(horizontal = dp(14)),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    val shown = if (t.password) "•".repeat(cur.length) else cur
                    Text(if (shown.isEmpty()) t.label else shown, color = if (shown.isEmpty()) Pal.ink2 else Pal.ink, fontSize = fs(22),
                        fontWeight = FontWeight.Bold, fontFamily = if (t.numeric) Head else Body, maxLines = 1)
                }
            }
            if (mode == "num") {
                val rows = listOf(listOf("7", "8", "9"), listOf("4", "5", "6"), listOf("1", "2", "3"))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(4))) {
                    Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(dp(4))) {
                        rows.forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(dp(4))) { r.forEach { k -> Key(k, mod = Modifier.weight(1f), size = 30) { add(k) } } } }
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(4))) {
                            Key(".", mod = Modifier.weight(1f), size = 30) { add(".") }
                            Key("0", mod = Modifier.weight(1f), size = 30) { add("0") }
                            Key("⌫", mod = Modifier.weight(1f), size = 28, bg = Pal.amberSoft) { back() }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(4))) {
                        Key("مسح", mod = Modifier.fillMaxWidth(), size = 22, bg = Pal.amberSoft) { t.set("") }
                        if (!t.numeric) Key("ع", mod = Modifier.fillMaxWidth(), size = 24) { mode = "ar" }
                    }
                }
            } else {
                val en = mode == "en"
                val rs = if (en) listOf(EN1, EN2, EN3) else listOf(AR1, AR2, AR3)
                rs.forEach { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(4))) { r.forEach { k -> Key(k.toString(), mod = Modifier.weight(1f), size = 26) { add(k.toString()) } } } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(4))) {
                    Key("123", mod = Modifier.weight(1.3f), size = 22) { mode = "num" }
                    Key(if (en) "ع" else "EN", mod = Modifier.weight(1.3f), size = 22) { mode = if (en) "ar" else "en" }
                    Key("مسافة", mod = Modifier.weight(4f), size = 22) { add(" ") }
                    Key("⌫", mod = Modifier.weight(1.3f), size = 26, bg = Pal.amberSoft) { back() }
                    Key("مسح", mod = Modifier.weight(1.3f), size = 20, bg = Pal.amberSoft) { t.set("") }
                }
            }
        }
      }
    }
}

/** جوه أي نافذة: اللوحة بتترسم جوه كارت النافذة نفسها، مش كنافذة تانية فوقها */
val LocalKbInline = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * الضغطة بره كارت النافذة: لو لوحة الأرقام فاتحة، الضغطة تقفل اللوحة بس والنافذة تفضل مفتوحة.
 * غير كده الضغطة تقفل النافذة. القاعدة دي هي اللي بتمنع ضغطة واحدة إنها تقفل النافذة وتتنفذ على
 * الشاشة اللي وراها في نفس الوقت (كانت بتفتح جلسة على جهاز تاني).
 */
fun outsideCardTap(kbOpen: Boolean, closeKeyboard: () -> Unit, closeDialog: () -> Unit) {
    if (kbOpen) closeKeyboard() else closeDialog()
}

/** اللوحة نسخة مدمجة جوه النافذة — بتستدعيها النافذة نفسها تحت المحتوى */
@Composable
fun KeyboardInlineHost(t: KbTarget) { KeyboardPanel(t) }

/** بتتحط جوه أي حقل: لما يكون هو النشط بتظهر لوحة المفاتيح تحت الشاشة (حتى جوه النوافذ). */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun KeyboardHost(t: KbTarget) {
    // جوه نافذة: النافذة هي اللي بترسم اللوحة جوه كارتـها
    if (LocalKbInline.current) return
    val win = LocalWindowInfo.current.containerSize
    val pos = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val below = anchorBounds.bottom + 6
                val y = if (below + popupContentSize.height <= windowSize.height) below
                    else if (anchorBounds.top - 6 - popupContentSize.height >= 0) anchorBounds.top - 6 - popupContentSize.height
                    else (windowSize.height - popupContentSize.height).coerceAtLeast(0)
                return IntOffset(x, y)
            }
        }
    }
    Popup(popupPositionProvider = pos, onDismissRequest = { Kb.outsideTap() }, properties = PopupProperties(focusable = false, dismissOnClickOutside = true)) {
        KeyboardPanel(t)
    }
}
