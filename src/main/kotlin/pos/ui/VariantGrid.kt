package pos.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * جدول الكميات جوه شاشة الصنف: صف لكل مقاس وعمود لكل لون، والكمية في كل خانة.
 * الكمية الكلية مشتق من الخانات — مفيش خانة كمية مستقلة لما يكون فيه أكتر من خانة.
 * الجدول بيتولد كامل (كل مقاس × كل لون) حتى لو الخانة صفر.
 */
@Composable
fun VariantGrid(
    sizes: List<String>,
    colors: List<String>,
    cell: (String, String) -> String,
    onCell: (String, String, String) -> Unit,
    onRemoveSize: (String) -> Unit,
    onRemoveColor: (String) -> Unit,
    total: Int,
    sizeTotals: Map<String, Int>,
    colorTotals: Map<String, Int>
) {
    val showColors = colors.size > 1
    Column(Modifier.fillMaxWidth()) {
        if (showColors) {
            Row(verticalAlignment = Alignment.Bottom) {
                Box(Modifier.width(dp(80)))
                colors.forEach { c ->
                    Column(Modifier.width(dp(98)), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                            Text(c, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.width(dp(4)))
                            Text("✕", color = Pal.red, fontSize = fs(14), fontFamily = Body, modifier = Modifier.clickable { onRemoveColor(c) })
                        }
                        Text("" + (colorTotals[c] ?: 0), color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                }
            }
            Spacer(Modifier.height(dp(6)))
        }
        sizes.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = dp(3))) {
                Column(Modifier.width(dp(80))) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.width(dp(4)))
                        Text("✕", color = Pal.red, fontSize = fs(14), fontFamily = Body, modifier = Modifier.clickable { onRemoveSize(s) })
                    }
                    Text("" + (sizeTotals[s] ?: 0), color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
                colors.forEach { c ->
                    Box(Modifier.width(dp(98)), contentAlignment = Alignment.Center) {
                        BigField(cell(s, c), { v -> onCell(s, c, v) }, "", Modifier.width(dp(90)), height = 50, keyboardNumbers = true, textSize = 17, kbIcon = false, kbOnPress = true)
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(8)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("الإجمالي: " + total + " قطعة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Text("كل خانة = مقاس × لون", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
        }
    }
}
