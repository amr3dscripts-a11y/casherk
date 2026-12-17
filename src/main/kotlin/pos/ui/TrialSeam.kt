package pos.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import pos.data.Store

/**
 * نسخة العميل: سطر الإصدار نص عادي، مفيش خمس دوسات ولا نافذة ولا شريط تجربة.
 * النسخة اللي فيها النافذة في مجلد نسخة الاختبار، والملف ده هو اللي بيتكومبايل هنا.
 */
@Composable
fun TrialVersionText(store: Store, text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = size, fontFamily = Body, modifier = modifier)
}

@Composable
fun TrialBanner(store: Store, toast: (String) -> Unit) {
    // مفيش شريط تجربة في نسخة العميل
}
