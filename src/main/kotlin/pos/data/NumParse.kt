package pos.data

/**
 * قراءة رقم مكتوب بإيد المستخدم — دالة واحدة لكل البرنامج.
 *
 * القاعدة (قرار أمر):
 * - فيه فاصلة ونقطة مع بعض → **الأخيرة** هي العلامة العشرية. «1,250.50» = ١٢٥٠.٥ و«1.250,50» = ١٢٥٠.٥.
 * - نقطة بس → عشرية.
 * - فاصلة بس وبعدها **بالظبط ٣ أرقام** → فاصلة آلاف، والقيمة صح بس بنرجّع **ملاحظة** عشان تظهر على الصف.
 * - فاصلة بس وبعدها ١ أو ٢ رقم → فاصلة عشرية. «12,50» = ١٢.٥.
 * - أي حاجة تانية (أكتر من فاصلة، أو ٤ أرقام بعد الفاصلة) → **null** وملاحظة.
 *
 * **ممنوع** أي موقع يخترع صفر أو واحد لما القراءة ترجع null: تظهر رسالة للمستخدم.
 */
data class ParsedNum(val value: Double?, val note: String = "") {
    val ok: Boolean get() = value != null
}

fun parseNum(raw: String): ParsedNum {
    val t = raw
        .replace("\u200f", "").replace("\u200e", "")
        .replace("\u00A0", "").replace(" ", "")
        .trim()
    if (t.isEmpty()) return ParsedNum(null)
    // إشارة سالبة أو موجبة في الأول مسموحة
    val sign = when {
        t.startsWith("-") -> "-"
        t.startsWith("+") -> ""
        else -> ""
    }
    val body = if (sign.isNotEmpty() || t.startsWith("+")) t.substring(1) else t
    if (body.isEmpty()) return ParsedNum(null)
    if (!body.all { it.isDigit() || it == '.' || it == ',' }) return ParsedNum(null)

    val hasDot = body.contains('.')
    val hasComma = body.contains(',')

    if (hasDot && hasComma) {
        val lastDot = body.lastIndexOf('.')
        val lastComma = body.lastIndexOf(',')
        return if (lastDot > lastComma) {
            // النقطة هي العشرية: الفواصل آلاف
            val digits = body.count { it == '.' }
            if (digits > 1) ParsedNum(null, "الرقم فيه أكتر من نقطة عشرية")
            else ParsedNum((sign + body.replace(",", "")).toDoubleOrNull())
        } else {
            // الفاصلة هي العشرية: النقط آلاف
            if (body.count { it == ',' } > 1) ParsedNum(null, "الرقم فيه أكتر من فاصلة عشرية")
            else ParsedNum((sign + body.replace(".", "").replace(',', '.')).toDoubleOrNull())
        }
    }

    if (hasComma) {
        val parts = body.split(',')
        if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return ParsedNum(null, "الرقم فيه فاصلة في مكان مش مفهوم")
        return when (parts[1].length) {
            3 -> ParsedNum(
                (sign + parts[0] + parts[1]).toDoubleOrNull(),
                "«${raw.trim()}» اتقريت ${parts[0]}.${parts[1]} كفاصلة آلاف — لو كانت عشرية اكتبها بنقطة"
            )
            1, 2 -> ParsedNum((sign + parts[0] + "." + parts[1]).toDoubleOrNull())
            else -> ParsedNum(null, "بعد الفاصلة ${parts[1].length} أرقام — مش واضح آلاف ولا عشرية")
        }
    }

    return ParsedNum((sign + body).toDoubleOrNull())
}

/** نص السطر قبل النقطتين (اسم الإضافة) — بيقبل النقطتين الإنجليزي والعربي */
private fun namePart(t: String): String = when {
    t.contains(':') -> t.substringBefore(':')
    t.contains('\uFF1A') -> t.substringBefore('\uFF1A')
    else -> t
}

/**
 * نص السعر بعد النقطتين. **مش سلسلة substringAfter اتنين**: التانية بترجّع القيمة الافتراضية
 * ("") لو النقطة التانية مش موجودة، فبتمسح نتيجة الأولى — وده اللي كان بيخلي كل سعر إضافة = صفر.
 */
private fun pricePart(t: String): String = when {
    t.contains(':') -> t.substringAfter(':')
    t.contains('\uFF1A') -> t.substringAfter('\uFF1A')
    else -> ""
}

/**
 * إضافات الصنف من نص حر: «سكر زيادة، حليب: 5، بدون بصل».
 * التقسيم على «،» والسطر الجديد **بس** — الفاصلة الإنجليزية بتاعة الرقم مش فاصل إضافات،
 * وإلا «حليب: 12,50» بيتقسم لإضافتين («حليب: 12» و«50» بسعر صفر).
 * السعر بعد النقطتين بيمشي على [parseNum]: فاضي = مجانًا، وغامض = صفر بس مع ملاحظة من [modsTextNotes].
 */
fun parseModsText(text: String): List<ItemMod> = text.split("،", "\n").mapNotNull { raw ->
    val t = raw.trim()
    if (t.isBlank()) return@mapNotNull null
    val nm = namePart(t).trim()
    val prRaw = pricePart(t).trim()
    if (nm.isBlank()) null else ItemMod(nm, Math.round((if (prRaw.isBlank()) 0.0 else (parseNum(prRaw).value ?: 0.0)) * 100.0) / 100.0)
}

/** ملاحظات الإضافات اللي لازم تظهر للمستخدم: سعر مش مفهوم، أو فاصلة غامضة */
fun modsTextNotes(text: String): List<String> = text.split("،", "\n").map { it.trim() }.filter { it.isNotBlank() }.mapNotNull { t ->
    val prRaw = pricePart(t).trim()
    if (prRaw.isBlank()) return@mapNotNull null
    val p = parseNum(prRaw)
    if (p.value == null) "سعر الإضافة «$prRaw» مش مفهوم — اكتبه بنقطة عشرية، مثلاً 12.50"
    else p.note.ifBlank { null }
}

/**
 * قيمة الخانة اللي بتتحقن: **من غير فاصلة آلاف محقونة** وبدقة المخزّن كاملة.
 * «1250.50» مش «1,250.50» — الفاصلة المحقونة هي أصل لبس القراءة، والقيمة الكاملة
 * هي اللي بتخلي «افتح واحفظ من غير تعديل» مايغيّرش الرقم (18.536 مش 18.54).
 */
fun plainNum(x: Double): String =
    java.math.BigDecimal.valueOf(x).stripTrailingZeros().toPlainString()
