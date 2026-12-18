package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * شاشة ٥ — الوصفات وهالك الخامات: كل صنف معمول في المحل ليه وصفة بتكلفتها، والهامش بيتحسب لوحده.
 * يمين: قايمة الأصناف بالتكلفة والهامش · شمال: وصفة الصنف المختار (تعديل وحفظ) + هالك الشهر.
 */
@Composable
fun RecipesScreen(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val items = store.liveItems
    val withRecipe = items.filter { it.recipe.isNotEmpty() }
    var selId by remember { mutableStateOf(withRecipe.firstOrNull()?.id ?: "") }
    val sel = items.firstOrNull { it.id == selId }
    var lines by remember(selId) { mutableStateOf(sel?.recipe ?: emptyList()) }

    val managerFigures = user.maySeeManagerFigures
    val low = withRecipe.count { store.itemMarginPct(it) < 60.0 }
    val month = today().take(7)
    val waste = store.db.wastes.filter { it.date.startsWith(month) }.groupBy { it.itemName }
        .map { (n, ws) -> n to ws.sumOf { it.cost } }.sortedByDescending { it.second }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(14), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Text("الوصفات وهالك الخامات", color = Pal.tealDeep, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("· ${withRecipe.size} وصفة" + (if (managerFigures && low > 0) " · هامش أقل من ٦٠٪: $low" else ""), color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("الصالة", onClose, Modifier.width(dp(110)), height = 44)
        }
        Text("كل صنف معمول في المحل ليه وصفة بتكلفتها — والهامش بيتحسب لوحده", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            GhostBtn("وصفة جديدة", {
                val next = items.firstOrNull { it.recipe.isEmpty() && it.salePrice > 0 }
                if (next == null) toast("كل الأصناف ليها وصفة") else { selId = next.id; toast("اختار «+ خامة» واكتب الوصفة") }
            }, Modifier.width(dp(170)), height = 46)
            GhostBtn("تحديث أسعار الخامات", {
                val (done, skipped) = store.refreshRecipeCosts()
                val e = store.lastWriteError()
                toast(e ?: ("اتحدّث $done سطر" + (if (skipped > 0) " · $skipped سطر وحدته مختلفة محتاج مراجعة" else "")))
                lines = store.liveItems.firstOrNull { it.id == selId }?.recipe ?: emptyList()
            }, Modifier.width(dp(240)), height = 46)
            Spacer(Modifier.weight(1f))
            if (managerFigures) Text("الهامش = (سعر البيع − التكلفة) ÷ سعر البيع", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.Top) {
            // ---------- قايمة الأصناف ----------
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(5))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text("الصنف", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    if (managerFigures) Text("التكلفة", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    Text("البيع", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    if (managerFigures) Text("الهامش", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                withRecipe.forEach { it0 ->
                    val cost = store.recipeCost(it0)
                    val m = store.itemMarginPct(it0)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10)))
                        .background(if (it0.id == selId) Pal.tealSoft else Pal.white)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.2f), if (it0.id == selId) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(10)))
                        .clickable { selId = it0.id; lines = it0.recipe }
                        .padding(horizontal = dp(8), vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it0.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                            Text((if (it0.station == "bar") "بار" else "مطبخ") + " · " + it0.recipe.joinToString("، ") { l -> l.name }, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
                        }
                        if (managerFigures) Text(money(cost), color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text(money(it0.salePrice), color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        if (managerFigures) Text("${plainNum(m)}%", color = if (m < 60.0) Pal.red else Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                            modifier = Modifier.width(dp(70)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                if (withRecipe.isEmpty()) Text("مفيش وصفات لسه — دوس «وصفة جديدة» وابدأ.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }

            // ---------- وصفة الصنف ----------
            CardBox(Modifier.width(dp(330))) {
                Text(if (sel == null) "وصفة" else "وصفة " + sel!!.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (sel != null) {
                    Text("سعر البيع " + money(sel!!.salePrice) + (if (managerFigures) " · تكلفة الطبق " + money(lines.sumOf { it.qty * it.unitCost }) else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Column(Modifier.heightIn(max = dp(220)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(4))) {
                        lines.forEachIndexed { i, l ->
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(4)), verticalAlignment = Alignment.CenterVertically) {
                                BigField(l.name, { v -> lines = lines.toMutableList().also { it[i] = l.copy(name = v.take(20)) } }, "الخامة", Modifier.weight(1f), height = 42)
                                BigField(plainNum(l.qty), { v -> v.toDoubleOrNull()?.let { n -> lines = lines.toMutableList().also { it[i] = l.copy(qty = n) } } }, "الكمية", Modifier.width(dp(70)), height = 42, keyboardNumbers = true)
                                BigField(plainNum(l.unitCost), { v -> v.toDoubleOrNull()?.let { n -> lines = lines.toMutableList().also { it[i] = l.copy(unitCost = n) } } }, "التكلفة", Modifier.width(dp(80)), height = 42, keyboardNumbers = true)
                            }
                        }
                    }
                    Spacer(Modifier.height(dp(6)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        GhostBtn("+ خامة", { lines = lines + RecipeLine("", 1.0, "جم", 0.0) }, Modifier.width(dp(100)), height = 42)
                        PrimaryBtn("حفظ", {
                            val e = store.setRecipe(sel!!.id, lines.filter { it.name.isNotBlank() })
                            toast(e ?: "الوصفة اتحفظت")
                        }, Modifier.weight(1f), height = 42)
                    }
                }
            }

            // ---------- هالك الخامات ----------
            CardBox(Modifier.width(dp(240))) {
                Text("هالك الخامات الشهر", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                if (waste.isEmpty()) Text("مفيش هالك متسجل الشهر ده", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                waste.take(8).forEach { (n, c) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(n, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(money(c), color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
                Spacer(Modifier.height(dp(4)))
                Text("إجمالي هالك الشهر " + money(waste.sumOf { it.second }) + " ج.م", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    }
}
