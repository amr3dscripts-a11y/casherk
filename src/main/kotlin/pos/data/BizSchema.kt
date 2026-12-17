package pos.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * مخطط النشاط: وحدات الأصناف وأقسامها وشاشاته.
 *
 * المحتوى نفسه **بيانات** في `/biz-schema.json` جوّه البرنامج، مش if في الكود:
 * البحث السوقي بيغيّر وحدات أو أقسام نشاط، فالتغيير بيحصل في الملف ده في مكان واحد.
 * لو الملف مش موجود أو بايظ، بنرجع للمخطط الافتراضي اللي تحت (نفس المحتوى) عشان البرنامج يفتح.
 */
@Serializable
data class BizTypeSchema(
    val units: List<String> = listOf("piece"),
    val groups: List<String> = listOf("أخرى"),
    val tabs: List<String> = listOf("common"),
    // حقول شاشة الصنف: sizes / colors / mods / madeInShop / packs / models
    val fields: List<String> = emptyList(),
    // النشاط ليه مخزون؟ الافتراضي أيوه. الذهب لأ: مالوش رصيد بالمعنى ده (عيار ووزن ومصنعية).
    // لما تقفل، كل تابات المخزون بتختفي من النشاط ده، ومفيش أي حساب بيفترض رصيد.
    val stock: Boolean = true,
    // أقسام بتفسد: تاريخ الصلاحية إجباري على بند استلامها. أي قسم مش هنا = اختياري،
    // والصنف من غير قسم = اختياري كمان. القايمة في الملف مش في الكود.
    val perishable: List<String> = emptyList()
)

@Serializable
data class BizSchemaFile(
    val version: Int = 1,
    val types: Map<String, BizTypeSchema> = emptyMap()
)

data class BizRule(
    val units: Set<String>,
    val groups: List<String>,
    val tabs: Set<String>,
    val fields: Set<String> = emptySet(),
    val stock: Boolean = true,
    val perishable: Set<String> = emptySet()
)

object BizSchema {
    private val loader = Json { ignoreUnknownKeys = true }

