package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import pos.BuildFlags
import pos.DemoSuper
import pos.data.Store

/**
 * نسخة الاختبار بس: خمس دوسات على سطر الإصدار بتفتح نافذة المالك.
 * النافذة فيها حاجتين: تغيير نوع النشاط، وبيانات التجربة.
 *
 * أقفال الأمان:
 *  - الملف ده مش بيتكومبايل في نسخة العميل خالص (مفيش دوسات ولا نافذة ولا نصوص ولا بيانات).
 *  - تحميل بيانات التجربة بيترفض لو المحل فيه أي بيانات (أصناف/فواتير/عملاء/ورديات/حسابات).
 *  - زراير المسح مقفولة إلا لو المحل نفسه محل تجربة (اتعمل من التحميل ده). محل حقيقي مايتلمسش من هنا.
 *  - المسح كمان محتاج كتابة كلمة «امسح» + تأكيد في ديالوج تاني.
 */
@Composable
fun TrialVersionText(store: Store, text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    var taps by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf(false) }
    Box(modifier.clickable {
        if (!BuildFlags.TEST) return@clickable
        taps += 1
        if (taps >= 5) { taps = 0; open = true }
    }) {
        Text(text, color = color, fontSize = size, fontFamily = Body)
    }
    if (open) TrialWindow(store) { open = false }
}

/** شريط «نسخة تجربة» — بيظهر طول ما فيه بيانات تجربة محمّلة */
@Composable
fun TrialBanner(store: Store, toast: (String) -> Unit) {
    if (!BuildFlags.TEST || !DemoSuper.isDemo(store)) return
    Row(
        Modifier.fillMaxWidth().background(Pal.red).padding(horizontal = dp(14), vertical = dp(7)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "نسخة تجربة — البيانات اللي في البرنامج ده بيانات تجربة مش حقيقية. امسحها من نافذة المالك قبل أي استخدام حقيقي.",
            color = Pal.onAccent, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body
        )
    }
}

@Composable
private fun TrialWindow(store: Store, onClose: () -> Unit) {
    var word by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var askType by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf("") }   // reseed | all
    val db = store.db
    val demo = DemoSuper.isDemo(store)
    val empty = DemoSuper.isEmptyShop(store)
    val wordOk = word.trim() == "امسح"

    if (askType) {
        OwnerTypeSwitchDialog(store, { msg = it }) { askType = false }
        return
    }

    if (pending.isNotBlank()) {
        WideAlertDialog(width = 620,
            onDismissRequest = { pending = "" }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "امسح", onClick = {
                    val what = pending
                    pending = ""
                    msg = if (!DemoSuper.isDemo(store)) "مقفول: المحل مش محل تجربة"
                    else if (what == "reseed") (DemoSuper.reseed(store) ?: "اتمسحت واتحمّلت بيانات تجربة جديدة")
                    else if (DemoSuper.wipeAll(store)) "اتمسح كل حاجة — البرنامج رجع لأول تشغيل" else "مقدرناش نمسح البيانات"
                }) { Text("امسح", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = {
                TextButton(tip = "رجوع", onClick = { pending = "" }) {
                    Text("رجوع", fontSize = fs(18), fontFamily = Body, color = Pal.ink2)
                }
            },
            title = { Text("تأكيد المسح", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Text(
                    if (pending == "reseed") "هتمسح كل البيانات الحالية وترجع بيانات تجربة جديدة من الأول. مفيش رجوع."
                    else "هتمسح كل حاجة: الأصناف والفواتير والعملاء والورديات والحسابات، والبرنامج هيرجع لأول تشغيل. مفيش رجوع.",
                    color = Pal.ink, fontSize = fs(18), fontFamily = Body
                )
            }
        )
        return
    }

    WideAlertDialog(width = 760,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "إغلاق", onClick = onClose) {
                Text("إغلاق", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        title = { Text("نافذة المالك — نسخة تجربة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(700)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text(
                    "المحل: ${db.settings.shopName.ifBlank { "—" }} · الأصناف ${db.items.size} · الفواتير ${db.invoices.size} · العملاء ${db.customers.size} · الحسابات ${db.users.size}",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                )
                Text(
                    if (demo) "بيانات تجربة: محمّلة" else "بيانات تجربة: مش محمّلة",
                    color = if (demo) Pal.red else Pal.tealDeep,
                    fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body
                )
                HLine()
                // ---------- ١) تغيير نوع النشاط ----------
                Text("تغيير نوع النشاط", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text("بيفتح نافذة كود المالك زي الأول، وبيغيّر الشاشات اللي بتظهر بس.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                GhostBtn("افتح تغيير نوع النشاط", { askType = true }, Modifier.width(dp(320)), height = 50)
                HLine()
                // ---------- ٢) بيانات تجربة ----------
                Text("بيانات تجربة (السوبر ماركت)", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Text(
                    if (demo) "المحل ده محل تجربة. المسح متاح."
                    else if (empty) "المحل فاضي — تقدر تحمّل بيانات التجربة."
                    else "المحل فيه بيانات حقيقية، فتحميل بيانات التجربة مقفول. المسح هنا كمان مقفول لأن المحل مش محل تجربة.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                PrimaryBtn("حمّل بيانات تجربة السوبر ماركت", {
                    msg = DemoSuper.seed(store) ?: "اتحمّلت بيانات تجربة السوبر ماركت"
                }, Modifier.width(dp(420)), height = 54, enabled = empty && !demo)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(word, { v -> word = v.take(10); msg = "" }, "اكتب: امسح", Modifier.width(dp(220)), height = 54)
                    GhostBtn("رجّع بيانات التجربة من الأول", {
                        msg = if (!demo) "مقفول: المحل مش محل تجربة" else if (!wordOk) "اكتب كلمة «امسح» في الخانة" else { pending = "reseed"; "" }
                    }, Modifier.width(dp(400)), height = 54)
                }
                GhostBtn("امسح كل حاجة وابدأ من الأول", {
                    msg = if (!demo) "مقفول: المحل مش محل تجربة" else if (!wordOk) "اكتب كلمة «امسح» في الخانة" else { pending = "all"; "" }
                }, Modifier.width(dp(420)), height = 54)
                if (!demo && !empty) Text("الزراير دي مقفولة لأن المحل مش محل تجربة.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                if (msg.isNotBlank()) Text(msg, color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}
