package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.Pay
import pos.data.PayPart
import pos.data.PersonSplit
import pos.data.PsSession
import pos.data.Store
import pos.data.User
import pos.data.allows
import pos.data.money

/**
 * تفاصيل جلسة البلايستيشن: أصنافها اللي على الجهاز، حذف صنف، وإلغاء الجلسة بسبب إجباري.
 * كل حذف/إلغاء بيطلع ورقة بوفيه بنفس رقم الروم عشان البوفيه مايجهزش حاجة ملغية.
 */
/** نصيب فرد في حساب جلسة مقسومة */
private data class PsShareRow(val person: Int, val method: String, val amount: String)

@Composable
fun PsSessionSheet(store: Store, user: User, session: PsSession, toast: (String) -> Unit, onClose: () -> Unit) {
    val live = store.db.psSessions.firstOrNull { it.id == session.id } ?: session
    var reason by remember { mutableStateOf("") }
    var confirmCancel by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var drinkQ by remember { mutableStateOf("") }
    // تحصيل الجلسة: طريقة الدفع، الخصم بالنسبة، والعميل لو الدفع آجل
    var payMethod by remember { mutableStateOf(Pay.CASH) }
    var discTxt by remember { mutableStateOf("") }
    var custQ by remember { mutableStateOf("") }
    var custId by remember { mutableStateOf("") }
    var settleErr by remember { mutableStateOf<String?>(null) }
    // تسوية لاعب في النص: اختيار اللاعب وطريقته (اختياري بالكامل — الجلسة العادية مش محتاجاه)
    var spOpen by remember { mutableStateOf(false) }
    var spPlayer by remember { mutableStateOf(0) }
    var spMethod by remember { mutableStateOf(Pay.CASH) }
    var spErr by remember { mutableStateOf<String?>(null) }
    // تقسيم الدفع: كل طريقة بمبلغها ورقم التحويل بتاعها
    var splitOn by remember { mutableStateOf(false) }
    var splitAmts by remember { mutableStateOf(mapOf<String, String>()) }
    var splitRefs by remember { mutableStateOf(mapOf<String, String>()) }
    // تقسيم الحساب على أفراد: الجلسة تتقسم بالتساوي، وكل فرد يدفع بطريقته
    var byPersons by remember { mutableStateOf(false) }
    var pCount by remember { mutableStateOf("2") }
    val pShares = remember { mutableStateListOf<PsShareRow>() }
    val dev = store.db.psDevices.firstOrNull { it.id == live.deviceId }
    val linesTotal = live.lines.sumOf { it.price * it.qty }
    val canCancel = user.role == "manager" || user.allows("session.cancel")
    val canDiscount = user.role == "manager" || user.allows("session.discount")

    WideAlertDialog(
        width = 720,
        maxHeight = 760,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "إغلاق", onClick = onClose) {
                Text("قفل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        title = {
            Text("جلسة " + live.deviceName + (if ((dev?.room ?: "").isNotBlank()) " · روم ${dev!!.room}" else ""),
                fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head)
        },
        text = {
            Column(Modifier.width(dp(672))) {
                Text("أصناف على الجهاز: ${live.lines.sumOf { it.qty }} · بحساب ${money(linesTotal)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                // شريط الجلسة: الشريحة (بتتغير أثناء الجلسة)، الإيقاف المؤقت بسقفه، والماتشات
                val tierNow = store.psTierOf(live)
                val pausedNow = live.pausedAt.isNotBlank()
                val cap = store.db.settings.pauseCapMin
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    listOf("single" to "فردي", "duo" to "زوجي", "multi" to "ملتي", "film" to "فيلم").forEach { (tid, lbl) ->
                        if (tid != "film" || store.db.settings.filmSection)
                            Chip(lbl, tierNow == tid, {
                                val e = store.psSwitchTier(live.id, tid, user.name)
                                toast(e ?: ("الشريحة بقت " + store.psTierLabel(tid) + " — السعر الجديد من دلوقتي"))
                            }, Modifier.weight(1f), stretch = true)
                    }
                }
                Spacer(Modifier.height(dp(8)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    GhostBtn(if (pausedNow) "استئناف اللعب" else "إيقاف مؤقت", {
                        val e = if (pausedNow) store.psResume(live.id) else store.psPause(live.id, user.name)
                        toast(e ?: if (pausedNow) "الجلسة رجعت والوقت بيمشي" else "الجلسة موقوفة — الوقت مش بيتحسب")
                    }, Modifier.width(dp(190)), height = 48)
                    GhostBtn("+1 ماتش", {
                        val e = store.psMatch(live.id)
                        toast(e ?: ("ماتش على " + live.deviceName + " · الإجمالي " + (live.matches + 1)))
                    }, Modifier.width(dp(130)), height = 48)
                    Text(
                        (if (pausedNow) "موقوف دلوقتي · " else "") + "إيقاف ${live.pausedTotalMin} من $cap د" +
                            (if (live.matches > 0) " · ${live.matches} ماتش" else ""),
                        color = if (pausedNow) Pal.amber else Pal.ink2, fontSize = fs(15), fontFamily = Body,
                        modifier = Modifier.weight(1f), maxLines = 2
                    )
                }
                // عدد اللاعبين على الجهاز (ملتي): كل لاعب ليه نصيبه، واللي بيمشي بيتسوّى لوحده والجلسة تكمل
                val pls = store.psPlayers(live)
                Spacer(Modifier.height(dp(8)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text("لاعبين", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    GhostBtn("−", {
                        val e = store.psSetPlayers(live.id, pls - 1, user.name)
                        toast(e ?: ("بقوا " + (pls - 1) + " لاعب — النصيب بيتحسب على العدد الجديد"))
                    }, Modifier.width(dp(60)), height = 46)
                    Text("$pls", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(34)))
                    GhostBtn("+", {
                        val e = store.psSetPlayers(live.id, pls + 1, user.name)
                        toast(e ?: ("بقوا " + (pls + 1) + " لاعب — النصيب بيتقسم عليهم من دلوقتي"))
                    }, Modifier.width(dp(60)), height = 46)
                    GhostBtn("حساب لاعب بيمشي", {
                        spPlayer = (1..pls).firstOrNull { p -> live.settlements.none { it.player == p } } ?: 1
                        spErr = null; spOpen = true
                    }, Modifier.width(dp(200)), height = 46)
                    Text(if (live.settlements.isEmpty()) "مفيش تسويات" else "اتسوّى: " + live.settlements.joinToString("، ") { "لاعب " + it.player + " بـ " + money(it.amount) + " ج.م" },
                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 2)
                }
                if (spOpen) {
                    // نصيب اللاعب بيتحسب من نفس دوال الجلسة (فترات + عدد لاعبين + أصنافه هو)
                    val shareOf = { p: Int -> store.psPlayerShare(live, p) }
                    val hisLines = live.lines.filter { it.player == spPlayer }.sumOf { it.price * it.qty }
                    val amt = Math.round((shareOf(spPlayer) + hisLines) * 100.0) / 100.0
                    CardBox(Modifier.fillMaxWidth(), pad = 8) {
                        Text("حساب لاعب بيمشي — الجلسة هتكمل للباقي والعدّاد مايقفش", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                            (1..pls).forEach { p ->
                                val done = live.settlements.any { it.player == p }
                                Chip("لاعب $p" + (if (done) " ✓" else ""), spPlayer == p && !done, {
                                    if (!done) { spPlayer = p; spErr = null }
                                }, Modifier.weight(1f), stretch = true)
                            }
                        }
                        Spacer(Modifier.height(dp(6)))
                        Text("نصيبه من الوقت " + money(shareOf(spPlayer)) + " ج.م" + (if (hisLines > 0.004) " · أصنافه " + money(hisLines) + " ج.م" else "") + " · الإجمالي " + money(amt) + " ج.م",
                            color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                            listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA).forEach { pm ->
                                Chip(Pay.short(pm), spMethod == pm, { spMethod = pm; spErr = null }, Modifier.weight(1f), stretch = true)
                            }
                        }
                        spErr?.let { Spacer(Modifier.height(dp(4))); Text(it, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
                        Spacer(Modifier.height(dp(8)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            PrimaryBtn("حاسب اللاعب " + money(amt) + " ج.م", {
                                val (inv, err) = store.psSettlePlayer(live.id, spPlayer, spMethod, user)
                                if (err != null) spErr = err else {
                                    spOpen = false
                                    toast("لاعب $spPlayer اتحاسب · فاتورة " + inv + " · الجلسة مكملة للباقي")
                                }
                            }, Modifier.weight(1f), height = 50)
                            GhostBtn("رجوع", { spOpen = false; spErr = null }, Modifier.width(dp(120)), height = 50)
                        }
                    }
                    Spacer(Modifier.height(dp(8)))
                }
                if (live.targetMinutes > 0 || live.targetAmount > 0) {
                    Spacer(Modifier.height(dp(6)))
                    Text(
                        "اتفاق الجلسة: " + listOfNotNull(
                            if (live.targetMinutes > 0) "${live.targetMinutes} دقيقة" else null,
                            if (live.targetAmount > 0) money(live.targetAmount) + " ج.م" else null
                        ).joinToString(" · "),
                        color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                    )
                }
                if (live.tierLog.isNotEmpty()) {
                    Spacer(Modifier.height(dp(6)))
                    Text("تغييرات الشريحة: " + live.tierLog.joinToString(" · ") {
                        store.psTierLabel(it.from) + " ← " + store.psTierLabel(it.to) + " · " + it.ts.take(16).replace("T", " ") + " · " + it.user
                    }, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 3)
                }
                Spacer(Modifier.height(dp(8)))
                HLine()
                Spacer(Modifier.height(dp(6)))
                if (live.lines.isEmpty()) {
                    Text("مفيش أصناف على الجهاز لسه.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                }
                ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(240))) {
                    live.lines.forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("× " + l.qty, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.width(dp(14)))
                            Text(money(l.price * l.qty) + " ج.م", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                            Spacer(Modifier.width(dp(12)))
                            GhostBtn("حذف", {
                                store.psRemoveLine(live.id, l.itemId)
                                Thread {
                                    val warn = pos.print.Buffet.send(store, live, listOf(pos.print.Buffet.Line(l.name, l.qty)), "remove")
                                    if (warn != null) toast(warn)
                                }.start()
                                toast("اتحذف ${l.name} من ${live.deviceName} — ورقة إلغاء للبوفيه")
                            }, Modifier.width(dp(96)), height = 42)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(8)))
                GhostBtn(if (addOpen) "اقفل قايمة الكافيه" else "أضف صنف كافيه على الجلسة", { addOpen = !addOpen }, Modifier.width(dp(320)), height = 50)
                // قايمة الكافيه بتفتح جوه الشيت نفسه — مفيش نافذة فوق نافذة
                if (addOpen) {
                    Spacer(Modifier.height(dp(8)))
                    val all = store.itemsForCurrentType().filter { it.salePrice > 0 }.sortedByDescending { it.soldCount }
                    val list = if (drinkQ.isBlank()) all else all.filter {
                        it.name.contains(drinkQ.trim(), true) || it.barcode.contains(drinkQ.trim(), true)
                    }
                    BigField(drinkQ, { drinkQ = it }, "ابحث بالاسم أو الباركود", Modifier.fillMaxWidth(), 52)
                    Spacer(Modifier.height(dp(6)))
                    if (list.isEmpty()) {
                        Text("مفيش صنف بالاسم أو الباركود ده", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    }
                    ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(220))) {
                        list.take(40).forEach { it0 ->
                            val avail = it0.qty / it0.scale.coerceAtLeast(1)
                            Row(
                                Modifier.fillMaxWidth().height(dp(58))
                                    .clip(RoundedCornerShape(dp(12))).background(Pal.chipBg)
                                    .clickable {
                                        val err = store.psAddItem(live.id, it0.id)
                                        if (err != null) toast(err) else {
                                            val had = live.lines.isNotEmpty()
                                            Thread {
                                                val warn = pos.print.Buffet.send(store, live, listOf(pos.print.Buffet.Line(it0.name, 1)), if (had) "add" else "new")
                                                if (warn != null) toast(warn)
                                            }.start()
                                            toast("اتضاف ${it0.name} على ${live.deviceName}")
                                        }
                                    }
                                    .padding(horizontal = dp(12)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(it0.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(money(it0.salePrice) + " ج.م", color = Pal.accent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                                Spacer(Modifier.width(dp(10)))
                                Text(if (avail > 0) "متاح $avail" else "خلص", color = if (avail > 0) Pal.tealDeep else Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                            Spacer(Modifier.height(dp(5)))
                        }
                    }
                }
                // ---------- اقفل وحاسب: الوقت + الواي فاي + الأصناف في فاتورة واحدة ----------
                Spacer(Modifier.height(dp(12)))
                HLine()
                Spacer(Modifier.height(dp(10)))
                val minsNow = store.psMinutes(live)
                // اللي اتحصّل من لاعبين قاموا في النص بيتخصم هنا كمان، مش في القفل بس
                val settledNow = store.psSettledTime(live)
                val timeNow = store.psRemainingTime(live, minsNow)
                val wifiNow = store.psWifiTotal(live)
                val grossNow = Math.round((timeNow + wifiNow + linesTotal) * 100.0) / 100.0
                val capPct = store.db.settings.psDiscountCapPct
                val discPct = if (canDiscount) (discTxt.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0) else 0.0
                val discNow = Math.round(grossNow * discPct / 100.0 * 100.0) / 100.0
                val needBase = Math.round((grossNow - discNow) * 100.0) / 100.0
                val needNow = Math.round((needBase + store.taxOnAmountAdd(needBase)) * 100.0) / 100.0
                Text(
                    "الحساب: وقت " + minsNow + " د = " + money(timeNow) + " ج.م" +
                        (if (settledNow > 0.004) " (بعد خصم " + money(settledNow) + " ج.م اتحصّلوا من لاعبين مشيوا)" else "") +
                        (if (wifiNow > 0.004) " · واي فاي " + money(wifiNow) else "") +
                        (if (linesTotal > 0.004) " · أصناف " + money(linesTotal) else ""),
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                )
                Spacer(Modifier.height(dp(4)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الإجمالي " + money(grossNow) + " ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    Text("المطلوب " + money(needNow) + " ج.م", color = Pal.tealDeep, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                Spacer(Modifier.height(dp(8)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA, Pay.CREDIT).forEach { pm ->
                        Chip(Pay.label(pm), payMethod == pm, { payMethod = pm; settleErr = null }, Modifier.weight(1f), stretch = true)
                    }
                }
                Spacer(Modifier.height(dp(8)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    GhostBtn(if (splitOn) "مقسوم بطريقة: شغال" else "دفع مقسوم (طريقة لكل جزء)", {
                        splitOn = !splitOn; byPersons = false; settleErr = null
                    }, Modifier.weight(1f), height = 46)
                    GhostBtn(if (byPersons) "تقسيم على أفراد: شغال" else "تقسيم على أفراد", {
                        byPersons = !byPersons; splitOn = false; settleErr = null
                        if (byPersons && pShares.isEmpty()) {
                            val n = pCount.toIntOrNull() ?: 2
                            PersonSplit.shares(needNow, n).forEachIndexed { i, a ->
                                pShares += PsShareRow(i + 1, Pay.CASH, if (a % 1.0 == 0.0) a.toInt().toString() else a.toString())
                            }
                        }
                    }, Modifier.weight(1f), height = 46)
                }
                if (byPersons) {
                    val pSum = Math.round(pShares.sumOf { it.amount.toDoubleOrNull() ?: 0.0 } * 100.0) / 100.0
                    val pGap = Math.round((needNow - pSum) * 100.0) / 100.0
                    Spacer(Modifier.height(dp(6)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(pCount, { v -> pCount = v.filter { c -> c.isDigit() }.take(2) }, "عدد الأفراد", Modifier.width(dp(150)), 48, keyboardNumbers = true)
                        GhostBtn("قسّم بالتساوي", {
                            val n = pCount.toIntOrNull() ?: 0
                            if (n > 0) {
                                pShares.clear()
                                PersonSplit.shares(needNow, n).forEachIndexed { i, a ->
                                    pShares += PsShareRow(i + 1, Pay.CASH, if (a % 1.0 == 0.0) a.toInt().toString() else a.toString())
                                }
                                settleErr = null
                            }
                        }, Modifier.width(dp(170)), height = 48)
                        Text(if (kotlin.math.abs(pGap) < 0.005) "المجموع مطابق ✓" else (if (pGap > 0) "فاضل " else "زيادة ") + money(kotlin.math.abs(pGap)) + " ج.م",
                            color = if (kotlin.math.abs(pGap) < 0.005) Pal.tealDeep else Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                    pShares.forEachIndexed { idx, r ->
                        val row = r
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Text("فرد ${row.person}", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(75)))
                            GhostBtn(Pay.short(row.method), {
                                val i = listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA).indexOf(row.method)
                                val next = listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA)[(if (i < 0) 0 else (i + 1) % 4)]
                                pShares[idx] = row.copy(method = next); settleErr = null
                            }, Modifier.width(dp(140)), height = 46)
                            BigField(row.amount, { v -> pShares[idx] = row.copy(amount = v.filter { c -> c.isDigit() || c == '.' }.take(9)); settleErr = null }, "المبلغ", Modifier.width(dp(140)), 46, keyboardNumbers = true)
                        }
                    }
                }
                if (splitOn) {
                    val splitSum = Math.round(splitAmts.values.sumOf { it.toDoubleOrNull() ?: 0.0 } * 100.0) / 100.0
                    val remain = Math.round((needNow - splitSum) * 100.0) / 100.0
                    Spacer(Modifier.height(dp(6)))
                    listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA).forEach { pm ->
                        val txt = splitAmts[pm].orEmpty()
                        val amt = txt.toDoubleOrNull() ?: 0.0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Text(Pay.short(pm), color = if (amt > 0.004) Pal.ink else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, modifier = Modifier.width(dp(120)))
                            BigField(txt, { v ->
                                val cleaned = v.filter { c -> c.isDigit() || c == '.' }.take(9)
                                splitAmts = splitAmts + (pm to cleaned)
                                settleErr = null
                            }, "المبلغ", Modifier.width(dp(150)), 48, keyboardNumbers = true)
                            if (pm != Pay.CASH && amt > 0.004) {
                                BigField(splitRefs[pm].orEmpty(), { v ->
                                    splitRefs = splitRefs + (pm to v.take(24)); settleErr = null
                                }, if (pm == Pay.VODAFONE) "رقم التحويل" else "رقم العملية", Modifier.weight(1f), 48, keyboardNumbers = false)
                            } else Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(dp(5)))
                    }
                    // سالب مش لغة كاشير: نقول ناقص / زيادة / مطابق بالكلمات
                    val matched = Math.abs(remain) < 0.011
                    val diffTxt = when {
                        matched -> "مطابق"
                        remain > 0 -> "ناقص " + money(remain) + " ج.م"
                        else -> "زيادة " + money(-remain) + " ج.م — اترجّع للعميل"
                    }
                    Text(
                        "المقسوم " + money(splitSum) + " · " + diffTxt,
                        color = if (matched) Pal.tealDeep else Pal.red,
                        fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body
                    )
                    Spacer(Modifier.height(dp(8)))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    if (canDiscount) BigField(discTxt, { v ->
                        val cleaned = v.filter { c -> c.isDigit() || c == '.' }.take(5)
                        // الخصم نسبة من الإجمالي: أكتر من ١٠٠ ملهاش معنى، فبتترفض هنا وبتقول السبب
                        if ((cleaned.toDoubleOrNull() ?: 0.0) > 100.0) settleErr = "الخصم نسبة من الإجمالي — أقصى حاجة ١٠٠%"
                        else { discTxt = cleaned; settleErr = null }
                    }, "خصم %", Modifier.width(dp(150)), 50, keyboardNumbers = true)
                    else Text("الخصم محتاج صلاحية «خصم على جلسة» من المدير", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(240)))
                    Text(
                        if (capPct > 0.0) "سقف الخصم " + money(capPct) + "%" else "مفيش سقف خصم محدد",
                        color = if (capPct > 0.0 && discPct > capPct + 0.001) Pal.red else Pal.ink2,
                        fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f)
                    )
                }
                if (payMethod == Pay.CREDIT) {
                    Spacer(Modifier.height(dp(8)))
                    BigField(custQ, { custQ = it.take(40); settleErr = null }, "دور على العميل بالاسم أو التليفون", Modifier.fillMaxWidth(), 50, keyboardNumbers = false)
                    val found = if (custQ.isBlank()) emptyList() else store.db.customers.filter {
                        it.name.contains(custQ.trim(), true) || it.phone.contains(custQ.trim())
                    }.take(4)
                    found.forEach { c ->
                        Spacer(Modifier.height(dp(4)))
                        GhostBtn(c.name + " · " + c.phone + (if (c.id == custId) "  ✓" else ""), { custId = c.id }, Modifier.fillMaxWidth(), height = 44)
                    }
                    if (custId.isNotBlank()) {
                        val c = store.db.customers.firstOrNull { it.id == custId }
                        Text("آجل على: " + (c?.name ?: ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                }
                settleErr?.let { e ->
                    Spacer(Modifier.height(dp(6)))
                    Text(e, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(8)))
                // التحصيل: طريقة واحدة أو مقسوم — اللي بيتحصل لازم يساوي المطلوب بالظبط، والرفض بيتكتب على الشاشة
                val settleNow: (List<PayPart>, String) -> Unit = { parts, meth ->
                    val res = store.psSettle(live.id, meth, splits = parts, customerId = custId, discountPct = discPct, by = user)
                    val e = res.second
                    if (e != null) settleErr = e
                    else {
                        val paidTxt = if (parts.isEmpty()) Pay.label(meth) + " " + money(needNow)
                            else parts.joinToString(" + ") { Pay.label(it.method) + " " + money(it.amount) }
                        toast("اتقفلت الجلسة — فاتورة رقم " + res.first + " · " + paidTxt + " ج.م")
                        // الفاتورة بتطبع على طول بعد التحصيل — لو مفيش طابعة الرسالة بتظهر للكاشير
                        Thread {
                            val inv = store.db.invoices.firstOrNull { it.id == res.first }
                            if (inv != null) {
                                val img = pos.print.Receipt.render(inv, store.db.settings.shopName,
                                    logo = Logo.buffered(store.db.settings.logoPng), brandMode = store.db.settings.brandMode,
                                    acctBal = if (inv.customerId.isNotBlank()) store.balanceAsOf(inv.customerId, inv.ts) else null,
                                    opts = pos.print.PrintOpts.of(store.db.settings))
                                val perr = pos.print.Printers.print(img, store.db.settings, silent = true,
                                    noPrinter = "الفاتورة اتسجلت — مفيش طابعة موصولة")
                                if (perr != null) toast(perr)
                            }
                        }.start()
                        onClose()
                    }
                }
                PrimaryBtn("اقفل وحاسب " + money(needNow) + " ج.م", {
                    if (byPersons) {
                        val parts = pShares.mapNotNull { r ->
                            val a = Math.round((r.amount.toDoubleOrNull() ?: 0.0) * 100.0) / 100.0
                            if (a > 0.004) PayPart(r.method, a, 0.0, "", r.person) else null
                        }
                        val sum = Math.round(parts.sumOf { it.amount } * 100.0) / 100.0
                        if (parts.isEmpty()) settleErr = "مفيش أنصبة — اكتب عدد الأفراد ودوس «قسّم بالتساوي»"
                        else if (Math.abs(sum - needNow) > 0.011) {
                            val gap = Math.round((needNow - sum) * 100.0) / 100.0
                            settleErr = "الأنصبة " + money(sum) + " والمطلوب " + money(needNow) + " — " + if (gap > 0) "ناقص " + money(gap) + " ج.م" else "زيادة " + money(-gap) + " ج.م"
                        } else settleNow(parts, parts.maxByOrNull { it.amount }?.method ?: Pay.CASH)
                    }
                    else if (!splitOn) settleNow(emptyList(), payMethod)
                    else {
                        val parts = splitAmts.entries.mapNotNull { en ->
                            val a = Math.round((en.value.toDoubleOrNull() ?: 0.0) * 100.0) / 100.0
                            if (a > 0.004) PayPart(en.key, a, 0.0, (splitRefs[en.key] ?: "").trim()) else null
                        }
                        val sum = Math.round(parts.sumOf { it.amount } * 100.0) / 100.0
                        if (parts.isEmpty()) settleErr = "التقسيم فاضي — اكتب مبلغ لكل طريقة"
                        else if (Math.abs(sum - needNow) > 0.011) {
                            val gap = Math.round((needNow - sum) * 100.0) / 100.0
                            settleErr = "المقسوم " + money(sum) + " والمطلوب " + money(needNow) + " — " +
                                if (gap > 0) "ناقص " + money(gap) + " ج.م" else "زيادة " + money(-gap) + " ج.م — اترجّع للعميل"
                        }
                        else settleNow(parts, parts.maxByOrNull { it.amount }?.method ?: Pay.CASH)
                    }
                }, Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(14)))
                HLine()
                Spacer(Modifier.height(dp(10)))
                if (!confirmCancel) {
                    GhostBtn("إلغاء الجلسة", {
                        if (!canCancel) toast("إلغاء الجلسة محتاج صلاحية «إلغاء جلسة بلايستيشن» من المدير")
                        else confirmCancel = true
                    }, Modifier.width(dp(220)), height = 50)
                } else {
                    Text("سبب الإلغاء (إجباري) — الأصناف هترجع للمخزون والجلسة تتقفل من غير فاتورة", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(reason, { reason = it.take(120) }, "ليه بنلغي الجلسة؟", Modifier.fillMaxWidth(), 54)
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        GhostBtn("أيوه الغي الجلسة", {
                            val err = store.psCancelSession(live.id, reason, user.name)
                            if (err != null) toast(err)
                            else {
                                val all = live.lines.map { pos.print.Buffet.Line(it.name, it.qty) }
                                Thread {
                                    val warn = pos.print.Buffet.send(store, live, all, "cancel")
                                    if (warn != null) toast(warn)
                                }.start()
                                toast("الجلسة اتلغت ورجعت الأصناف للمخزون — ورقة إلغاء للبوفيه")
                                onClose()
                            }
                        }, Modifier.width(dp(240)), height = 52)
                        GhostBtn("رجوع", { confirmCancel = false; reason = "" }, Modifier.width(dp(140)), height = 52)
                    }
                }
            }
        }
    )
}
