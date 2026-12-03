package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.Pay
import pos.data.Store
import pos.data.User
import java.util.UUID

@Composable
fun SettingsScreen(store: Store, toast: (String) -> Unit) {
    val s = store.db.settings
    val users = store.db.users
    var edit by remember { mutableStateOf<User?>(null) }
    var creating by remember { mutableStateOf(false) }
    var groupEdit by remember { mutableStateOf<String?>(null) }
    var groupNew by remember { mutableStateOf(false) }

    fun toggle(method: String, on: Boolean) {
        if (!on && store.enabledMethods().size <= 1 && store.enabledMethods().contains(method)) {
            toast("لازم تفضل طريقة دفع واحدة على الأقل شغالة")
            return
        }
        store.setPayMethod(method, on)
        toast(if (on) "${Pay.label(method)} اتفتحت" else "${Pay.label(method)} اتقفلت ومش هتظهر للكاشير")
    }

    ScrollCol(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("الإعدادات", "ظبط المحل مرة واحدة — طرق الدفع والحسابات")
        Spacer(Modifier.height(dp(18)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("نوع النشاط", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("بيظبط الألوان والمجموعات والأصناف بالوزن. اللي مش بتاع النوع بيختفي من الشاشات.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            BusinessTypeChooser(store, toast)
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("شعار المحل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("ارفع الشعار مرة واحدة: بيظهر فوق في الشاشة وعلى الفاتورة المطبوعة، وبيتبعت لتابلت الأسعار على درايف.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(12)), verticalAlignment = Alignment.CenterVertically) {
                if (store.db.settings.logoPng.isNotBlank()) LogoImage(store.db.settings.logoPng, 96)
                PrimaryBtn(if (store.db.settings.logoPng.isBlank()) "اختار صورة الشعار" else "غيّر الشعار", {
                    val b = Logo.pick()
                    if (b != null) { store.setLogo(b); toast("الشعار اتحفظ") } else toast("⚠️ مقدرتش أقرا الصورة دي")
                }, Modifier.width(dp(240)), height = 56)
                if (store.db.settings.logoPng.isNotBlank()) GhostBtn("شيل الشعار", { store.setLogo(""); toast("الشعار اتشال") }, Modifier.width(dp(170)), height = 56)
            }
            Spacer(Modifier.height(dp(14)))
            Text("الشكل اللي يظهر (على الشاشة والفاتورة وتابلت الأسعار)", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                listOf("both" to "صورة واسم", "image" to "صورة بس", "name" to "اسم بس").forEach { (k, n) ->
                    Chip(n, store.db.settings.brandMode == k, { store.setBrandMode(k); toast("اتغيّر: $n") })
                }
            }
            if (store.db.settings.logoPng.isBlank() && store.db.settings.brandMode != "name") {
                Spacer(Modifier.height(dp(6)))
                Text("لسه مفيش صورة، فهيظهر الاسم لحد ما ترفع الشعار.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            var pairPin by remember { mutableStateOf("") }
            var pairOk by remember { mutableStateOf<User?>(null) }
            var pairCode by remember { mutableStateOf("") }
            val paired = store.db.settings.pairKey.isNotBlank()
            Text("ربط موبايل المدير", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("الموبايل بيبعت أوامر (أسعار وأصناف) متوقعة بمفتاح خاص بالمحل. ولّد كود هنا واكتبه في الموبايل خلال 10 دقايق. الكود مابيتحفظش على درايف خالص.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            if (paired) Text("فيه موبايل مربوط دلوقتي. توليد كود جديد بيلغي القديم فورًا.", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            if (pairCode.isNotBlank()) {
                Spacer(Modifier.height(dp(8)))
                Text(pairCode, color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text("اكتب الكود ده في الموبايل خلال 10 دقايق — مش هيظهر تاني.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(8)))
            BigField(pairPin, { v -> pairPin = v.filter { c -> c.isDigit() }.take(4); pairOk = store.tryManagerPin(pairPin) }, "كود المدير", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true, password = true)
            if (pairPin.length >= 4 && pairOk == null) Text("الكود مش صح", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                PrimaryBtn("ولّد كود ربط جديد", { pairCode = store.rotatePairKey(); toast("اتولد كود جديد — اكتبه في الموبايل خلال 10 دقايق") }, Modifier.width(dp(240)), height = 56, enabled = pairOk != null)
                if (paired) GhostBtn("إلغاء الاقتران", { store.revokePairKey(); pairCode = ""; toast("الاتصال بالموبايل اتلغى") }, Modifier.width(dp(190)), height = 56, enabled = pairOk != null)
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("كيبورد على الشاشة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("لوحة أرقام كبيرة وحروف عربي بتظهر لما تضغط على أي خانة، علشان تشتغل بالماوس أو اللمس بس. الإعداد ده على الجهاز ده بس.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            MethodRow("الكيبورد على الشاشة", if (Kb.enabled) "شغال" else "مقفول", Kb.enabled) { Kb.turn(!Kb.enabled) }
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("حجم الكيبورد", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                listOf("صغير", "وسط", "كبير").forEachIndexed { i, n ->
                    val on = Kb.size == i
                    Box(Modifier.clip(RoundedCornerShape(dp(10))).background(if (on) Pal.tealBtn else Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))).clickable { Kb.pickSize(i) }
                        .padding(horizontal = dp(18), vertical = dp(10)), contentAlignment = Alignment.Center) {
                        Text(n, color = if (on) Pal.onAccent else Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        if (s.businessType != "mobile") CardBox(Modifier.fillMaxWidth()) {
            Text("أصناف بالوزن أو اللتر والهالك", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("للبقالة ومحلات الألبان والجبن. لما تفتحها بيظهر نوع الوحدة (كيلو/لتر) في الصنف، وزرار «هالك». لو مقفولة، محدش بيشوف حاجة منها.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            MethodRow("الأصناف بالوزن واللتر", if (s.looseItems) "شغالة" else "مقفولة", s.looseItems) { store.updateSettings { it.copy(looseItems = !it.looseItems) } }
            if (s.looseItems) {
                Spacer(Modifier.height(dp(12)))
                Text("شكل باركود الميزان (13 رقم): البادئة، ثم كود الصنف، ثم القيمة. كود الصنف هو «الباركود» المسجل على الصنف.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    var pre by remember { mutableStateOf(s.scalePrefix) }
                    var cl by remember { mutableStateOf(s.scaleCodeLen.toString()) }
                    var vl by remember { mutableStateOf(s.scaleValLen.toString()) }
                    BigField(vl, { vl = it.filter { c -> c.isDigit() }.take(2); vl.toIntOrNull()?.let { n -> store.updateSettings { st -> st.copy(scaleValLen = n.coerceIn(1, 8)) } } }, "أرقام القيمة", Modifier.width(dp(150)), height = 54, keyboardNumbers = true)
                    BigField(cl, { cl = it.filter { c -> c.isDigit() }.take(2); cl.toIntOrNull()?.let { n -> store.updateSettings { st -> st.copy(scaleCodeLen = n.coerceIn(1, 8)) } } }, "أرقام الكود", Modifier.width(dp(150)), height = 54, keyboardNumbers = true)
                    BigField(pre, { pre = it.filter { c -> c.isDigit() }.take(3); store.updateSettings { st -> st.copy(scalePrefix = pre) } }, "البادئة", Modifier.width(dp(120)), height = 54, keyboardNumbers = true)
                    Chip("سعر بالقرش", s.scaleMode == "price", { store.updateSettings { it.copy(scaleMode = "price") } })
                    Chip("وزن بالجرام", s.scaleMode == "weight", { store.updateSettings { it.copy(scaleMode = "weight") } })
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        Row(Modifier.fillMaxWidth()) {
            CardBox(Modifier.weight(1f)) {
                Text("طرق الدفع", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text(
                    "الطرق اللي شغالة بتظهر في شاشة الدفع. كل فاتورة بتتسجل بطريقتها، وآخر اليوم بيجمع كل طريقة لوحدها: الكاش اللي في الدرج مقابل التحويلات.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                Spacer(Modifier.height(dp(14)))
                MethodRow("كاش", "العميل بيدفع كاش، والبرنامج بيحسب الباقي", s.payCash) { toggle(Pay.CASH, !s.payCash) }
                HLine()
                MethodRow("فودافون كاش", "تحويل على محفظة المحل — من غير باقي", s.payVodafone) { toggle(Pay.VODAFONE, !s.payVodafone) }
                HLine()
                MethodRow("إنستاباي", "تحويل بنكي فوري على حساب المحل", s.payInstapay) { toggle(Pay.INSTAPAY, !s.payInstapay) }
                HLine()
                MethodRow("فيزا", "ماكينة الكارت — للمحلات اللي عندها ماكينة", s.payVisa) { toggle(Pay.VISA, !s.payVisa) }
                HLine()
                MethodRow("طباعة تلقائية بعد البيع", "الفاتورة بتتطبع على طابعة ويندوز الافتراضية بعد كل بيع ناجح", s.autoPrint) { store.updateSettings { it.copy(autoPrint = !it.autoPrint) } }
            }
            Spacer(Modifier.width(dp(16)))
            CardBox(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الحسابات والكودات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    GhostBtn("إضافة موظف +", { creating = true }, Modifier.width(dp(170)), height = 50)
                }
                Spacer(Modifier.height(dp(6)))
                Text(
                    "كل واحد بيدخل بكوده (4 أرقام). غيّر الكود لو حد عرفه، وغيّر الاسم لو حبيت.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                Spacer(Modifier.height(dp(10)))
                ScrollCol(Modifier.heightIn(max = dp(230))) {
                    users.forEach { u ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(9)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(u.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(
                                    (if (u.role == "manager") "مدير — صلاحيات كاملة" else "موظف — بيع وإرجاع" + (if (u.canReceive) " + استلام" else "") + (if (u.canSupReturn) " + مرتجع مورد" else "") + (if (u.canExpense) " + مصروف" else "")) + " · اسم الدخول ${u.username} · الكود محفوظ مشفرًا",
                                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body
                                )
                            }
                            GhostBtn("تعديل", { edit = u }, Modifier.width(dp(100)), height = 46)
                        }
                        HLine()
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("مجموعات الأصناف", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text("دوس على مجموعة عشان تغيّر اسمها أو تمسحها. لو مسحتها أصنافها بتروح «أخرى».", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                (store.allGroups.map { it as String? } + listOf<String?>(null)).chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        row.forEach { g ->
                            if (g == null) Chip("+ مجموعة جديدة", false, { groupNew = true })
                            else Chip(g, false, { groupEdit = g }, badge = store.groupCount(g).toString())
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(14)))
        BackupCard(store, toast)
        Spacer(Modifier.height(dp(14)))
        CardBox(Modifier.fillMaxWidth()) {
            Text(
                "ملاحظة: الإعدادات دي للمحل كله، وأي حد بيدخل بحساب مدير يقدر يغيرها. الفواتير القديمة محتفظة بطريقتها زي ما كانت.",
                color = Pal.ink2, fontSize = fs(15), fontFamily = Body
            )
        }
    }

    if (groupNew || groupEdit != null) {
        GroupDialog(store, groupEdit, onDismiss = { groupNew = false; groupEdit = null }, toast = toast)
    }

    if (edit != null || creating) {
        UserDialog(
            store = store,
            user = edit,
            onDismiss = { edit = null; creating = false },
            onSaved = { name ->
                edit = null; creating = false
                toast("الحساب «$name» اتحفظ")
            }
        )
    }
}

@Composable
private fun UserDialog(store: Store, user: User?, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    var name by remember { mutableStateOf(user?.name ?: "") }
    var username by remember { mutableStateOf(user?.username ?: "") }
    var pin by remember { mutableStateOf("") }   // فاضي في التعديل = الكود زي ما هو
    var role by remember { mutableStateOf(user?.role ?: "employee") }
    var pRecv by remember { mutableStateOf(user?.canReceive ?: false) }
    var pSup by remember { mutableStateOf(user?.canSupReturn ?: user?.canReceive ?: false) }
    var pCust by remember { mutableStateOf(user?.canCustReturn ?: true) }
    var pExp by remember { mutableStateOf(user?.canExpense ?: false) }
    var pStk by remember { mutableStateOf(user?.canStocktake ?: false) }
    var error by remember { mutableStateOf("") }

    fun save() {
        val n = name.trim()
        if (n.isBlank()) { error = "اكتب الاسم"; return }
        val un = username.trim()
        if (un.isBlank() || un.any { it.isWhitespace() }) { error = "اكتب اسم دخول من غير مسافات"; return }
        if (store.usernameTaken(un, user?.id ?: "")) { error = "اسم الدخول ده مستخدم مع حساب تاني"; return }
        val keepPin = user != null && pin.isBlank()
        if (!keepPin && (pin.length != 4 || pin.any { !it.isDigit() })) { error = if (user == null) "الكود لازم 4 أرقام" else "سيب الكود فاضي لو مش هتغيره، أو اكتب 4 أرقام"; return }
        if (!keepPin && store.pinTaken(pin, user?.id ?: "")) { error = "الكود ده مستخدم مع حساب تاني"; return }
        if (user != null && user.role == "manager" && role != "manager" && store.managersCount() <= 1) {
            error = "لازم يفضل مدير واحد على الأقل"; return
        }
        val id = user?.id ?: "u-" + UUID.randomUUID().toString().substring(0, 6)
        store.upsertUser(User(id = id, name = n, role = role, pin = if (keepPin) user!!.pin else pin, username = un, canReceive = role != "manager" && pRecv, canSupReturn = role != "manager" && pSup, canCustReturn = role == "manager" || pCust, canExpense = role != "manager" && pExp, canStocktake = role != "manager" && pStk))
        onSaved(n)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = { save() }) {
                Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (user == null) "حساب جديد" else "تعديل الحساب", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(420)).heightIn(max = dp(480))) {
                Text("الاسم", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(name, { name = it; error = "" }, "مثال: محمود", Modifier.fillMaxWidth(), height = 52)
                Spacer(Modifier.height(dp(12)))
                Text("اسم الدخول (بدون مسافات)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(username, { username = it.filter { c -> !c.isWhitespace() }; error = "" }, "مثال: mahmoud", Modifier.fillMaxWidth(), height = 52)
                Spacer(Modifier.height(dp(12)))
                Text("الكود (4 أرقام)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); error = "" }, if (user == null) "••••" else "سيبه فاضي لو مش هتغير الكود", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true, password = true)
                Spacer(Modifier.height(dp(12)))
                Text("الصلاحية", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("مدير", role == "manager", { role = "manager"; error = "" }, Modifier.weight(1f))
                    Chip("موظف", role == "employee", { role = "employee"; error = "" }, Modifier.weight(1f))
                }
                if (role == "employee") {
                    Spacer(Modifier.height(dp(12)))
                    Text("صلاحيات الموظف", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("كاشير فقط", false, { pRecv = false; pSup = false; pCust = true; pExp = false; pStk = false }, Modifier.weight(1f))
                        Chip("كاشير + مخزن", false, { pRecv = true; pSup = true; pCust = true; pExp = false; pStk = false }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(6)))
                    Text("البيع متاح دايمًا. علّم على الباقي حسب الحاجة (الأسعار بتتاخد تلقائي من الصنف، وكله بيتسجل باسمه):", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip(if (pRecv) "استلام بضاعة" else "استلام بضاعة", pRecv, { pRecv = !pRecv }, Modifier.weight(1f))
                        Chip(if (pSup) "مرتجع لمورد" else "مرتجع لمورد", pSup, { pSup = !pSup }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(6)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip(if (pCust) "مرتجع عميل" else "مرتجع عميل", pCust, { pCust = !pCust }, Modifier.weight(1f))
                        Chip(if (pExp) "مصروف" else "مصروف", pExp, { pExp = !pExp }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(dp(4)))
                    Text("تعديل الأسعار وحذف الأصناف والتقارير والمكافآت: للمدير بس دايمًا.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(dp(10)))
                    Text(error, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
        }
    )
}

@Composable
private fun MethodRow(name: String, hint: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = dp(12)).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
            Text(hint, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Box(
            Modifier.clip(RoundedCornerShape(dp(10)))
                .background(if (on) Pal.tealSoft else Pal.redSoft)
                .border(BorderStroke(dp(1.2f), if (on) Pal.teal else Pal.red), RoundedCornerShape(dp(10)))
                .padding(horizontal = dp(18), vertical = dp(9))
        ) {
            Text(
                if (on) "شغال" else "مقفول",
                color = if (on) Pal.tealDeep else Pal.red,
                fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
            )
        }
    }
}


@Composable
private fun GroupDialog(store: Store, group: String?, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var name by remember { mutableStateOf(group ?: "") }
    var error by remember { mutableStateOf("") }
    var confirmDel by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                val err = if (group == null) store.addGroup(name) else store.renameGroup(group, name)
                if (err != null) error = err else { toast("اتحفظت: ${name.trim()}"); onDismiss() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = {
            Row {
                if (group != null && group != "أخرى") TextButton(tip = "مسح المجموعة", onClick = { confirmDel = true }) {
                    Text("مسح المجموعة", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                }
                TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) }
            }
        },
        title = { Text(if (group == null) "مجموعة جديدة" else "تعديل المجموعة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(420))) {
                BigField(name, { name = it; error = "" }, "اسم المجموعة", Modifier.fillMaxWidth(), height = 58)
                if (group != null) {
                    Spacer(Modifier.height(dp(8)))
                    Text("فيها ${store.groupCount(group)} صنف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(dp(8)))
                    Text(error, color = Pal.red, fontSize = fs(16), fontFamily = Body)
                }
            }
        }
    )
    if (confirmDel && group != null) {
        AlertDialog(
            onDismissRequest = { confirmDel = false },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "امسح", onClick = { store.deleteGroup(group); toast("اتمسحت: $group"); onDismiss() }) {
                    Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { confirmDel = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح مجموعة «$group»؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("أصنافها (${store.groupCount(group)}) هتنتقل لمجموعة «أخرى».", fontSize = fs(18), fontFamily = Body) }
        )
    }
}
