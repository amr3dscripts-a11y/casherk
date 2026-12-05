package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

@Composable
fun ExpensesScreen(store: Store, user: User, toast: (String) -> Unit) {
    var type by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var paidTo by remember { mutableStateOf("") }
    var supPay by remember { mutableStateOf<Supplier?>(null) }
    var from by remember { mutableStateOf(Pay.CASH) }
    LaunchedEffect(store.db.expenses.size) { store.markExpensesSeen(user.id) }
    val isSupPay = type.trim() == "سداد مورد"
    LaunchedEffect(isSupPay) { if (!isSupPay) supPay = null }
    val list = store.expensesOnly()
    val total = list.sumOf { it.amount }
    val amt = amount.replace(',', '.').toDoubleOrNull() ?: 0.0

    // الصفحة كلها بتتسكرول (شريط ظاهر)، وقايمة النهارده ليها ارتفاع ثابت باسكرول خاص — فمابتضايقش مهما كبر كارت التسجيل أو الخط
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("المصروفات", "من الدرج أو بتحويل، وبتظهر في آخر اليوم") {}
        Spacer(Modifier.height(dp(8)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            StatCard("مصروفات النهاردة", "${money(total)} ج.م", "${list.size} مصروف", Modifier.weight(1f), if (total > 0) Pal.red else Pal.ink)
        }
        Spacer(Modifier.height(dp(8)))
        // كارت التسجيل بيسكرول لوحده، وقايمة مصروفات النهاردة بتاخد باقي الشاشة وتسكرول جوه إطارها
        ScrollCol(Modifier.fillMaxWidth().weight(1.25f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        CardBox(Modifier.fillMaxWidth()) {
            Text("مصروف جديد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                BigField(type, { type = it }, "نوع المصروف", Modifier.weight(1.3f), height = 58)
                BigField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "المبلغ", Modifier.weight(0.8f), height = 58, keyboardNumbers = true)
                if (isSupPay) {
                    // سداد مورد: الاختيار من قايمة الموردين بس — ممنوع كتابة اسم حر عشان الدفعة تتسجل على حسابه
                    Box(
                        Modifier.weight(1.3f).height(dp(58)).clip(RoundedCornerShape(dp(12))).background(Pal.tealSoft)
                            .border(BorderStroke(dp(1.2f), if (supPay != null) Pal.teal else Pal.hair), RoundedCornerShape(dp(12))).padding(horizontal = dp(16)),
                        contentAlignment = Alignment.Center
                    ) { Text(supPay?.let { "سداد لـ ${it.name}" } ?: "اختار المورد من القايمة تحت", color = if (supPay != null) Pal.tealDeep else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
                } else BigField(paidTo, { paidTo = it }, "اتدفعت لمين؟", Modifier.weight(1.3f), height = 58)
            }
            if (isSupPay) {
                Spacer(Modifier.height(dp(10)))
                if (store.db.suppliers.isEmpty()) {
                    Text("مفيش موردين متسجلين — ضيف المورد من صفحة استلام الموردين الأول.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else {
                    Text("المورد (من القايمة بس):", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        store.db.suppliers.forEach { s ->
                            val owed = store.owedTo(s.id)
                            Chip(s.name + " · عليه ${money(owed)} ج.م", supPay?.id == s.id, { supPay = s })
                        }
                    }
                    supPay?.let { s ->
                        val owed = store.owedTo(s.id)
                        Spacer(Modifier.height(dp(6)))
                        Text(
                            if (amt > owed + 0.005) "المستحق ${money(owed)} ج.م — والزيادة ${money(Math.round((amt - owed) * 100.0) / 100.0)} ج.م هتتسجل رصيد ليك عنده"
                            else "الباقي على ${s.name} بعد السداد: ${money(Math.round((owed - amt) * 100.0) / 100.0)} ج.م",
                            color = if (amt > owed + 0.005) Pal.amber else Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            }
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                BigField(note, { note = it }, "ملاحظة (اختياري)", Modifier.weight(1f), height = 58)
                PrimaryBtn("سجّل", {
                    if (isSupPay) {
                        val s = supPay ?: return@PrimaryBtn
                        val err = store.paySupplierExpense(s, amt, note, from, user)
                        if (err != null) toast(err)
                        else { toast("اتسجل سداد ${money(amt)} ج.م لـ ${s.name} · الباقي عليه ${money(store.owedTo(s.id))} ج.م"); type = ""; amount = ""; note = ""; supPay = null }
                    } else {
                        store.addExpense(type, amt, note, user, from, paidTo)
                        toast("اتسجل مصروف ${money(amt)} ج.م: ${type.trim()}")
                        type = ""; amount = ""; note = ""; paidTo = ""
                    }
                }, Modifier.width(dp(150)), color = Pal.tealBtn, height = 58, enabled = type.isNotBlank() && amt > 0 && (!isSupPay || supPay != null))
            }
            Spacer(Modifier.height(dp(12)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("اتدفع من:", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Chip("الدرج (كاش)", from == Pay.CASH, { from = Pay.CASH })
                store.enabledMethods().filter { !Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), from == m, { from = m }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("أجور العمال:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                listOf("يومية", "أسبوعي", "شهري").forEach { t -> Chip(t, type.trim() == t, { type = t }) }
            }
            Spacer(Modifier.height(dp(8)))
            val typeHits = store.expenseTypes.filter { type.isBlank() || (it.contains(type.trim()) && it != type.trim()) }.take(6)
            if (typeHits.isNotEmpty()) {
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (type.isBlank()) "النوع (اللي اتكتب قبل كده):" else "اختار:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    typeHits.forEach { t -> Chip(t, false, { type = t }) }
                }
            } else if (type.isNotBlank() && store.expenseTypes.none { it == type.trim() }) {
                Spacer(Modifier.height(dp(8)))
                Text("نوع جديد: «${type.trim()}» هيتحفظ للمرة الجاية", color = Pal.tealDeep, fontSize = fs(15), fontFamily = Body)
            }
            val payeeHits = if (isSupPay) emptyList() else store.expensePayees.filter { paidTo.isBlank() || (it.contains(paidTo.trim()) && it != paidTo.trim()) }.take(6)
            if (payeeHits.isNotEmpty()) {
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (paidTo.isBlank()) "اتدفع لـ (قبل كده):" else "اختار:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    payeeHits.forEach { t -> Chip(t, false, { paidTo = t }) }
                }
            } else if (paidTo.isNotBlank() && store.expensePayees.none { it == paidTo.trim() }) {
                Spacer(Modifier.height(dp(8)))
                Text("اسم جديد: «${paidTo.trim()}» هيتحفظ للمرة الجاية", color = Pal.tealDeep, fontSize = fs(15), fontFamily = Body)
            }
        }
        }
        if (list.isEmpty()) {
            Spacer(Modifier.height(dp(6)))
            Text("مفيش مصروفات النهاردة.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
        } else {
        Spacer(Modifier.height(dp(6)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("مصروفات النهاردة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            Text("${list.size} مصروف · ${money(total)} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(6)))
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
            LazyCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            items(list) { e ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(16)),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.type, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                        val sub = listOf(if (e.paidFrom == Pay.CASH) "من الدرج" else Pay.label(e.paidFrom), if (e.paidTo.isNotBlank()) "لـ ${e.paidTo}" else "", e.note, if (e.by.isNotBlank()) "سجّله ${e.by}" else "").filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                    Text("${money(e.amount)} ج.م", color = Pal.red, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (user.allows("reports")) GhostBtn("مسح", { store.deleteExpense(e.id); toast("اتمسح المصروف") }, Modifier.width(dp(86)), height = 44, tint = Pal.red)
                }
            }
            }
        }
        }
    }
}
