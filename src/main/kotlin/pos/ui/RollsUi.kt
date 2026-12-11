package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * لفات الكهربا: كل لفة بطولها والمحص منها والمتبقي. البيع بالمتر بيقص من اللفة الأقل متبقيًا،
 * وهالك القص بينزل من اللفة ومن المخزون وبيتسجل هالك باسم اللي سجّله.
 */
@Composable
fun RollsDialog(store: Store, item: Item, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    val rolls = store.rollsOf(live.id)
    val remaining = store.rollsRemainingCm(live.id)
    val mismatch = store.rollMismatchCm(live.id)
    var meters by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var wasteFor by remember { mutableStateOf<Roll?>(null) }
    var wasteMeters by remember { mutableStateOf("") }
    var wasteWhy by remember { mutableStateOf("") }

    WideAlertDialog(
        width = 760,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(live.name + " · لفات", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("المخزون ${fmtQ(live.qty, live.scale)} · في اللفات ${fmtQ(remaining, live.scale)}", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                if (mismatch != 0) Text(
                    if (mismatch > 0) "فيه ${fmtQ(mismatch, live.scale)} في المخزون مش متسجلين على لفة — اعمل لفة بيهم"
                    else "اللفات أكبر من المخزون بـ ${fmtQ(-mismatch, live.scale)} — راجع الجرد",
                    color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
                )
                Spacer(Modifier.height(dp(10)))
                HLine()
                rolls.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(6)).clip(RoundedCornerShape(dp(10))).background(Pal.sand).padding(horizontal = dp(10), vertical = dp(6)),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (r.label.isBlank()) "لفة #${r.id}" else r.label, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(150)))
                        Text("طول ${fmtQ(r.totalCm, 100)} · اتحص ${fmtQ(r.usedCm, 100)} · هالك ${fmtQ(r.wasteCm, 100)}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("متبقي ${fmtQ(r.remainingCm, 100)}", color = if (r.isOpen) Pal.tealDeep else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(150)))
                        if (r.isOpen) GhostBtn("هالك قص", { wasteFor = r; wasteMeters = ""; wasteWhy = "" }, Modifier.width(dp(110)), height = 38)
                    }
                }
                HLine()
                Spacer(Modifier.height(dp(8)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BigField(meters, { v -> meters = v.filter { c -> c.isDigit() || c == '.' } }, "طول اللفة بالمتر", Modifier.width(dp(220)), height = 52, keyboardNumbers = true)
                    Spacer(Modifier.width(dp(8)))
                    BigField(label, { v -> label = v.take(20) }, "رقم اللفة (اختياري)", Modifier.width(dp(220)), height = 52)
                    Spacer(Modifier.width(dp(8)))
                    PrimaryBtn("أضف لفة", {
                        val err = store.addRoll(live.id, meters.toDoubleOrNull() ?: 0.0, label, user)
                        if (err != null) toast(err) else { toast("اتضافت لفة " + meters + " م"); meters = ""; label = "" }
                    }, Modifier.width(dp(160)), color = Pal.tealBtn, height = 52)
                }
                wasteFor?.let { r ->
                    Spacer(Modifier.height(dp(10)))
                    HLine()
                    Text("هالك قص من " + (if (r.label.isBlank()) "لفة #${r.id}" else r.label) + " · متبقي ${fmtQ(r.remainingCm, 100)}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BigField(wasteMeters, { v -> wasteMeters = v.filter { c -> c.isDigit() || c == '.' } }, "الأمتار", Modifier.width(dp(160)), height = 50, keyboardNumbers = true)
                        Spacer(Modifier.width(dp(8)))
                        BigField(wasteWhy, { v -> wasteWhy = v.take(30) }, "السبب (أطراف، تلف…)", Modifier.width(dp(260)), height = 50)
                        Spacer(Modifier.width(dp(8)))
                        PrimaryBtn("سجّل الهالك", {
                            val err = store.rollWaste(r.id, wasteMeters.toDoubleOrNull() ?: 0.0, wasteWhy, user)
                            if (err != null) toast(err) else { toast("اتسجل هالك " + wasteMeters + " م"); wasteFor = null }
                        }, Modifier.width(dp(170)), color = Pal.amber, height = 50)
                        Spacer(Modifier.width(dp(8)))
                        GhostBtn("إلغاء", { wasteFor = null }, Modifier.width(dp(100)), height = 50)
                    }
                }
            }
        }
    )
}
