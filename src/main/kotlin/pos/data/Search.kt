package pos.data

private val TASHKEEL = Regex("[\\u064B-\\u0652\\u0670\\u0640]")
private val NON_TEXT = Regex("[^\\p{L}\\p{N} ]+")
private val SPACES = Regex("\\s+")

/** توحيد الحروف: أ/إ/آ → ا، ة → ه، ى → ي، أرقام عربية → إنجليزية، وشيل التشكيل. */
private val NORM_CACHE = java.util.concurrent.ConcurrentHashMap<String, String>()
fun norm(s: String): String {
    // الأصناف بتتنورمل كل ضغطة حرف على كتالوج كامل: بنحفظ الناتج عشان البحث والسكانر ميتقلوش
    if (s.length > 80) return norm0(s)
    if (NORM_CACHE.size > 60000) NORM_CACHE.clear()
    return NORM_CACHE.getOrPut(s) { norm0(s) }
}
private fun norm0(s: String): String {
    var t = s.lowercase()
    t = TASHKEEL.replace(t, "")
    t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي')
    val sb = StringBuilder()
    for (c in t) {
        sb.append(
            when (c) {
                in '\u0660'..'\u0669' -> ('0' + (c - '\u0660'))
                in '\u06F0'..'\u06F9' -> ('0' + (c - '\u06F0'))
                else -> c
            }
        )
    }
    t = NON_TEXT.replace(sb.toString(), " ")
    return SPACES.replace(t, " ").trim()
}

/** بحث متسامح: يبدأ بالكلمة الأول، بعدين جزء من الاسم، بعدين كل الكلمات موجودة، بعدين تشابه حروف. */
fun searchItems(items: List<Item>, query: String, limit: Int = 12): List<Item> {
    val q = norm(query)
    if (q.isEmpty()) return emptyList()
    // باركود (أرقام بس، 5 أو أكتر): تطابق مباشر على الباركود/الكود من غير أي بحث تقريبي، عشان السكانر يكتب بسرعة من غير ما كل رقم يمسح الكتالوج
    val qt = query.trim()
    if (qt.length >= 5 && qt.all { it in '0'..'9' }) {
        val hit = items.filter { it.barcode == qt || (it.packBarcode.isNotEmpty() && it.packBarcode == qt) }
        if (hit.isNotEmpty()) return hit.take(limit)
        if (qt.length >= 8) return emptyList()
    }
    val digitsOnly = qt.isNotEmpty() && qt.all { it in '0'..'9' }   // أرقام بس: من غير تشابه حروف (أرخص بكتير على كل ضغطة سكانر)
    val qTokens = q.split(" ").filter { it.isNotBlank() }
    val scored = items.mapNotNull { item ->
        val n = norm(item.name)
        val g = norm(item.group)
        val code = norm(item.code)
        val score = when {
            (item.barcode.isNotEmpty() && item.barcode == query.trim()) || (item.packBarcode.isNotEmpty() && item.packBarcode == query.trim()) -> 0
            code == q -> 0
            // الموديل والماركة: نشاط الكاميرات بيدور بالموديل (DS-2CE16) مش بالاسم
            (item.modelName.isNotBlank() && norm(item.modelName) == q) -> 0
            (item.modelName.isNotBlank() && norm(item.modelName).contains(q)) -> 2
            (item.brand.isNotBlank() && norm(item.brand).contains(q)) -> 3
            n.startsWith(q) -> 1
            n.split(" ").any { it.startsWith(qTokens.first()) } -> 2
            n.contains(q) -> 3
            qTokens.all { n.contains(it) } -> 4
            item.models.any { norm(it).contains(q) } -> 3
            g.contains(q) -> 5
            !digitsOnly && fuzzy(n, q) -> 6
            else -> -1
        }
        if (score < 0) null else item to score
    }
    return scored.sortedWith(compareBy({ it.second }, { it.first.name })).take(limit).map { it.first }
}

/** كل حروف البحث موجودة بالترتيب في الاسم (تسامح مع الحروف الزايدة أو الناقصة). */
private fun fuzzy(name: String, q: String): Boolean {
    if (q.length < 3) return false
    var i = 0
    for (c in name) {
        if (c == q[i]) {
            i++
            if (i == q.length) return true
        }
    }
    return false
}
