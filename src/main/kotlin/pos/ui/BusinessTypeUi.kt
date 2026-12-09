package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
            val on = cur == t.id && store.db.settings.businessType.isNotBlank()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (on) Pal.tealSoft else Pal.white)
                    .border(BorderStroke(dp(if (on) 2.4f else 1.2f), if (on) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(12)))
                    .clickable {
                        if (store.db.settings.businessType == t.id) return@clickable
                        if (firstRun && t.id == "general") {
                            if (store.setBusinessType("general", false)) { toast("اتحفظ: عام"); onDone() }
                            else toast(store.writeBlockReason() ?: store.writeFailed() ?: "نوع النشاط ماتحفظش — حاول تاني")
                        } else pending = t
                    }.padding(horizontal = dp(16), vertical = dp(10))
            ) {
                Text(t.label, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text(t.hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    }
    pending?.let { t ->
        val hidden = store.looseCountHiddenBy(t.id)
        WideAlertDialog(width = 528, 
            onDismissRequest = { pending = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "اطبّق", onClick = { store.setBusinessType(t.id, true); pending = null; toast("نوع النشاط: ${t.label}"); onDone() }) {
                    Text("اطبّق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { pending = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("نوع النشاط: ${t.label}؟", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(480)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    val parts = buildList {
                        when (t.loose) { true -> add("تشغيل الأصناف بالوزن واللتر"); false -> add("قفل الأصناف بالوزن واللتر والهالك"); null -> {} }
                        if (t.groups.isNotEmpty()) add("إضافة المجموعات الناقصة: " + t.groups.filter { it !in store.allGroups }.joinToString("، ").ifBlank { "(كلها موجودة)" })
                    }
                    Text(if (parts.isEmpty()) "مفيش تغيير في شاشات المحل." else "هيتطبق: " + parts.joinToString("، "), color = Pal.ink, fontSize = fs(17), fontFamily = Body)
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
    // مفيش «اختار بعدين»: النوع بيتحدد مرة واحدة وقت التثبيت، ومفيش طريق تاني لتغييره في نسخة العميل
    WideAlertDialog(width = 568, 
        onDismissRequest = { }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = {},
        title = { Text("نشاط المحل إيه؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Column(Modifier.width(dp(520))) { BusinessTypeChooser(store, toast, firstRun = true, onDone = { later = true }) } }
    )
}
