package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/** اختيار نوع النشاط. التغيير بيسأل الأول ويقول إيه اللي هيتطبق وكام صنف بالوزن هيتخفي. */
@Composable
fun BusinessTypeChooser(store: Store, toast: (String) -> Unit, firstRun: Boolean = false, onDone: () -> Unit = {}) {
    val cur = BusinessTypes.effective(store.db.settings)
    var pending by remember { mutableStateOf<BizType?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
        BusinessTypes.all.forEach { t ->
            Chip(t.label + (if (t.id == "general") "" else ""), cur == t.id && store.db.settings.businessType.isNotBlank(), {
                if (store.db.settings.businessType == t.id) return@Chip
                if (firstRun && t.id == "general") { store.setBusinessType("general", false); toast("اتحفظ: عام"); onDone() } else pending = t
            }, Modifier.fillMaxWidth())
            Text(t.hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
    }
    pending?.let { t ->
        val hidden = store.looseCountHiddenBy(t.id)
        AlertDialog(
            onDismissRequest = { pending = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "اطبّق", onClick = { store.setBusinessType(t.id, true); pending = null; toast("نوع النشاط: ${t.label}"); onDone() }) {
                    Text("اطبّق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { pending = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("نوع النشاط: ${t.label}؟", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(480)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("هيتطبق: لون الشاشات الهادي بتاع النوع" +
                        (when (t.loose) { true -> "، وتشغيل الأصناف بالوزن واللتر"; false -> "، وقفل الأصناف بالوزن واللتر والهالك"; null -> "" }) +
                        (if (t.groups.isNotEmpty()) "، وإضافة المجموعات الناقصة: " + t.groups.filter { it !in store.allGroups }.joinToString("، ").ifBlank { "(كلها موجودة)" } else ""), color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                    if (hidden > 0) Text("تنبيه: $hidden صنف بالوزن/اللتر هيتخفوا من الشاشات (بياناتهم مابتتمسحش، ولو رجّعت النوع بيرجعوا).", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("مفيش أصناف أو بيانات بتتمسح، وتقدر تغيّر النوع في أي وقت من الإعدادات.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
            }
        )
    }
}

/** مرة واحدة للمدير لو النوع لسه ما اتختارش (المحلات القديمة بتفضل «عام» لحد ما يختار) */
@Composable
fun BusinessTypeFirstRun(store: Store, toast: (String) -> Unit) {
    var later by remember { mutableStateOf(false) }
    if (later) return
    AlertDialog(
        onDismissRequest = { }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "اختار بعدين", onClick = { store.setBusinessType("general", false); later = true }) { Text("اختار بعدين", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("نشاط المحل إيه؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Column(Modifier.width(dp(520))) { BusinessTypeChooser(store, toast, firstRun = true, onDone = { later = true }) } }
    )
}
