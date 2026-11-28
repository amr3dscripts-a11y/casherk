package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.*
import java.time.LocalDate
import java.util.UUID

@Composable
fun OffersScreen(store: Store, toast: (String) -> Unit) {
    val offers = store.db.offers
    var showAdd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Offer?>(null) }

    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("العروض", "خصومات جاهزة يختار منها الموظف على الفاتورة — ومحدش يكتب خصم من دماغه") {
            PrimaryBtn("عرض جديد +", { showAdd = true }, Modifier.width(dp(200)), height = 56)
        }
        Spacer(Modifier.height(dp(18)))
        if (offers.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("مفيش عروض لسه. اعمل أول عرض من زرار «عرض جديد».", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                items(offers, key = { it.id }) { o ->
                    OfferCard(o, store,
                        onToggle = { store.upsertOffer(o.copy(active = !o.active)); toast(if (o.active) "العرض اتوقف" else "العرض شغال تاني") },
                        onDelete = { confirmDelete = o })
                }
            }
        }
    }

    if (showAdd) {
        AddOfferDialog(store, onDismiss = { showAdd = false }) { name ->
            showAdd = false
            toast("العرض «$name» اتحفظ وشغال دلوقتي")
        }
    }

    confirmDelete?.let { o ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = {
                TextButton(onClick = { store.deleteOffer(o.id); confirmDelete = null; toast("العرض اتمسح") }) {
                    Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح العرض", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("هتمسح عرض «${o.name}». الفواتير القديمة اللي اتطبق عليها هيفضل مسجل فيها اسمه.", fontSize = fs(17), fontFamily = Body) }
        )
    }
}

@Composable
private fun OfferCard(o: Offer, store: Store, onToggle: () -> Unit, onDelete: () -> Unit) {
    val today = today()
    val running = o.active && (o.startDate.isBlank() || o.startDate <= today) && (o.endDate.isBlank() || o.endDate >= today)
    val below = store.offerBelowCostItems(o)
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(o.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.width(dp(12)))
                    Pill(if (o.kind == "percent") "${money(o.value)}%" else "${money(o.value)} ج.م", Pal.tealDeep, Pal.tealSoft)
                    if (!running) {
                        Spacer(Modifier.width(dp(8)))
                        Pill(if (o.active) "خارج المدة" else "متوقف", Pal.ink2, Pal.hair)
                    }
                }
                Spacer(Modifier.height(dp(4)))
                Text(
                    (if (o.startDate.isBlank()) "من أي وقت" else "من ${fmtDate(o.startDate)}") +
                        (if (o.endDate.isBlank()) " — مفتوح" else " — لحد ${fmtDate(o.endDate)}"),
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                if (below.isNotEmpty()) {
                    Spacer(Modifier.height(dp(6)))
                    Text("تحذير: ${below.size} صنف هيتباع تحت تكلفة الاستبدال مع العرض ده (${below.take(3).joinToString("، ") { it.name }})",
                        color = Pal.red, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
            Spacer(Modifier.width(dp(12)))
            GhostBtn(if (o.active) "إيقاف" else "تشغيل", onToggle, Modifier.width(dp(120)), height = 50)
            Spacer(Modifier.width(dp(8)))
            GhostBtn("مسح", onDelete, Modifier.width(dp(100)), height = 50)
        }
    }
}

@Composable
private fun AddOfferDialog(store: Store, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("percent") }
    var value by remember { mutableStateOf("10") }
    var start by remember { mutableStateOf(today()) }
    var end by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
    val v = value.toDoubleOrNull() ?: 0.0
    val preview = Offer(id = "preview", name = name, kind = kind, value = v, startDate = start, endDate = end)
    val below = store.offerBelowCostItems(preview)
    val valid = name.isNotBlank() && v > 0 && (kind == "amount" || v <= 90)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (!valid) return@TextButton
                store.upsertOffer(Offer(
                    id = UUID.randomUUID().toString().substring(0, 8),
                    name = name.trim(), kind = kind, value = v,
                    startDate = start, endDate = end, active = true
                ))
                onDone(name.trim())
            }) { Text("احفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (valid) Pal.tealDeep else Pal.ink2) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("عرض جديد", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(440))) {
                Text("اسم العرض", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(name, { name = it }, "مثال: عرض نهاية الأسبوع", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(12)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("نسبة %", kind == "percent", { kind = "percent" }, Modifier.weight(1f))
                    Chip("مبلغ ثابت ج.م", kind == "amount", { kind = "amount" }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(dp(12)))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(value, { value = it.filter { c -> c.isDigit() || c == '.' } }, "10", Modifier.weight(1f), height = 58, keyboardNumbers = true)
                    Text(if (kind == "percent") "%" else "ج.م", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                Spacer(Modifier.height(dp(12)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Column(Modifier.weight(1f)) {
                        Text("من يوم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(start, { start = it }, "2026-11-28", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("لحد يوم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(end, { end = it }, "2026-12-05", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                    }
                }
                if (below.isNotEmpty()) {
                    Spacer(Modifier.height(dp(12)))
                    Text("تحذير: النسبة دي هتخلي ${below.size} صنف يتباع تحت تكلفة الاستبدال",
                        color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
        }
    )
}