    /** المخطط الافتراضي — نسخة مطابقة للملف، عشان البرنامج مايقفش لو الملف اتشال أو اتكسر */
    private val fallback: Map<String, BizTypeSchema> = mapOf(
        "super" to BizTypeSchema(listOf("piece", "kg", "l"), listOf("ألبان وأجبان", "بقالة جافة", "زيوت وسمن", "مشروبات", "شاي وقهوة", "مخبوزات", "لحوم ودواجن", "أسماك", "خضار وفاكهة", "ديلي", "مجمدات", "سناكس وبسكويت", "حلويات ومكسرات", "منظفات", "عناية شخصية", "مستلزمات منزل وورقيات", "أدوات ومطبخ", "سجاير وكروت وخدمات", "أخرى"), listOf("common")),
        "wholesale" to BizTypeSchema(listOf("piece"), listOf("بقالة", "مشروبات", "منظفات", "حلويات وسناكس", "أدوات منزلية", "أخرى"), listOf("common", "cheques")),
        "mobile" to BizTypeSchema(listOf("piece"), listOf("موبايلات", "إكسسوارات", "كفرات وجرابات", "شواحن وكابلات", "كروت وشحن", "صيانة", "أخرى"), listOf("common", "repairs", "serialunits", "serial"), listOf("serials")),
        "spare" to BizTypeSchema(listOf("piece"), listOf("شاشات", "بطاريات", "فلاتات ووصلات", "بورد وIC", "زجاج وعدسات", "سماعات وميكات", "أدوات", "معدات صيانة", "أخرى"), listOf("common", "testing", "serialunits", "serial")),
        "restaurant" to BizTypeSchema(listOf("piece"), listOf("مشروبات ساخنة", "مشروبات باردة", "أكل", "حلويات", "سناكس", "أخرى"), listOf("common", "hall")),
        "play" to BizTypeSchema(listOf("piece"), listOf("مشروبات", "سناكس", "أخرى"), listOf("common", "ps")),
        "sweets" to BizTypeSchema(listOf("piece", "kg"), listOf("شرقي", "غربي", "تورت", "بتيفور", "كحك وبسكوت", "علب وهدايا", "أخرى"), listOf("common", "preorders")),
        "gold" to BizTypeSchema(listOf("piece"), listOf("خواتم", "سلاسل", "أسورة", "حلقان", "تعليقات", "سبائك", "كسر", "أخرى"), listOf("common", "cheques"), stock = false),
        "vape" to BizTypeSchema(listOf("piece"), listOf("أجهزة", "بودات", "كويلات", "سوائل", "ديسپوزابل", "إكسسوارات", "أخرى"), listOf("common", "coils", "liquids")),
        "camera" to BizTypeSchema(listOf("piece", "m"), listOf("كاميرات", "أجهزة تسجيل", "إنتركم", "كابلات ومحولات", "تركيب", "صيانة", "أخرى"), listOf("common", "serialunits", "serial", "workorders", "contracts", "quotes", "dayschedule"), listOf("device", "project", "serials")),
        "clothes" to BizTypeSchema(listOf("piece", "kg"), listOf("رجالي", "حريمي", "أولادي", "أحذية", "شنط", "إكسسوارات", "أخرى"), listOf("common", "exchange", "sizes"), listOf("sizes", "colors")),
        "electric" to BizTypeSchema(listOf("piece", "m"), listOf("أسلاك وكابلات", "مفاتيح وبريزات", "لمبات وإضاءة", "قواطع ولوحات", "أدوات", "تركيبات", "أخرى"), listOf("common")),
        "general" to BizTypeSchema(listOf("piece"), listOf("بقالة", "ألبان وجبن", "مشروبات", "منظفات", "حلويات وسناكس", "خضار وفاكهة", "أدوات منزلية", "أخرى"), listOf("common", "-offers"))
    )

    /** الملف المقروء مرة واحدة. المصدر الحقيقي هو الملف، والافتراضي شبكة أمان بس. */
    private val file: Map<String, BizTypeSchema> by lazy {
        val loaded = runCatching {
            BizSchema::class.java.getResourceAsStream("/biz-schema.json")?.use { s ->
                loader.decodeFromString<BizSchemaFile>(s.readBytes().decodeToString())
            }
        }.getOrNull()
        if (loaded == null || loaded.types.isEmpty()) fallback else fallback + loaded.types
    }

    /** هل المخطط جاي من الملف ولا من الافتراضي؟ (بيظهر في الإعدادات للتشخيص) */
    val fromFile: Boolean by lazy {
        runCatching { BizSchema::class.java.getResourceAsStream("/biz-schema.json") != null }.getOrDefault(false)
    }

    fun of(type: String): BizRule {
        val t = file[type] ?: file["general"] ?: BizTypeSchema()
        // «common» = الشاشات المشتركة، وأي اسم بشَرطة قبله (-offers) معناه «النشاط ده مش واخدها».
        // كده الملف يقدر يستثني شاشة مشتركة من نشاط واحد من غير if في الكود.
        val add = t.tabs.filterNot { it.startsWith("-") }
        val del = t.tabs.filter { it.startsWith("-") }.map { it.removePrefix("-") }.toSet()
        var tabs = add.flatMap { k ->
            if (k == "common") BizTabs.common else setOf(k)
        }.toSet() - del
        // مفتاح المخزون: نشاط مالوش مخزون مابيشوفش تابات المخزون ولا الجرد ولا الراكد،
        // حتى لو كتبها في «common» — الشرط واحد ومكانه واحد.
        if (!t.stock) tabs = tabs - BizTabs.stockTabs
        return BizRule(t.units.toSet(), t.groups, tabs, t.fields.toSet(), t.stock, t.perishable.toSet())
    }

