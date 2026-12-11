package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.Store
import kotlinx.serialization.json.*

private fun openUrl(url: String) {
    try { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } catch (_: Throwable) {}
}

/** كارت النسخ الاحتياطي على جوجل في الإعدادات */
@Composable
fun BackupCard(store: Store, toast: (String) -> Unit) {
    val b = store.backup
    var tick by remember { mutableStateOf(0) }
    var working by remember { mutableStateOf("") }
    var id by remember { mutableStateOf(b.cfg.clientId) }
    var secret by remember { mutableStateOf("") }
    var confirmRestore by remember { mutableStateOf(false) }
    var showClient by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { }
    @Suppress("UNUSED_EXPRESSION") tick

    fun run(label: String, f: () -> String?) {
        if (working.isNotEmpty()) return
        working = label
        Thread {
            val err = f()
            working = ""
            tick++
            toast(err ?: "تمام")
        }.start()
    }

    CardBox(Modifier.fillMaxWidth()) {
        Text("نسخة احتياطية على جوجل درايف", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(6)))
        Text("الشغل بيفضل على الجهاز وبيشتغل من غير نت. النسخة بتترفع لوحدها كل شوية على حساب جوجل بتاع المحل، في مكان مخفي مش بيظهر في ملفات الدرايف.",
            color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(10)))
        if (!b.hasClient || showClient) {
            Text("خطوة الإعداد (مرة واحدة): الصق Client ID و Client Secret من Google Cloud.", color = Pal.ink, fontSize = fs(16), fontFamily = Body)
            Spacer(Modifier.height(dp(6)))
            BigField(id, { id = it.trim() }, "Client ID", Modifier.fillMaxWidth(), height = 54)
            Spacer(Modifier.height(dp(6)))
            BigField(secret, { secret = it.trim() }, "Client Secret", Modifier.fillMaxWidth(), height = 54, password = true)
            Spacer(Modifier.height(dp(8)))
            GhostBtn("حفظ", {
                if (id.isBlank() || secret.isBlank()) toast("اكتب الاتنين")
                else if (b.setClient(id, secret)) { secret = ""; showClient = false; tick++; toast("اتحفظ") }
                else toast("مقدرتش أحفظ إعدادات جوجل على القرص — اتأكد من مساحة القرص وحاول تاني")
            }, Modifier.width(dp(160)), height = 50)
        } else if (!b.signedIn) {
            GhostBtn(if (working == "signin") "استنى... كمّل في المتصفح" else "ربط حساب جوجل", {
                run("signin") { b.signIn { openUrl(it) } }
            }, Modifier.width(dp(260)), height = 54)
            if (!b.builtInClient) {
                Spacer(Modifier.height(dp(8)))
                GhostBtn("تغيير Client ID", { showClient = true }, Modifier.width(dp(200)), height = 44)
            }
        } else {
            Text("مربوط بحساب: ${b.cfg.email.ifBlank { "جوجل" }}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(4)))
            val last = if (b.cfg.lastOk.isBlank()) "لسه ما اتعملتش نسخة" else "آخر نسخة: " + b.cfg.lastOk.replace("T", " ").take(16)
            Text(last, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Text(if (b.lastSummary.isBlank()) "ملخص الموبايل: لسه ما اتبعتش (بيتبعت مع أول نسخة)" else "ملخص الموبايل: " + b.lastSummary.replace("T", " ").take(16), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            if (b.lastSummaryError.isNotBlank()) Text("ملخص الموبايل فشل: ${b.lastSummaryError}", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            Text(if (b.lastPo.isBlank()) "طلبات التوريد: لسه ما اتزامنتش" else "طلبات التوريد: " + b.lastPo.replace("T", " ").take(16), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            if (b.lastPoError.isNotBlank()) Text("مزامنة الطلبات فشلت: ${b.lastPoError}", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            if (b.lastNewSupplierError.isNotBlank()) Text("مزامنة الموردين الجداد فشلت: ${b.lastNewSupplierError}", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            if (b.lastNewSupplierSync.isNotBlank()) Text("آخر فحص لموردين الموبايل: ${b.lastNewSupplierSync}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            if (b.cfg.lastError.isNotBlank()) Text("آخر محاولة فشلت: ${b.cfg.lastError} (هيحاول تاني لوحده)", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                GhostBtn(if (working == "backup") "بيرفع..." else "انسخ دلوقتي", { run("backup") { b.backupNow() } }, Modifier.width(dp(200)), height = 54)
                GhostBtn(if (working == "sync") "بيزامن..." else "زامن دلوقتي", { run("sync") {
                    val errs = listOfNotNull(b.syncOrders(), b.syncCounts(), b.syncNewItems(), b.syncNewSuppliers()); b.publishSummaryNow(); errs.firstOrNull()
                } }, Modifier.width(dp(200)), height = 54)
                GhostBtn("استرجاع آخر نسخة", { confirmRestore = true }, Modifier.width(dp(230)), height = 54)
                GhostBtn("فصل الحساب", { b.signOut(); tick++ }, Modifier.width(dp(170)), height = 54)
            }
        }
    }
    if (confirmRestore) {
        WideAlertDialog(
            width = 168,
            onDismissRequest = { confirmRestore = false },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "استرجع", onClick = {
                    confirmRestore = false
                    run("restore") {
                        val (text, err) = b.fetchLatest()
                        if (text == null) err else store.restoreFrom(text)
                    }
                }) { Text("استرجع", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { confirmRestore = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("استرجاع النسخة؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("بيانات الجهاز دلوقتي هتتبدل بآخر نسخة على جوجل. بنحتفظ بنسخة من الحالي على الجهاز قبل الاستبدال.", fontSize = fs(18), fontFamily = Body) }
        )
    }
}

/**
 * النسخ المحلية على الجهاز: نسخة دلوقتي، وكل نسخة بأرقامها، واسترجاع بمعاينة قبل التأكيد.
 * الاسترجاع المتجرب: بيقول أرقام النسخة وأرقام الجهاز قبل ما يستبدل، وبعدها بيقول اللي رجع.
 */
@Composable
fun LocalBackupsCard(store: Store, toast: (String) -> Unit) {
    var tick by remember { mutableStateOf(0) }
    var pick by remember { mutableStateOf<pos.data.BackupInfo?>(null) }
    val list = remember(tick, store.db.invoices.size, store.db.items.size, store.db.shifts.size) { store.localBackupList(6) }
    val live = store.liveSummary()
    CardBox(Modifier.fillMaxWidth()) {
        Text("النسخ المحلية على الجهاز", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(6)))
        Text("نسخة كاملة بتتحفظ على الجهاز كل ساعة وكل يوم، وبتتحفظ كمان قبل أي استرجاع. الاسترجاع بيوريك أرقام النسخة وأرقام الجهاز قبل ما يستبدل.",
            color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            GhostBtn("نسخة دلوقتي", {
                val err = store.backupNowLocal()
                toast(err ?: "اتعملت نسخة على الجهاز")
                tick++
            }, Modifier.width(dp(200)), height = 52)
            Text("الجهاز دلوقتي: " + live.numbers, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        Spacer(Modifier.height(dp(10)))
        list.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(b.whenTs, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(150)))
                Text(b.numbers, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                Text("${b.sizeKb} ك.ب", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(90)))
                GhostBtn("استرجاع", { pick = b }, Modifier.width(dp(130)), height = 44)
            }
        }
        if (list.isEmpty()) Text("مفيش نسخ محلية لسه — اضغط «نسخة دلوقتي».", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
    }
    val p = pick
    if (p != null) {
        WideAlertDialog(width = 640,
            onDismissRequest = { pick = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "استرجع", onClick = {
                    val err = store.restoreFromLocal(p.file)
                    pick = null
                    tick++
                    toast(err ?: ("رجعت النسخة — الجهاز دلوقتي: " + store.liveSummary().numbers))
                }) { Text("استرجع", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(onClick = { pick = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("استرجاع نسخة؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(600)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("النسخة (${p.whenTs}): ${p.numbers}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("الجهاز دلوقتي: ${live.numbers}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Text("لو استرجعت، بيانات الجهاز هتتبدل بالنسخة. بنحتفظ بالحالي في ملف جنبه (shop-before-restore) لو حبيت ترجع.", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                }
            })
    }
}

/** معاينة نسخة: (تاريخ آخر فاتورة، عدد الفواتير) من نص JSON */
private fun backupPreview(text: String): Pair<String, Int> = try {
    val o = kotlinx.serialization.json.Json.parseToJsonElement(text).jsonObject
    val invs = o["invoices"]?.jsonArray ?: return "تاريخ غير معروف" to 0
    val last = invs.mapNotNull { it.jsonObject["ts"]?.jsonPrimitive?.contentOrNull }.maxOrNull() ?: ""
    (if (last.isBlank()) "تاريخ غير معروف" else last.replace("T", " ").take(16)) to invs.size
} catch (_: Throwable) { "تاريخ غير معروف" to 0 }

/** في شاشة أول تشغيل: استرجاع محل قديم من جوجل بدل ما تبدأ من الصفر */
@Composable
fun RestoreFromGoogle(store: Store) {
    val b = store.backup
    var working by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var fetched by remember { mutableStateOf<String?>(null) }
    var fetchedInfo by remember { mutableStateOf("" to 0) }
    @Suppress("UNUSED_EXPRESSION") tick
    GhostBtn("عندي نسخة على جوجل: دخول واسترجاع", { open = !open }, Modifier.fillMaxWidth(), height = 52)
    if (open) {
        Spacer(Modifier.height(dp(8)))
        if (!b.hasClient) {
            BigField(id, { id = it.trim() }, "Client ID", Modifier.fillMaxWidth(), height = 52)
            Spacer(Modifier.height(dp(6)))
            BigField(secret, { secret = it.trim() }, "Client Secret", Modifier.fillMaxWidth(), height = 52, password = true)
            Spacer(Modifier.height(dp(6)))
            GhostBtn("حفظ", { if (id.isNotBlank() && secret.isNotBlank()) { b.setClient(id, secret); tick++ } else msg = "اكتب الاتنين" }, Modifier.fillMaxWidth(), height = 46)
        } else if (fetched == null) {
            GhostBtn(if (working.isNotEmpty()) "استنى... $working" else "سجّل دخول جوجل وهات آخر نسخة", {
                if (working.isEmpty()) {
                    working = "كمّل في المتصفح"; msg = ""
                    Thread {
                        var err = b.signIn { openUrl(it) }
                        if (err == null) {
                            working = "بنحضّر النسخة"
                            val (text, e) = b.fetchLatest()
                            if (text == null) err = e else { fetched = text; fetchedInfo = backupPreview(text) }
                        }
                        working = ""
                        msg = err ?: ""
                    }.start()
                }
            }, Modifier.fillMaxWidth(), height = 52)
        } else {
            // تأكيد قبل الاسترجاع: تاريخ النسخة وعدد فواتيرها، وتنبيه لو فيه بيانات على الجهاز
            Text("لقيت نسخة: ${fetchedInfo.first} · فيها ${fetchedInfo.second} فاتورة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(4)))
            Text(if (store.db.invoices.isNotEmpty()) "تنبيه: فيه بيانات على الجهاز دلوقتي — الاسترجاع هيستبدلها بالنسخة (بنحتفظ بالحالية على الجهاز)." else "النسخة هتتنزّل مكان الإعداد الفاضي الحالي.",
                color = if (store.db.invoices.isNotEmpty()) Pal.red else Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                GhostBtn(if (working.isNotEmpty()) "بيسترجع..." else "استرجع النسخة دي", {
                    if (working.isEmpty()) {
                        working = "بيسترجع"; msg = ""
                        Thread {
                            val err = store.restoreFrom(fetched!!)
                            working = ""
                            if (err != null) msg = err else fetched = null
                        }.start()
                    }
                }, Modifier.weight(1f), height = 52)
                GhostBtn("إلغاء", { fetched = null }, Modifier.width(dp(120)), height = 52)
            }
        }
        if (msg.isNotEmpty()) {
            Spacer(Modifier.height(dp(6)))
            Text(msg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
    }
}
