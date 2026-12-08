package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.CsvCheck
import pos.data.CsvItems
import pos.data.ImportResult
import pos.data.Store
import pos.data.money
import java.io.File

/**
 * استيراد أصناف من ملف CSV — البقالة والمحلات اللي بتجهز أصنافها في إكسل.
 * التدفق: كود مدير ← اختيار الملف ← معاينة (عدد الصفوف + أول ١٠ صفوف + التحذيرات) ← استيراد ← تقرير.
 */
@Composable
fun CsvItemsCard(store: Store, toast: (String) -> Unit) {
    var ask by remember { mutableStateOf("") }          // "import" | "export" | "template"
    var pin by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf("") }
    var checks by remember { mutableStateOf<List<CsvCheck>?>(null) }
    var updateMode by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ImportResult?>(null) }

    CardBox(Modifier.fillMaxWidth()) {
        Text("أصناف من ملف CSV", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(4)))
        Text(
            "ملف إكسل محفوظ CSV أو ملف من أي برنامج تاني. الأعمدة: الباركود (اختياري)، الاسم، القسم، الوحدة، سعر البيع، سعر الشراء، الكمية — وأي عمود زيادة بيتجاهل. بيقبل ملفات Excel العربي (ANSI) و UTF-8.",
            color = Pal.ink2, fontSize = fs(15), fontFamily = Body
        )
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            GhostBtn("استيراد أصناف", { ask = "import" }, Modifier.width(dp(190)), height = 50)
            GhostBtn("تصدير الأصناف", { ask = "export" }, Modifier.width(dp(170)), height = 50)
            GhostBtn("قالب فاضي", { ask = "template" }, Modifier.width(dp(150)), height = 50)
        }
    }

    if (ask.isNotBlank()) {
        val label = when (ask) { "import" -> "استيراد أصناف من CSV"; "export" -> "تصدير الأصناف CSV"; else -> "قالب أصناف CSV" }
        WideAlertDialog(
            width = 560,
            onDismissRequest = { ask = ""; pin = ""; toast("اتلغى — مفيش حاجة اتعملت") },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "كمّل", onClick = {
                    val e = store.managerGate(pin)
                    if (e != null) toast(e + " — مفيش حاجة اتعملت")
                    else {
                        val what = ask; ask = ""; pin = ""
                        if (what == "import") pick = true
                        else if (what == "export") {
                            val f = CsvItems.exportItems(store)
                            toast("اتصدّر: " + f.absolutePath)
                        } else {
                            val f = CsvItems.template(store)
                            toast("القالب اتحفظ: " + f.absolutePath)
                        }
                    }
                }) { Text("كمّل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { ask = ""; pin = ""; toast("اتلغى — مفيش حاجة اتعملت") }) {
                Text("إلغاء", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink2) } },
            title = { Text(label, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("الاستيراد والتصدير بكود مدير.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Text("كود المدير", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4) }, "٤ أرقام", Modifier.width(dp(220)), height = 58, keyboardNumbers = true, password = true)
                }
            })
    }

    if (pick) {
        CsvPickDialog(store, onClose = { pick = false }, onPicked = { f ->
            pick = false
            val rows = runCatching { CsvItems.parse(CsvItems.decode(f.readBytes())) }.getOrElse { emptyList() }
            if (rows.isEmpty()) { toast("الملف فاضي أو مش CSV — اتأكد من الملف"); return@CsvPickDialog }
            fileName = f.name
            updateMode = false
            checks = CsvItems.check(store, rows, false)
        })
    }

    val list = checks
    if (list != null) {
        CsvPreviewDialog(
            store = store, fileName = fileName, checks = list, updateMode = updateMode,
            onMode = { m -> updateMode = m; checks = CsvItems.check(store, list.map { it.row }, m) },
            onClose = { checks = null; toast("اتلغى — مفيش حاجة اتسجلت") },
            onConfirm = {
                val file = File(store.dir, "import.csv")
                // بنعيد القراءة من نفس الصفوف اللي اتعرضت في المعاينة
                val rows = list.map { it.row }
                val r = CsvItems.runRows(store, fileName, rows, updateMode)
                checks = null
                result = r
            }
        )
    }

    result?.let { r ->
        ImportReportDialog(store, r, onClose = { result = null }, onNewBarcode = { toast("الباركود موجود بالفعل — اطبع من كارت الصنف") })
    }
}