    fun of(s: Settings): BizRule = of(BusinessTypes.effective(s))
    fun unitsOf(s: Settings): Set<String> = of(s).units
    fun groupsOf(s: Settings): List<String> = of(s).groups
    fun tabsOf(s: Settings): Set<String> = of(s).tabs
    /** الشرط الواحد اللي كل الشاشات والحسابات بتقراه: النشاط ليه مخزون؟ */
    fun stockOn(s: Settings): Boolean = of(s).stock

    /** الأقسام اللي بتفسد في النشاط ده — الاستلام بيطلب تاريخ صلاحية لبندها بس */
    fun perishableOf(s: Settings): Set<String> = of(s).perishable

    /** حقول شاشة الصنف المسموحة للنشاط ده — المقاسات مش لكل نشاط، والإضافات بتاعة المطعم والكافيه. */
    fun fieldsOf(s: Settings): Set<String> = of(s).fields

    fun unitAr(u: String): String = when (u) {
        "piece" -> "قطعة"
        "kg" -> "كيلو"
        "l" -> "لتر"
        "m" -> "متر"
        else -> u
    }

    /**
     * سبب رفض الصنف أو null لو مطابق لمخطط نشاطه.
     * `isNew` = صنف جديد بيتعمل دلوقتي: ساعتها ختم النشاط بيتفحص كمان.
     * الصنف الموجود قبل كده بيتفحص على وحدته بس، عشان تعديل صنف قديم مايتقفلش بسبب ختم قديم.
     */
    fun checkItem(s: Settings, item: Item, isNew: Boolean = false): String? {
        // نوع المحل ما اتحددش = مفيش نشاط نعلن عليه قيود: الوزن واللتر بيفضلوا شغالين زي الأول.
        // القيود بتشتغل أول ما النشاط يتحدد، واللي نوعه «عام» بياخد مخطط «عام» بحدوده.
        if (s.businessType.isBlank()) return null
        val sch = of(s)
        val type = BusinessTypes.effective(s)
        if (isNew && item.type.isNotBlank() && item.type != type) {
            return "الصنف ده متسجل على نشاط تاني («" + BusinessTypes.of(item.type).label + "») — ماينفعش يتحفظ في محل «" + BusinessTypes.of(type).label + "»"
        }
        val u = if (item.unitType.isBlank()) "piece" else item.unitType
        if (u !in sch.units) {
            return "الوحدة «" + unitAr(u) + "» مش من نشاط «" + BusinessTypes.of(type).label + "» — المسموح: " + sch.units.joinToString("، ") { unitAr(it) }
        }
        // وحدة وزن (كيلو/لتر) لصنف جديد محتاجة وضع «الأصناف بالوزن» مفتوح في المحل.
        // الملابس: كيلو أو وحدة — الوضع هو اللي بيحدد، مش اختيار لكل صنف.
        if (isNew && (u == "kg" || u == "l") && !s.looseItems) {
            return "الوحدة «" + unitAr(u) + "» محتاجة «الأصناف بالوزن» مفتوحة من الإعدادات الأول"
        }
        // الأقسام اقتراحات مش قايمة مقفولة: صاحب المحل بيضيف قسمه («سكريتات» في محل موبايلات قسم حقيقي)،
        // والممنوع هو الصنف اللي أصله من نشاط تاني أو وحدة مش من النشاط — مش اسم القسم.
        return null
    }

    /** الأصناف الحالية المخالفة لمخطط النشاط (وحدة مش من النشاط بس — القسم والختم مش مخالفة) */
    fun violations(s: Settings, items: List<Item>): List<Item> =
        items.filter { !it.archived && checkItem(s, it) != null }

    /** سبب المخالفة لصنف موجود، من غير فحص ختم النشاط (بيتستخدم في التقرير والتحويل) */
    fun shapeWhy(s: Settings, item: Item): String? = checkItem(s, item, isNew = false)
}
