package pos.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** وصف قصير للزرار. بيظهر لو وقفت عليه 5 ثواني من غير ضغط، ويختفي لما تحرك الماوس. */
private val tips = mapOf(
    "إضافة" to "يحفظ الصنف ويقفل الشاشة",
    "حفظ وإضافة تاني" to "يحفظ الصنف ويفتح شاشة صنف جديد فاضية",
    "حفظ" to "يحفظ التعديلات",
    "إلغاء" to "يقفل من غير ما يحفظ حاجة",
    "رجوع" to "يرجعك للشاشة اللي قبلها",
    "تعديل" to "يفتح بيانات الصنف عشان تعدلها",
    "هالك" to "تسجيل كمية تالفة أو منسكبة بسبب، وتتخصم من المخزون",
    "نقل" to "ينقل كمية من المخزن للمحل",
    "+" to "إضافة سريعة لكمية في المخزون",
    "+ صنف جديد" to "إضافة صنف جديد للمخزون",
    "استلام بضاعة" to "تسجيل بضاعة وصلت من مورد وزيادة المخزون",
    "إنشاء باركود" to "يعمل باركود جديد للصنف",
    "طباعة ملصق" to "يطبع ملصق الباركود",
    "طباعة" to "يطبع الفاتورة",
    "علبة" to "الكمية بالعلب (الكمية × عدد القطع في العلبة)",
    "قطعة" to "الكمية بالقطع",
    "الوضع الداكن" to "يبدّل بين الشاشة الفاتحة والداكنة",
    "A+" to "تكبير الخط",
    "A−" to "تصغير الخط",
    "تسجيل خروج" to "يخرجك من حسابك ويرجع لشاشة الدخول",
    "إنهاء الشيفت" to "يقفل الوردية بعدّ الدرج",
    "ابدأ الشيفت" to "يبدأ وردية جديدة بعدّ الدرج",
    "تأكيد" to "يأكد العملية ويسجلها",
    "امسح" to "يمسح العنصر ده",
    "شيل" to "يشيل الصنف من القائمة",
    "تم" to "يقفل لوحة الكيبورد",
    "إضافة للفاتورة" to "يضيف الصنف للفاتورة الحالية",
    "إلغاء الجرد" to "يلغي الجرد الحالي من غير ما يغير المخزون",
    "إلغاء الطلب" to "يلغي طلب الشراء",
    "استرجع" to "يرجّع الصنف اللي اتمسح",
    "استكمال" to "يكمل الفاتورة المعلقة",
    "افتح الصنف الموجود" to "يفتح الصنف اللي بنفس الاسم أو الباركود عشان تعدله أو تزوّد كميته",
    "انقل للمحل" to "ينقل الكمية من المخزن للمحل",
    "تأكيد الاستلام" to "يسجل البضاعة ويزوّد المخزون",
    "تأكيد التحصيل" to "يسجل المبلغ ويخصمه من دين العميل",
    "تأكيد وتعديل المخزون" to "يعدّل المخزون على العدّ الفعلي ويسجل الفروق",
    "تم البيع" to "يسجل الفاتورة ويخصم من المخزون",
    "تأكيد المرتجع" to "يسجل المرتجع ويرجّع الأصناف للمخزون",
    "رجوع للعد" to "يرجعك لشاشة العد من غير ما يسجل",
    "رجوع وتعديل الاسم" to "يرجعك لتعديل بيانات الصنف",
    "زوّد" to "يزوّد كمية الصنف في المخزون",
    "سجّل الهالك" to "يسجل الكمية التالفة وتتخصم من المخزون بسعر الشراء",
    "ضيفه صنف منفصل" to "يضيفه كصنف جديد رغم تكرار الاسم",
    "طباعة الملصق" to "يطبع ملصق الباركود",
    "زوّد كميته دلوقتي" to "يقفل الشاشة ويفتح زيادة كمية الصنف الموجود",
    "طبّق" to "يطبق التغيير",
    "قفل" to "يقفل الشاشة دي",
    "مسح" to "يمسح العنصر ده",
    "مسح المجموعة" to "يمسح المجموعة (الأصناف بتفضل من غير مجموعة)",
    "البيع" to "شاشة البيع وعمل الفواتير",
    "المخزون" to "الأصناف والكميات والاستلام والجرد",
    "الفلوس" to "المصروفات والعملاء الآجل وتقفيل اليوم والتقارير",
    "الفريق" to "الموظفين والعروض ورفع الأسعار",
    "الإعدادات" to "إعدادات المحل والموظفين والنسخ الاحتياطي",
    "المشتريات" to "فواتير شراء البضاعة من الموردين",
    "الموردين" to "بيانات الموردين وطلبات الشراء",
    "الجرد" to "عدّ البضاعة الفعلي ومقارنته بالمخزون",
    "العملاء" to "العملاء الآجل وديونهم",
    "آخر اليوم" to "ملخص اليوم والدرج وتقفيل اليوم",
    "الورديات" to "ورديات الموظفين وعدّ الدرج",
    "الملخص" to "ملخص سريع للمبيعات والأرباح",
    "التقارير" to "تقارير الفترات والأرباح والهالك",
    "المصروفات" to "تسجيل مصروفات المحل",
    "ترتيب الموظفين" to "ترتيب الموظفين حسب المبيعات",
    "العروض" to "عروض وخصومات المدير",
    "رفع الأسعار" to "رفع أسعار مجموعة أصناف بنسبة",
    "استلام الموردين" to "استلام بضاعة من المورد"
)

private fun describe(text: String): String {
    val t = text.trim()
    tips[t]?.let { return it }
    return when {
        t.startsWith("اعتبرها علبة") -> "يحوّل القطع دي لعلب بسعر العلبة الأرخص"
        t.startsWith("+ إنشاء مجموعة") -> "ينشئ مجموعة أصناف جديدة بالاسم ده"
        t.startsWith("خصم من رصيد") -> "يخصم من رصيدك عند المورد"
        t.startsWith("دفع") || t.startsWith("ادفع") -> "يكمل الدفع ويقفل الفاتورة"
        else -> "دوس: $t"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipArea(
        modifier = modifier,
        delayMillis = 5000,
        tooltip = {
            Text(
                describe(text),
                color = Color.White, fontSize = fs(15),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xE6222222)).padding(horizontal = 12.dp, vertical = 8.dp)
            )
        },
        content = content
    )
}

/** زرار نصي (في الشاشات المنبثقة) بوصف لما تقف عليه */
@Composable
fun TextButton(onClick: () -> Unit, enabled: Boolean = true, tip: String = "", content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val b: @Composable () -> Unit = { androidx.compose.material3.TextButton(onClick = onClick, enabled = enabled, content = content) }
    if (tip.isBlank()) b() else Tip(tip) { b() }
}