/** اختيار ملف CSV: ملفات المجلدات المعتادة، أو من أي مكان */
@Composable
private fun CsvPickDialog(store: Store, onClose: () -> Unit, onPicked: (File) -> Unit) {
    val files = remember {
        val dirs = listOf(
            File(store.dir, "exports"),
            File(System.getProperty("user.home") ?: ".", "Downloads"),
            File(System.getProperty("user.home") ?: ".", "Desktop")
        )
        dirs.flatMap { d -> (d.listFiles() ?: emptyArray()).filter { it.isFile && (it.name.lowercase().endsWith(".csv") || it.name.lowercase().endsWith(".txt")) } }
            .distinctBy { it.absolutePath }
            .sortedByDescending { it.lastModified() }
            .take(40)
    }
    WideAlertDialog(
        width = 720,
        onDismissRequest = onClose,
        containerColor = Pal.sand, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink2) } },
        title = { Text("استيراد أصناف — اختار ملف CSV", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(672)).heightIn(max = dp(500))) {
                if (files.isEmpty()) Text("مفيش ملفات CSV في مجلدات exports والتنزيلات — استخدم «ملف من مكان تاني».", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(340))) {
                    files.forEach { f ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).clickable { onPicked(f) }.padding(vertical = dp(8), horizontal = dp(10))) {
                            Text(f.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text(f.parentFile?.absolutePath ?: "", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(8)))
                GhostBtn("ملف من مكان تاني…", {
                    val dlg = java.awt.FileDialog(null as java.awt.Frame?, "اختار ملف CSV", java.awt.FileDialog.LOAD)
                    dlg.filenameFilter = java.io.FilenameFilter { _, n -> n.lowercase().endsWith(".csv") || n.lowercase().endsWith(".txt") }
                    dlg.isVisible = true
                    val d = dlg.directory; val n = dlg.file
                    if (d != null && n != null) onPicked(File(d, n))
                }, Modifier.width(dp(260)), height = 50)
            }
        }
    )
}

/** المعاينة قبل الاستيراد: عدد الصفوف، أول ١٠ صفوف زي ما هيتسجلوا، والتحذيرات، وقرار الباركود الموجود */
@Composable
private fun CsvPreviewDialog(
    store: Store,
    fileName: String,
    checks: List<CsvCheck>,
    updateMode: Boolean,
    onMode: (Boolean) -> Unit,
    onClose: () -> Unit,
    onConfirm: () -> Unit
) {
    val adds = checks.count { it.action == "add" }
    val upd = checks.count { it.action == "update" }
    val skips = checks.count { it.action == "skip" }
    val warns = checks.count { it.warnings.isNotEmpty() }
    val existing = checks.count { it.existingId.isNotBlank() }
    WideAlertDialog(
        width = 980,
        onDismissRequest = onClose,
        containerColor = Pal.sand, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "استورد", onClick = onConfirm) { Text("استورد " + (adds + upd) + " صنف", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink2) } },
        title = { Text("معاينة الاستيراد — " + fileName, fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(932)).heightIn(max = dp(560))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(16))) {
                    Text("صفوف الملف: ${checks.size}", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("هيتضاف: $adds", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (upd > 0) Text("هيتحدّث: $upd", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("هيتخطى: $skips", color = if (skips > 0) Pal.red else Pal.ink2, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (warns > 0) Text("تحذيرات: $warns", color = Pal.red, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                Spacer(Modifier.height(dp(6)))
                Text("أول " + minOf(10, checks.size) + " صف زي ما هيتسجلوا في المخزون:", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(4)))
                Row(Modifier.fillMaxWidth().background(Pal.chipBg).padding(horizontal = dp(8), vertical = dp(6))) {
                    listOf("الاسم" to 2.2f, "القسم" to 1.2f, "الوحدة" to 1f, "بيع" to 0.8f, "شراء" to 0.8f, "كمية" to 0.8f, "الباركود" to 1.5f, "القرار" to 1.6f).forEach { (t, w) ->
                        Text(t, color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(w))
                    }
                }
                ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(240))) {
                    checks.take(10).forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = dp(8), vertical = dp(5)), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.name.ifBlank { "—" }, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(2.2f), maxLines = 1)
                            Text(c.group, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1.2f), maxLines = 1)
                            Text(unitArOf(c.unit), color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(money(c.sale), color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(0.8f), maxLines = 1)
                            Text(money(c.buy), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(0.8f), maxLines = 1)
                            Text(if (c.unit == "piece") c.qty.toString() else (c.qty.toDouble() / if (c.unit == "m") 100 else 1000).toString(), color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(0.8f), maxLines = 1)
                            Text(c.barcode.ifBlank { "—" }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1.5f), maxLines = 1)
                            val (txt, col) = when (c.action) {
                                "add" -> "هيتضاف" to Pal.tealDeep
                                "update" -> "هيتحدّث" to Pal.tealDeep
                                else -> "اتخطى: " + c.why to Pal.red
                            }
                            Text(txt, color = col, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1.6f), maxLines = 2)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(8)))
                if (existing > 0) {
                    Text("في $existing صنف موجود بالفعل بنفس الباركود — تحب تعمل فيهم إيه؟", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        ModeBtn("اتخطى (المعتاد)", !updateMode) { onMode(false) }
                        ModeBtn("حدّث السعر والكمية", updateMode) { onMode(true) }
                    }
                    Spacer(Modifier.height(dp(6)))
                }
                val warnRows = checks.filter { it.warnings.isNotEmpty() }
                if (warnRows.isNotEmpty()) {
                    Text("تحذيرات (الملف هيتستورد عادي، بس شوفها):", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    ScrollCol(Modifier.fillMaxWidth().heightIn(max = dp(120))) {
                        warnRows.take(30).forEach { c ->
                            Text("• صف ${c.row.line} «${c.name}»: " + c.warnings.joinToString(" — "), color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.padding(vertical = dp(2)))
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun ModeBtn(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(dp(12)))
            .background(if (on) Pal.tealSoft else Pal.chipBg)
            .clickable { onClick() }
            .padding(horizontal = dp(16), vertical = dp(12)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text((if (on) "✓ " else "") + label, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

private fun unitArOf(u: String): String = when (u) { "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "قطعة" }
