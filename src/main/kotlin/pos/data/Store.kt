package pos.data

import pos.ltr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pos.AppInfo
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

/** سبب المرتجع اللي بيتحاسب على مدة المعيب */
const val DEFECTIVE_RETURN_REASON = "عيب في المنتج"

/** علامة صف الحضور المشتق من attDays — بنعرف بيه صفوفنا ومابنلمسش صفوف النسخ الأقدم */
const val AUTO_ATT_MARK = "تلقائي"

val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

/** أكواد الدخول: SHA-256 بملح عشوائي لكل حساب. الصيغة s$<salt16>$<hash64>؛ أي قيمة تانية = نص قديم بيترحّل عند التحميل */
object Pins {
    private val re = Regex("^s\\$([0-9a-f]{16})\\$([0-9a-f]{64})$")
    fun isHashed(p: String) = re.matches(p)
    fun new(pin: String): String { val salt = java.util.UUID.randomUUID().toString().replace("-", "").take(16); return "s\$$salt\$${sha256("$salt:$pin")}" }
    fun verify(pin: String, stored: String): Boolean {
        val m = re.matchEntire(stored) ?: return pin == stored
        return sha256("${m.groupValues[1]}:$pin") == m.groupValues[2]
    }
    private fun sha256(s: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

/**
 * اسم مجلد البيانات. **بناء المعاينة له مجلد خاص بيه**، مش مجلد المحل الحقيقي:
 * المعاينة بتزرع محل تجريبي وبتحط زر «امسح البيانات» — لو الاتنين على نفس المجلد،
 * تشغيل نسخة المعاينة على جهاز فيه محل حقيقي ممكن يعدّل إعداداته أو يمسحها.
 */
fun dataDirName(preview: Boolean): String = if (preview) "MobileShopPOS-Preview" else "MobileShopPOS"

fun dataDir(): File {
    // للتطوير فقط: -Ddev.shop=<مجلد> يوجّه بيانات المحل على مجلد معيّن (بيتزال في الحزمة النهائية)
    System.getProperty("dev.shop")?.takeIf { it.isNotBlank() }?.let { return File(it).also { d -> d.mkdirs() } }
    val base = System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home")
    return File(base, dataDirName(pos.BuildFlags.PREVIEW)).also { it.mkdirs() }
}

fun today(): String = LocalDate.now().toString()
fun nowStamp(): String = LocalDateTime.now().toString()

/** «3 أصناف» / «صنف واحد» / «صنفين» — عشان الكلام يبان طبيعي مش «3 صنف» */
fun itemsWord(n: Int): String = when {
    n == 1 -> "صنف"
    n == 2 -> "صنفين"
    n in 3..10 -> "أصناف"
    else -> "صنف"
}
private val monthsAr = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

/** يقبل yyyy-MM-dd أو dd-MM-yyyy أو dd/MM/yyyy ويرجّع ISO (yyyy-MM-dd). أي شكل تاني بيرجع زي ما هو */
fun toIsoDate(s: String): String {
    // نشيل علامات الاتجاه اللي بنحطها في العرض (LRM) عشان التحويل يشتغل
    val t = s.replace("\u200E", "").replace("\u200F", "").trim()
    if (t.isEmpty()) return t
    Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").find(t)?.let { m ->
        return "%04d-%02d-%02d".format(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }
    Regex("""^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$""").find(t)?.let { m ->
        return "%04d-%02d-%02d".format(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
    }
    return t
}

/** شكل التاريخ المعروض في البرنامج كله: 09-12-2026 */
fun dmy(s: String): String {
    val m = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").find(toIsoDate(s)) ?: return s
    // علامة اتجاه يسار قبل الأرقام: من غيرها العربي بيعرض 25-12-2026 مقلوب كأنه 2026-12-25
    return "\u200E" + m.groupValues[3] + "-" + m.groupValues[2] + "-" + m.groupValues[1]
}

/** عرض التاريخ في كل الشاشات: يوم-شهر-سنة، وبيشتغل مع المخزّن ISO أو dd-MM-yyyy */
fun fmtDate(iso: String): String = dmy(iso)

fun fmtTime(iso: String): String = try {
    LocalDateTime.parse(iso).format(DateTimeFormatter.ofPattern("HH:mm"))
} catch (t: Throwable) { "" }

/**
 * تقسيم فاتورة على أفراد بالتساوي: كل نصيب لقرشين، وآخر نصيب بياخد فرق التقريب،
 * فمجموع الأنصبة = الإجمالي بالظبط (مفيش قرش ضايع ولا قرش زيادة).
 */
object PersonSplit {
    fun shares(total: Double, persons: Int): List<Double> {
        val n = persons.coerceIn(0, 200)
        if (n <= 0) return emptyList()
        val t = Math.round(total * 100.0) / 100.0
        if (t <= 0.0) return List(n) { 0.0 }
        val each = Math.round(t / n * 100.0) / 100.0
        return (1..n).map { i -> if (i < n) each else Math.round((t - each * (n - 1)) * 100.0) / 100.0 }
    }
}

fun money(n: Double): String {
    val v = Math.round(Math.abs(n) * 100.0) / 100.0
    val whole = Math.floor(v).toLong()
    val cents = Math.round((v - whole) * 100).toInt()
    val grouped = whole.toString().reversed().chunked(3).joinToString(",").reversed()
    val body = if (cents == 0) grouped else "$grouped.${cents.toString().padStart(2, '0')}"
    // السالب بيتعزل LTR مع الرقم: من غير LRM علامة الناقص بتقف على شمال الرقم في النص العربي («22 -» بدل «-22»)
    return if (n < 0 && (whole != 0L || cents != 0)) pos.ltr("-$body") else body
}

/** إحصاء تحضير محطة: عدد التكتات، متوسط الدقايق، أطول تكت، ومتوسط «من التكت للويتر» */
data class PrepStat(val count: Int, val avgMin: Int, val maxMin: Int, val servedAvgMin: Int)

class Store(val dir: File = dataDir()) {
    companion object {
        /** رقم شكل البيانات الحالي. أي تغيير محتاج ترقية بياخد رقم أكبر، والترقية بتمشي للأمام بس */
        const val SCHEMA_CURRENT = 3
    }

    /** خطوات الترقية: (من رقم → الخطوة اللي بتوصّل للرقم اللي بعده). بتتضاف في الآخر بس، ومفيش خطوة بتمسح بيانات */
    private val migrations: List<Pair<Int, (Db) -> Db>> = listOf(
        1 to { d -> withLayers(d) },  // v2: طبقات التكلفة FIFO لكل صنف موجود (قبل كده كانت بتتعمل بـ flag لوحده)
        2 to { d -> superGroups(d) }   // v3: أقسام السوبر ماركت بقت ١٨ قسم من ورقة السوق
    )

    /**
     * v3: أقسام السوبر ماركت الـ١٨ (ألبان وأجبان · بقالة جافة · ... · سجاير وكروت وخدمات).
     * المحل اللي نوعه سوبر ماركت وأصنافه متسجلة بالأسماء القديمة بتتسمّى بالجديد، والاسم اللي مش في
     * الخريطة بيفضل زي ما هو — مفيش صنف بيتغيّر قسمه بغير ما نعرف، ومفيش بيانات بتتمسح.
     */
    private fun superGroups(d: Db): Db {
        if (BusinessTypes.effective(d.settings) != "super") return d
        val map = mapOf("بقالة" to "بقالة جافة", "ألبان وجبن" to "ألبان وأجبان", "حلويات وسناكس" to "سناكس وبسكويت")
        if (d.items.none { it.group in map } && d.settings.groups.none { it in map }) return d
        return d.copy(
            items = d.items.map { if (it.group in map) it.copy(group = map.getValue(it.group)) else it },
            settings = d.settings.copy(groups = d.settings.groups.map { map[it] ?: it }.distinct())
        )
    }

    private val file = File(dir, "shop.json")

    /** true = الملف موجود بس مقدرناش نقراه: ممنوع الحفظ لحد ما المستخدم يختار (إعادة محاولة / استرجاع / بداية جديدة) */
    var loadFailed: Boolean by mutableStateOf(false)
        private set
    /** رسالة فشل حفظ ظاهرة للمستخدم (فاضية = تمام) */
    var saveError: String by mutableStateOf("")
    /** التفاصيل التقنية لآخر فشل حفظ — بتظهر جوه «تفاصيل» وفي اللوج بس، مش على شاشة الكاشير */
    var saveErrorTech: String by mutableStateOf("")
    var saveFailureKeptPendingChange: Boolean by mutableStateOf(true)
        private set
    /** من فين رجّعنا البيانات لو الملف الأساسي كان تالف (فاضي = الملف الأساسي سليم) */
    var recoveredFrom: String by mutableStateOf("")
        private set
    /** اتحط true لو آخر محاولة تعديل اترفضت — الشاشة بتعرض بانر أحمر بسببه */
    var writeBlocked: Boolean by mutableStateOf(false)
        private set
    /** سبب رفض إضافة سطر جديد: مفيش مسار كتابة دائم شغال (فاضي = فيه مسار) */
    var writeStop: String by mutableStateOf("")
        private set

    /** فحص فعلي مش تخمين: بنكتب ملف صغير في مجلد المحل ونتأكد إن الكتابة وصلت القرص. null = فيه مسار دائم */
    fun durableWriteProblem(): String? {
        writeBlockReason()?.let { r -> writeStop = r; return r }
        val probe = File(dir, ".odys-probe")
        return try {
            java.io.FileOutputStream(probe).use { out -> out.write(1); out.flush(); out.fd.sync() }
            probe.delete()
            writeStop = ""
            null
        } catch (t: Throwable) {
            val msg = ((t.message ?: "") + " " + t.javaClass.simpleName).lowercase()
            val why = when {
                msg.contains("space") || msg.contains("enospc") -> "مساحة القرص خلصت — فضّي مساحة على الجهاز عشان تقدر تبيع"
                msg.contains("permission") || msg.contains("denied") || msg.contains("access") -> "مجلد المحل مش قابل للكتابة — البيعة مش هتتحفظ، كلّم المدير"
                else -> "مش قادر أكتب على مجلد المحل — البيعة مش هتتحفظ، كلّم المدير"
            }
            writeStop = why
            why
        }
    }
    private val lock = Any()

    /** سبب رفض الترقية لو الأرقام كانت هتتغير (فاضي = مفيش مشكلة) */
    var migrationRefused: String by mutableStateOf("")
        private set
    /** رسالة نجاح الترقية بأرقامها (فاضية = مفيش ترقية حصلت) */
    var migrationNote: String by mutableStateOf("")
        private set
    var db: Db by mutableStateOf(load())
        private set

    /** يعيد قراءة shop.json من القرص — بيستخدمه الاسترجاع الكامل بعد ما يكتب الملف مرة واحدة */
    fun reloadFromDisk() { db = load() }

    private fun hashUser(u: User): User {
        val withPin = if (u.pin.isBlank() || Pins.isHashed(u.pin)) u else u.copy(pin = Pins.new(u.pin))
        return if (withPin.approvalPin.isBlank() || Pins.isHashed(withPin.approvalPin)) withPin else withPin.copy(approvalPin = Pins.new(withPin.approvalPin))
    }

    /** نسخة احتياطية اتعملت قبل آخر ترقية (لو حصلت) — عشان لو الترقية فشلت البيانات القديمة تفضل موجودة */
    var lastMigrationBackup: File? = null
        private set

    /**
     * ترقية شكل البيانات: بتمشي للأمام بس، خطوة لكل رقم، وكل خطوة بتضيف أو بتظبط — مش بتمسح.
     * قبل أول خطوة بيتعمل نسخة من ملف المحل نفسه في backups/ وجنبه، فالرجوع لبيانات ما قبل الترقية ممكن دايمًا.
     */
    private fun migrateIfNeeded(d: Db): Db {
        if (d.schemaVersion >= SCHEMA_CURRENT) return d
        if (file.exists()) {
            try {
                val bdir = File(dir, "backups").also { it.mkdirs() }
                val stamp = nowStamp().replace(":", "-").replace("T", "-").take(19)
                val safe = File(bdir, "pre-migration-v${d.schemaVersion}-$stamp.json")
                file.copyTo(safe, overwrite = true)
                try { safe.copyTo(File(dir, "shop-pre-v${d.schemaVersion}-$stamp.json"), overwrite = true) } catch (_: Throwable) {}
                lastMigrationBackup = safe
            } catch (_: Throwable) {}
        }
        var cur = d
        val before = numbersOf(d)
        try {
            migrations.forEach { (from, step) -> if (cur.schemaVersion == from) cur = step(cur).copy(schemaVersion = from + 1) }
        } catch (_: Throwable) {
            return d   // الترقية فشلت: بنرجع البيانات زي ما هي، والملف الأصلي والنسخة الاحتياطية موجودين
        }
        if (cur.schemaVersion < SCHEMA_CURRENT) cur = cur.copy(schemaVersion = SCHEMA_CURRENT)
        // التحديث فوق بيانات حقيقية مايضيّعش رقم: بنقارن الأرقام قبل وبعد، ولو اختلفت بنرفض الترقية
        val after = numbersOf(cur)
        if (!before.sameAs(after)) {
            migrationRefused = "الترقية وقفت: أرقام المحل هتتغير لو كملنا (قبل: ${before.brief} — بعد: ${after.brief}). البيانات القديمة زي ما هي."
            return d
        }
        migrationRefused = ""
        if (d.schemaVersion < SCHEMA_CURRENT)
            migrationNote = "اترقّت بيانات المحل من إصدار ${d.schemaVersion} لإصدار $SCHEMA_CURRENT — الأرقام قبل وبعد زي ما هي: ${after.brief}"
        return cur
    }

    /** بصمة أرقام المحل اللي الترقية ماينفعش تغيّرها */
    fun numbersOf(d: Db): NumbersFingerprint {
        fun r2(v: Double) = Math.round(v * 100.0) / 100.0
        return NumbersFingerprint(
            invoices = d.invoices.size,
            salesTotal = r2(d.invoices.filter { it.status == "sale" }.sumOf { it.total }),
            returnsTotal = r2(d.returns.sumOf { it.amount }),
            items = d.items.size,
            stockPieces = r2(d.items.sumOf { (it.qty + it.wqty).toDouble() }),
            customers = d.customers.size,
            creditTotal = r2(d.collections.sumOf { it.amount }),
            shifts = d.shifts.size,
            countedTotal = r2(d.shifts.filter { it.closed }.sumOf { it.counted }),
            expensesTotal = r2(d.expenses.sumOf { it.amount })
        )
    }

    /**
     * استرجاع من الملف المؤقت أو آخر نسخة سليمة: بيفضل أحسن من محل فاضي.
     * بيرجع null لو مفيش أي نسخة سليمة تقرأ.
     */
    private fun recoverFromFallback(): Db? {
        val candidates = ArrayList<File>()
        candidates += File(dir, "shop.tmp")
        candidates += File(dir, "shop.prev.json")
        candidates += localBackups().take(20)
        for (c in candidates) {
            try {
                if (!c.isFile) continue
                val d = json.decodeFromString(Db.serializer(), c.readText())
                if (file.exists()) try { file.copyTo(File(dir, "shop-broken-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
                recoveredFrom = c.name
                loadFailed = false
                val fixed = migrateIfNeeded(d)
                save(fixed)      // نرجّع الملف الأساسي سليم على طول
                return fixed
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun load(): Db {
        // 3 محاولات: ممكن الملف مقفول لحظيًا (أنتي فيروس مثلًا)
        repeat(3) {
            try {
                val raw = if (file.exists()) json.decodeFromString(Db.serializer(), file.readText())
                          else if (File(dir, "shop.tmp").isFile || File(dir, "shop.prev.json").isFile || localBackups().isNotEmpty()) recoverFromFallback() ?: seed()
                          else seed()
                loadFailed = false
                val d = migrateIfNeeded(raw)   // ترقية الشكل للأمام (ونسخة احتياطية قبلها لو فيه خطوة)
                // صنف معمول في المحل مالوش سعر شراء ولا تنبيه كمية — تصفير أي رقم قديم اتسجل قبل كده
                val migrated = withLayers(withUsernames(d)).let { dd -> dd.copy(users = dd.users.map { hashUser(it) }) }
                    .let { dd -> dd.copy(items = dd.items.map { i ->
                        var x = i
                        if (x.noStock && (x.buyPrice != 0.0 || x.lowAt != 0)) x = x.copy(buyPrice = 0.0, lowAt = 0)
                        // الكافيه مفيش فيه كيلو ولا لتر ولا متر: بنصلّح أصناف قديمة اتسجلت بالوزن لو مالهاش مخزون.
                        // اللي عليها مخزون بنسيبها زي ما هي — تحويلها محتاج جرد، ومش بنغيّر وحدة بصمت.
                        if (x.unitType != "piece" && x.qty == 0 && x.wqty == 0 && BusinessTypes.pieceOnly(dd.settings, x.group, x.noStock))
                            x = x.copy(unitType = "piece", wastePct = 0.0)
                        x
                    }) }
                    // المحل التجريبي (علامة المحل نفسه، مش متغير بيئة): لو مخزونه لسه من السيد
                    // القديم، بيتستبدل بأصناف نوعه — الشروط كلها في DemoSeed.refreshStock
                    .let { dd -> DemoSeed.refreshStock(dd, isDemoShop()) }
                if (migrated.users != raw.users || migrated.schemaVersion != raw.schemaVersion || migrated.layersSeeded != raw.layersSeeded || migrated.items != raw.items) save(migrated)
                return migrated
            } catch (t: Throwable) {
                if (System.getenv("POS_DEBUG_LOAD") != null) t.printStackTrace()
                try { Thread.sleep(250) } catch (_: Throwable) {}
            }
        }
        // الملف الأساسي تالف (قفل/كهربا وسط الكتابة): نجرب الملف المؤقت بعدين آخر نسخة سليمة،
        // قبل ما نفتح محل فاضي — الفاضي معناه إن البياع يفتكر إن الشغل كله ضاع.
        recoverFromFallback()?.let { return it }
        loadFailed = true
        try { file.copyTo(File(dir, "shop-broken-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
        return seed()
    }

    // ---------- طبقات التكلفة FIFO ----------
    /** أول تشغيل بعد التحديث: بناء طبقة واحدة لكل صنف/مكان من المخزون الحالي بسعر الشراء الحالي */
    private fun withLayers(d: Db): Db {
        if (d.layersSeeded) return d
        var next = 1L
        val ls = ArrayList<CostLayer>()
        d.items.forEach { i ->
            if (i.qty > 0) { ls.add(CostLayer(next, i.id, i.buyDate.ifBlank { today() }, i.qty, i.qty, i.buyPrice, "shop")); next++ }
            if (i.wqty > 0) { ls.add(CostLayer(next, i.id, i.buyDate.ifBlank { today() }, i.wqty, i.wqty, i.buyPrice, "wh")); next++ }
        }
        return d.copy(layers = ls, nextLayer = next, layersSeeded = true)
    }

    /** خصم FIFO من طبقات مكان معين (الأقدم أولًا). بيرجع الطبقات بعد الخصم + متوسط التكلفة الفعلي للوحدة الصغرى؛ اللي مش متغطي بطبقات بيتحسب بسعر الشراء الحالي */
    private fun fifoTake(layers: List<CostLayer>, itemId: String, place: String, qty: Int, fallback: Double): Pair<List<CostLayer>, Double> {
        if (qty <= 0) return layers to fallback
        var need = qty
        var sum = 0.0
        // FEFO: اللي له صلاحية أقرب بيتخصم الأول، وبعده اللي ملهوش صلاحية بالأقدم تاريخًا (ثم الأقدم إنشاء)
        val order = layers.indices.filter { val l = layers[it]; l.itemId == itemId && l.place == place && l.qtyLeft > 0 }
            .sortedWith(compareBy(
                { if (layers[it].expiry.isBlank()) "9999-12-31" else layers[it].expiry.take(10) },
                { normTs(layers[it].ts) },
                { layers[it].id }))
        val used = HashMap<Int, Int>()
        for (i in order) {
            if (need <= 0) break
            val l = layers[i]
            val t = minOf(need, l.qtyLeft); need -= t; sum += t * l.cost
            used[i] = l.qtyLeft - t
        }
        val out = layers.mapIndexed { i, l -> used[i]?.let { l.copy(qtyLeft = it) } ?: l }
        return out to Math.round((sum + need * fallback) / qty * 1000000.0) / 1000000.0
    }

    /** نقل FIFO: بيشيل من طبقات المخزن الأقدم أولًا ويضيف طبقات للمحل بنفس التاريخ والتكلفة. اللي مش متغطي بينقل بسعر الشراء الحالي */
    private fun fifoMove(layers: List<CostLayer>, next0: Long, itemId: String, qty: Int, fallback: Double): Pair<List<CostLayer>, Long> {
        var need = qty
        var next = next0
        val moved = ArrayList<CostLayer>()
        // من المخزن الأقدم تاريخًا (ثم الأقدم إنشاء)، مش بترتيب القايمة
        val order = layers.indices.filter { val l = layers[it]; l.itemId == itemId && l.place == "wh" && l.qtyLeft > 0 }
            .sortedWith(compareBy({ normTs(layers[it].ts) }, { layers[it].id }))
        val used = HashMap<Int, Int>()
        for (i in order) {
            if (need <= 0) break
            val l = layers[i]
            val t = minOf(need, l.qtyLeft); need -= t
            moved.add(CostLayer(next, itemId, l.ts, t, t, l.cost, "shop")); next++
            used[i] = l.qtyLeft - t
        }
        val out = layers.mapIndexed { i, l -> used[i]?.let { l.copy(qtyLeft = it) } ?: l }
        if (need > 0) { moved.add(CostLayer(next, itemId, nowStamp(), need, need, fallback, "shop")); next++ }
        return (out + moved) to next
    }

    /** طبقات صنف ليها باقي (للعرض في المخزون) */
    fun layersOf(itemId: String): List<CostLayer> = db.layers.filter { it.itemId == itemId && it.qtyLeft > 0 }

    /** ضبط الطبقات على كمية جديدة بعد الجرد/التعديل: الزيادة طبقة بسعر الشراء الحالي، النقص خصم FIFO */
    private fun fifoReconcile(layers: List<CostLayer>, next0: Long, itemId: String, place: String, oldQty: Int, newQty: Int, fallback: Double): Pair<List<CostLayer>, Long> {
        val diff = newQty - oldQty
        if (diff > 0) return (layers + CostLayer(next0, itemId, nowStamp(), diff, diff, fallback, place)) to (next0 + 1)
        if (diff < 0) return fifoTake(layers, itemId, place, -diff, fallback).first to next0
        return layers to next0
    }

    /** طبقة تاريخية: ts ممكن يكون تاريخ بس (yyyy-mm-dd) في البيانات القديمة — بنوحّد الصيغة للمقارنة والترتيب */
    private fun normTs(ts: String): String = if (ts.length == 10) ts + "T00:00" else ts

    /** المدير بس يقدر يعدّل سعر شراء طبقة (بيأثر على البيع اللي جاي منها، مش اللي فات) */
    fun setLayerCost(id: Long, cost: Double, by: User?): Boolean {
        if (by != null && !by.allows("prices")) return false
        if (cost < 0) return false
        mutate { d -> d.copy(layers = d.layers.map { if (it.id == id) it.copy(cost = Math.round(cost * 1000000.0) / 1000000.0) else it }) }
        return true
    }

    // ---------- تقرير الصلاحيات (FEFO) ----------
    /** صف في تقرير الصلاحيات: دفعة ليها تاريخ صلاحية، الكمية المتبقية منها، وفاضل كام يوم */
    data class ExpiryRow(val itemId: String, val name: String, val expiry: String, val qtyLeft: Int,
                         val scale: Int, val unitWord: String, val daysLeft: Long, val cost: Double, val place: String)

    /**
     * الدفعات اللي ليها صلاحية، مرتبة بالأقرب: اللي فاتت صلاحيته (سالب) الأول، وبعده اللي فاضل له [days] يوم أو أقل.
     * [days] = 0 يعني كل اللي ليه صلاحية مسجلة.
     */
    fun expiryRows(days: Int = 60, place: String = "shop"): List<ExpiryRow> {
        val today = java.time.LocalDate.now()
        return db.layers.filter { it.place == place && it.qtyLeft > 0 && it.expiry.isNotBlank() }.mapNotNull { l ->
            val d = try { java.time.LocalDate.parse(l.expiry.take(10)) } catch (_: Throwable) { return@mapNotNull null }
            val left = java.time.temporal.ChronoUnit.DAYS.between(today, d)
            val item = db.items.firstOrNull { it.id == l.itemId } ?: return@mapNotNull null
            ExpiryRow(l.itemId, item.name, l.expiry.take(10), l.qtyLeft, item.scale, item.unitWord, left, l.cost, l.place)
        }.filter { days <= 0 || it.daysLeft <= days.toLong() }
            .sortedWith(compareBy({ it.daysLeft }, { it.name }))
    }

    /** اللي فاتت صلاحيته ولسه في المخزون */
    fun expiredRows(place: String = "shop"): List<ExpiryRow> = expiryRows(0, place).filter { it.daysLeft < 0 }

    fun retryLoad() { synchronized(lock) { db = load() } }

    /** النسخ المحلية من الأحدث للأقدم */
    fun localBackups(): List<File> =
        (File(dir, "backups").listFiles() ?: emptyArray())
            .filter { it.name.startsWith("shop-") && it.name.endsWith(".json") }
            .sortedByDescending { it.lastModified() }

    /** بيرجع null لو نجح، أو رسالة */
    fun restoreLatestLocal(): String? {
        for (f in localBackups()) {
            val txt = try { f.readText() } catch (_: Throwable) { continue }
            if (restoreFrom(txt) == null) return null
        }
        return "مفيش نسخة سليمة على الجهاز"
    }

    /** ملخص نسخة من نص JSON — الأرقام اللي هترجع لو استرجعناها */
    fun backupInfoOf(text: String, name: String = "", sizeKb: Long = 0): BackupInfo? = try {
        val d = json.decodeFromString(Db.serializer(), text)
        val sales = d.invoices.filter { it.status == "sale" }
        BackupInfo(name, nowStamp(), sizeKb, d.invoices.size,
            Math.round(sales.sumOf { it.total } * 100.0) / 100.0, d.items.size, d.customers.size, d.shifts.size,
            d.invoices.mapNotNull { it.ts }.maxOrNull() ?: "")
    } catch (_: Throwable) { null }

    /** أرقام الجهاز دلوقتي بنفس الشكل — للمقارنة قبل/بعد الاسترجاع */
    fun liveSummary(): BackupInfo {
        val sales = db.invoices.filter { it.status == "sale" }
        return BackupInfo("shop.json", nowStamp(), 0, db.invoices.size,
            Math.round(sales.sumOf { it.total } * 100.0) / 100.0, db.items.size, db.customers.size, db.shifts.size,
            db.invoices.mapNotNull { it.ts }.maxOrNull() ?: "")
    }

    /** كل النسخ المحلية بملخصها، الأحدث الأول */
    fun localBackupList(limit: Int = 12): List<BackupInfo> =
        localBackups().take(limit).mapNotNull { f ->
            try {
                val info = backupInfoOf(f.readText(), f.name, f.length() / 1024) ?: return@mapNotNull null
                val stamp = java.time.Instant.ofEpochMilli(f.lastModified())
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().replace("T", " ").take(16)
                info.copy(whenTs = stamp)
            } catch (_: Throwable) { null }
        }

    /** نسخة محلية دلوقتي بالاسم والوقت — من غير ما تستنى الساعة */
    fun backupNowLocal(): String? {
        return try {
            val bdir = File(dir, "backups").also { it.mkdirs() }
            val name = "shop-" + nowStamp().replace(":", "").replace("T", "-").take(15) + ".json"
            val f = File(bdir, name)
            writeDurable(f, json.encodeToString(Db.serializer(), db))
            null
        } catch (t: Throwable) { "النسخة ما اتعملتش (" + (t.message ?: t.javaClass.simpleName) + ")" }
    }

    /** استرجاع من نسخة محلية بالاسم */
    fun restoreFromLocal(name: String): String? {
        val f = localBackups().firstOrNull { it.name == name } ?: return "النسخة مش موجودة"
        val txt = try { f.readText() } catch (t: Throwable) { return "مقدرتش أقرا النسخة" }
        return restoreFrom(txt)
    }

    /** بداية محل جديد: الملف القديم بيتحفظ جنبه */
    fun startFresh() {
        synchronized(lock) {
            try { if (file.exists()) file.copyTo(File(dir, "shop-discarded-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
            loadFailed = false
            // إعادة ضبط المحل مش إعادة ضبط الترخيص: التفعيل وبداية السماح وآخر تاريخ بيفضلوا زي ما هما
            db = licenceAnchor(seed(), db)
        }
    }

    /** نسخة جديدة فاضية: مفيش أصناف ولا حسابات ولا عروض. التجربة بس لما CASHERK_DEMO=1 */
    private fun seed(): Db {
        if (System.getenv("CASHERK_DEMO") != "1") return Db(settings = Settings(shopName = ""))
        // المحل اللي بيتعمل من نسخة التجربة بيتحط في مجلده علامة demo-shop.marker. العلامة دي
        // هي هوية المحل التجريبي بعد كده — أي تجديد لبياناته بيتحدد بيها هي، مش بمتغير بيئة
        // ممكن يتشغّل على محل حقيقي. (المحلات اللي اتعملت قبل العلامة مالهاش علامة = مابنلمسهاش.)
        try { demoMarker().writeText("demo") } catch (_: Throwable) {}
        // الأصناف التجريبية بتتحط أول ما نوع النشاط يتحدد (setBusinessType) — عشان تبقى أصناف
        // النشاط نفسه مش أصناف نوع تاني. القايمة في DemoSeed، والتست بيلف على كل الأنواع.
        return Db(users = defaultUsers(), offers = defaultOffers())
    }

    /** علامة المحل التجريبي: ملف جوّه مجلد بيانات المحل نفسه (مش إعداد بيتسيريالايز ومش متغير بيئة) */
    fun demoMarker(): File = File(dir, "demo-shop.marker")
    fun isDemoShop(): Boolean = try { demoMarker().isFile } catch (_: Throwable) { false }

    /**
     * إعادة ضبط المحل التجريبي (زرار في الإعدادات، بيبان في المحل التجريبي بس):
     * بنحتفظ بملف بالحالي جنب المحل، وبعدين المحل يبدأ من الأول بنفس السيد التجريبي —
     * يعني نوع النشاط يرجع فاضي، ولما يختاره تاني بترجع أصناف نوعه.
     * بتشتغل بس على محل عليه العلامة: محل صاحب محل حقيقي مالهاش أي أثر عليه (بترجع رسالة).
     * الترخيص بيفضل زي ما هو — دي إعادة ضبط بيانات، مش إعادة ضبط ترخيص (زي startFresh).
     */
    fun resetDemoShop(): String? {
        if (!isDemoShop()) return "إعادة الضبط دي للمحل التجريبي بس"
        beginWrite()?.let { return it }
        try { if (file.exists()) file.copyTo(File(dir, "shop-discarded-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
        val fresh = Db(users = defaultUsers(), offers = defaultOffers()).copy(schemaVersion = SCHEMA_CURRENT)
        return if (mutate { d -> licenceAnchor(fresh, d) }) null else (writeFailed() ?: "الضبط ماحصلش")
    }

    val backup: Backup by lazy { Backup(this) }

    @Volatile var onSaved: (() -> Unit)? = null

    fun rawJson(): String = json.encodeToString(Db.serializer(), db)

    /** استرجاع من نسخة: بنتأكد إنها سليمة، وبنحفظ نسخة من الحالي الأول. بيرجع null لو تمام */
    // ملاحظة: النسخ الاحتياطية فيها بيانات المحل بس (مفيش licence.json ولا توكن جواها).
    // لو اتضاف يومًا استرجاع لمجلد كامل، لازم التوكن الجاي منه يتحقق بـ Licence.verifyToken
    // (توقيع + بصمة الجهاز + الإيميل) قبل ما يتقبل، عشان نسخة قديمة ماترجّعش ترخيص منتهي.
    fun restoreFrom(text: String): String? {
        val d = try { withLayers(withUsernames(json.decodeFromString(Db.serializer(), text))) } catch (t: Throwable) { return "النسخة دي تالفة" }
        try { if (file.exists()) file.copyTo(File(dir, "shop-before-restore-${System.currentTimeMillis()}.json"), overwrite = true) } catch (_: Throwable) {}
        synchronized(lock) { loadFailed = false; db = licenceAnchor(d, db); save(d) }
        return writeFailed()
    }

    /** كتابة مع fsync عشان قطع الكهربا ما يسيبش ملف فاضي أو ناقص */
    private fun writeDurable(f: File, text: String) {
        // DIAG: كتابة ذرية — مؤقت في نفس المجلد ثم ATOMIC_MOVE
        val w = File(f.parentFile, f.name + ".w")
        java.io.FileOutputStream(w).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        java.nio.file.Files.move(w.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    /** نسخة كل ساعة (آخر 48) + نسخة كل يوم (آخر 60) */
    private fun rotateBackups(bdir: File, text: String) {
        val hourFile = File(bdir, "shop-${today()}-%02d.json".format(LocalDateTime.now().hour))
        val dayFile = File(bdir, "shop-${today()}.json")
        var created = false
        if (!dayFile.exists()) { writeDurable(dayFile, text); created = true }
        if (!hourFile.exists()) { writeDurable(hourFile, text); created = true }
        if (!created) return
        val hourly = Regex("""shop-\d{4}-\d{2}-\d{2}-\d{2}\.json""")
        val daily = Regex("""shop-\d{4}-\d{2}-\d{2}\.json""")
        val files = bdir.listFiles() ?: return
        files.filter { hourly.matches(it.name) }.sortedByDescending { it.name }.drop(48).forEach { it.delete() }
        files.filter { daily.matches(it.name) }.sortedByDescending { it.name }.drop(60).forEach { it.delete() }
    }

    private fun save(next: Db, retainedInMemory: Boolean = true) {
        if (loadFailed) return   // مش هنكتب فوق ملف ماقدرناش نقراه
        try {
            val text = json.encodeToString(Db.serializer(), next)
            val tmp = File(dir, "shop.tmp")
            writeDurable(tmp, text)
            // آخر حالة سليمة قبل الاستبدال: لو الملف الأساسي اتلف بعد كده، دي أقرب نسخة للاسترجاع
            if (file.exists()) try { writeDurable(File(dir, "shop.prev.json"), file.readText()) } catch (_: Throwable) {}
            // استبدال ذري بس: لو النظام مش قادر يستبدل ذريًا، الحفظ بيفشل ومفيش أي استبدال عادي بعده
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            // الاسم الجديد نفسه لازم ينزل على القرص، وإلا قطع الكهربا بعد اللحظة دي ممكن يرجّع الاسم القديم
            try { java.nio.channels.FileChannel.open(dir.toPath(), java.nio.file.StandardOpenOption.READ).use { it.force(true) } } catch (_: Throwable) {}
            saveError = ""
            saveErrorTech = ""
            try { rotateBackups(File(dir, "backups").also { it.mkdirs() }, text) } catch (_: Throwable) {}
        } catch (t: Throwable) {
            saveFailureKeptPendingChange = retainedInMemory
            saveErrorTech = (t.message ?: t.javaClass.simpleName)
            saveError = if (retainedInMemory) "⚠ الحفظ متوقف — الفاتورة في الذاكرة ومش محفوظة على الجهاز."
                else "⚠ الحفظ فشل — التغيير ماتسجّلش. اتأكد من مساحة القرص وحاول تاني."
        }
        if (retainedInMemory) notifySaved()
    }

    private fun notifySaved() {
        try { onSaved?.invoke() } catch (_: Throwable) {}
    }

    /** الجهاز اتفعّل مرة: العلامة بتتكتب هنا كمان، فمسح ملف الترخيص مايرجّعوش لحالة «مفعلش ولا مرة» */
    /** أنكور الترخيص: التفعيل (أو)، بداية السماح (الأقدم)، آخر تاريخ (الأكبر) — عشان مسح licence.json أو استرجاع نسخة قديمة مايرجّعش السماح من الأول */
    private fun licenceAnchor(fresh: Db, old: Db): Db {
        val a = old.settings
        val b = fresh.settings
        val grace = listOf(a.licenceGraceStart, b.licenceGraceStart).filter { it > 0 }.minOrNull() ?: 0L
        val trial = listOf(a.licenceTrialStart, b.licenceTrialStart).filter { it > 0 }.minOrNull() ?: 0L
        return fresh.copy(settings = b.copy(
            licenceActivated = a.licenceActivated || b.licenceActivated,
            licenceGraceStart = grace,
            licenceSeen = maxOf(a.licenceSeen, b.licenceSeen),
            licenceTrialStart = trial
        ))
    }

    /**
     * بداية السماح محفوظة في بيانات المحل كمان: مسح licence.json مايبدأش أسبوع سماح جديد.
     * بتتكتب مرة واحدة ومبتنزلش أبدًا (أقدم قيمة هي اللي تفضل)، وبتشتغل حتى والترخيص موقوف —
     * عشان كده مش بتعدي على بوابة الكتابة العادية.
     */
    fun noteLicenceGraceStart(sec: Long) {
        if (sec <= 0) return
        val cur = db.settings.licenceGraceStart
        if (cur in 1 until sec) return
        synchronized(lock) {
            val next = db.copy(settings = db.settings.copy(licenceGraceStart = sec))
            db = next
            save(next)
        }
    }

    /**
     * أقدم نشاط مسجّل في البيانات (فاتورة/وردية/جلسة) بالثواني — 0 لو مفيش.
     * بيستخدم عشان بيانات مستوردة من تركيب قديم ماتجيبش تجربة جديدة: البداية بترجع لأقدم نشاط.
     */
    fun earliestActivitySec(): Long {
        val d = licenceActivityDays(db)
            .mapNotNull { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            // أي تاريخ أقدم من أول إصدار للبرنامج مش نشاط حقيقي: ملف تمبلت أو نسخة تجريبية قديمة
            // مايحرقش تجربة محل جديد. الأرضية ثابتة في الكود، مش تاريخ النهاردة.
            .filter { !it.isBefore(LICENCE_ACTIVITY_FLOOR) }
            .minOrNull() ?: return 0L
        return d.atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
    }

    /** بداية التجربة في بيانات المحل: الأقدم هو اللي يمشي، ومسح licence.json مايبدأش ٣٠ يوم جداد */
    fun noteLicenceTrialStart(sec: Long) {
        if (sec <= 0) return
        val cur = db.settings.licenceTrialStart
        if (cur in 1 until sec) return
        synchronized(lock) {
            val next = db.copy(settings = db.settings.copy(licenceTrialStart = sec))
            db = next
            save(next)
        }
    }

    /** آخر تاريخ شافه البرنامج — نسخة قاعدة البيانات، بتعيش بعد مسح ملف الترخيص (بيكشف رجوع الساعة) */
    fun noteLicenceSeen(sec: Long) {
        if (sec <= 0 || sec <= db.settings.licenceSeen) return
        synchronized(lock) {
            val next = db.copy(settings = db.settings.copy(licenceSeen = sec))
            db = next
            save(next)
        }
    }

    /** قبول توكن جديد بس هو اللي بيمسح الأنكور (الترخيص رجع ساري، مفيش سماح) */
    fun clearLicenceGraceStart() {
        if (db.settings.licenceGraceStart == 0L) return
        synchronized(lock) {
            val next = db.copy(settings = db.settings.copy(licenceGraceStart = 0L))
            db = next
            save(next)
        }
    }

    fun markLicenceActivated() {
        try {
            if (db.settings.licenceActivated) return
            synchronized(lock) {
                val next = db.copy(settings = db.settings.copy(licenceActivated = true))
                db = next
                save(next)
            }
        } catch (_: Throwable) {}
    }

    /** سبب رفض الكتابة، أو null لو الكتابة مسموحة. أي عملية بتعدّل بيانات المحل لازم تسأل ده الأول. */
    fun writeBlockReason(): String? = when {
        pos.licence.Licence.readOnly -> pos.licence.Licence.blockReason()
        loadFailed ->
            "ملف المحل مش مقروء، فالكتابة متوقفة عشان البيانات مابتتكتبش فوق بعض. اعمل نسخة احتياطية واتصل بالدعم."
        else -> null
    }

    /** آخر كتابة نجحت فعلًا على القرص؟ بيترجع true قبل أي كتابة، وبيتحدد بعد كل mutate */
    private var lastWriteOk = true

    /** أول سطر في أي عملية بتعدّل: بيرجّع سبب الرفض (ترخيص/ملف) أو null، وبيصفّر نتيجة آخر كتابة */
    private fun beginWrite(): String? { lastWriteOk = true; return writeBlockReason() }

    /** سبب فشل الكتابة بعد المحاولة، أو null لو اتحفظت فعلًا. بيمنع أي «اتحفظ» بعد حفظ فشل. */
    /** سبب فشل آخر كتابة (ترخيص موقوف أو حفظ فشل)، أو null لو العملية اتكتبت فعلًا.
     *  للواجهة اللي بتنادي عملية تعديل من غير ما تقرا نتيجتها. */
    fun lastWriteError(): String? = writeBlockReason() ?: writeFailed()

    /** إعادة محاولة الحفظ من غير ما نلمس معنى البيع: نفس البيانات اللي في الذاكرة بتتحفظ تاني */
    fun retrySave(): Boolean {
        // نفس بوابة الترخيص: إعادة المحاولة مش طريقًا للكتابة والترخيص موقوف
        if (writeBlockReason() != null) { writeBlocked = true; return false }
        synchronized(lock) { save(db) }
        lastWriteOk = saveError.isEmpty()
        writeBlocked = !lastWriteOk
        return lastWriteOk
    }

    fun writeFailed(): String? = if (lastWriteOk) null
        else saveError.ifBlank { "الحفظ فشل والبيانات في الذاكرة بس. اتأكد من مساحة القرص، واعمل نسخة احتياطية قبل ما تقفل البرنامج. لو فضلت المشكلة قول للمدير." }

    /** true لو الكتابة حصلت فعلًا. false = العملية اترفضت (ترخيص منتهي أو ملف مش مقروء) ومفيش حاجة اتكتبت. */
    private fun mutate(commitBeforeDisplay: Boolean = false, f: (Db) -> Db): Boolean {
        // الترخيص الموقوف = قراءة فقط: مفيش أي كتابة على بيانات المحل. القراءة والتقارير والتصدير شغالين عادي.
        lastWriteOk = true
        if (writeBlockReason() != null) {
            writeBlocked = true
            try { pos.licence.Licence.onBlocked?.invoke() } catch (_: Throwable) {}
            return false
        }
        synchronized(lock) {
            val next = endTillException(f(db))
            // مسارات المراجعة تفضل على الحالة القديمة لو الحفظ فشل، عشان ينفع تعيد المحاولة.
            if (commitBeforeDisplay) {
                save(next, retainedInMemory = false)
                if (saveError.isEmpty()) { db = next; notifySaved() }
            } else {
                db = next
                save(next)
            }
        }
        writeBlocked = false
        lastWriteOk = saveError.isEmpty()
        if (!lastWriteOk) writeBlocked = true
        return lastWriteOk
    }

    /**
     * استثناء «اتعمل من الكاشير» (tillCreated) بيخلص نهائيًا أول ما يبقى للصنف رصيد حقيقي —
     * استلام بضاعة أو جرد أو تعديل كمية. العلامة بتتشال من الصنف نفسه مش بتتحسب وقت الفحص،
     * عشان لو رصيده رجع صفر تاني يخضع لقواعد المخزون العادية وتظهر عليه «خلص».
     */
    private fun endTillException(d: Db): Db {
        if (d.items.none { it.tillCreated && it.qty > 0 }) return d
        return d.copy(items = d.items.map { if (it.tillCreated && it.qty > 0) it.copy(tillCreated = false) else it })
    }

    // ---------- مستخدمين وعروض ----------
    /** حسابات النسخ القديمة ملهاش اسم دخول: نديها واحد مميّز */
    private fun withUsernames(d: Db): Db {
        if (d.users.none { it.username.isBlank() }) return d
        val taken = d.users.map { it.username.trim().lowercase() }.filter { it.isNotBlank() }.toMutableSet()
        var n = 0
        val fixed = d.users.map { u ->
            if (u.username.isNotBlank()) u else {
                var cand = if (u.role == "manager") "manager" else "user"
                var i = 1
                var c = cand
                while (c in taken) { i++; c = cand + i }
                taken += c
                u.copy(username = c)
            }
        }
        return d.copy(users = fixed)
    }

    /** أول تشغيل: لسه مفيش حسابات */
    val needsSetup: Boolean get() = db.users.isEmpty()

    fun completeSetup(shopName: String, managerName: String, username: String, pin: String) = mutate { d ->
        d.copy(
            settings = d.settings.copy(shopName = shopName.trim()),
            users = listOf(hashUser(User(id = "u-" + UUID.randomUUID().toString().substring(0, 6), name = managerName.trim(), role = "manager", pin = pin, username = username.trim())))
        )
    }

    // ---------- كود استرجاع صاحب المحل ----------
    /** بيولّد كود جديد، بيخزّن هاشه + بصمة الجهاز، وبيرجّع النص للعرض مرة واحدة بس */
    fun issueRecoveryCode(device: String): String {
        val code = Recovery.newCode()
        val h = Recovery.hash(code)
        mutate { d -> d.copy(settings = d.settings.copy(recHash = h, recDev = device)) }
        Recovery.pending = code
        return code
    }
    fun recHash(): String = db.settings.recHash
    fun recDevice(): String = db.settings.recDev
    fun managerUser(): User? = db.users.firstOrNull { it.role == "manager" }

    /** تغيير كود دخول المدير من مسار الاسترجاع — بعد ما الكود يتحقق بس */
    fun setManagerPin(pin: String): Boolean {
        val m = managerUser() ?: return false
        mutate { d -> d.copy(users = d.users.map { if (it.id == m.id) hashUser(it.copy(pin = pin)) else it }) }
        return true
    }

    // قفل محاولات كود الاسترجاع: ٥ غلط = ١٥ دقيقة، محفوظ على القرص (مايتصفّرش بقفل البرنامج)
    private val recLockFile: java.io.File get() = java.io.File(dir, "recovery-lock.txt")
    fun recoveryLockLeftSec(): Long {
        val until = try { recLockFile.readText().trim().substringAfter('|').toLongOrNull() ?: 0L } catch (_: Throwable) { 0L }
        val left = until - System.currentTimeMillis() / 1000
        return if (left > 0) left else 0L
    }
    /** محاولة غلط: بيرجّع عدد المحاولات، ولو وصلت ٥ بيتقفل ١٥ دقيقة */
    fun noteRecoveryFail(): Int {
        val txt = try { recLockFile.readText().trim() } catch (_: Throwable) { "" }
        val fails = (txt.substringBefore('|').toIntOrNull() ?: 0) + 1
        val oldUntil = txt.substringAfter('|', "").toLongOrNull() ?: 0L
        val until = if (fails >= 5) System.currentTimeMillis() / 1000 + 15 * 60 else oldUntil
        try { recLockFile.writeText("$fails|$until") } catch (_: Throwable) {}
        return fails
    }
    fun resetRecoveryFails() { try { recLockFile.delete() } catch (_: Throwable) {} }

    /** سجل محاولات الاسترجاع على القرص — كل محاولة فاشلة بتتكتب عشان تبان في المحل */
    fun logRecovery(line: String) {
        try {
            java.io.File(dir, "recovery-log.txt").appendText(
                java.time.LocalDateTime.now().toString() + "  " + line + "\n"
            )
        } catch (_: Throwable) {}
    }

    /**
     * نسخة المعاينة بس: مسح شامل والبدء من الأول.
     * بيرجّع إعدادات المصنع مع الاحتفاظ بحالة الترخيص (عشان التجربة ماترجعش من الصفر كل مرة).
     */
    fun wipeForPreview(): Boolean = mutate { d ->
        Db(settings = Settings(
            licenceTrialStart = d.settings.licenceTrialStart,
            licenceSeen = d.settings.licenceSeen
        ))
    }

    fun usernameTaken(username: String, exceptUserId: String = ""): Boolean =
        db.users.any { it.username.trim().lowercase() == username.trim().lowercase() && it.id != exceptUserId }

    // قفل تخمين كود الدخول: ٥ محاولات غلط = دقيقة، محفوظ على القرص (مابيتصفّرش بقفل البرنامج ولا بإعادة التشغيل)
    private val loginLockFile: java.io.File get() = java.io.File(dir, "login-lock.txt")
    private var loginFails: MutableMap<String, Int> = mutableMapOf()
    private var loginLockUntil: MutableMap<String, Long> = mutableMapOf()
    private var loginLockLoaded = false
    private fun loadLoginLock() {
        if (loginLockLoaded) return; loginLockLoaded = true
        try {
            loginLockFile.readLines().filter { it.contains('|') }.forEach { line ->
                val p = line.split('|')
                if (p.size >= 3) {
                    loginFails[p[0]] = p[1].toIntOrNull() ?: 0
                    val until = p[2].toLongOrNull() ?: 0L
                    if (until > System.currentTimeMillis()) loginLockUntil[p[0]] = until
                }
            }
        } catch (_: Throwable) {}
    }
    private fun saveLoginLock() {
        try {
            loginLockFile.writeText((loginFails.keys + loginLockUntil.keys).distinct().joinToString("\n") { k ->
                "$k|${loginFails[k] ?: 0}|${loginLockUntil[k] ?: 0L}"
            })
        } catch (_: Throwable) {}
    }
    /** فاضل كام ثانية قفل على اسم الدخول ده */
    fun loginLockedSeconds(username: String): Int {
        loadLoginLock()
        val k = username.trim().lowercase()
        val until = loginLockUntil[k] ?: 0L
        val left = ((until - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)
        if (left == 0 && until != 0L) { loginLockUntil.remove(k); saveLoginLock() }
        return left
    }

    /** دخول بالاسم والكود + القفل. بيرجع (المستخدم، رسالة الخطأ) */
    fun loginChecked(username: String, pin: String): Pair<User?, String> {
        loadLoginLock()
        val k = username.trim().lowercase()
        if (k.isBlank()) return null to ""
        val left = loginLockedSeconds(k)
        if (left > 0) return null to "محاولات كتير غلط — استنى $left ثانية"
        val u = db.users.firstOrNull { it.username.trim().lowercase() == k && Pins.verify(pin, it.pin) }
        if (u != null) {
            if ((loginFails[k] ?: 0) != 0 || loginLockUntil.containsKey(k)) { loginFails[k] = 0; loginLockUntil.remove(k); saveLoginLock() }
            return u to ""
        }
        val f = (loginFails[k] ?: 0) + 1
        if (f >= 5) {
            loginFails[k] = 0
            loginLockUntil[k] = System.currentTimeMillis() + 60_000
            saveLoginLock()
            return null to "الكود غلط ٥ مرات — استنى دقيقة"
        }
        loginFails[k] = f; saveLoginLock()
        return null to ""
    }

    /** دخول بالاسم والكود. نفس النتيجة (null) لو الاسم أو الكود غلط أو الاسم مقفول */
    fun login(username: String, pin: String): User? = loginChecked(username, pin).first

    private fun defaultUsers(): List<User> = listOf(
        hashUser(User(id = "u-mgr", name = "أحمد", role = "manager", pin = "1111", username = "manager")),
        hashUser(User(id = "u-mgr-emp", name = "أحمد (موظف)", role = "employee", pin = "2222", username = "ahmed")),
        hashUser(User(id = "u-emp", name = "محمود", role = "employee", pin = "3333", username = "mahmoud"))
    )

    private fun defaultOffers(): List<Offer> = listOf(
        Offer(id = "of-1", name = "عرض نهاية الأسبوع", kind = "percent", value = 10.0,
            startDate = LocalDate.now().minusDays(3).toString(), endDate = LocalDate.now().plusDays(4).toString()),
        Offer(id = "of-2", name = "خصم 50 جنيه", kind = "amount", value = 50.0,
            startDate = "", endDate = LocalDate.now().plusDays(10).toString())
    )

    fun defaultUser(): User = db.users.firstOrNull { it.role == "manager" } ?: db.users.first()

    // ---------- طرق الدفع ----------
    /**
     * طرق الدفع المسموحة لنشاط واحد. الكاش دايمًا موجود.
     * الشيك (وأي طريقة مش كاش) مابيظهرش غير لو النشاط مفعّلهاله بنفسه — الافتراضي مقفول.
     */
    fun methodsFor(biz: String): List<String> {
        val s = db.settings
        val explicit = s.payByBiz[biz]
        val raw = explicit ?: listOfNotNull(
            Pay.VODAFONE.takeIf { s.payVodafone },
            Pay.INSTAPAY.takeIf { s.payInstapay },
            Pay.VISA.takeIf { s.payVisa })
        // الشيك للنشاطين اللي بيشتغلوا بيه بس (الذهب والجملة) — قاعدة أمر. حتى لو المفتاح اتكتب
        // لنشاط تاني في بيانات قديمة، مايظهرش في شاشة الدفع.
        val nonCash = if (chequesAllowed(biz)) raw else raw.filter { it != Pay.CHEQUE }
        return (listOf(Pay.CASH) + nonCash.filter { it != Pay.CASH }).distinct()
    }

    /** النشاط ده من الأنشطة اللي الشيك جزء منها؟ (ذهب وجملة بس) */
    fun chequesAllowed(biz: String = BusinessTypes.effective(db.settings)): Boolean =
        biz == "gold" || biz == "wholesale"

    /** تاب «الشيكات» يظهر؟ لازم النشاط يشتغل بالشيك والمفتاح مفتوح — أو يكون فيه شيكات مسجّلة
     *  أصلًا، عشان بيانات محل ما تختفيش لو المفتاح اتقفل. */
    fun chequesTabOn(): Boolean = (chequesAllowed() && activityMethodOn(Pay.CHEQUE)) || db.cheques.isNotEmpty()

    /** طرق الدفع للنشاط الحالي (اللي المحل شغال بيه) */
    fun enabledMethods(): List<String> = methodsFor(BusinessTypes.effective(db.settings))

    fun isMethodOn(method: String): Boolean = enabledMethods().contains(method)

    /** الطريقة دي مفتوحة للنشاط ده؟ (النشاط الحالي لو مش محدد) */
    fun activityMethodOn(method: String, biz: String = BusinessTypes.effective(db.settings)): Boolean =
        methodsFor(biz).contains(method)

    /** فتح/قفل طريقة دفع لنشاط واحد بس — النشاط التاني مايتأثرش */
    fun setActivityMethod(biz: String, method: String, on: Boolean) = mutate { d ->
        val cur = methodsFor(biz).toMutableList()
        if (on) { if (!cur.contains(method)) cur.add(method) } else cur.remove(method)
        if (cur.isEmpty()) cur.add(Pay.CASH)
        d.copy(settings = d.settings.copy(payByBiz = d.settings.payByBiz + (biz to cur)))
    }

    fun setPayMethod(method: String, on: Boolean) = mutate { d ->
        val s = d.settings
        d.copy(settings = when (method) {
            Pay.CASH -> s.copy(payCash = on)
            Pay.VODAFONE -> s.copy(payVodafone = on)
            Pay.INSTAPAY -> s.copy(payInstapay = on)
            Pay.VISA -> s.copy(payVisa = on)
            else -> s
        })
    }

    fun methodTotals(date: String = reportDay()): List<MethodTotal> {
        val sales = salesOf(date)
        val on = enabledMethods()
        return Pay.all.filter { m -> on.contains(m) || sales.any { it.payMethod == m } }.map { m ->
            val invs = sales.filter { it.payMethod == m || it.viaMethod(m) > 0.004 }
            MethodTotal(m, invs.size, invs.sumOf { it.viaMethod(m) } - returnRecs(date).filter { it.refundMethod == m }.sumOf { it.refund }, invs.sumOf { it.commVia(m) })
        }
    }

    /** إجمالي العمولات المحصلة النهاردة (منفصلة عن المبيعات) */
    fun commissionOf(date: String = reportDay()): Double = salesOf(date).sumOf { it.commission }

    /** المبلغ اللي المفروض يبان في المحفظة/البنك = التحويلات + العمولات */
    fun transfersTotal(date: String = reportDay()): Double =
        salesOf(date).sumOf { it.paidNow - it.viaMethod(Pay.CASH) + it.commission }

    fun setCommDefault(method: String, value: Double) = mutate { d ->
        d.copy(settings = d.settings.copy(commDefault = d.settings.commDefault + (method to value)))
    }

    fun commDefault(method: String): Double = db.settings.commDefault[method] ?: 0.0

    /** حساب كل موظف: فواتير، مبيعات، كاش، تحويلات، عمولات */
    /** مفتاح تجميع البائع: الـ id لو موجود (ثابت)، وإلا الاسم زي الفواتير القديمة */
    private fun sellerKey(inv: Invoice): String = inv.sellerId.ifBlank { inv.sellerName.ifBlank { "غير معروف" } }
    private fun sellerLabel(key: String): String = db.users.firstOrNull { it.id == key }?.name ?: key

    fun sellerTotals(date: String = reportDay()): List<SellerTotal> =
        salesOf(date).groupBy { sellerKey(it) }.map { (key, invs) ->
            SellerTotal(
                name = sellerLabel(key),
                count = invs.size,
                total = invs.sumOf { it.total },
                cash = invs.sumOf { it.viaMethod(Pay.CASH) },
                transfers = invs.sumOf { it.paidNow - it.viaMethod(Pay.CASH) },
                commission = invs.sumOf { it.commission }
            )
        }.sortedByDescending { it.total }

    fun methodTotal(method: String, date: String = reportDay()): Double =
        salesOf(date).sumOf { if (method == Pay.CREDIT) it.onCredit else it.viaMethod(method) }

    fun upsertUser(u: User) = mutate { d ->
        val uu = hashUser(u)
        val exists = d.users.any { it.id == uu.id }
        d.copy(users = if (exists) d.users.map { if (it.id == uu.id) uu else it } else d.users + uu)
    }

    fun pinTaken(pin: String, exceptUserId: String = ""): Boolean =
        db.users.any { Pins.verify(pin, it.pin) && it.id != exceptUserId }

    fun managersCount(): Int = db.users.count { it.role == "manager" }

    /** كود مدير صح؟ بيرجع اسم المدير أو null. للفحص بس (من غير عدّ محاولات) — لإدخال الكود استخدم tryManagerPin */
    fun managerByPin(pin: String): User? = if (pin.isBlank()) null else db.users.firstOrNull { it.role == "manager" && Pins.verify(pin, it.pin) }

    /** الإضافة السريعة من الكاشير: مسموحة افتراضيًا؛ المدير بيقفلها بمفتاح till.add.off */
    fun canTillAdd(u: User?): Boolean = u == null || u.role == "manager" || "till.add.off" !in u.perms

    /** كود موافقة المدير: لو متسجل بيستخدمه، ولو فاضي بيرجع لكود الدخول */
    fun managerByApprovalPin(pin: String): User? {
        if (pin.isBlank()) return null
        return db.users.firstOrNull { it.role == "manager" && it.approvalPin.isNotBlank() && Pins.verify(pin, it.approvalPin) }
            ?: db.users.firstOrNull { it.role == "manager" && it.approvalPin.isBlank() && Pins.verify(pin, it.pin) }
    }

    /** كود الموافقة مش مستخدم مع مدير تاني ولا مع كود دخول حد */
    fun approvalPinTaken(pin: String, exceptUserId: String = ""): Boolean =
        db.users.any { it.id != exceptUserId && (Pins.verify(pin, it.pin) || (it.approvalPin.isNotBlank() && Pins.verify(pin, it.approvalPin))) }

    // قفل مركزي لتخمين كود المدير: 5 محاولات غلط = دقيقة قفل، ساري على التطبيق كله (دفع/مرتجع/استلام) ومابيتصفّرش بقفل البرنامج (محفوظ على القرص)
    private var pinFails = 0
    @Volatile private var pinLockUntil = 0L
    private var lockLoaded = false
    private val lockFile: java.io.File get() = java.io.File(dir, "pin-lock.txt")
    private fun loadLock() {
        if (lockLoaded) return; lockLoaded = true
        try { val p = lockFile.readText().trim().split('|'); pinLockUntil = p[0].toLong(); pinFails = p[1].toInt() } catch (_: Throwable) {}
    }
    private fun saveLock() { try { lockFile.writeText("$pinLockUntil|$pinFails") } catch (_: Throwable) {} }
    fun pinLockedSeconds(): Int { loadLock(); return ((pinLockUntil - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0) }
    /** محاولة كود مدير واحدة — تتنادى لما الكود يكتمل (4 أرقام) بس، مش مع كل رقم. بيرجع المدير لو صح، null لو غلط أو مقفول */
    fun tryManagerPin(pin: String): User? {
        if (pinLockedSeconds() > 0) return null
        val u = managerByApprovalPin(pin)
        if (u != null) { pinFails = 0; saveLock(); return u }
        if (pin.length == 4) { pinFails++; if (pinFails >= 5) { pinLockUntil = System.currentTimeMillis() + 60_000; pinFails = 0 }; saveLock() }
        return null
    }
    /** المتاح للعميل: الحد - اللي عليه. null = من غير حد */
    fun creditAvailable(customerId: String): Double? {
        val c = customerById(customerId) ?: return null
        return if (c.limit > 0) (c.limit - balanceOf(customerId)).coerceAtLeast(0.0) else null
    }

    fun checkPin(userId: String, pin: String): Boolean =
        db.users.firstOrNull { it.id == userId }?.let { Pins.verify(pin, it.pin) } == true

    // ---------- الحضور والانصراف بكود الموظف ----------
    // الموظف بيكتب كوده، والنظام بيسجل حضوره أو انصرافه هو — مفيش تسجيل باسم حد تاني من غير مدير.
    // التسجيل اليدوي للمدير بيتسجل معاه سببه ومين عمله، ومبيتمسحش.

    /** الموظف اللي الكود بتاعه ده (كود الدخول). بيرجع null لو مفيش تطابق */
    fun userByCode(code: String): User? {
        val c = code.trim()
        if (c.isBlank()) return null
        return db.users.firstOrNull { Pins.verify(c, it.pin) }
    }

    /**
     * كود الحضور مع القفل: ٥ محاولات غلط = قفل دقيقة، والقفل محفوظ على القرص زي قفل الدخول
     * (عشان مايتلفش بإعادة تشغيل البرنامج). بيرجع (الموظف، رسالة الخطأ).
     */
    fun userByCodeChecked(code: String): Pair<User?, String> {
        loadLoginLock()
        val c = code.trim()
        if (c.isBlank()) return null to ""
        // القفل على الحضور كله مش على الكود اللي اتجرب: كود ٤ أرقام يعني ١٠٠٠٠ احتمال، قفل لكل كود لوحده مايحميش حاجة
        val k = "attendance"
        val left = loginLockedSeconds(k)
        if (left > 0) return null to "محاولات كتير غلط — استنى $left ثانية"
        val u = db.users.firstOrNull { Pins.verify(c, it.pin) }
        if (u != null) {
            if ((loginFails[k] ?: 0) != 0 || loginLockUntil.containsKey(k)) { loginFails[k] = 0; loginLockUntil.remove(k); saveLoginLock() }
            return u to ""
        }
        val f = (loginFails[k] ?: 0) + 1
        if (f >= 5) {
            loginFails[k] = 0
            loginLockUntil[k] = System.currentTimeMillis() + 60_000
            saveLoginLock()
            return null to "الكود غلط ٥ مرات — استنى دقيقة"
        }
        loginFails[k] = f; saveLoginLock()
        return null to ""
    }

    /** آخر موظف سجل دخول على الجهاز — للانصراف التلقائي وقت إغلاق البرنامج */
    private var lastLoginUserId: String = ""

    /** حضور تلقائي: أول ما الموظف يسجل دخول بحسابه (قاعدة أمر: الحضور مش محتاج كود تاني) */
    fun attAutoIn(user: User): String? {
        lastLoginUserId = user.id
        // أي يوم سابق سايب فترة مفتوحة = البرنامج اتقفل من غير خروج. بنحاول نقفلها على آخر نبضة
        attRecoverOpenSpans()
        // صف قديم مفتوح من يوم تاني مايمنعش حضور النهاردة (attOpenOf مفيهوش فلتر تاريخ).
        // وصف الملخص المشتق (AUTO_ATT_MARK) مش «تسجيل حضور قديم» — الفترات هي اللي بتحكم، مش الملخص.
        if (db.attendance.lastOrNull { it.userId == user.id && it.open && it.byName != AUTO_ATT_MARK }?.date == today()) return null
        if (attDayOf(user.id)?.open == true) return null
        beginWrite()?.let { return it }
        val now = nowStamp()
        val day = today()
        mutate { d ->
            val exists = d.attDays.any { it.userId == user.id && it.date == day }
            val days = if (exists) d.attDays.map {
                if (it.userId == user.id && it.date == day) it.copy(spans = it.spans + AttSpan(inTs = now)) else it
            } else d.attDays + AttDay(
                id = d.nextAttDay, userId = user.id, userName = user.name, date = day, spans = listOf(AttSpan(inTs = now))
            )
            d.copy(attDays = days, nextAttDay = if (exists) d.nextAttDay else d.nextAttDay + 1)
                .withAttSummary(user.id, day)
        }
        writeHeartbeat()
        return writeFailed()
    }

    /** يوم حضور موظف في تاريخ معيّن (آخر صف لو اتكرر) */
    fun attDayOf(userId: String, date: String = today()): AttDay? =
        db.attDays.lastOrNull { it.userId == userId && it.date == date }

    /**
     * ملخص `attendance` بيتحدّث **مشتق** من `attDays`: صف واحد لكل (موظف، يوم) بيتعاد بناؤه من الفترات.
     * الشاشة والتقارير بتقرا `attendance` (فالنسخ القديمة والرجوع لورا بيفضلوا شغالين)، والفترات الخام في `attDays`.
     * أي كتابة على `attDays` بتعدّي من هنا، فالاتنين مستحيل يختلفوا. الصف اليدوي (manual) مابنلمسوش.
     */
    private fun Db.withAttSummary(userId: String, date: String): Db {
        val day = attDays.lastOrNull { it.userId == userId && it.date == date } ?: return this
        if (day.spans.isEmpty()) return this
        val inTs = day.spans.first().inTs
        val outTs = if (day.spans.all { it.outTs.isNotBlank() }) day.spans.last().outTs else ""
        val sameDay = attendance.filter { it.userId == userId && it.date == date }
        val mine = sameDay.lastOrNull { it.byName == AUTO_ATT_MARK }
        return when {
            // صف الملخص بتاعنا: بيتحدّث في مكانه
            mine != null -> copy(attendance = attendance.map { if (it.id == mine.id) it.copy(inTs = inTs, outTs = outTs) else it })
            // صف قديم لنفس اليوم (من نسخة أقدم أو تسجيل يدوي): مابنلمسوش ومابنضيفش صف تاني جنبه
            sameDay.isNotEmpty() -> this
            else -> copy(attendance = attendance + Attendance(
                id = nextAtt, userId = userId, userName = day.userName, date = date,
                inTs = inTs, outTs = outTs, byName = AUTO_ATT_MARK
            ), nextAtt = nextAtt + 1)
        }
    }

    /** دقايق فترة واحدة. الفترة المفتوحة بتتحسب لحد دلوقتي، والمفتوحة اللي عليها unresolved مابتتحسبش */
    fun attSpanMinutes(sp: AttSpan): Int {
        if (sp.unresolved) return 0
        return try {
            val from = LocalDateTime.parse(sp.inTs)
            val to = if (sp.outTs.isNotBlank()) LocalDateTime.parse(sp.outTs) else LocalDateTime.parse(nowStamp())
            ChronoUnit.MINUTES.between(from, to).toInt().coerceAtLeast(0)
        } catch (_: Throwable) { 0 }
    }

    /** إجمالي اليوم = مجموع الفترات بس — الوقت اللي البرنامج كان مقفول فيه مش داخل */
    fun attDayMinutes(d: AttDay): Int = d.spans.sumOf { attSpanMinutes(it) }

    /** الفجوات بين الفترات: (من، لـ، دقايق) — للعرض بس، مش بتتحسب */
    fun attDayGaps(d: AttDay): List<Triple<String, String, Int>> {
        val out = ArrayList<Triple<String, String, Int>>()
        val closed = d.spans.filter { it.outTs.isNotBlank() }
        for (i in 0 until closed.size - 1) {
            val a = closed[i]; val b = closed[i + 1]
            val m = try {
                ChronoUnit.MINUTES.between(LocalDateTime.parse(a.outTs), LocalDateTime.parse(b.inTs)).toInt()
            } catch (_: Throwable) { 0 }
            if (m > 0) out.add(Triple(a.outTs, b.inTs, m))
        }
        return out
    }

    /** ملف النبضة: ملف صغير مستقل، مش shop.json — بيكتبه الثريد الدوري كل دقيقة */
    private fun heartbeatFile() = File(dir, "att-heartbeat.txt")

    fun writeHeartbeat() {
        // كتابة ذرية زي shop.json بالظبط: ملف مؤقت + fsync + ATOMIC_MOVE.
        // قبل كده كانت writeText عادية، وقتل في نص الكتابة كان بيسيب ملف مقطوع →
        // lastHeartbeat() ترجّع null → فترات الحضور تفضل «غير محسوم» بلا داعي.
        try {
            val tmp = File(dir, "att-heartbeat.tmp")
            writeDurable(tmp, System.currentTimeMillis().toString())
            java.nio.file.Files.move(tmp.toPath(), heartbeatFile().toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Throwable) {}
    }

    private fun lastHeartbeat(): LocalDateTime? = try {
        val ms = heartbeatFile().readText().trim().toLong()
        if (ms <= 0) null else LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), java.time.ZoneId.systemDefault())
    } catch (_: Throwable) { null }

    /**
     * قفل الفترات اللي فضلت مفتوحة من تشغيل سابق (قفل مفاجئ).
     * فرق لحد ٣ دقايق بين آخر نبضة والآن = القفل كان قريب، فبنقفلها على آخر نبضة وبنعلّمها estimated.
     * أي حاجة أكبر، أو مفيش نبضة، = «غير محسوم»: مفيش وقت بنخترعه، والفترة بتفضل مفتوحة وعليها العلامة.
     */
    fun attRecoverOpenSpans() {
        val openDays = db.attDays.filter { it.open }
        if (openDays.isEmpty()) return
        val hb = lastHeartbeat()
        val now = LocalDateTime.now()
        beginWrite()?.let { return }
        val touched = openDays.map { it.userId to it.date }
        mutate { d ->
            var nd = d.copy(attDays = d.attDays.map { day ->
                if (!day.open) day else {
                    val sp = day.spans.last()
                    val diff = if (hb == null) Long.MAX_VALUE else ChronoUnit.MINUTES.between(hb, now)
                    if (hb != null && diff in 0..3 && hb.toString() >= sp.inTs) {
                        day.copy(spans = day.spans.dropLast(1) + sp.copy(
                            outTs = hb.toString(), closedBy = "نبضة", estimated = true
                        ))
                    } else {
                        day.copy(spans = day.spans.dropLast(1) + sp.copy(unresolved = true, closedBy = "غير محسوم"))
                    }
                }
            })
            touched.forEach { (u, dt) -> nd = nd.withAttSummary(u, dt) }
            nd
        }
    }

    /** انصراف تلقائي: عند خروج الموظف من حسابه أو قفل ورديته */
    fun attAutoOut(user: User): String? {
        val day = attDayOf(user.id)
        if (day != null && day.open) {
            beginWrite()?.let { return it }
            val now = nowStamp()
            mutate { d ->
                d.copy(attDays = d.attDays.map {
                    if (it.id == day.id) it.copy(spans = it.spans.dropLast(1) + it.spans.last().copy(outTs = now, closedBy = "قفل طبيعي")) else it
                }).withAttSummary(day.userId, day.date)
            }
            return writeFailed()
        }
        // مسار قديم: صف attendance مفتوح من نسخة أقدم (مش صف الملخص المشتق)
        val open = db.attendance.lastOrNull { it.userId == user.id && it.open && it.byName != AUTO_ATT_MARK } ?: return null
        beginWrite()?.let { return it }
        mutate { d ->
            d.copy(attendance = d.attendance.map {
                if (it.id == open.id) it.copy(outTs = nowStamp(), byName = "تسجيل خروج") else it
            })
        }
        return writeFailed()
    }

    /** انصراف آخر موظف دخل على الجهاز (وقت ما البرنامج يتقفل) */
    fun attAutoOutCurrent() {
        db.users.firstOrNull { it.id == lastLoginUserId }?.let { attAutoOut(it) }
    }

    /** تسجيل اليوم المفتوح لموظف (لو موجود) */
    fun attOpenOf(userId: String): Attendance? =
        db.attendance.lastOrNull { it.userId == userId && it.open }

    fun attOfDay(date: String = today()): List<Attendance> = db.attendance.filter { it.date == date }

    /** حضور بكود الموظف. بيرجع رسالة لو مش ممكن، أو null لو اتسجل */
    fun attIn(user: User, by: String = ""): String? {
        beginWrite()?.let { return it }
        val open = attOpenOf(user.id)
        if (open != null) return "${user.name} مسجّل حضور النهاردة الساعة ${open.inTs.substringAfter('T').take(5)} — لازم انصراف الأول"
        val now = nowStamp()
        mutate { d ->
            d.copy(attendance = d.attendance + Attendance(
                id = d.nextAtt, userId = user.id, userName = user.name, date = today(),
                inTs = now, byName = by.ifBlank { user.name }
            ), nextAtt = d.nextAtt + 1)
        }
        return writeFailed()
    }

    /** انصراف بكود الموظف */
    fun attOut(user: User, by: String = ""): String? {
        beginWrite()?.let { return it }
        val open = attOpenOf(user.id) ?: return "${user.name} مش مسجّل حضور النهاردة"
        mutate { d ->
            d.copy(attendance = d.attendance.map {
                if (it.id == open.id) it.copy(outTs = nowStamp(), byName = if (by.isBlank()) it.byName else by) else it
            })
        }
        return writeFailed()
    }

    /** تسجيل يدوي من المدير (نسي يبصم أو الجهاز كان مقفول) — بسبب مكتوب ومين عمله */
    fun attManual(user: User, date: String, inTime: String, outTime: String, reason: String, by: String): String? {
        beginWrite()?.let { return it }
        if (reason.isBlank()) return "اكتب سبب التسجيل اليدوي"
        if (inTime.isBlank()) return "وقت الحضور مطلوب"
        if (outTime.isNotBlank() && outTime <= inTime) return "وقت الانصراف لازم يكون بعد الحضور"
        mutate { d ->
            d.copy(attendance = d.attendance + Attendance(
                id = d.nextAtt, userId = user.id, userName = user.name, date = date,
                inTs = "${date}T$inTime", outTs = if (outTime.isBlank()) "" else "${date}T$outTime",
                note = reason.trim(), byName = by, manual = true
            ), nextAtt = d.nextAtt + 1)
        }
        return writeFailed()
    }

    /** دقايق الشغل المسجلة في يوم (المفتوح بيتحسب لحد دلوقتي) */
    fun attMinutes(a: Attendance): Int = try {
        val from = LocalDateTime.parse(a.inTs)
        val to = if (a.outTs.isNotBlank()) LocalDateTime.parse(a.outTs) else LocalDateTime.parse(nowStamp())
        ChronoUnit.MINUTES.between(from, to).toInt().coerceAtLeast(0)
    } catch (_: Throwable) { 0 }
    /**
     * الفترة «مش معروفة»: صف مفتوح من يوم فات (البرنامج اتقفل قبل الانصراف ومفيش نبضة قريبة)،
     * أو ملخص يوم فيه فترة عليها `unresolved`. **النهاردة المفتوح معروف** — الموظف لسه في الشغل.
     * الصفر معناها «ماشتغلش»؛ الحالة دي معناها «مش عارف» — والاتنين مش حاجة واحدة.
     */
    fun attUnknown(a: Attendance): Boolean {
        val day = db.attDays.lastOrNull { it.userId == a.userId && it.date == a.date }
        if (a.byName == AUTO_ATT_MARK && day != null && day.unresolved) return true
        return a.outTs.isBlank() && a.date != today()
    }

    /** دقايق الشغل، أو null لو مش معروفة. أي مجموع بيجمع اللي معروف بس وبيعدّ المش معروف لوحده */
    fun attMinutesOrNull(a: Attendance): Int? = if (attUnknown(a)) null else attMinutes(a)

    /** الفترة اتقفلت على آخر نبضة (تقدير) مش على انصراف حقيقي — لازم تتعلّم في العرض والتصدير */
    fun attEstimated(a: Attendance): Boolean =
        db.attDays.lastOrNull { it.userId == a.userId && it.date == a.date }?.spans?.any { it.estimated } == true

    fun activeOffers(date: String = today()): List<Offer> = db.offers.filter {
        it.active && (it.startDate.isBlank() || it.startDate <= date) && (it.endDate.isBlank() || it.endDate >= date)
    }

    /** العروض اللي بتديك خصم على الفاتورة دي، الأكبر خصم الأول (الأحدث عند التعادل) */
    fun matchingOffers(lines: List<SaleLine>): List<Offer> =
        activeOffers().withIndex().map { (i, o) -> Triple(o, discountFor(o, lines), i) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Triple<Offer, Double, Int>> { it.second }.thenByDescending { it.third })
            .map { it.first }

    /** الأسطر اللي العرض بيسري عليها */
    fun offerLines(offer: Offer, lines: List<SaleLine>): List<SaleLine> {
        if (offer.scope == "all") return lines
        val byId = db.items.associateBy { it.id }
        return lines.filter { l ->
            when (offer.scope) {
                "items" -> offer.itemIds.contains(l.itemId)
                "groups" -> byId[l.itemId]?.let { offer.groups.contains(it.group) } ?: false
                else -> true
            }
        }
    }

    fun eligibleTotal(offer: Offer, lines: List<SaleLine>): Double = offerLines(offer, lines).sumOf { it.total }

    /** الخصم بيتحسب على الأسطر اللي في نطاق العرض بس */
    fun discountFor(offer: Offer?, lines: List<SaleLine>): Double {
        if (offer == null || lines.isEmpty()) return 0.0
        val base = eligibleTotal(offer, lines)
        if (base <= 0) return 0.0
        val d = if (offer.kind == "percent") base * offer.value / 100.0 else offer.value
        return Math.round(d.coerceIn(0.0, base) * 100.0) / 100.0
    }

    /** نصيب كل سطر من خصم العرض (بالجنيه) — بالتناسب على إجمالي السطر، ومجموع الأنصبة = الخصم بالظبط.
     *  ده اللي بيخلي «قبل/بعد» على السطر يطابق إجمالي الفاتورة، والمرتجع الجزئي يتحسب صح. */
    fun offerShares(offer: Offer?, lines: List<SaleLine>): Map<String, Double> {
        val d = discountFor(offer, lines)
        if (d <= 0.0) return emptyMap()
        val elig = offerLines(offer!!, lines)
        val parts = allocateProportional(elig.map { it.total }, d)
        val out = LinkedHashMap<String, Double>()
        elig.forEachIndexed { i, l -> out[l.lineKey] = parts[i] }
        return out
    }

    /** هل العرض هيخلي الفاتورة دي تحت تكلفة الشراء */
    fun offerBelowCost(offer: Offer?, lines: List<SaleLine>): Boolean {
        if (offer == null) return false
        val byId = db.items.associateBy { it.id }
        val elig = offerLines(offer, lines)
        if (elig.isEmpty()) return false
        val cost = elig.sumOf { l -> (byId[l.itemId]?.buyPrice ?: 0.0) * l.pieces / l.scale }
        if (cost <= 0) return false
        val total = elig.sumOf { it.total }
        return total - discountFor(offer, lines) < cost
    }

    /** أصناف العرض (حسب النطاق) */
    fun scopeItems(offer: Offer): List<Item> = when (offer.scope) {
        "items" -> liveItems.filter { offer.itemIds.contains(it.id) }
        "groups" -> liveItems.filter { offer.groups.contains(it.group) }
        "ps" -> liveItems.filter { it.id == offer.psItemId }
        else -> liveItems
    }

    /** أصناف هتتباع تحت التكلفة لو نسبة العرض اتطبقت على سعر البيع */
    fun offerBelowCostItems(offer: Offer): List<Item> {
        if (offer.kind != "percent") return emptyList()
        return scopeItems(offer).filter { it.buyPrice > 0 && it.salePrice * (1 - offer.value / 100.0) < it.buyPrice }
    }

    /**
     * أصناف راكدة: عليها مخزون وماباعتش خلال آخر (days) يوم.
     * الاقتراح بيختار أكبر نسبة (من مضاعفات 5، بحد أقصى 25%) تسيب هامش 5% فوق تكلفة الشراء على الأقل.
     */
    fun slowMovers(days: Int = 30): List<SlowItem> {
        val cutoff = LocalDate.now().minusDays(days.toLong()).toString()
        val sold = mutableMapOf<String, Int>()
        db.invoices.filter { it.status == "sale" && it.ts.take(10) >= cutoff }
            .flatMap { it.lines }
            .forEach { l -> sold[l.itemId] = (sold[l.itemId] ?: 0) + l.pieces }
        return liveItems
            .filter { it.qty > 0 && (sold[it.id] ?: 0) <= 0 }
            .map { item ->
                var p = 0.0
                if (item.buyPrice > 0 && item.salePrice > 0) {
                    var cand = 25.0
                    while (cand >= 5.0) {
                        if (item.salePrice * (1 - cand / 100.0) >= item.buyPrice * 1.05) { p = cand; break }
                        cand -= 5.0
                    }
                }
                SlowItem(item, sold[item.id] ?: 0, days, p)
            }
            .sortedWith(compareByDescending<SlowItem> { it.item.qty }.thenBy { it.suggestedPercent })
    }

    /**
     * صنف راكد: عليه مخزون وماباعتش في آخر [window] يوم (أو ماباعش خالص).
     * القيمة المحجوزة = الكمية بسعر الشراء (ولو مفيش سعر شراء، بسعر البيع).
     */
    fun deadStock(window: Int = 30): List<DeadRow> {
        val today = LocalDate.now()
        val lastBy = mutableMapOf<String, String>()
        db.invoices.filter { it.status == "sale" }.forEach { inv ->
            val d = inv.ts.take(10)
            if (d.isEmpty()) return@forEach
            inv.lines.forEach { l ->
                val cur = lastBy[l.itemId]
                if (cur == null || d > cur) lastBy[l.itemId] = d
            }
        }
        return liveItems.filter { it.qty > 0 }.mapNotNull { item ->
            val last = lastBy[item.id]
            // مفيش بيع خالص: منعتمدش على تاريخ الشراء بس — الصنف اللي اتضاف النهاردة (رصيد افتتاحي أو استلام)
            // لسه مامرّش عليه مدة، فمش راكد. بنقيس من تاريخ إضافته (أو الشراء للأصناف القديمة).
            val ref = last ?: item.addedAt.ifEmpty { item.buyDate }
            val days = if (ref.isEmpty()) -1 else runCatching { ChronoUnit.DAYS.between(LocalDate.parse(ref.take(10)), today).toInt() }.getOrDefault(-1)
            if (days >= 0 && days < window) return@mapNotNull null
            val unitCost = if (item.buyPrice > 0) item.buyPrice else item.salePrice
            DeadRow(item, last, days, item.qty.toDouble() / item.scale * unitCost)
        }.sortedByDescending { it.value }
    }

    fun upsertOffer(offer: Offer) = mutate { d ->
        val exists = d.offers.any { it.id == offer.id }
        d.copy(offers = if (exists) d.offers.map { if (it.id == offer.id) offer else it } else d.offers + offer)
    }

    fun deleteOffer(id: String) = mutate { d -> d.copy(offers = d.offers.filterNot { it.id == id }) }

    // ---------- أصناف ----------
    /**
     * إضافة أصناف بجملة (فاتورة أول المدة): حفظ واحد للدفعة كلها، والأكواد بتتاخد من نفس العدّاد.
     * الكمية للكيلو واللتر بتتخزن بالألف، وللمتر بالمئة — زي باقي البرنامج.
     *
     * كل سطر بيعدي على **نفس بوابة إضافة الصنف الواحد** (BizSchema.checkItem): السطر اللي وحدته
     * أو حقوله مش من نشاط المحل بيترفض ويرجع برقم سطره وسبب رفضه، والباقي بيتسجل عادي.
     * يعني الإدخال بالجملة مابيدخّلش صنف كان الدايلوج العادي هيرفضه.
     */
    fun addItemsBulk(rows: List<BulkRow>): BulkResult {
        if (rows.isEmpty()) return BulkResult(0, emptyList())
        var added = 0
        val rejected = ArrayList<BulkReject>()
        mutate { d0 ->
            var code = d0.nextCode
            var items = d0.items
            var groups = d0.settings.groups
            rows.forEach { r ->
                val unit = when (r.unitType) {
                    "kg", "l" -> r.unitType
                    "m" -> "m"
                    else -> "piece"
                }
                val item = Item(
                    type = BusinessTypes.effective(d0.settings),
                    id = "MS-%04d".format(code),
                    name = r.name.trim(),
                    group = r.group.ifBlank { "أخرى" },
                    salePrice = r.sale,
                    buyPrice = r.buy,
                    buyDate = today(),
                    qty = if (r.qty > 0) r.qty else 0,
                    unitType = unit,
                    addedAt = today()
                )
                val why = BizSchema.checkItem(d0.settings, item, isNew = true)
                if (why != null) {
                    rejected.add(BulkReject(r.line, r.name.trim(), why))
                    return@forEach
                }
                items = items + item
                code++
                added++
                if (r.group.isNotBlank() && groups.none { it == r.group }) groups = groups + r.group
            }
            d0.copy(items = items, nextCode = code, settings = d0.settings.copy(groups = groups))
        }
        return BulkResult(added, rejected)
    }

    /** أصناف النوع الحالي: الصنف اللي اتعمل في نوع تاني مابيظهرش في شاشة البيع. الأصناف القديمة (نوعها فاضي) بتظهر في الكل. */
    fun itemsForCurrentType(): List<Item> {
        val t = BusinessTypes.effective(db.settings)
        // «عام» بيظهر في أي نشاط: لو الصنف متسجل عام مايتشالش من شاشة البيع لما المحل يكون نشاط معين
        return liveItems.filter { it.type.isBlank() || it.type == t || it.type == "general" }
    }
    /** كام صنف ظاهر في الشاشة من غير نوع نشاط (قديم أو مش متحدد) — بيتعرض وعليه علامة «بلا نشاط» */
    fun blankTypeCount(): Int = itemsForCurrentType().count { it.type.isBlank() }
    /** كام صنف مخفي عن النوع الحالي لأنه معمول في نوع تاني */
    fun itemsOfOtherTypes(): Int {
        val t = BusinessTypes.effective(db.settings)
        return liveItems.count { it.type.isNotBlank() && it.type != t && it.type != "general" }
    }

    fun upsertItem(item: Item): String? {
        beginWrite()?.let { return it }
        // نفس قاعدة التكرار على التعديل كمان
        barcodeConflict(item.barcode, item.id)?.let { return it }
        barcodeConflict(item.packBarcode, item.id, isPack = true)?.let { return it }
        // الباب اللي بيتقفل: صنف بوحدة أو قسم أو نوع مش من نشاط المحل مايتحفظش، والسبب بيرجع للشاشة
        BizSchema.checkItem(db.settings, item, isNew = db.items.none { it.id == item.id })?.let { return it }
        mutate { d0 ->
        // الصنف بيتختم بنوع النشاط اللي اتعمل فيه، فمابيختلطش مع نوع تاني
        val it2 = if (item.type.isBlank()) item.copy(type = BusinessTypes.effective(d0.settings)) else item
        val d = if (it2.group.isNotBlank() && allGroups.none { it == it2.group }) d0.copy(settings = d0.settings.copy(groups = allGroups + it2.group)) else d0
        val exists = d.items.any { it.id == it2.id }
        val items = if (exists) d.items.map { if (it.id == it2.id) it2 else it } else d.items + it2
        d.copy(items = items)
        }
        return writeFailed()
    }

    /** تدوير مفتاح اقتران الموبايل (إعدادات المدير): بيلغي القديم فورًا. يرجع الكود المعروض (base32 مجموعات 4) */
    fun rotatePairKey(): String { val k = CmdMap.newPairKey(); mutate { d -> d.copy(settings = d.settings.copy(pairKey = k)) }; return CmdMap.pairCode(k) }
    fun revokePairKey() = mutate { d -> d.copy(settings = d.settings.copy(pairKey = "")) }

    /** تنفيذ أمر موبايل (cmd.v1): item.upsert | price.set — body كلها strings. يرجع "applied" أو "rejected: السبب" */
    fun applyCmd(cmdId: String, type: String, body: Map<String, String>, by: String): String {
        if (cmdId in db.processedCmds) return "rejected: متنفذ قبل كده"
        val res = when (type) {
            "item.upsert" -> {
                val bc = body["barcode"]?.trim().orEmpty(); val name = body["name"]?.trim().orEmpty()
                val ex = db.items.firstOrNull { it.id.isNotBlank() && it.id == body["id"].orEmpty() && !it.archived }
                    ?: db.items.firstOrNull { bc.isNotBlank() && it.barcode == bc && !it.archived }
                if (ex != null) {
                    upsertItem(ex.copy(name = name.ifBlank { ex.name },
                        salePrice = body["sellPrice"]?.toDoubleOrNull() ?: ex.salePrice,
                        buyPrice = body["buyPrice"]?.toDoubleOrNull() ?: ex.buyPrice,
                        perPack = body["perPack"]?.toIntOrNull()?.coerceAtLeast(1) ?: ex.perPack))
                    "applied"
                } else if (name.isBlank() || bc.isBlank()) "rejected: باركود أو اسم ناقص"
                else {
                    val ut = when (body["unitWord"]?.trim()) { "كيلو" -> "kg"; "لتر" -> "l"; "متر" -> "m"; else -> "piece" }
                    val itm = runCatching {
                        addItem(name, body["group"]?.trim()?.ifBlank { "أخرى" } ?: "أخرى",
                            body["sellPrice"]?.toDoubleOrNull() ?: 0.0, body["buyPrice"]?.toDoubleOrNull() ?: 0.0,
                            today(), 0, 2, bc, body["perPack"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                    }.getOrNull()
                    if (itm == null) "rejected: " + lastGuard
                    else {
                        if (ut != "piece") upsertItem(itm.copy(unitType = ut))
                        val openQty = body["qty"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                        if (openQty > 0) mutate { d ->   // رصيد افتتاحي بطبقة استلام في المحل
                            val cost = d.items.first { it.id == itm.id }.buyPrice
                            d.copy(items = d.items.map { if (it.id == itm.id) it.copy(qty = it.qty + openQty) else it },
                                layers = d.layers + CostLayer(d.nextLayer, itm.id, nowStamp(), openQty, openQty, cost, "shop"), nextLayer = d.nextLayer + 1)
                        }
                        "applied"
                    }
                }
            }
            "price.set" -> {
                val bc = body["barcode"]?.trim().orEmpty()
                val ex = db.items.firstOrNull { it.id.isNotBlank() && it.id == body["id"].orEmpty() && !it.archived }
                    ?: db.items.firstOrNull { bc.isNotBlank() && it.barcode == bc && !it.archived }
                if (ex == null) "rejected: صنف مش موجود"
                else {
                    val sp = body["sellPrice"]?.toDoubleOrNull(); val bp = body["buyPrice"]?.toDoubleOrNull()
                    if (sp == null && bp == null) "rejected: مفيش سعر"
                    else { upsertItem(ex.copy(salePrice = sp ?: ex.salePrice, buyPrice = bp ?: ex.buyPrice)); "applied" }
                }
            }
            else -> "rejected: نوع مش معروف"
        }
        if (res == "applied") mutate { d ->
            val cut = LocalDateTime.now().minusDays(30).toString()
            d.copy(processedCmds = d.processedCmds.filterValues { it >= cut } + (cmdId to nowStamp()))
        }
        return res
    }

    /** الأصناف الشغالة (من غير المؤرشفة) */
    val liveItems: List<Item> get() = db.items.filter { !it.archived }

    /** لو الصنف ليه فواتير قديمة بنخفيه بس (عشان الربح والتكلفة القديمة تفضل صح)، غير كده بنمسحه */
    fun deleteItem(id: String, by: User? = null): String? {
        if (by != null && !by.allows("item.delete")) return "مفيش صلاحية حذف أصناف — كلم المدير"
        return if (deleteItemNow(id)) writeFailed() else (writeBlockReason() ?: writeFailed() ?: "الصنف ماتمسحش — حاول تاني")
    }
    private fun deleteItemNow(id: String) = mutate { d ->
        val used = d.invoices.any { inv -> inv.lines.any { it.itemId == id } }
        if (used) d.copy(items = d.items.map { if (it.id == id) it.copy(archived = true) else it })
        else d.copy(items = d.items.filterNot { it.id == id })
    }

    // ---------- مجموعات الأصناف ----------
    /** المجموعات المعرّفة + أي مجموعة عليها أصناف (للنسخ القديمة) */
    private val oldPresetGroups = listOf("كفرات", "شواحن", "شاشات", "سماعات", "إكسسوارات", "أخرى")
    val allGroups: List<String> get() = ((if (db.settings.groups == oldPresetGroups) listOf("أخرى") else db.settings.groups) + liveItems.map { it.group }).filter { it.isNotBlank() }.distinct()
    /** هل نعرض اسم المجموعة؟ لو المحل مالوش مجموعات حقيقية (كله في «أخرى») مش بنعرضها خالص */
    val showGroups: Boolean get() = allGroups.let { it.isNotEmpty() && !(it.size == 1 && it[0] == "أخرى") }

    fun groupCount(g: String) = liveItems.count { it.group == g }

    /** بيرجع رسالة خطأ أو null */
    fun addGroup(name: String): String? {
        beginWrite()?.let { return it }
        val n = name.trim()
        if (n.isEmpty()) return "اكتب اسم المجموعة"
        if (allGroups.any { it == n }) return "المجموعة دي موجودة"
        mutate { d -> d.copy(settings = d.settings.copy(groups = allGroups + n)) }
        return writeFailed()
    }

    fun renameGroup(old: String, name: String): String? {
        beginWrite()?.let { return it }
        val n = name.trim()
        if (n.isEmpty()) return "اكتب اسم المجموعة"
        if (n == old) return writeFailed()
        if (allGroups.any { it == n }) return "المجموعة دي موجودة"
        mutate { d ->
            d.copy(
                settings = d.settings.copy(groups = allGroups.map { if (it == old) n else it }),
                items = d.items.map { if (it.group == old) it.copy(group = n) else it },
                offers = d.offers.map { o -> if (old in o.groups) o.copy(groups = o.groups.map { if (it == old) n else it }) else o }
            )
        }
        return writeFailed()
    }

    /** الأصناف اللي فيها بتتنقل لـ «أخرى» */
    fun deleteGroup(g: String) {
        if (g == "أخرى") return
        mutate { d ->
            val keep = (allGroups.filter { it != g } + "أخرى").distinct()
            d.copy(
                settings = d.settings.copy(groups = keep),
                items = d.items.map { if (it.group == g) it.copy(group = "أخرى") else it },
                offers = d.offers.map { o -> if (g in o.groups) o.copy(groups = (o.groups.filter { it != g } + "أخرى").distinct()) else o }
            )
        }
    }

    fun findByBarcode(code: String): Item? {
        val c = code.trim()
        return if (c.isEmpty()) null else liveItems.firstOrNull { it.barcode == c || (it.packBarcode.isNotEmpty() && it.packBarcode == c) }
    }
    /** الصنف + هل الباركود ده بتاع العلبة */
    fun scan(code: String): Pair<Item, Boolean>? {
        val it = findByBarcode(code) ?: return null
        return it to (it.packBarcode.isNotEmpty() && it.packBarcode == code.trim() && it.barcode != code.trim())
    }
    /** الصنف اللي واخد الباركود ده (قطعة أو علبة) غير الصنف الحالي، حتى لو متأرشف */
    fun barcodeOwner(code: String, exceptId: String? = null): Item? =
        if (code.isBlank()) null else db.items.firstOrNull { it.id != exceptId && !it.archived && (it.barcode == code.trim() || it.packBarcode == code.trim()) }

    fun barcodeTaken(code: String, exceptId: String? = null) =
        code.isNotBlank() && db.items.any { (it.barcode == code.trim() || it.packBarcode == code.trim()) && it.id != exceptId }

    /** باركود EAN-13 داخلي (بادئة 200) مضمون إنه مش متكرر */
    fun generateBarcode(): String {
        while (true) {
            val body = "200" + (100000000..999999999).random().toString()
            val code = body + pos.print.Label.checkDigit(body)
            if (!barcodeTaken(code)) return code
        }
    }

    fun newItemCode(d: Db = db): String = "MS-%04d".format(d.nextCode)

    /**
     * استيراد من Excel: بيضيف الناقص بس.
     * مابيعدّلش صنف موجود، ومابيمسحش حاجة، ومابيلمسش كميات ولا درج ولا ورديات.
     */
    fun importAppend(
        items: List<Item> = emptyList(),
        customers: List<Customer> = emptyList(),
        invoices: List<Invoice> = emptyList(),
        purchases: List<Purchase> = emptyList(),
        returns: List<ReturnRec> = emptyList(),
        expenses: List<Expense> = emptyList(),
        collections: List<DebtPayment> = emptyList(),
        wastes: List<Waste> = emptyList(),
        shifts: List<Shift> = emptyList(),
        cashTakes: List<CashTake> = emptyList(),
        suppliers: List<Supplier> = emptyList(),
        supPayments: List<SupPayment> = emptyList(),
        supCredits: List<SupCredit> = emptyList(),
        supplierReturns: List<SupplierReturn> = emptyList(),
        nextInvoice: Long = 0
    ) {
        if (items.isEmpty() && customers.isEmpty() && invoices.isEmpty() && purchases.isEmpty() && returns.isEmpty() && expenses.isEmpty() && collections.isEmpty() && wastes.isEmpty() && shifts.isEmpty() && cashTakes.isEmpty()
            && suppliers.isEmpty() && supPayments.isEmpty() && supCredits.isEmpty() && supplierReturns.isEmpty()) return
        mutate { d ->
            val maxCode = items.mapNotNull { it.code.substringAfter("-").toIntOrNull() }.maxOrNull() ?: 0
            d.copy(
                // الأصناف اللي جاية من ملف استيراد بتتختم بنوع المحل الحالي، فمابتختلطش مع نوع تاني
                items = d.items + items.map { if (it.type.isBlank()) it.copy(type = BusinessTypes.effective(d.settings)) else it },
                customers = d.customers + customers,
                invoices = d.invoices + invoices,
                purchases = d.purchases + purchases,
                returns = d.returns + returns,
                expenses = d.expenses + expenses,
                collections = d.collections + collections,
                wastes = d.wastes + wastes,
                shifts = d.shifts + shifts,
                cashTakes = d.cashTakes + cashTakes,
                suppliers = d.suppliers + suppliers,
                supPayments = d.supPayments + supPayments,
                supCredits = d.supCredits + supCredits,
                supplierReturns = d.supplierReturns + supplierReturns,
                nextCode = maxOf(d.nextCode, maxCode + 1),
                nextInvoice = maxOf(d.nextInvoice, nextInvoice),
                nextExpense = maxOf(d.nextExpense, (expenses.map { it.id }.maxOrNull() ?: 0L) + 1),
                nextCollection = maxOf(d.nextCollection, (collections.map { it.id }.maxOrNull() ?: 0L) + 1),
                nextCashTake = maxOf(d.nextCashTake, (cashTakes.map { it.id }.maxOrNull() ?: 0L) + 1)
            )
        }
    }

    /** استيراد الإعدادات: بيعدّل الإعدادات بس (مش الفواتير ولا المخزون)، وبيترجع كل إعداد اتغيّر */
    fun importSettings(change: (Settings) -> Settings) = mutate { d -> d.copy(settings = change(d.settings)) }

    /** باركود جديد لصنف (من تقرير الاستيراد لما الباركود يتعارض) */
    fun reissueBarcode(itemId: String): String? {
        beginWrite()?.let { return it }
        val it0 = db.items.firstOrNull { it.id == itemId } ?: return writeFailed()
        val nb = generateBarcode()
        mutate { d -> d.copy(items = d.items.map { if (it.id == it0.id) it.copy(barcode = nb) else it }) }
        return nb
    }

    // ---------- الذهب والمجوهرات ----------
    /** سعر جرام عيار معيّن محسوب من سعر عيار ٢٤ (عيار ٢١ = ٨٧.٥٪ من ٢٤) */
    fun goldGramPrice(karat: Int, price24: Double = db.settings.goldPrice24): Double =
        if (karat <= 0 || price24 <= 0) 0.0 else Math.round(price24 * karat / 24.0 * 100.0) / 100.0

    /** سعر بيع القطعة: وزن × سعر جرام العيار + مصنعية الجرام × الوزن + مصنعية مقطوعة */
    fun goldPriceOf(i: Item, price24: Double = db.settings.goldPrice24): Double =
        if (!i.isGold) i.salePrice
        else Math.round((i.weightG * goldGramPrice(i.karat, price24) + i.makingPerG * i.weightG + i.makingFixed) * 100.0) / 100.0

    /** تحديث سعر جرام ٢٤ وإعادة تسعير كل قطع الذهب بسعر اليوم — سعر الجرام بيتغير كل يوم في السوق */
    fun setGoldPrice24(price: Double, by: User? = null): String? {
        // سعر الجرام بيعيد تسعير كل قطع الذهب، فمحتاج صلاحية لوحده (P1-11)
        if (by != null && by.role != "manager" && !by.allows("gold.price"))
            return "تعديل سعر الجرام محتاج صلاحية «تعديل سعر جرام الذهب» من المدير"
        beginWrite()?.let { return it }
        mutate { d ->
            val p = Math.round(price.coerceAtLeast(0.0) * 100.0) / 100.0
            d.copy(settings = d.settings.copy(goldPrice24 = p),
                items = d.items.map { i -> if (!i.isGold) i else i.copy(salePrice = goldPriceOf(i, p)) })
        }
        return writeFailed()
    }

    /** تفاصيل القطعة: العيار والوزن والمصنعية، والسعر بيتحسب منها على طول */
    fun setItemGold(itemId: String, karat: Int, weightG: Double, makingPerG: Double, makingFixed: Double = 0.0): String? {
        beginWrite()?.let { return it }
        karatProblem(karat)?.let { return it }
        weightProblem(weightG)?.let { return it }
        if (badNum(makingPerG) || makingPerG < 0) return "المصنعية للجرام سالبة أو مش منطقية"
        if (badNum(makingFixed) || makingFixed < 0) return "المصنعية الثابتة سالبة أو مش منطقية"
        mutate { d ->
        d.copy(items = d.items.map { i ->
            if (i.id != itemId) i else {
                val n = i.copy(
                    karat = karat.coerceAtLeast(0),
                    weightG = Math.round(weightG.coerceAtLeast(0.0) * 1000.0) / 1000.0,
                    makingPerG = Math.round(makingPerG.coerceAtLeast(0.0) * 100.0) / 100.0,
                    makingFixed = Math.round(makingFixed.coerceAtLeast(0.0) * 100.0) / 100.0
                )
                n.copy(salePrice = if (n.isGold) goldPriceOf(n, d.settings.goldPrice24) else n.salePrice)
            }
        })
        }
        return writeFailed()
    }

    /** باركود مكرر: استثناء برسالة جاهزة للعرض — أي مسار بيضيف صنف بيترفض قبل ما يتكتب أي حاجة */
    class DuplicateBarcode(message: String) : Exception(message)

    /** رسالة آخر رفض لباركود مكرر — الشاشة بتعرضها للكاشير */
    var lastGuard: String by mutableStateOf("")

    /**
     * باركود مكرر: بيرجع رسالة فيها اسم الصنف اللي واخد الباركود، أو null لو الباركود حر.
     * الفحص هنا في البيانات نفسها، مش في الشاشة — أي مسار بيضيف صنف (كاشير، استيراد، إضافة سريعة) بيعدي عليه.
     */
    fun barcodeConflict(code: String, exceptId: String?, isPack: Boolean = false): String? {
        val c = code.trim()
        if (c.isBlank()) return null
        val owner = barcodeOwner(c, exceptId) ?: return null
        lastGuard = "الباركود " + c + " متسجل على «" + owner.name + "»" + (if (isPack) " كباركود علبة" else "") + " — مش هينفع يتكرر"
        return lastGuard
    }

    fun addItem(name: String, group: String, sale: Double, buy: Double, buyDate: String, qty: Int, lowAt: Int, barcode: String = "", perPack: Int = 1, packPrice: Double = 0.0, packBarcode: String = "", noStock: Boolean = false, tillCreated: Boolean = false, serialOnSale: Boolean = SerialRules.autoFlag(group)): Item {
        // باركود مكرر = رفض: المسح بعد كده بيبيع أول تطابق، فالتكرار معناه بيع صنف غلط.
        // الرفض هنا بيرمي استثناء برسالة عربية — كل مسار بيضيف صنف بيمسكها ويعرضها للكاشير،
        // ومفيش صنف بيتحفظ بالغلط (كان ممكن يتعمل صنفين بنفس الباركود والمسح يبيع واحد منهم).
        barcodeConflict(barcode, null)?.let { throw DuplicateBarcode(it) }
        barcodeConflict(packBarcode, null)?.let { throw DuplicateBarcode(it) }
        val grp = group.trim().ifBlank { "أخرى" }
        if (allGroups.none { it == grp }) mutate { d -> d.copy(settings = d.settings.copy(groups = allGroups + grp)) }
        val item = Item(
            type = BusinessTypes.effective(db.settings),
            id = UUID.randomUUID().toString().substring(0, 8),
            name = name.trim(), group = group.ifBlank { "أخرى" }, salePrice = sale, buyPrice = buy,
            buyDate = buyDate, qty = qty, lowAt = lowAt, code = newItemCode(), barcode = barcode.trim(), perPack = perPack.coerceAtLeast(1), packPrice = packPrice, packBarcode = packBarcode.trim(),
            addedAt = today(), noStock = noStock, tillCreated = tillCreated, serialOnSale = serialOnSale
        )
        mutate { d -> d.copy(items = d.items + item, nextCode = d.nextCode + 1) }
        return item
    }

    // ---------- مصفوفة المقاسات والألوان (ملابس/أحذية) ----------
    /**
     * بتبني مصفوفة مقاسات × ألوان. الخلايا القديمة بتفضل بكمياتها، والجديدة بتبدأ صفر،
     * وكمية الصنف بتتظبط على مجموع الخلايا عشان باقي البرنامج (المخزون، التنبيهات، التقارير) يفضل شغال زي ما هو.
     */
    /** أول تشغيل لمحلات الكافيه (مطاعم وكافيهات أو بلايستيشن كافيه): «شاي» و«قهوة» جاهزين بمقاساتهم،
     *  معمولين في المحل (بلا مخزون) وبسعر لكل مقاس. بتتنفذ مرة واحدة، ومبتكررش صنف موجود بالاسم. */
    fun seedCafeDrinks() {
        val t = BusinessTypes.effective(db.settings)
        if (t != "restaurant" && t != "play") return
        if (db.settings.cafeDrinksSeeded) return
        val group = if (t == "play") "مشروبات" else "مشروبات ساخنة"
        fun one(name: String, sizes: List<Pair<String, Double>>) {
            if (db.items.any { !it.archived && norm(it.name) == norm(name) }) return
            val it0 = runCatching { addItem(name, group, sizes.first().second, 0.0, today(), 0, 0, "", 1, 0.0, "", true) }.getOrNull() ?: return
            setMatrix(it0.id, sizes.map { it.first }, listOf("بدون"))
            sizes.forEach { (sz, pr) -> setVariantQty(it0.id, sz, "بدون", 0, pr, "") }
        }
        one("شاي", listOf("سنجل" to 10.0, "دبل" to 15.0, "تربل" to 20.0))
        one("قهوة", listOf("سنجل" to 20.0, "دبل" to 30.0))
        mutate { d -> d.copy(settings = d.settings.copy(cafeDrinksSeeded = true)) }
    }

    /** تعبئة مرة واحدة لخانة «بيتطلب سيريال» على الأصناف القديمة (موبايلات/كاميرات) —
     *  بعد كده الخانة ملك صاحب المحل: بيعلّمها أو بيشيلها من شاشة الصنف. */
    fun backfillSerialFlags() {
        if (db.settings.serialFlagSeeded) return
        beginWrite()?.let { return }
        val targets = db.items.filter { !it.serialOnSale && SerialRules.autoFlag(it.group, it.deviceKind) }.map { it.id }.toSet()
        mutate { d -> d.copy(
            items = d.items.map { if (it.id in targets) it.copy(serialOnSale = true) else it },
            settings = d.settings.copy(serialFlagSeeded = true)
        ) }
    }

    fun setMatrix(itemId: String, sizes: List<String>, colors: List<String>): String? {
        beginWrite()?.let { return it }
        val sz = sizes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cl = colors.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (sz.isEmpty()) return "اكتب مقاس واحد على الأقل"
        if (cl.isEmpty()) return "اكتب لون واحد على الأقل"
        if (db.items.none { it.id == itemId }) return "الصنف مش موجود"
        mutate { d -> d.copy(items = d.items.map { i ->
            if (i.id != itemId) i else {
                val old = i.variants.associateBy { v -> v.size + "|" + v.color }
                val cells = sz.flatMap { s -> cl.map { c -> old[s + "|" + c]?.copy(size = s, color = c) ?: Variant(size = s, color = c) } }
                i.copy(variants = cells, qty = cells.sumOf { it.qty })
            }
        }) }
        return writeFailed()
    }

    object Dist {
        /** توزيع إجمالي على نسب: الباقي بيتوزّع بأكبر البواقي الكسرية، والمجموع لازم يساوي الإجمالي بالظبط */
        fun byShares(total: Int, shares: List<Int>): List<Int> {
            if (shares.isEmpty() || total <= 0) return shares.map { 0 }
            val sumShares = shares.sum()
            if (sumShares <= 0) {
                val each = total / shares.size
                val out = MutableList(shares.size) { each }
                var left = total - out.sum()
                var k = 0
                while (left > 0) { out[k % out.size] = out[k % out.size] + 1; left--; k++ }
                return out
            }
            val exact = shares.map { sh -> total.toDouble() * sh / sumShares }
            val out = exact.map { Math.floor(it).toInt() }.toMutableList()
            var left = total - out.sum()
            val order = exact.indices.sortedByDescending { exact[it] - out[it] }
            var k = 0
            while (left > 0 && order.isNotEmpty()) { out[order[k % order.size]] = out[order[k % order.size]] + 1; left--; k++ }
            return out
        }
    }

    /**
     * مبيعات كل خانة (مقاس × لون) في قسم معيّن بين تاريخين — من سطور الفواتير الموجودة، مفيش تخزين جديد.
     * المفتاح «المقاس|اللون» (والسطر اللي مالوش لون بيتحسب تحت «بدون»)، والقيمة عدد القطع المبيعة.
     * نفس قواعد sizeSalesInGroup: المرتجع مش داخل (status = return)، والسطر اللي مالوش مقاس مش داخل.
     * from/to بيقارنوا بأول ١٠ حروف من تاريخ الفاتورة، وفاضي = من غير حد.
     */
    fun sizeColorSalesBetween(group: String, fromIso: String = "", toIso: String = ""): Map<String, Int> {
        val g = group.trim()
        if (g.isBlank()) return emptyMap()
        val from = fromIso.take(10)
        val to = toIso.take(10)
        val ids = db.items.filter { it.group.trim() == g }.map { it.id }.toSet()
        val out = LinkedHashMap<String, Int>()
        for (inv in db.invoices) {
            if (inv.status != "sale") continue
            val d = inv.ts.take(10)
            if (from.isNotBlank() && d < from) continue
            if (to.isNotBlank() && d > to) continue
            for (l in inv.lines) {
                if (l.size.isBlank() || l.itemId !in ids) continue
                val k = l.size + "|" + l.color.ifBlank { "بدون" }
                out[k] = (out[k] ?: 0) + l.pieces
            }
        }
        return out
    }

    /**
     * مبيعات كل مقاس في قسم معيّن من آخر N يوم — نفس حساب sizeColorSalesBetween مجمّع على المقاس.
     * بترجع المقاس → عدد القطع المبيعة (المرتجع مش داخل، لأنه status = return).
     */
    fun sizeSalesInGroup(group: String, days: Int = 90): Map<String, Int> {
        val since = java.time.LocalDate.now().minusDays(days.toLong()).toString()
        val out = LinkedHashMap<String, Int>()
        for ((k, v) in sizeColorSalesBetween(group, since)) {
            val sz = k.substringBefore("|")
            out[sz] = (out[sz] ?: 0) + v
        }
        return out
    }

    /**
     * حفظ المصفوفة كاملة بكمياتها مرة واحدة (شاشة الصنف): المقاسات والألوان والخانات.
     * الخانة اللي كانت موجودة بيفضل سعرها وباركودها، والكمية بتيجي من الخانة الجديدة.
     * إجمالي الصنف = مجموع الخانات، وطبقات التكلفة بتتظبط على الفرق بس.
     */
    fun setMatrixCells(itemId: String, sizes: List<String>, colors: List<String>, cells: Map<String, Int>): String? {
        beginWrite()?.let { return it }
        val sz = sizes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cl = colors.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (sz.isEmpty()) return "اختار مقاس واحد على الأقل"
        if (cl.isEmpty()) return "اختار لون واحد على الأقل"
        val i0 = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        val old = i0.variants.associateBy { v -> v.size + "|" + v.color }
        val fresh = sz.flatMap { s -> cl.map { c ->
            val q = (cells[s + "|" + c] ?: 0).coerceAtLeast(0)
            old[s + "|" + c]?.copy(size = s, color = c, qty = q) ?: Variant(size = s, color = c, qty = q)
        } }
        val total = fresh.sumOf { it.qty }
        val delta = total - i0.qty
        mutate { d ->
            val layers = if (delta > 0) d.layers + CostLayer(d.nextLayer, itemId, nowStamp(), delta, delta, i0.buyPrice, "shop")
                         else if (delta < 0) eatLayers(d.layers, itemId, -delta) else d.layers
            d.copy(items = d.items.map { i -> if (i.id == itemId) i.copy(variants = fresh, qty = total) else i },
                layers = layers, nextLayer = if (delta > 0) d.nextLayer + 1 else d.nextLayer)
        }
        return writeFailed()
    }

    /**
     * كمية خلية واحدة. الزيادة بتسجّل طبقة تكلفة بسعر الشراء (زي زرار +)،
     * والنقص بياكل من الطبقات عشان مجموع الطبقات يفضل = الرصيد.
     */
    fun setVariantQty(itemId: String, size: String, color: String, qty: Int, price: Double = 0.0, barcode: String = ""): String? {
        beginWrite()?.let { return it }
        val i0 = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        if (!i0.matrix) return "الصنف ده مفيهوش مصفوفة — اعمل المصفوفة الأول"
        val cell = i0.variants.firstOrNull { it.size == size && it.color == color } ?: return "الخلية «$size / $color» مش في المصفوفة"
        val want = qty.coerceAtLeast(0)
        val delta = want - cell.qty
        mutate { d ->
            val i1 = d.items.firstOrNull { it.id == itemId } ?: return@mutate d
            val vs = i1.variants.map { v -> if (v.size == size && v.color == color) v.copy(qty = want, price = price, barcode = barcode.trim()) else v }
            val layers = if (delta > 0) d.layers + CostLayer(d.nextLayer, itemId, nowStamp(), delta, delta, i1.buyPrice, "shop") else eatLayers(d.layers, itemId, -delta)
            d.copy(items = d.items.map { i -> if (i.id == itemId) i.copy(variants = vs, qty = vs.sumOf { it.qty }) else i },
                layers = layers, nextLayer = if (delta > 0) d.nextLayer + 1 else d.nextLayer)
        }
        return writeFailed()
    }

    /** بيع من خلية: بتنقص من الخلية بس، ومجموع كمية الصنف بينقص معاها. مش بتسجّل فاتورة — دي للاختبارات ولأي مسار بيع بيعرف المقاس واللون */
    fun sellVariant(itemId: String, size: String, color: String, qty: Int = 1): String? {
        beginWrite()?.let { return it }
        if (qty <= 0) return "الكمية لازم تكون أكبر من صفر"
        val i0 = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        val cell = i0.variants.firstOrNull { it.size == size && it.color == color } ?: return "الخلية «$size / $color» مش في المصفوفة"
        if (cell.qty < qty) return "مفيش كفاية من «$size / $color» — اللي فاضل ${cell.qty}"
        mutate { d -> d.copy(items = d.items.map { i ->
            if (i.id != itemId) i else {
                val vs = i.variants.map { v -> if (v.size == size && v.color == color) v.copy(qty = v.qty - qty) else v }
                i.copy(variants = vs, qty = vs.sumOf { it.qty })
            }
        }) }
        return writeFailed()
    }

    /** بتشيل كمية من طبقات التكلفة من الأحدث للأقدم */
    private fun eatLayers(layers: List<CostLayer>, itemId: String, n: Int): List<CostLayer> {
        if (n <= 0) return layers
        var left = n
        val out = layers.toMutableList()
        for (i in out.indices.reversed()) {
            if (left <= 0) break
            val l = out[i]
            if (l.itemId != itemId || l.qtyLeft <= 0) continue
            val take = minOf(l.qtyLeft, left)
            out[i] = l.copy(qtyLeft = l.qtyLeft - take)
            left -= take
        }
        return out
    }

    /** زيادة كمية يدوية (زرار +): بتتسجل طبقة تكلفة بسعر الشراء الحالي (أو السعر الجديد لو اتكتب) عشان الطبقات تفضل = الرصيد */
    fun restock(id: String, add: Int, cost: Double = -1.0) = mutate { d ->
        val it0 = d.items.firstOrNull { it.id == id } ?: return@mutate d
        if (add <= 0) return@mutate d
        val c = if (cost > 0) Math.round(cost * 1000000.0) / 1000000.0 else it0.buyPrice
        d.copy(items = d.items.map { if (it.id == id) it.copy(qty = it.qty + add) else it },
            layers = d.layers + CostLayer(d.nextLayer, id, nowStamp(), add, add, c, "shop"), nextLayer = d.nextLayer + 1)
    }

    // ---------- عملاء آجل ----------
    fun customerById(id: String): Customer? = db.customers.firstOrNull { it.id == id }
    fun balanceOf(customerId: String): Double =
        db.invoices.filter { it.customerId == customerId && it.status == "sale" }.sumOf { it.onCredit } -
            db.collections.filter { it.customerId == customerId }.sumOf { it.amount } -
            db.returns.filter { it.customerId == customerId }.sumOf { it.creditReduced }
    /** رصيد العميل لحد وقت معيّن (شامل الفاتورة اللي ts بتاعها بالظبط): بيتستخدم في سطر الحساب على الفاتورة المطبوعة عشان إعادة الطباعة ماتعرضش رقم غلط */
    fun balanceAsOf(customerId: String, ts: String): Double =
        db.invoices.filter { it.customerId == customerId && it.status == "sale" && it.ts <= ts }.sumOf { it.onCredit } -
            db.collections.filter { it.customerId == customerId && it.ts <= ts }.sumOf { it.amount } -
            db.returns.filter { it.customerId == customerId && it.ts <= ts }.sumOf { it.creditReduced }
    fun totalOwed(): Double = db.customers.sumOf { balanceOf(it.id).coerceAtLeast(0.0) }
    fun upsertCustomer(c: Customer) = mutate { d ->
        val ex = d.customers.any { it.id == c.id }
        d.copy(customers = if (ex) d.customers.map { if (it.id == c.id) c else it } else d.customers + c)
    }
    fun newCustomer(name: String, phone: String, limit: Double = 0.0): Customer {
        val c = Customer(UUID.randomUUID().toString().substring(0, 8), name.trim(), phone.trim(), limit)
        upsertCustomer(c); return c
    }
    fun deleteCustomer(id: String): String? {
        beginWrite()?.let { return it }
        if (balanceOf(id) > 0.009) return "عليه فلوس، حصّلها الأول"
        if (balanceOf(id) < -0.009) return "له رصيد عندنا، استخدمه أو صفّيه الأول"
        mutate { d -> d.copy(customers = d.customers.filterNot { it.id == id }) }; return writeFailed()
    }
    /** هل الفاتورة دي هتعدي حد العميل؟ (الحد 0 = من غير حد) */
    fun overLimit(customerId: String, amount: Double): Boolean {
        val c = customerById(customerId) ?: return false
        return c.limit > 0 && balanceOf(customerId) + amount > c.limit + 0.009
    }
    /** اللي لسه متبقي على العميل من فاتورة آجل معينة (بعد التحصيلات المربوطة بيها والمرتجعات) */
    fun invoiceDue(inv: Invoice): Double =
        (inv.onCredit - db.collections.filter { it.invoiceId == inv.id && it.kind == "collect" }.sumOf { it.amount } -
            db.returns.filter { it.invoiceId == inv.id }.sumOf { it.creditReduced }).coerceAtLeast(0.0)
    /** فواتير العميل الآجل اللي لسه عليها فلوس، الأحدث الأول */
    fun openInvoicesOf(customerId: String): List<Pair<Invoice, Double>> =
        db.invoices.filter { it.customerId == customerId && it.status == "sale" && it.onCredit > 0.004 }.sortedByDescending { it.id }
            .map { it to invoiceDue(it) }.filter { it.second > 0.004 }
    /** تحصيل. لو invoiceId اتحدد: اللي لحد دين الفاتورة بيتسجل «تحصيل فاتورة»، والزيادة عليها بتتسجل «زيادة تحصيل فاتورة» (رصيد للعميل) على نفس الفاتورة. من غير فاتورة: زي ما كان. */
    /** أي رقم مش منطقي (NaN/إنفينيتي/أكبر من مليار) مرفوض برسالة، مش بيتحفظ */
    fun badNum(v: Double): Boolean = v.isNaN() || v.isInfinite() || v > 1_000_000_000.0 || v < -1_000_000_000.0

    // ---------- حدود الأرقام: كل واحدة ليها رسالة بتظهر للمستخدم ----------
    /** العيارات المعروفة في الذهب */
    val goldKarats = listOf(24, 22, 21, 18, 14, 12, 10, 9)

    fun weightProblem(weightG: Double, what: String = "الوزن"): String? = when {
        badNum(weightG) -> "$what مش منطقي — راجع الرقم"
        weightG < 0 -> "$what سالب — مايكونش أقل من صفر"
        weightG > 100_000 -> "$what أكبر من المعقول — راجع الرقم"
        else -> null
    }

    fun karatProblem(karat: Int): String? =
        if (karat !in goldKarats) "العيار $karat مش عيار معروف — العيارات: " + goldKarats.joinToString(" / ") else null

    /** تاريخ: لازم سنة-شهر-يوم، مش قبل ٢٠٠٠، ومش في المستقبل (إلا لو التاريخ مستقبلي بطبيعته زي استحقاق الشيك) */
    fun dateProblem(d: String, allowFuture: Boolean = false, what: String = "التاريخ"): String? {
        if (d.isBlank()) return null
        val t = try { java.time.LocalDate.parse(d.take(10)) } catch (_: Throwable) { return "$what «$d» مش تاريخ صح (سنة-شهر-يوم)" }
        if (t.isBefore(java.time.LocalDate.of(2000, 1, 1))) return "$what $d قديم جدًا — راجع الرقم"
        if (!allowFuture && t.isAfter(java.time.LocalDate.now().plusDays(1))) return "$what $d في المستقبل — راجع الرقم"
        return null
    }

    /** مدة جلسة البلايستيشن بالدقايق */
    fun psMinutesProblem(minutes: Int): String? = when {
        minutes < 0 -> "مدة الجلسة سالبة — راجع الدقايق"
        minutes > 24 * 60 -> "مدة الجلسة أطول من ٢٤ ساعة — راجع الدقايق"
        else -> null
    }

    /**
     * سبب رفض أرقام الفاتورة، بنص يظهر للكاشير (مش رفض صامت):
     * كمية صفر أو أقل، سعر سالب، خصم أو رسوم سالبة، مبلغ مدفوع أو آجل سالب أو مش منطقي.
     */
    fun sellNumProblem(lines: List<SaleLine>, paid: Double = 0.0, owed: Double = 0.0, discount: Double = 0.0, service: Double = 0.0): String? {
        lines.forEach { l ->
            if (badNum(l.price) || badNum(l.qty.toDouble())) return "السطر «${l.name}» فيه رقم مش منطقي — راجع السعر والكمية"
            if (l.qty <= 0) return "السطر «${l.name}» كميته صفر أو أقل — شيله أو اكتب كمية صح"
            if (l.price < 0) return "سعر «${l.name}» سالب — السعر مايكونش أقل من صفر"
        }
        if (badNum(paid) || paid < 0) return "المبلغ المستلم من العميل مش منطقي — راجع الرقم"
        if (badNum(owed) || owed < 0) return "المبلغ الآجل مش منطقي — راجع الرقم"
        if (badNum(discount) || discount < 0) return "الخصم سالب — الخصم مايكونش أقل من صفر"
        if (badNum(service) || service < 0) return "رسوم الخدمة سالبة — راجع الرقم"
        return null
    }

    fun collect(customerId: String, amount: Double, method: String, by: User?, invoiceId: Long = 0L): String? {
        beginWrite()?.let { return it }
        if (badNum(amount)) return "المبلغ مش منطقي — راجع الرقم"
        if (by == null || !(by.allows("customers") || by.allows("collect"))) return "مش مسموحلك تستلم دفعات من عملاء الآجل"
        val c = customerById(customerId) ?: return "العميل مش موجود"
        if (amount <= 0) return "اكتب مبلغ"
        val inv = if (invoiceId > 0) db.invoices.firstOrNull { it.id == invoiceId && it.customerId == customerId && it.status == "sale" } ?: return "الفاتورة دي مش على العميل ده" else null
        val part = if (inv != null) Math.round(minOf(amount, invoiceDue(inv)) * 100.0) / 100.0 else amount
        val excess = if (inv != null) Math.round((amount - part) * 100.0) / 100.0 else 0.0
        // الزيادة عن الدين بتتحول لرصيد للعميل (balanceOf بيبقى سالب)
        mutate { d ->
            var n = d.nextCollection
            val add = ArrayList<DebtPayment>()
            if (part > 0.004) add += DebtPayment(n++, c.id, c.name, nowStamp(), today(), part, method, by?.name ?: "", "collect", "", inv?.id ?: 0L, workDay())
            if (excess > 0.004) add += DebtPayment(n++, c.id, c.name, nowStamp(), today(), excess, method, by?.name ?: "", "overpay", "", inv?.id ?: 0L, workDay())
            d.copy(collections = d.collections + add, nextCollection = n)
        }
        return writeFailed()
    }
    // ---------- الشيكات: مش كاش، ورصيد العميل ماينقصش غير عند التحصيل ----------
    fun cheques(): List<Cheque> = db.cheques.sortedByDescending { it.id }
    fun chequeById(id: Long): Cheque? = db.cheques.firstOrNull { it.id == id }
    fun chequeStateLabel(state: String): String = when (state) {
        "received" -> "تحت التحصيل"
        "collected" -> "محصّل"
        "bounced" -> "مرتجع"
        "replaced" -> "اتبدل"
        else -> state
    }
    /** اللي لسه تحت التحصيل: مش كاش ومش في الدرج */
    fun chequesPendingTotal(): Double = Math.round(db.cheques.filter { it.state == "received" }
        .sumOf { (it.amount - it.collectedAmount).coerceAtLeast(0.0) } * 100.0) / 100.0
    fun chequesOverdue(today: String = today()): List<Cheque> =
        db.cheques.filter { it.state == "received" && it.dueDate.isNotBlank() && it.dueDate < today }

    private fun chequePermitted(by: User?) =
        by != null && (by.role == "manager" || by.allows("collect") || by.allows("cheque") || by.allows("customers"))

    /** استلام شيك: بيتسجل وخلاص. مفيش فلوس في الدرج ورصيد العميل زي ما هو */
    fun chequeReceive(no: String, customerId: String, bank: String, amount: Double, dueDate: String,
                      by: User?, invoiceId: Long = 0L): Pair<Long, String?> {
        beginWrite()?.let { return 0L to it }
        if (!chequePermitted(by)) return 0L to "استلام شيك محتاج صلاحية الشيكات أو التحصيل"
        val me = by!!
        val c = customerById(customerId) ?: return 0L to "اختار العميل صاحب الشيك"
        if (no.isBlank()) return 0L to "اكتب رقم الشيك"
        if (badNum(amount)) return 0L to "مبلغ الشيك مش منطقي — راجع الرقم"
        val amt = Math.round(amount * 100.0) / 100.0
        if (amt <= 0.004) return 0L to "مبلغ الشيك لازم يكون أكبر من صفر"
        if (dueDate.isBlank()) return 0L to "اكتب تاريخ استحقاق الشيك"
        var id = 0L
        mutate { d ->
            id = d.nextCheque
            d.copy(cheques = d.cheques + Cheque(id = id, no = no.trim(), customerId = c.id, customerName = c.name,
                bank = bank.trim(), amount = amt, dueDate = dueDate, receivedAt = nowStamp(), receivedBy = me.name,
                invoiceId = invoiceId,
                log = listOf(ChequeMove(nowStamp(), "receive", amt, "استلام شيك من " + c.name, me.name))),
                nextCheque = id + 1)
        }
        writeFailed()?.let { return 0L to it }
        return id to null
    }

    /** تحصيل الشيك (كلي أو جزئي): هنا بس رصيد العميل ينقص والفلوس تدخل الدرج */
    fun chequeCollect(id: Long, amount: Double, by: User?, at: String = today()): String? {
        beginWrite()?.let { return it }
        if (!chequePermitted(by)) return "تحصيل الشيك محتاج صلاحية التحصيل"
        val me = by!!
        val ch = chequeById(id) ?: return "الشيك مش موجود"
        if (ch.state != "received") return "الشيك ده " + chequeStateLabel(ch.state) + " — مفيش تحصيل عليه"
        if (ch.dueDate.isNotBlank() && at < ch.dueDate) return "الشيك مستحق في " + ch.dueDate + " — مايتحصلش قبل تاريخه"
        if (badNum(amount)) return "مبلغ التحصيل مش منطقي — راجع الرقم"
        val left = Math.round((ch.amount - ch.collectedAmount) * 100.0) / 100.0
        val take = Math.round(minOf(amount, left).coerceAtLeast(0.0) * 100.0) / 100.0
        if (take <= 0.004) return "اكتب مبلغ التحصيل"
        mutate { d ->
            val c = d.cheques.firstOrNull { it.id == id } ?: return@mutate d
            val nv = Math.round((c.collectedAmount + take) * 100.0) / 100.0
            d.copy(nextCollection = d.nextCollection + 1,
                collections = d.collections + DebtPayment(d.nextCollection, c.customerId, c.customerName, nowStamp(), at,
                    take, Pay.CASH, me.name, "collect", "شيك " + c.no, c.invoiceId, workDay()),
                cheques = d.cheques.map { x -> if (x.id != id) x else x.copy(
                    collectedAmount = nv, collectedAt = nowStamp(),
                    state = if (nv >= c.amount - 0.004) "collected" else "received",
                    log = x.log + ChequeMove(nowStamp(), "collect", take, "تحصيل شيك " + c.no, me.name)) })
        }
        return writeFailed()
    }

    /** ارتجاع الشيك: يرجع على رصيد العميل، والفلوس اللي كانت اتحصّلت تخرج من الدرج، والرسوم بند لوحده */
    fun chequeBounce(id: Long, reason: String, fee: Double, by: User?): String? {
        beginWrite()?.let { return it }
        if (!chequePermitted(by)) return "ارتجاع الشيك محتاج صلاحية التحصيل"
        val me = by!!
        if (reason.isBlank()) return "اكتب سبب الارتجاع"
        val ch = chequeById(id) ?: return "الشيك مش موجود"
        if (ch.state == "bounced") return "الشيك مرتجع خلاص"
        if (ch.state == "replaced") return "الشيك ده اتبدل بشيك تاني"
        val back = ch.collectedAmount
        val f = Math.round(fee.coerceAtLeast(0.0) * 100.0) / 100.0
        mutate { d ->
            val n = d.nextCollection
            val add = ArrayList<DebtPayment>()
            if (back > 0.004) add += DebtPayment(n, ch.customerId, ch.customerName, nowStamp(), today(), -back, Pay.CASH,
                me.name, "bounce", "ارتجاع شيك " + ch.no + ": " + reason, ch.invoiceId, workDay())
            // الرسوم مش فلوس خرجت من الدرج: بند على العميل بس (method مش كاش عشان ماتخصمش من الخزنة)
            if (f > 0.004) add += DebtPayment(n + add.size, ch.customerId, ch.customerName, nowStamp(), today(), -f, "fee",
                me.name, "bouncefee", "رسوم ارتجاع شيك " + ch.no, ch.invoiceId, workDay())
            d.copy(nextCollection = n + add.size, collections = d.collections + add,
                cheques = d.cheques.map { x -> if (x.id != id) x else x.copy(state = "bounced",
                    bounceReason = reason, bounceFee = f,
                    log = x.log + ChequeMove(nowStamp(), "bounce", back, "ارتجاع: " + reason, me.name)) })
        }
        return writeFailed()
    }

    /** شيك بديل: القديم بيتقفل «اتبدل» والجديد بيمسك نفس المبلغ */
    fun chequeReplace(id: Long, no: String, dueDate: String, by: User?): Pair<Long, String?> {
        beginWrite()?.let { return 0L to it }
        if (!chequePermitted(by)) return 0L to "تبديل الشيك محتاج صلاحية التحصيل"
        val me = by!!
        val ch = chequeById(id) ?: return 0L to "الشيك مش موجود"
        if (ch.state != "received") return 0L to "الشيك ده " + chequeStateLabel(ch.state) + " — مينفعش يتبدل"
        if (no.isBlank()) return 0L to "اكتب رقم الشيك الجديد"
        if (dueDate.isBlank()) return 0L to "اكتب تاريخ استحقاق الشيك الجديد"
        var nid = 0L
        mutate { d ->
            nid = d.nextCheque
            val old = d.cheques.firstOrNull { it.id == id } ?: return@mutate d
            val fresh = old.copy(id = nid, no = no.trim(), dueDate = dueDate, receivedAt = nowStamp(),
                receivedBy = me.name, state = "received", collectedAmount = 0.0, collectedAt = "",
                replacementOf = old.id, log = listOf(ChequeMove(nowStamp(), "receive", old.amount, "شيك بديل عن " + old.no, me.name)))
            d.copy(nextCheque = nid + 1,
                cheques = d.cheques.map { x -> if (x.id != id) x else x.copy(state = "replaced", replacedBy = nid,
                    log = x.log + ChequeMove(nowStamp(), "replace", 0.0, "اتبدل بالشيك " + no.trim(), me.name)) } + fresh)
        }
        writeFailed()?.let { return 0L to it }
        return nid to null
    }

    fun creditSalesOf(date: String = reportDay()): List<Invoice> = salesOf(date).filter { it.onCredit > 0.004 }
    fun collectionsOf(date: String = reportDay()): List<DebtPayment> = db.collections.filter { dayKey(it.workDay, it.date) == date && it.kind != "applied" && it.kind != "returncredit" && it.kind != "bouncefee" }
    fun collectedVia(method: String, date: String = reportDay()): Double = collectionsOf(date).filter { it.method == method }.sumOf { it.amount }
    fun customerInvoices(customerId: String): List<Invoice> = db.invoices.filter { it.customerId == customerId && it.onCredit > 0.004 && it.status == "sale" }.sortedByDescending { it.id }

    // ---------- جرد ----------
    val hasWarehouse: Boolean get() = db.items.any { it.wqty > 0 }

    /**
     * عمود المخزن في شاشة المخزون بيظهر حسب **تصميم النشاط** (نشاط ليه مخزون) مش حسب وجود بضاعة.
     * قبل كده كان مربوط بـ`hasWarehouse`، فمحل جديد أو مخزن فاضي = العمود وزرار «نقل» يختفوا،
     * والمستخدم يفتكر إن حد شال شغله. العمود الفاضي بعنوانه صح؛ الشاشة اللي بتقص عمود هي الغلط.
     */
    val showsWarehouse: Boolean get() = BizSchema.stockOn(db.settings)
    fun qtyAt(i: Item, place: String): Int = when (place) { "wh" -> i.wqty; "van" -> i.vqty; else -> i.qty }
    /** اسم المكان بالعربي — المحل / المخزن / العربية */
    fun placeName(p: String): String = when (p) { "wh" -> "المخزن"; "van" -> "العربية"; else -> "المحل" }
    /** كام صنف بالوزن/اللتر هيتخفوا لو النوع الجديد من غير وزن */
    fun looseCountHiddenBy(type: String): Int = if (BusinessTypes.of(type).loose == false) liveItems.count { it.loose } else 0
    /** تغيير نوع النشاط: بيحفظ النوع، ولو applyDefaults بيطبق افتراضيات النوع (الوزن/اللتر + المجموعات الناقصة). الأصناف نفسها مابتتمسحش. */
    /** النوع بيتحدد مرة واحدة بس: لو اتحدد قبل كده، الطلب بيترفض ومفيش حاجة بتتغير. بيرجع true لو اتحفظ. */
    fun setBusinessType(type: String, applyDefaults: Boolean): Boolean {
        if (db.settings.businessType.isNotBlank()) return false
        val t = BusinessTypes.of(type)
        return mutate { d ->
            var st = d.settings.copy(businessType = t.id)
            if (applyDefaults) {
                t.loose?.let { st = st.copy(looseItems = it) }
                if (t.id == "restaurant") st = st.copy(tableCount = 8)
                val cur = st.groups
                st = st.copy(groups = cur + t.groups.filter { it !in cur })
            }
            // المحل التجريبي (العلامة في مجلد المحل): أول ما النشاط يتحدد بنحط أصناف النشاط نفسه.
            // محل جديد عند صاحبه (مش تجريبي) مايتلمسش — الأصناف بتتضاف بس لو مفيش أصناف خالص.
            var items = d.items
            var code = d.nextCode
            if (isDemoShop() && items.isEmpty()) {
                val (seeded, nextCode) = DemoSeed.build(t.id, code, today())
                items = seeded
                code = nextCode
            }
            d.copy(settings = st, items = items, nextCode = code)
        }
    }

    /**
     * تغيير نوع النشاط بكود المالك: بيغيّر الأقسام اللي بتظهر في القوايم بس.
     * مابيلمسش أصناف ولا فواتير ولا أرصدة ولا إعدادات الوزن ولا المجموعات — عرض مش بيانات.
     */
    fun switchBusinessType(type: String): Boolean = switchBusinessTypeWhy(type) == null

    /** نفس التحويل بس بيرجع السبب لو اترفض — الأصناف اللي من نشاط تاني بتمنع التحويل بدل ما تتسرّب */
    fun switchBusinessTypeWhy(type: String): String? {
        beginWrite()?.let { return it }
        if (BusinessTypes.all.none { it.id == type }) return "نوع محل غير معروف"
        val target = db.settings.copy(businessType = type)
        val bad = BizSchema.violations(target, db.items)
        if (bad.isNotEmpty()) {
            val names = bad.take(5).joinToString("، ") { it.name + " (" + it.group + (if (it.unitType != "piece") " · " + BizSchema.unitAr(it.unitType) else "") + ")" }
            return "مش هينفع تحوّل لـ«" + BusinessTypes.of(type).label + "»: فيه " + bad.size + " صنف مش من النشاط ده — " + names +
                (if (bad.size > 5) " وغيرهم" else "") + ". ظبطهم الأول (غيّر وحدة الصنف — الأقسام مفتوحة)."
        }
        return if (mutate { d -> d.copy(settings = d.settings.copy(businessType = type)) }) writeFailed() else null
    }

    // ---------------- بلايستيشن كافيه ----------------
    /** الأجهزة الشغالة. أول مرة: بنقترح 4 أجهزة بسعر افتراضي يقدر المدير يعدله. */
    fun psDevices(): List<PsDevice> = db.psDevices.filter { it.active }
    fun psSeedDevices(count: Int = 4) {
        if (db.psDevices.isNotEmpty()) return
        mutate { d -> d.copy(psDevices = (1..count).map { i -> PsDevice(id = i.toLong(), name = "جهاز $i", kind = "PS5", singleRate = 20.0, multiRate = 30.0) }) }
    }
    fun psSaveDevice(dev: PsDevice) {
        mutate { d ->
            val nextId = (d.psDevices.maxOfOrNull { it.id } ?: 0L) + 1
            val rec = if (dev.id == 0L) dev.copy(id = nextId) else dev
            val exists = d.psDevices.any { it.id == rec.id }
            d.copy(psDevices = if (exists) d.psDevices.map { if (it.id == rec.id) rec else it } else d.psDevices + rec)
        }
    }
    fun psOpenOf(deviceId: Long): PsSession? = db.psSessions.firstOrNull { it.open && it.deviceId == deviceId }
    fun psOpenSessions(): List<PsSession> = db.psSessions.filter { it.open }

    /** فتح جلسة على جهاز. بيرجع رقم الجلسة، أو 0 لو الجهاز مشغول. */
    fun psStart(device: PsDevice, multi: Boolean, user: String, customerName: String = "", customerPhone: String = "",
                mode: String = "play", platform: String = "", bundleName: String = "", bundleHours: Double = 0.0,
                pending: Boolean = false, tier: String = "", targetMinutes: Int = 0, targetAmount: Double = 0.0): Long {
        if (psOpenOf(device.id) != null) return 0
        var id = 0L
        // الشريحة: اللي جاية من الشاشة، وإلا بتتستنتج من النمط القديم (فيلم / ملتي / فردي)
        val t = if (tier.isNotBlank()) tier else if (mode == "film") "film" else if (multi) "multi" else "single"
        val rate = psRateFor(device, t)
        // النوع اللي مش متسعّر مايبدأش بسعر نوع تاني: يتقال للمحل يحدد سعره
        if (rate <= 0.0) return 0
        mutate { d ->
            id = d.nextPsSession
            val s = PsSession(
                id = id, deviceId = device.id, deviceName = device.name, multi = t == "multi", tier = t,
                // وضع الفيلم ليه سعره المستقل، ولو مش متسعّر بنرجع لسعر اللعب
                ratePerHour = rate,
                // pending = تجهيز بس: العدّاد مابيبدأش غير لما الكاشير يدوس «بدء الجلسة»
                startTs = if (pending) "" else nowStamp(), open = true, user = user, pending = pending,
                customerName = customerName.trim(), customerPhone = customerPhone.trim(),
                mode = if (t == "film") "film" else mode, platform = platform.trim(),
                bundleName = bundleName.trim(), bundleHours = bundleHours,
                targetMinutes = targetMinutes.coerceAtLeast(0), targetAmount = targetAmount.coerceAtLeast(0.0)
            )
            d.copy(psSessions = d.psSessions + s, nextPsSession = id + 1)
        }
        return id
    }

    /** بدء جلسة كانت مجهّزة: أول لحظة بيتحسب منها الوقت هي دلوقتي. بيرجع رسالة لو مفيش حاجة تبدأ */
    fun psStartNow(sessionId: Long): String? {
        beginWrite()?.let { return it }
        val s = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s.pending) return writeFailed()
        mutate { d -> d.copy(psSessions = d.psSessions.map { if (it.id != sessionId) it else it.copy(startTs = nowStamp(), pending = false) }) }
        return writeFailed()
    }

    /** ثواني الجلسة من أول ما بدأت — للعدّاد اللي بيعرض ساعات:دقايق:ثواني */
    /** أعلى لحظة شافها البرنامج على الجلسة (في الذاكرة) — لو الكاشير رجّع ساعة الجهاز الوقت ما بينقصش */
    private val psSeen = java.util.HashMap<Long, String>()
    private fun psMark(s: PsSession, until: String): String {
        val top = Clock.later(Clock.later(until, s.maxSeenTs), psSeen[s.id] ?: "")
        psSeen[s.id] = top
        return top
    }

    fun psSeconds(s: PsSession, until: String = Clock.stamp()): Int = try {
        if (s.startTs.isBlank()) 0 else {
            val a = LocalDateTime.parse(s.startTs)
            val b = LocalDateTime.parse(psMark(s, until))
            val raw = ChronoUnit.SECONDS.between(a, b).toLong().coerceAtLeast(0)
            val pauseNow = if (s.pausedAt.isBlank()) 0L else try {
                ChronoUnit.SECONDS.between(LocalDateTime.parse(s.pausedAt), b).toLong().coerceAtLeast(0)
            } catch (_: Throwable) { 0L }
            (raw - s.pausedTotalMin * 60L - pauseNow).toInt().coerceAtLeast(0)
        }
    } catch (_: Throwable) { 0 }

    /** بيانات العميل على جلسة (تتكتب وقت الفتح أو وقت الحساب لو اتنسيت) */
    fun psSetCustomer(sessionId: Long, name: String, phone: String) {
        mutate { d -> d.copy(psSessions = d.psSessions.map { s ->
            if (s.id != sessionId) s else s.copy(customerName = name.trim(), customerPhone = phone.trim())
        }) }
    }

    /** دقايق فاضلة لحد حد الجهاز (سالب = عدّى الحد). null = الجهاز ملوش حد */
    fun psMinutesLeft(s: PsSession, device: PsDevice?): Int? {
        val h = device?.maxHours ?: 0.0
        if (h <= 0.0) return null
        return (h * 60).toInt() - psMinutes(s)
    }

    /** المشروب بينزل من المخزون مرة واحدة وقت ما يتحط على الجلسة، والقفل مش بيخصم تاني */
    fun psAddLine(sessionId: Long, item: Item, qty: Int = 1, player: Int = 0) {
        if (qty <= 0) return
        mutate { d ->
            val s0 = d.psSessions.firstOrNull { it.id == sessionId }
            if (s0 == null || !s0.open) return@mutate d
            val ex = s0.lines.firstOrNull { it.itemId == item.id && it.player == player }
            val lines = if (ex == null) s0.lines + PsLine(item.id, item.name, qty, item.salePrice, player)
            else s0.lines.map { if (it.itemId == item.id && it.player == player) it.copy(qty = it.qty + qty) else it }
            d.copy(
                psSessions = d.psSessions.map { s -> if (s.id != sessionId) s else s.copy(lines = lines) },
                items = d.items.map { i ->
                    if (i.id != item.id) i
                    else i.copy(qty = i.qty - qty * i.scale.coerceAtLeast(1), soldCount = i.soldCount + qty)
                }
            )
        }
    }

    /** إضافة صنف (مشروب) على جلسة مفتوحة مع التحقق من المخزون. بيرجع رسالة لو مش ممكن.
     *  player = رقم اللاعب اللي طلبه (0 = على الجلسة كلها) — عشان تسويته لوحده لما يقوم. */
    fun psAddItem(sessionId: Long, itemId: String, player: Int = 0): String? {
        val s0 = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s0.open) return "الجلسة مقفولة"
        val it0 = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        // الصنف المعمول في المحل مفيش له مخزون أصلاً — بيتضاف عادي
        if (!it0.noStock && it0.qty < it0.scale.coerceAtLeast(1)) return "«${it0.name}» خلص من المخزون — مش هينفع يتضاف"
        psAddLine(sessionId, it0, player = player)
        return null
    }

    // ---------- الواي فاي كوقت مفتوح ----------
    // السعر بيتثبت لحظة التشغيل، والمدة بتتحسب لحد القفل. لو اتقفل واتفتح تاني، الدقايق بتتراكم.

    /** تشغيل الواي فاي على جلسة. بيرجع رسالة لو مش ممكن، أو null لو اشتغل */
    fun psWifiOn(sessionId: Long): String? {
        beginWrite()?.let { return it }
        val rate = db.settings.wifiRate
        if (rate <= 0.0) return "حدد سعر ساعة الواي فاي من «الأجهزة والأسعار» الأول"
        val s0 = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s0.open) return "الجلسة مقفولة"
        if (s0.wifiStart.isNotBlank()) return writeFailed()
        mutate { d -> d.copy(psSessions = d.psSessions.map { s ->
            if (s.id != sessionId || !s.open || s.wifiStart.isNotBlank()) s
            else s.copy(wifiStart = nowStamp(), wifiRate = rate)
        }) }
        return writeFailed()
    }

    /** قفل الواي فاي: الدقايق اللي عدّت بتتضاف للمتراكم */
    fun psWifiOff(sessionId: Long) {
        mutate { d -> d.copy(psSessions = d.psSessions.map { s ->
            if (s.id != sessionId || s.wifiStart.isBlank()) s
            else s.copy(wifiMinutes = s.wifiMinutes + psMinutes(s.copy(startTs = s.wifiStart)), wifiStart = "")
        }) }
    }

    /** دقايق الواي فاي لحد دلوقتي (المتراكم + الفتحة المفتوحة) */
    fun psWifiMinutes(s: PsSession, until: String = nowStamp()): Int =
        s.wifiMinutes + (if (s.wifiStart.isBlank()) 0 else psMinutes(s.copy(startTs = s.wifiStart), until))

    /** قيمة الواي فاي بالسعر المثبت على الجلسة */
    fun psWifiTotal(s: PsSession, until: String = nowStamp()): Double =
        Math.round(s.wifiRate * psWifiMinutes(s, until) / 60.0 * 100.0) / 100.0

    /** شيل بند من الجلسة قبل القفل: المخزون بيرجع زي ما كان بالظبط. البند اللي مش موجود مبيحركش مخزون (مفيش خصم مزدوج) */
    fun psRemoveLine(sessionId: Long, itemId: String) {
        mutate { d ->
            val s = d.psSessions.firstOrNull { it.id == sessionId } ?: return@mutate d
            if (!s.open) return@mutate d
            val line = s.lines.firstOrNull { it.itemId == itemId } ?: return@mutate d
            val it0 = d.items.firstOrNull { it.id == itemId }
            val back = line.qty * (it0?.scale ?: 1).coerceAtLeast(1)
            d.copy(
                psSessions = d.psSessions.map { x -> if (x.id != sessionId) x else x.copy(lines = x.lines.filter { it.itemId != itemId }) },
                items = if (it0 == null) d.items else d.items.map { i ->
                    if (i.id != itemId) i
                    else i.copy(qty = i.qty + back, soldCount = (i.soldCount - line.qty).coerceAtLeast(0))
                }
            )
        }
    }

    /** دقايق اللعب من بداية الجلسة لحد دلوقتي (أو لحد وقت معيّن) */
    fun psTierLabel(tier: String): String = when (tier) {
        "duo" -> "زوجي"; "multi" -> "ملتي"; "film" -> "فيلم"; else -> "فردي"
    }
    /** شريحة الجلسة: المخزنة، وإلا بتتستنتج من الجلسات القديمة (multi/mode) */
    fun psTierOf(s: PsSession): String =
        if (s.tier.isNotBlank()) s.tier else if (s.mode == "film") "film" else if (s.multi) "multi" else "single"
    /** سعر الساعة للشريحة على الجهاز */
    fun psRateFor(device: PsDevice?, tier: String): Double {
        if (device == null) return 0.0
        return when (tier) {
            "film" -> device.filmRate
            // مفيش استعارة صامتة: الزوجي ليه سعره، ولو مش متسعّر بيرجع صفر عشان الشاشة تقولها
            "duo" -> device.duoRate
            "multi" -> device.multiRate
            else -> device.singleRate
        }
    }
    /** دقايق الإيقاف المؤقت الجارية دلوقتي (من لحظة الإيقاف لحد دلوقتي) */
    fun psPausedNow(s: PsSession, until: String = nowStamp()): Int = try {
        if (s.pausedAt.isBlank()) 0 else {
            val a = LocalDateTime.parse(s.pausedAt); val b = LocalDateTime.parse(until)
            ChronoUnit.MINUTES.between(a, b).toInt().coerceAtLeast(0)
        }
    } catch (_: Throwable) { 0 }

    /** إيقاف مؤقت بسقف من الإعدادات. الوقت الموقوف مش بيتحسب على العميل ومش بيدخل الحد الأدنى. */
    fun psPause(sessionId: Long, user: String): String? {
        beginWrite()?.let { return it }
        val s = db.psSessions.firstOrNull { it.id == sessionId && it.open } ?: return "الجلسة مش موجودة"
        if (s.pending || s.startTs.isBlank()) return "الجلسة لسه ما بدأتش"
        if (s.pausedAt.isNotBlank()) return "الجلسة موقوفة بالفعل"
        val cap = db.settings.pauseCapMin.coerceAtLeast(0)
        if (cap <= 0) return "الإيقاف المؤقت مقفول من الإعدادات"
        if (s.pausedTotalMin >= cap) return "سقف الإيقاف $cap دقيقة خلص — الوقت الجاي بيتحسب لعب"
        mutate { d -> d.copy(psSessions = d.psSessions.map { if (it.id != sessionId) it else it.copy(pausedAt = nowStamp()) }) }
        return writeFailed()
    }

    /** رجوع اللعب. اللي يعدّي سقف الإيقاف بيتحسب لعب، مش إيقاف. */
    fun psResume(sessionId: Long): String? {
        beginWrite()?.let { return it }
        val s = db.psSessions.firstOrNull { it.id == sessionId && it.open } ?: return "الجلسة مش موجودة"
        if (s.pausedAt.isBlank()) return "الجلسة مش موقوفة"
        val cap = db.settings.pauseCapMin.coerceAtLeast(0)
        val add = psPausedNow(s).coerceAtMost((cap - s.pausedTotalMin).coerceAtLeast(0))
        mutate { d -> d.copy(psSessions = d.psSessions.map { if (it.id != sessionId) it else it.copy(pausedAt = "", pausedTotalMin = s.pausedTotalMin + add) }) }
        return writeFailed()
    }

    /** +1 ماتش على الجلسة — عداد بيتسجل عليها وبيبان في الحساب */
    fun psMatch(sessionId: Long): String? {
        beginWrite()?.let { return it }
        val s = db.psSessions.firstOrNull { it.id == sessionId && it.open } ?: return "الجلسة مش موجودة"
        if (s.pending || s.startTs.isBlank()) return "الجلسة لسه ما بدأتش"
        mutate { d -> d.copy(psSessions = d.psSessions.map { if (it.id != sessionId) it else it.copy(matches = it.matches + 1) }) }
        return writeFailed()
    }

    /** تغيير الشريحة أثناء الجلسة: السعر الجديد بيسري من دلوقتي، وكل تغيير بيتسجل بمين وامتى وبأي سعر */
    fun psSwitchTier(sessionId: Long, tier: String, user: String): String? {
        beginWrite()?.let { return it }
        val s = db.psSessions.firstOrNull { it.id == sessionId && it.open } ?: return "الجلسة مش موجودة"
        if (s.pending || s.startTs.isBlank()) return "الجلسة لسه ما بدأتش"
        val dev = db.psDevices.firstOrNull { it.id == s.deviceId }
        val from = psTierOf(s)
        if (from == tier) return "الجلسة على ${psTierLabel(tier)} بالفعل"
        val newRate = psRateFor(dev, tier)
        if (newRate <= 0.0) return "الشريحة دي مش متسعّرة على ${s.deviceName} — ظبطها من الأجهزة والأسعار"
        val ch = PsTierChange(ts = nowStamp(), from = from, to = tier, fromRate = s.ratePerHour, rate = newRate, user = user)
        mutate { d -> d.copy(psSessions = d.psSessions.map {
            if (it.id != sessionId) it
            else it.copy(tier = tier, multi = tier == "multi", mode = if (tier == "film") "film" else "play",
                ratePerHour = newRate, tierLog = it.tierLog + ch)
        }) }
        return writeFailed()
    }

    fun psMinutes(s: PsSession, until: String = Clock.stamp()): Int = try {
        val a = LocalDateTime.parse(s.startTs)
        // حماية من رجوع ساعة الجهاز: بنحسب على الأكبر بين الساعة الحالية وآخر لحظة مسجلة للجلسة
        val b = LocalDateTime.parse(psMark(s, until))
        val raw = ChronoUnit.MINUTES.between(a, b).toInt().coerceAtLeast(0)
        // الوقت الموقوف مش بيتحسب على العميل
        (raw - s.pausedTotalMin - psPausedNow(s, until)).coerceAtLeast(0)
    } catch (_: Throwable) { 0 }

    // ---------- صيانة الموبايلات ----------
    fun repairs(): List<Repair> = db.repairs
    fun repairById(id: Long): Repair? = db.repairs.firstOrNull { it.id == id }
    fun repairByCode(code: String): Repair? = db.repairs.firstOrNull { it.code.trim().equals(code.trim(), ignoreCase = true) }
    fun repairsOpen(): List<Repair> = db.repairs.filter { it.status == "in" || it.status == "done" }

    /** إضافة جهاز للصيانة. بيرجع الكود اللي اتطبع على الليبل، أو "" لو الترخيص في القراءة فقط */
    fun repairAdd(r: Repair, by: String = ""): Long {
        var id = 0L
        mutate { d ->
            id = d.nextRepair
            val code = if (r.code.isBlank()) "RP-" + id.toString().padStart(4, '0') else r.code.trim()
            val rec = r.copy(id = id, code = code, receivedAt = if (r.receivedAt.isBlank()) nowStamp() else r.receivedAt,
                receivedBy = if (r.receivedBy.isBlank()) by else r.receivedBy)
            d.copy(repairs = d.repairs + rec, nextRepair = id + 1)
        }
        return id
    }

    fun repairUpdate(r: Repair) {
        mutate { d -> d.copy(repairs = d.repairs.map { if (it.id == r.id) r else it }) }
    }

    /** تغيير حالة الجهاز: in / done / canceled بس. التسليم مش من هنا: يا بتحصيل بفاتورة، يا بتسليم من غير
     *  فلوس وسبب مكتوب. تغيير الحالة لوحده مايخليش جهاز يسيب المحل من غير فلوس ولا سبب. */
    fun repairSetStatus(id: Long, status: String): String? {
        if (status == "delivered") return "التسليم بيتعمل من «اتسلّم — تحصيل» أو «تسليم من غير فلوس» بسبب مكتوب"
        if (status !in setOf("in", "done", "canceled")) return "حالة مش معروفة"
        beginWrite()?.let { return it }
        if (db.repairs.none { it.id == id }) return "الجهاز مش موجود"
        mutate { d -> d.copy(repairs = d.repairs.map { if (it.id != id) it else it.copy(status = status) }) }
        return writeFailed()
    }

    /** تسليم جهاز من غير فلوس (ضمان، أو إصلاح ما اتحصّلش): سبب إلزامي، وبيتكتب مين وامتى على الجهاز.
     *  مفيش فاتورة ومفيش حركة درج — بس مفيش تسليم صامت كمان. بيرجع رسالة الخطأ أو null. */
    fun deliverRepairFree(id: Long, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        val r = db.repairs.firstOrNull { it.id == id } ?: return "الجهاز مش موجود"
        if (r.status == "canceled") return "الجهاز ملغي"
        if (r.status == "delivered") return "الجهاز اتسلّم خلاص"
        if (r.invoiceId > 0L) return "الجهاز ده اتحصّل وفاتورته رقم " + r.invoiceId
        val why = reason.trim()
        if (why.length < 4) return "اكتب سبب التسليم من غير فلوس (٤ حروف على الأقل)"
        val stamp = nowStamp().replace('T', ' ').take(16)
        mutate { d -> d.copy(repairs = d.repairs.map {
            if (it.id != id) it else it.copy(
                status = "delivered",
                deliveredAt = if (it.deliveredAt.isBlank()) nowStamp() else it.deliveredAt,
                note = listOf(it.note.trim(), "تسليم من غير فلوس: " + why + " — " + (by?.name ?: "من غير مستخدم") + " " + stamp)
                    .filter { s -> s.isNotBlank() }.joinToString(" · ")
            )
        }) }
        return writeFailed()
    }

    /** تحصيل صيانة عند التسليم: كشف + تصليح + قطع غيار = فاتورة بيع حقيقية وقيد في الدرج والتقرير.
     *  تغيير الحالة لوحده مايحملش فلوس. بيرجع (رقم الفاتورة أو 0، رسالة خطأ أو null). */
    fun collectRepair(id: Long, inspection: Double, repairCost: Double, parts: Double, method: String, by: User?, partsCost: Double = 0.0): Pair<Long, String?> {
        beginWrite()?.let { return 0L to it }
        val r = db.repairs.firstOrNull { it.id == id } ?: return 0L to "الجهاز مش موجود"
        if (r.status == "canceled") return 0L to "الجهاز ملغي"
        if (r.status == "delivered") return 0L to "الجهاز اتسلّم خلاص"
        if (r.invoiceId > 0L) return 0L to "الجهاز ده اتحصّل وفاتورته رقم " + r.invoiceId
        val ins = Math.round(inspection.coerceAtLeast(0.0) * 100.0) / 100.0
        val rep = Math.round(repairCost.coerceAtLeast(0.0) * 100.0) / 100.0
        val prt = Math.round(parts.coerceAtLeast(0.0) * 100.0) / 100.0
        val pcost = Math.round(partsCost.coerceAtLeast(0.0) * 100.0) / 100.0   // اللي المحل دفعه في قطع الغيار — بيخصم من الربح
        val total = Math.round((ins + rep + prt) * 100.0) / 100.0
        if (total <= 0.004) return 0L to "اكتب مبلغ التحصيل (كشف أو تصليح أو قطع غيار)"
        if (method !in Pay.all) return 0L to "اختار طريقة الدفع"
        val dev = (if (r.device.isNotBlank()) r.device else "جهاز") + " — " + r.code
        val lines = ArrayList<SaleLine>()
        if (ins > 0.004) lines.add(SaleLine(itemId = "", name = "كشف عطل " + dev, price = ins, qty = 1, cost = 0.0))
        if (rep > 0.004) lines.add(SaleLine(itemId = "", name = "تصليح " + dev, price = rep, qty = 1, cost = pcost))
        if (prt > 0.004) lines.add(SaleLine(itemId = "", name = "قطع غيار على العميل " + dev, price = prt, qty = 1, cost = 0.0))
        if (rep <= 0.004 && prt <= 0.004 && ins > 0.004 && pcost > 0.004) lines[0] = lines[0].copy(cost = pcost)
        val inv = sell(lines = lines, seller = by, method = method, paid = if (Pay.isCash(method)) total else 0.0)
        if (inv <= 0L) return 0L to (writeBlockReason() ?: writeFailed() ?: "الفاتورة ماتعملتش — حاول تاني")
        mutate { d -> d.copy(repairs = d.repairs.map {
            if (it.id != id) it else it.copy(status = "delivered", deliveredAt = if (it.deliveredAt.isBlank()) nowStamp() else it.deliveredAt,
                invoiceId = inv, collected = total, partsCost = pcost)
        }) }
        return inv to writeFailed()
    }

    /**
     * إلغاء جلسة مفتوحة: بترجّع أصنافها للمخزون، وبتقفلها من غير فاتورة، وبتسجل مين وامتى وليه.
     * بيرجع رسالة لو مش ممكن، أو null لو اتلغت.
     */
    fun psCancelSession(sessionId: Long, reason: String, by: String): String? {
        beginWrite()?.let { return it }
        if (reason.isBlank()) return "اكتب سبب الإلغاء الأول"
        val s0 = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s0.open) return "الجلسة مقفولة خلاص"
        mutate { d ->
            val s = d.psSessions.firstOrNull { it.id == sessionId } ?: return@mutate d
            var items = d.items
            s.lines.forEach { l ->
                val it0 = items.firstOrNull { it.id == l.itemId } ?: return@forEach
                val back = l.qty * it0.scale.coerceAtLeast(1)
                items = items.map { i ->
                    if (i.id != l.itemId) i
                    else i.copy(qty = i.qty + back, soldCount = (i.soldCount - l.qty).coerceAtLeast(0))
                }
            }
            d.copy(
                items = items,
                psSessions = d.psSessions.map { x ->
                    if (x.id != sessionId) x
                    else x.copy(open = false, endTs = nowStamp(), minutes = 0, timeTotal = 0.0, canceled = true,
                        cancelReason = reason.trim(), canceledBy = by, canceledAt = nowStamp())
                }
            )
        }
        return writeFailed()
    }

    // ---------- السجل المشترك للسيريال (نسخة المحل) ----------
    fun serialReports(): List<SerialReport> = db.serialReports.sortedByDescending { it.ts }

    /** تسجيل بلاغ أو شك عند المحل — محلي الأول، والرفع للسجل بيتسجل معاه */
    fun serialSave(imei: String, proof: String, reportNo: String, reportDate: String,
                   ownerName: String, ownerPhone: String, note: String, state: String,
                   uploaded: Boolean, by: String, serverWhy: String = ""): Long {
        var id = 0L
        mutate { d ->
            id = d.nextSerialReport
            val rec = SerialReport(
                id = id, imei = SerialRegistry.digits(imei), proof = proof,
                reportNo = reportNo.trim(), reportDate = reportDate.trim(),
                ownerName = ownerName.trim(), ownerPhone = ownerPhone.trim(), note = note.trim(),
                state = state, uploaded = uploaded, ts = nowStamp(), by = by, serverWhy = serverWhy
            )
            d.copy(serialReports = d.serialReports + rec, nextSerialReport = id + 1)
        }
        return id
    }

    fun serialSetState(id: Long, state: String) = mutate { d ->
        d.copy(serialReports = d.serialReports.map { if (it.id == id) it.copy(state = state) else it })
    }

    fun serialMarkUploaded(id: Long, uploaded: Boolean, why: String = "") = mutate { d ->
        d.copy(serialReports = d.serialReports.map { if (it.id == id) it.copy(uploaded = uploaded, serverWhy = why) else it })
    }

    /** آخر بلاغ ساري عند المحل على السيريال ده (لو موجود) */
    fun serialOf(imei: String): SerialReport? {
        val n = SerialRegistry.digits(imei)
        return db.serialReports.filter { it.imei == n && it.state != "withdrawn" }.maxByOrNull { it.ts }
    }

    // ---------- الحجز المسبق (من غير عربون) ----------
    // الحجز بيمسك جهاز في يوم وساعة. العميل مبيقطعش عربون، فالحجز مش بيمنع البيع —
    // بس لو الميعاد عدّى ١٠ دقايق والعميل مجاش، النظام بينبّه المدير عشان يقرر: يستنى أو يفضي الجهاز.

    fun psBookMinutesLate(b: PsBooking): Int = try {
        val at = LocalDateTime.parse("${b.date}T${b.fromTime}")
        ChronoUnit.MINUTES.between(at, LocalDateTime.parse(nowStamp())).toInt()
    } catch (_: Throwable) { 0 }

    /** حجوزات يوم لسه قايمة (مش اتقعدت ولا اتلغت)، بترتيب الساعة */
    fun psBookingsOn(date: String = today()): List<PsBooking> =
        db.psBookings.filter { it.date == date && it.status == "booked" }.sortedBy { it.fromTime }

    /** حجوزات جاية بعد النهاردة — للمدير يشوف الأيام الجاية */
    fun psBookingsUpcoming(): List<PsBooking> =
        db.psBookings.filter { it.status == "booked" && it.date > today() }.sortedBy { it.date + it.fromTime }

    /** حجز جهاز معين في نفس اليوم والساعة (تعارض) */
    fun psBookClash(b: PsBooking): PsBooking? = db.psBookings.firstOrNull {
        it.status == "booked" && it.id != b.id && it.deviceId == b.deviceId && it.date == b.date && it.fromTime == b.fromTime
    }

    /** إضافة أو تعديل حجز. بيرجع رسالة لو مش ممكن، أو null */
    fun psBookSave(b: PsBooking): String? {
        beginWrite()?.let { return it }
        if (b.date.isBlank() || b.fromTime.isBlank()) return "اليوم والساعة مطلوبين"
        if (b.deviceId <= 0) return "اختار الجهاز"
        if (b.customerName.isBlank() && b.customerPhone.isBlank()) return "اكتب اسم العميل أو تليفونه"
        psBookClash(b)?.let { return "الجهاز محجوز في نفس الميعاد (${it.customerName.ifBlank { it.customerPhone }})" }
        mutate { d ->
            if (b.id > 0 && d.psBookings.any { it.id == b.id }) {
                d.copy(psBookings = d.psBookings.map { if (it.id == b.id) b else it })
            } else {
                val id = d.nextPsBooking
                d.copy(psBookings = d.psBookings + b.copy(id = id, createdTs = nowStamp()),
                    nextPsBooking = id + 1)
            }
        }
        return writeFailed()
    }

    /** إلغاء حجز بسبب مكتوب — السبب بيفضل في السجل */
    fun psBookCancel(id: Long, reason: String, by: String): String? {
        beginWrite()?.let { return it }
        if (reason.isBlank()) return "اكتب سبب الإلغاء"
        val b = db.psBookings.firstOrNull { it.id == id } ?: return "الحجز مش موجود"
        if (b.status != "booked") return "الحجز مش قايم"
        mutate { d ->
            d.copy(psBookings = d.psBookings.map {
                if (it.id == id) it.copy(status = "cancelled", cancelReason = reason.trim() + (if (by.isNotBlank()) " — $by" else "")) else it
            })
        }
        return writeFailed()
    }

    /** العميل مجاش: الحجز بيتقفل كـ «مجاش» والسبب بيفضل مسجل */
    fun psBookNoShow(id: Long, by: String): String? {
        beginWrite()?.let { return it }
        val b = db.psBookings.firstOrNull { it.id == id } ?: return "الحجز مش موجود"
        if (b.status != "booked") return "الحجز مش قايم"
        mutate { d ->
            d.copy(psBookings = d.psBookings.map {
                if (it.id == id) it.copy(status = "noshow", cancelReason = "العميل مجاش" + (if (by.isNotBlank()) " — $by" else "")) else it
            })
        }
        return writeFailed()
    }

    /** تحويل الحجز لجلسة على نفس الجهاز، ببيانات العميل المحجوز */
    fun psBookSeat(id: Long, user: String): String? {
        beginWrite()?.let { return it }
        val b = db.psBookings.firstOrNull { it.id == id } ?: return "الحجز مش موجود"
        if (b.status != "booked") return "الحجز مش قايم"
        val dev = psDevices().firstOrNull { it.id == b.deviceId } ?: return "الجهاز مش موجود"
        if (psOpenOf(dev.id) != null) return "${dev.name} مشغول دلوقتي — اقفل الجلسة الأول أو حوّل الحجز لجهاز تاني"
        val sid = psStart(dev, false, user, b.customerName, b.customerPhone)
        if (sid <= 0) return "مش هينفع أبدأ الجلسة"
        mutate { d ->
            d.copy(psBookings = d.psBookings.map {
                if (it.id == id) it.copy(status = "seated", sessionId = sid) else it
            })
        }
        return writeFailed()
    }

    /**
     * المدير بيدي مهلة ١٠ دقايق كمان للحجز اللي فات وقته.
     * المهلة بتتسجل بالساعة ومين داها، والتنبيه بيرجع تاني لما الـ١٠ دقايق دول يخلصوا.
     */
    fun psBookGrace(id: Long, by: String): String? {
        beginWrite()?.let { return it }
        val b = db.psBookings.firstOrNull { it.id == id } ?: return "الحجز مش موجود"
        if (b.status != "booked") return "الحجز مش قايم"
        val stamp = nowStamp().substringAfter('T').take(5)
        mutate { d ->
            d.copy(psBookings = d.psBookings.map {
                if (it.id != id) it else it.copy(
                    graceMin = it.graceMin + 10,
                    graceLog = (if (it.graceLog.isBlank()) "" else it.graceLog + " · ") + "$stamp +10 د" + (if (by.isNotBlank()) " ($by)" else "")
                )
            })
        }
        return writeFailed()
    }

    /** الحجز فات وقته؟ أول تنبيه بعد ١٠ دقايق، وكل مهلة المدير بيدّيها بتزوّد ١٠ كمان */
    fun psBookIsLate(b: PsBooking): Boolean = psBookMinutesLate(b) >= 10 + b.graceMin

    /** حجوزات فات وقتها والعميل مجاش (بعد المهل اللي المدير داها) */
    fun psBookLate(): List<PsBooking> = psBookingsOn().filter { psBookIsLate(it) }

    /** فاضل كام دقيقة لحد ما التنبيه يرجع تاني (0 = التنبيه شغال دلوقتي) */
    fun psBookGraceLeft(b: PsBooking): Int = (10 + b.graceMin - psBookMinutesLate(b)).coerceAtLeast(0)

    // ---------- الدراعات على الجلسة ----------
    // الدراع أصل (kind = controller) بيتعرف بالباركود. اللي على جلسة مفتوحة مش متاح لغيره،
    // والمكسور بيروح الصيانة، ولو العميل هو اللي كسره بيتحسب بند على الجلسة.

    /** الدراعات المتاحة للقاعة: أصل شغال، نوعه دراع، حالته سليمة، ومش على جلسة مفتوحة */
    fun dartsFree(): List<Asset> {
        val busy = db.psSessions.filter { it.open }.flatMap { it.darts }.map { it.trim().lowercase() }.toSet()
        return db.assets.filter { it.active && it.kind == "controller" && it.status == "ok" && it.barcode.trim().lowercase() !in busy }
    }

    fun psDarts(s: PsSession): List<Asset> = s.darts.mapNotNull { b -> db.assets.firstOrNull { it.barcode.trim().equals(b.trim(), ignoreCase = true) } }

    /**
     * تسجيل دراعات المحل أول مرة: بيعمل أصول نوعها controller (متاحة على طول في القاعة).
     * الاسم افتراضي «دراع N»، والباركود اختياري — لو فاضي بيتولّد DRT-001 وأول رقم مش مستخدم بعده.
     * لو العدد أكبر من واحد: أسماء وباركودات متسلسلة، وباركود مكتوب باليد لدراع واحد بس.
     */
    fun dartsCreate(name: String, barcode: String, count: Int): String? {
        beginWrite()?.let { return it }
        val n = count.coerceIn(1, 50)
        val typed = barcode.trim()
        if (typed.isNotEmpty() && n > 1) return "باركود واحد لدراع واحد — سيب الباركود فاضي لو بتعمل أكتر من واحد"
        val have = db.assets.map { it.barcode.trim().lowercase() }.toSet()
        if (typed.isNotEmpty() && typed.lowercase() in have) return "الباركود " + typed + " موجود قبل كده — غيّره أو سيبه فاضي"
        val baseName = name.trim()
        val firstNo = db.assets.count { it.kind == "controller" } + 1
        val used = have.toMutableSet()
        var nextDrt = 1
        var nid = (db.assets.maxOfOrNull { it.id } ?: 0L) + 1
        val made = mutableListOf<Asset>()
        repeat(n) { i ->
            val bc = if (typed.isNotEmpty()) typed else {
                while (used.contains(("DRT-" + nextDrt.toString().padStart(3, '0')).lowercase())) nextDrt++
                "DRT-" + nextDrt.toString().padStart(3, '0')
            }
            used.add(bc.lowercase())
            val nm = if (baseName.isNotEmpty() && n == 1) baseName else "دراع " + (firstNo + i)
            made += Asset(id = nid++, barcode = bc, kind = "controller", name = nm, active = true, status = "ok")
        }
        mutate { d -> d.copy(assets = d.assets + made, nextAsset = maxOf(d.nextAsset, nid)) }
        return writeFailed()
    }

    /** إضافة دراع للجلسة بالباركود. بيرجع رسالة لو مش ممكن، أو null */
    fun psAddDart(sessionId: Long, barcode: String): String? {
        beginWrite()?.let { return it }
        val b = barcode.trim()
        if (b.isEmpty()) return "اكتب باركود الدراع"
        val a = assetByBarcode(b) ?: return "مفيش أصل بالباركود ده"
        if (a.kind != "controller") return "الأصل ده مش دراع"
        if (a.status == "maint") return "الدراع في الصيانة — مش بيطلع للقاعة"
        val s0 = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s0.open) return "الجلسة مقفولة"
        if (s0.darts.any { it.trim().equals(b, ignoreCase = true) }) return writeFailed()
        if (dartsFree().none { it.barcode.trim().equals(b, ignoreCase = true) }) return "الدراع ده على جلسة تانية"
        mutate { d -> d.copy(psSessions = d.psSessions.map { s ->
            if (s.id != sessionId || !s.open) s else s.copy(darts = s.darts + a.barcode)
        }) }
        return writeFailed()
    }

    /** رجوع الدراع من الجلسة للمخزون (من غير كسر) */
    fun psRemoveDart(sessionId: Long, barcode: String) {
        mutate { d -> d.copy(psSessions = d.psSessions.map { s ->
            if (s.id != sessionId) s else s.copy(darts = s.darts.filterNot { it.trim().equals(barcode.trim(), ignoreCase = true) })
        }) }
    }

    /** تبديل دراع في خطوة واحدة: القديم يرجع متاح، والجديد يطلع على نفس الجلسة */
    fun psSwapDart(sessionId: Long, oldBarcode: String, newBarcode: String, who: String = "", reason: String = ""): String? {
        beginWrite()?.let { return it }
        val e = psAddDart(sessionId, newBarcode)
        if (e != null) return e
        psRemoveDart(sessionId, oldBarcode)
        // سجل التبديل: نفس معيار بلاغ الصيانة — مين، امتى، من إيه لإيه، والسبب لو اتكتب
        mutate { d ->
            val s0 = d.psSessions.firstOrNull { it.id == sessionId }
            val id = d.nextDartSwap
            val rec = DartSwap(
                id = id, sessionId = sessionId, deviceName = s0?.deviceName ?: "",
                oldBarcode = oldBarcode.trim(), newBarcode = newBarcode.trim(),
                ts = nowStamp(), who = who, reason = reason.trim()
            )
            d.copy(dartSwaps = d.dartSwaps + rec, nextDartSwap = id + 1)
        }
        return writeFailed()
    }

    /** سجل تبديل الدراعات — الأحدث الأول */
    fun dartSwapLog(): List<DartSwap> = db.dartSwaps.sortedByDescending { it.id }

    /** دراع اتكسر: الأصل بيروح الصيانة ببلاغ مسجل، ولو العميل هو اللي كسره بيتحسب بند على الجلسة */
    fun psBreakDart(sessionId: Long, barcode: String, onCustomer: Boolean, price: Double, by: String): String? {
        beginWrite()?.let { return it }
        val a = assetByBarcode(barcode) ?: return "مفيش أصل بالباركود ده"
        val s0 = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s0.open) return "الجلسة مقفولة"
        psRemoveDart(sessionId, barcode)
        // بلاغ كسر: العدّاد بيتسجل زي ما هو، والتصفير مش بيحصل غير بصيانة معتمدة
        mutate { d ->
            val nextId = (d.maintRecs.maxOfOrNull { it.id } ?: 0L) + 1
            val rec = MaintRec(id = nextId, assetId = a.id, barcode = a.barcode, name = a.name, ts = nowStamp(), who = by,
                work = "بلاغ كسر", hoursBefore = a.hours, reset = false, cost = 0.0,
                note = if (onCustomer) "العميل كسره — اتسجل بند على جلسة ${ltr("#${s0.id}")}" else "كسر أثناء اللعب")
            d.copy(
                assets = d.assets.map { x -> if (x.id == a.id) x.copy(status = "maint", note = "مكسور — بانتظار صيانة") else x },
                maintRecs = d.maintRecs + rec
            )
        }
        if (onCustomer && price > 0.004) {
            mutate { d -> d.copy(psSessions = d.psSessions.map { s ->
                if (s.id != sessionId) s else s.copy(lines = s.lines + PsLine("dart:" + a.barcode, "دراع مكسور (${a.barcode})", 1, price))
            }) }
        }
        return writeFailed()
    }

    // ---------- منصات الأفلام ----------
    // كل منصة اشتراك بيتجدد: التكلفة وتاريخ الاشتراك والتجديد مسجلين، فحسابات المحل بتشيل حملها.

    fun platforms(): List<Platform> = db.platforms.filter { it.active }

    fun platformById(id: Long): Platform? = db.platforms.firstOrNull { it.id == id }

    fun platformSave(p: Platform): Long {
        var out = p.id
        mutate { d ->
            val rec = if (p.id == 0L) p.copy(id = d.nextPlatform) else p
            out = rec.id
            val exists = d.platforms.any { it.id == rec.id }
            d.copy(
                platforms = if (exists) d.platforms.map { if (it.id == rec.id) rec else it } else d.platforms + rec,
                nextPlatform = maxOf(d.nextPlatform, rec.id + 1)
            )
        }
        return out
    }

    /** المنصة بتتقفل مش بتتمسح: تاريخها بيفضل في السجل */
    fun platformOff(id: Long, why: String = "") {
        mutate { d -> d.copy(platforms = d.platforms.map { p -> if (p.id != id) p else p.copy(active = false, note = if (why.isBlank()) p.note else why) }) }
    }

    /** حمل المنصات على الشهر: الشهري كامل، والسنوي مقسوم على ١٢ */
    fun platformsMonthly(): Double {
        val sum = platforms().sumOf { p -> if (p.period == "year") p.cost / 12.0 else p.cost }
        return Math.round(sum * 100.0) / 100.0
    }

    /** منصات مستحق تجديدها خلال الأيام الجاية (بتحسب من تاريخ التجديد المسجل) */
    fun platformsDueSoon(days: Long = 7): List<Platform> = platforms().filter { p ->
        if (p.renewDate.isBlank()) false else try {
            val d = java.time.LocalDate.parse(p.renewDate)
            val today = java.time.LocalDate.now()
            !d.isBefore(today) && java.time.temporal.ChronoUnit.DAYS.between(today, d) <= days
        } catch (_: Throwable) { false }
    }

    // ---------- الأصول والصيانة ----------

    /** الأصول الشغالة. العدّاد بيتقارن بحد الصيانة، والباركود هو الهوية. */
    fun assets(): List<Asset> = db.assets.filter { it.active }

    fun assetOfPs(deviceId: Long): Asset? = db.assets.firstOrNull { it.psDeviceId == deviceId && it.active }

    fun assetByBarcode(barcode: String): Asset? {
        val b = barcode.trim()
        if (b.isEmpty()) return null
        return db.assets.firstOrNull { it.barcode.trim().equals(b, ignoreCase = true) && it.active }
    }

    /** أي جهاز في القاعة مالوش أصل بباركود → نعمل واحد تلقائي (PS-001…) */
    fun psSeedAssets() {
        val devices = db.psDevices
        if (devices.isEmpty()) return
        val missing = devices.filter { dev -> db.assets.none { it.psDeviceId == dev.id } }
        if (missing.isEmpty()) return
        mutate { d ->
            var nid = (d.assets.maxOfOrNull { it.id } ?: 0L) + 1
            var nbc = d.assets.count { it.kind == "playstation" }
            val add = missing.map { dev ->
                nbc++
                Asset(id = nid++, barcode = "PS-" + nbc.toString().padStart(3, '0'), kind = "playstation", name = dev.name, psDeviceId = dev.id)
            }
            d.copy(assets = d.assets + add, nextAsset = nid)
        }
    }

    fun assetSave(a: Asset) {
        mutate { d ->
            val nextId = (d.assets.maxOfOrNull { it.id } ?: 0L) + 1
            val rec = if (a.id == 0L) a.copy(id = nextId) else a
            val exists = d.assets.any { it.id == rec.id }
            d.copy(assets = if (exists) d.assets.map { if (it.id == rec.id) rec else it } else d.assets + rec,
                nextAsset = maxOf(d.nextAsset, nextId + 1))
        }
    }

    /** ساعات تشغيل بتتضاف على الأصل بعد قفل الجلسة — مش إدخال يدوي */
    /** نفس عدّاد الساعات بس لأصل بالباركود (دراع، أو أي أصل مش مربوط بجهاز) */
    fun assetAddHoursBarcode(barcode: String, hours: Double) {
        if (hours <= 0.0) return
        val b = barcode.trim()
        if (b.isEmpty()) return
        mutate { d ->
            d.copy(assets = d.assets.map { a ->
                if (a.barcode.trim().equals(b, ignoreCase = true) && a.active) a.copy(hours = a.hours + hours, totalHours = a.totalHours + hours) else a
            })
        }
    }

    fun assetAddHours(deviceId: Long, hours: Double) {
        if (hours <= 0.0) return
        mutate { d ->
            d.copy(assets = d.assets.map { a ->
                if (a.psDeviceId == deviceId && a.active) a.copy(hours = a.hours + hours, totalHours = a.totalHours + hours) else a
            })
        }
    }

    /** فاضل كام ساعة لحد الصيانة (سالب = عدّى الحد). null = مفيش حد متسجل */
    fun assetHoursLeft(a: Asset): Double? = if (a.maintLimit <= 0.0) null else a.maintLimit - a.hours

    /** تسجيل صيانة: بيسجل مين/امتى/العدّاد قبل، وبيرجّع العدّاد صفر لو مطلوب. مفيش تصفير من غيره. */
    fun maintSave(assetId: Long, work: String, who: String, cost: Double, reset: Boolean, note: String): MaintRec? {
        val a = db.assets.firstOrNull { it.id == assetId } ?: return null
        var saved: MaintRec? = null
        mutate { d ->
            val nextId = (d.maintRecs.maxOfOrNull { it.id } ?: 0L) + 1
            val rec = MaintRec(id = nextId, assetId = a.id, barcode = a.barcode, name = a.name, ts = nowStamp(), who = who,
                work = work, hoursBefore = a.hours, reset = reset, cost = cost, note = note)
            saved = rec
            d.copy(
                maintRecs = d.maintRecs + rec,
                nextMaint = nextId + 1,
                assets = d.assets.map {
                    if (it.id != a.id) it else it.copy(
                        hours = if (reset) 0.0 else it.hours,
                        status = "ok"
                    )
                }
            )
        }
        return saved
    }

    fun maintOf(assetId: Long): List<MaintRec> = db.maintRecs.filter { it.assetId == assetId }.sortedByDescending { it.ts }


    // ---------- اللاعبين على الجلسة (ملتي): عدد، وأصناف لكل لاعب، وتسوية لاعب في النص ----------
    /** عدد اللاعبين على الجلسة (الجلسات القديمة = لاعب واحد) */
    fun psPlayers(s: PsSession): Int = if (s.players <= 0) 1 else s.players

    /** اللي اتحصّل خلاص من لاعبين قاموا في النص */
    fun psSettledTotal(s: PsSession): Double = Math.round(s.settlements.sumOf { it.amount } * 100.0) / 100.0
    fun psSettledTime(s: PsSession): Double = Math.round(s.settlements.sumOf { it.timeShare } * 100.0) / 100.0

    /**
     * وقت الجلسة المطلوب بعد خصم اللي اتحصّل من لاعبين قاموا في النص.
     * الشيت وطريقة القفل لازم يقروا من هنا، عشان الرقم اللي الكاشير بيحصّله هو نفسه اللي بيدخل الفاتورة.
     */
    fun psRemainingTime(s: PsSession, minutes: Int): Double =
        Math.round((psSessionTimeTotal(s, minutes) - psSettledTime(s)).coerceAtLeast(0.0) * 100.0) / 100.0

    /** فترات الجلسة: كل فترة بعدد لاعبينها وسعر شريحتها، واللاعبين الموجودين فيها */
    data class PsSeg(val from: LocalDateTime, val to: LocalDateTime, val players: Int, val rate: Double, val present: Set<Int>, val weight: Double)

    fun psSegments(s: PsSession, until: String = nowStamp()): List<PsSeg> {
        val start = runCatching { LocalDateTime.parse(s.startTs) }.getOrNull() ?: return emptyList()
        val end = runCatching { LocalDateTime.parse(until) }.getOrNull() ?: return emptyList()
        if (!end.isAfter(start)) return emptyList()
        // حدود الفترات: تغيير الشريحة وتغيير عدد اللاعبين
        val marks = ArrayList<LocalDateTime>()
        marks += start
        s.tierLog.mapNotNull { runCatching { LocalDateTime.parse(it.ts) }.getOrNull() }.filter { it.isAfter(start) && it.isBefore(end) }.forEach { marks += it }
        s.playerLog.mapNotNull { runCatching { LocalDateTime.parse(it.ts) }.getOrNull() }.filter { it.isAfter(start) && it.isBefore(end) }.forEach { marks += it }
        marks += end
        val bounds = marks.distinct().sorted()
        val segs = ArrayList<PsSeg>()
        var rate = s.tierLog.sortedBy { it.ts }.firstOrNull()?.fromRate ?: s.ratePerHour
        var count = psPlayers(s)
        var present = (1..count).toMutableSet()
        var cursor = start
        // نطبّق التغييرات اللي حصلت قبل البداية الفعلية (نادرًا) بالترتيب الزمني مع كل حد
        val changes = (s.tierLog.map { it.ts to it.rate } + s.playerLog.map { it.ts to it.outPlayer })
            .filter { it.first.isNotBlank() }.sortedBy { it.first }
        var ci = 0
        for (i in 0 until bounds.size - 1) {
            val a = bounds[i]; val b = bounds[i + 1]
            // التغييرات اللي وقعت عند اللحظة a
            while (ci < changes.size) {
                val (ts, _) = changes[ci]
                val t = runCatching { LocalDateTime.parse(ts) }.getOrNull() ?: break
                if (t.isAfter(a)) break
                s.tierLog.firstOrNull { it.ts == ts }?.let { rate = it.rate }
                s.playerLog.firstOrNull { it.ts == ts }?.let { ch ->
                    if (ch.outPlayer > 0) present.remove(ch.outPlayer)
                    if (ch.to > ch.from) present.add(present.maxOrNull()?.plus(1) ?: 1)
                    count = ch.to
                }
                ci++
            }
            val mins = java.time.Duration.between(a, b).toMinutes().toDouble().coerceAtLeast(0.0)
            if (mins <= 0.0) continue
            val w = rate * mins / 60.0 / count.coerceAtLeast(1)
            segs += PsSeg(a, b, count, rate, present.toSet(), w)
            cursor = b
        }
        return segs
    }

    /**
     * نصيب لاعب من وقت الجلسة: كل فترة بعدد لاعبينها تتقاسم عليهم، ونصيبه = مجموع فتراته.
     * الإجمالي المرجع هو نفس حساب الجلسة (أقل مدة، مضاعف المساء، تقريب)، فالأنصبة بتجمع للإجمالي.
     */
    fun psPlayerShare(s: PsSession, player: Int, until: String = nowStamp()): Double {
        val segs = psSegments(s, until)
        val totalW = segs.sumOf { it.rate * java.time.Duration.between(it.from, it.to).toMinutes().toDouble().coerceAtLeast(0.0) / 60.0 }
        val mine = segs.filter { player in it.present }.sumOf { it.weight }
        val t = psSessionTimeTotal(s, psMinutes(s, until), until)
        if (totalW <= 0.0 || mine <= 0.0) return 0.0
        return Math.round(t * mine / totalW * 100.0) / 100.0
    }

    /** عدد اللاعبين: المدير أو اللي عنده صلاحية الأسعار. بيتسجل بلحظته عشان الحساب يتقسم فترات */
    fun psSetPlayers(sessionId: Long, players: Int, user: String): String? {
        beginWrite()?.let { return it }
        val s = db.psSessions.firstOrNull { it.id == sessionId && it.open } ?: return "الجلسة مش موجودة أو مقفولة"
        if (players < 1 || players > 8) return "عدد اللاعبين من ١ لـ٨"
        val from = psPlayers(s)
        if (players == from) return null
        val ch = PsPlayerChange(nowStamp(), from, players, 0, user)
        mutate { d -> d.copy(psSessions = d.psSessions.map { if (it.id != sessionId) it else it.copy(players = players, playerLog = it.playerLog + ch) }) }
        return writeFailed()
    }

    /**
     * تسوية لاعب قام في نص الجلسة: نصيبه من الوقت + أصنافه هو، في فاتورة منفصلة،
     * والجلسة بتكمل للباقي والعدّاد مايقفش، والعدد بينزل واحد.
     */
    fun psSettlePlayer(sessionId: Long, player: Int, method: String, by: User?, until: String = nowStamp()): Pair<Long, String?> {
        val s = db.psSessions.firstOrNull { it.id == sessionId } ?: return 0L to "الجلسة مش موجودة"
        if (!s.open) return 0L to "الجلسة مقفولة"
        if (psPlayers(s) <= 1) return 0L to "لو فاضل لاعب واحد اقفل الجلسة بالحساب العادي"
        if (player < 1 || player > psPlayers(s)) return 0L to "مفيش لاعب رقم " + player
        if (s.settlements.any { it.player == player }) return 0L to "اللاعب " + player + " اتحسب خلاص"
        val share = psPlayerShare(s, player, until)
        val his = s.lines.filter { it.player == player }
        val linesT = Math.round(his.sumOf { it.price * it.qty } * 100.0) / 100.0
        if (share <= 0.004 && linesT <= 0.004) return 0L to "مفيش حاجة على اللاعب ده لسه"
        val base = Math.round((share + linesT) * 100.0) / 100.0
        val need = Math.round((base + taxOnAmountAdd(base)) * 100.0) / 100.0
        val sl = ArrayList<SaleLine>()
        if (share > 0.004) sl += SaleLine("ps:player:" + s.id + ":" + player, "وقت لاعب " + player + " · " + s.deviceName, share, 1)
        his.forEach { l -> sl += SaleLine(l.itemId, l.name, l.price, l.qty) }
        val inv = sell(sl, seller = by, method = method, paid = if (Pay.isCash(method)) need else 0.0,
            stockAlreadyOut = true, source = "playstation")
        if (inv == 0L) return 0L to "الفاتورة ما اتعملتش — راجع طريقة الدفع"
        mutate { d ->
            d.copy(psSessions = d.psSessions.map { x ->
                if (x.id != sessionId) x else x.copy(
                    lines = x.lines.filter { it.player != player },
                    players = psPlayers(x) - 1,
                    playerLog = x.playerLog + PsPlayerChange(until, psPlayers(x), psPlayers(x) - 1, player, by?.name ?: ""),
                    settlements = x.settlements + PsPlayerSettle(
                        id = (x.settlements.maxOfOrNull { it.id } ?: 0L) + 1, player = player, ts = until,
                        minutes = psMinutes(x, until), timeShare = share, linesTotal = linesT, amount = need,
                        method = method, by = by?.name ?: "", invoiceId = inv)
                )
            })
        }
        writeFailed()?.let { return inv to it }
        return inv to null
    }

    fun psTimeTotal(ratePerHour: Double, minutes: Int): Double = Math.round(ratePerHour * minutes / 60.0 * 100.0) / 100.0
    fun psLinesTotal(s: PsSession): Double = Math.round(s.lines.sumOf { it.price * it.qty } * 100.0) / 100.0

    /** قيمة الوقت على الجلسة: ساعات الباكدج متدفوعة في بند لوحده، فأي زيادة بعدها بسعر ساعة الجهاز */
    fun psSessionTimeTotal(s: PsSession, minutes: Int, until: String = nowStamp()): Double {
        val included = if (s.bundleHours > 0.0) (s.bundleHours * 60).toInt() else 0
        val billable = psBilledMinutes(s, (minutes - included).coerceAtLeast(0))
        if (s.tierLog.isEmpty() || billable == 0) return psFinishTime(s, psTimeTotal(s.ratePerHour, billable), until)
        // تغيير الشريحة بيقسّم الوقت: كل جزء بسعر شريحته من لحظة التغيير.
        // الدقايق الموقوفة مش بتتحسب، فالأجزاء بتتقاس على الوقت اللي اتحسب فعلًا (billable)
        val start = runCatching { LocalDateTime.parse(s.startTs) }.getOrNull()
        val end = runCatching { LocalDateTime.parse(until) }.getOrNull()
        if (start == null || end == null) return psFinishTime(s, psTimeTotal(s.ratePerHour, billable), until)
        val wall = ChronoUnit.MINUTES.between(start, end).toInt().coerceAtLeast(1)
        val changes = s.tierLog.filter { it.ts.isNotBlank() }.sortedBy { it.ts }
        var segTotal = 0.0
        var cursor = start
        var rate = changes.firstOrNull()?.fromRate ?: s.ratePerHour
        changes.forEach { c ->
            val t = runCatching { LocalDateTime.parse(c.ts) }.getOrNull()
            if (t != null && !t.isBefore(cursor) && !t.isAfter(end)) {
                val mm = ChronoUnit.MINUTES.between(cursor, t).toInt().coerceAtLeast(0)
                segTotal += rate * mm / 60.0
                cursor = t; rate = c.rate
            }
        }
        segTotal += rate * ChronoUnit.MINUTES.between(cursor, end).toInt().coerceAtLeast(0) / 60.0
        val scaled = segTotal * billable.toDouble() / wall.toDouble()
        return psFinishTime(s, Math.round(scaled * 100.0) / 100.0, until)
    }

    /** أقل مدة: بتتحسب على الجلسة العادية، وأجهزة VIP ليها رقمها. صفر = زي القديم */
    fun psBilledMinutes(s: PsSession, minutes: Int): Int {
        if (minutes <= 0) return 0
        val dev = db.psDevices.firstOrNull { it.id == s.deviceId }
        val vip = dev != null && dev.kind.trim().uppercase().contains("VIP")
        val floor = if (vip) db.settings.psVipMinMinutes else db.settings.psMinMinutes
        return if (floor > 0) minutes.coerceAtLeast(floor) else minutes
    }

    /**
     * مضاعف المساء والتقريب: الجزء اللي بعد ساعة المساء بيتضرب في المضاعف،
     * والتقريب لأقرب جنيه لو مفعّل. الاتنين مقفولين افتراضيًا فالحساب القديم مايتغيرش.
     */
    fun psFinishTime(s: PsSession, base: Double, until: String = nowStamp()): Double {
        var v = base
        val from = db.settings.psEveningFromHour
        val f = db.settings.psEveningFactor
        if (from in 1..23 && f > 1.0 && v > 0.0) {
            val start = runCatching { LocalDateTime.parse(s.startTs) }.getOrNull()
            val end = runCatching { LocalDateTime.parse(until) }.getOrNull()
            if (start != null && end != null) {
                val evenStart = start.toLocalDate().atTime(from, 0)
                val totalMin = ChronoUnit.MINUTES.between(start, end).toDouble().coerceAtLeast(1.0)
                val evenMin = if (end.isAfter(evenStart)) {
                    val a = if (start.isAfter(evenStart)) start else evenStart
                    ChronoUnit.MINUTES.between(a, end).toDouble().coerceAtLeast(0.0)
                } else 0.0
                if (evenMin > 0.0) {
                    val share = (evenMin / totalMin).coerceIn(0.0, 1.0)
                    v = v * (1.0 - share) + v * share * f
                }
            }
        }
        if (db.settings.psRoundToPound) v = Math.round(v).toDouble()
        return Math.round(v * 100.0) / 100.0
    }

    /** الباكدجات الشغالة (بلايستيشن): بتظهر في نافذة بدء الجلسة كزرار واحد بسعرها */
    fun psBundles(): List<Offer> = db.offers.filter { it.scope == "ps" && it.active && it.psHours > 0 && it.psPrice > 0 }

    /** تسجيل الباكدج على الجلسة: بند بسعره + الصنف المجاني بصفر، وكل واحد بيبان في الحساب */
    fun psBundleOn(sessionId: Long, offer: Offer): String? {
        beginWrite()?.let { return it }
        val s0 = db.psSessions.firstOrNull { it.id == sessionId } ?: return "الجلسة مش موجودة"
        if (!s0.open) return "الجلسة مقفولة"
        if (s0.lines.any { it.itemId.startsWith("bundle:") }) return "فيه باكدج على الجلسة بالفعل"
        val free = db.items.firstOrNull { it.id == offer.psItemId }
        mutate { d ->
            d.copy(
                psSessions = d.psSessions.map { s ->
                    if (s.id != sessionId) s else {
                        var lines = s.lines + PsLine("bundle:" + offer.id, offer.name, 1, offer.psPrice)
                        if (free != null) {
                            val ex = lines.firstOrNull { it.itemId == free.id }
                            lines = if (ex == null) lines + PsLine(free.id, free.name + " (مع الباكدج)", 1, 0.0)
                            else lines.map { if (it.itemId == free.id) it.copy(qty = it.qty + 1) else it }
                        }
                        s.copy(lines = lines, bundleName = offer.name, bundleHours = offer.psHours)
                    }
                },
                // مشروب الباكدج (بسعر صفر) بينزل من المخزون برضه — وحدة واحدة
                items = if (free == null) d.items else d.items.map { i ->
                    if (i.id != free.id) i
                    else i.copy(qty = i.qty - free.scale.coerceAtLeast(1), soldCount = i.soldCount + 1)
                }
            )
        }
        return writeFailed()
    }

    /** قفل الجلسة وحساب الوقت */
    fun psClose(sessionId: Long, minutes: Int): PsSession? {
        if (psMinutesProblem(minutes) != null) return null
        var closed: PsSession? = null
        mutate { d ->
            d.copy(psSessions = d.psSessions.map { s ->
                if (s.id != sessionId || !s.open) s else {
                    val m = minutes.coerceAtLeast(0)
                    val wm = psWifiMinutes(s)
                    val c = s.copy(open = false, endTs = nowStamp(), minutes = m, timeTotal = psSessionTimeTotal(s, m),
                        wifiMinutes = wm, wifiTotal = Math.round(s.wifiRate * wm / 60.0 * 100.0) / 100.0, wifiStart = "")
                    closed = c
                    c
                }
            })
        }
        // عدّاد الأصل بيمشي بالساعات الفعلية للجلسة المقفولة (مش إدخال يدوي)
        closed?.let { c ->
            if (c.minutes > 0) {
                assetAddHours(c.deviceId, c.minutes / 60.0)
                // الدراعات على الجلسة بتاخد نفس الساعات — العدّاد هو اللي بيحدد صيانتها
                c.darts.forEach { b -> assetAddHoursBarcode(b, c.minutes / 60.0) }
            }
        }
        return closed
    }
    /** رقم تحويل استُخدم قبل كده في فاتورة تانية؟ بيرجع رقم الفاتورة، أو صفر لو جديد */
    fun transferRefUsed(ref: String, exceptInvoice: Long = 0L): Long {
        val r = ref.trim()
        if (r.isBlank()) return 0L
        return db.invoices.firstOrNull { inv ->
            inv.id != exceptInvoice && inv.status != "return" && inv.parts.any { it.ref.trim() == r }
        }?.id ?: 0L
    }

    /** قفل الجلسة وحسابها بفاتورة واحدة: الوقت + الواي فاي + البنود، والفلوس بتدخل الدرج من نفس مسار البيع.
     *  بيرجع (رقم الفاتورة, رسالة الخطأ). رقم صفر = مفيش فاتورة، والسبب مكتوب. */
    fun psSettle(sessionId: Long, method: String, splits: List<PayPart> = emptyList(), paid: Double = 0.0,
                 owed: Double = 0.0, customerId: String = "", discountPct: Double = 0.0,
                 by: User? = null): Pair<Long, String?> {
        val s = db.psSessions.firstOrNull { it.id == sessionId } ?: return 0L to "الجلسة مش موجودة"
        if (!s.open) return 0L to "الجلسة مقفولة بالفعل"
        if (s.invoiceId != 0L) return 0L to "الجلسة دي عليها فاتورة رقم ${s.invoiceId}"
        val tier = psTierOf(s)
        val dev0 = db.psDevices.firstOrNull { it.id == s.deviceId }
        if (psRateFor(dev0, tier) <= 0.0) return 0L to "سعر ${psTierLabel(tier)} مش متحدد — حدده من «الأجهزة والأسعار» الأول"
        if (method !in Pay.all && method != Pay.CREDIT) return 0L to "طريقة دفع غير معروفة"
        val m = psMinutes(s)
        // اللي اتحصّل من لاعبين قاموا في النص بيتخصم، عشان مايتحصّلش مرتين
        val timeT = psRemainingTime(s, m)
        val wm = psWifiMinutes(s)
        val wifiT = Math.round(psWifiTotal(s) * 100.0) / 100.0
        val linesT = Math.round(s.lines.sumOf { it.price * it.qty } * 100.0) / 100.0
        val gross = Math.round((timeT + wifiT + linesT) * 100.0) / 100.0
        if (gross <= 0.004) return 0L to "مفيش مبلغ على الجلسة — الوقت لسه ما كملش دقيقة ومفيش أصناف"
        val cap = db.settings.psDiscountCapPct
        val pct = discountPct.coerceIn(0.0, 100.0)
        if (cap > 0.0 && pct > cap + 0.001) return 0L to "الخصم ${money(pct)}% أكبر من السقف المسموح (${money(cap)}%)"
        val disc = Math.round(gross * pct / 100.0 * 100.0) / 100.0
        val needBase = Math.round((gross - disc) * 100.0) / 100.0
        val need = Math.round((needBase + taxOnAmountAdd(needBase)) * 100.0) / 100.0
        val owedEff = if (method == Pay.CREDIT) need else Math.round(owed.coerceAtLeast(0.0) * 100.0) / 100.0
        if (owedEff > 0.004 && customerById(customerId) == null) return 0L to "الدفع آجل محتاج عميل مسجّل — اختار العميل"
        // حماية رقم التحويل: نفس الرقم مايتحصلش بيه مرتين — الفلوس بتتسجل مرة واحدة والغلط بيتقال على الشاشة
        splits.forEach { p ->
            if (p.method != Pay.CASH && p.ref.isNotBlank()) {
                val used = transferRefUsed(p.ref)
                if (used > 0L) return 0L to "رقم التحويل " + p.ref.trim() + " متسجل قبل كده في فاتورة رقم " + used + " — راجع الرقم"
            }
        }
        val sl = ArrayList<SaleLine>()
        if (timeT > 0.004) {
            // الجلسة على الفاتورة: من/إلى وسعر الساعة، عشان الورقة تشرح نفسها لو العميل سأل
            val fromHm = s.startTs.substringAfter('T', "").take(5)
            val toHm = nowStamp().substringAfter('T', "").take(5)
            val rateH = psRateFor(dev0, tier)
            val sessionNotes = buildList {
                if (fromHm.isNotBlank() && toHm.isNotBlank()) add(ItemMod("من " + fromHm + " إلى " + toHm))
                if (rateH > 0.004) add(ItemMod("سعر الساعة " + money(rateH) + " ج.م"))
            }
            sl.add(SaleLine("ps:time:" + s.id, "وقت " + psTierLabel(tier) + " · " + s.deviceName + " · " + m + " دقيقة", timeT, 1, mods = sessionNotes))
        }
        if (wifiT > 0.004) sl.add(SaleLine("ps:wifi:" + s.id, "واي فاي · " + wm + " دقيقة", wifiT, 1))
        s.lines.forEach { l -> sl.add(SaleLine(l.itemId, l.name, l.price, l.qty)) }
        val inv = sell(sl, seller = by, method = method, paid = if (method == Pay.CASH) need else paid,
            customerId = customerId, owed = owedEff, splits = splits, source = "playstation",
            stockAlreadyOut = true, manualDiscount = disc)
        if (inv == 0L) return 0L to "الفاتورة ما اتعملتش — راجع طريقة الدفع والمبلغ (كاش أقل من الإجمالي أو تقسيم مش مطابق)"
        mutate { d -> d.copy(psSessions = d.psSessions.map { x ->
            if (x.id != sessionId) x else x.copy(open = false, endTs = nowStamp(), minutes = m, timeTotal = timeT,
                wifiMinutes = wm, wifiTotal = wifiT, wifiStart = "", invoiceId = inv)
        }) }
        val after = db.psSessions.firstOrNull { it.id == sessionId }
        if (after == null || after.open || after.invoiceId != inv) return inv to "الفاتورة ${inv} اتعملت بس الجلسة ما اتقفلتش — اقفلها من الشاشة"
        if (m > 0) {
            assetAddHours(s.deviceId, m / 60.0)
            s.darts.forEach { b -> assetAddHoursBarcode(b, m / 60.0) }
        }
        return inv to null
    }
    fun updateSettings(f: (Settings) -> Settings) = mutate { d -> d.copy(settings = f(d.settings)) }

    /** نسبة رسوم الخدمة الفعلية: صفر لو المفتاح مقفول — عشان مفيش مكان يعرض أو يحسب نسبة وهو مقفول */
    fun servicePctNow(): Double = if (db.settings.serviceOn) db.settings.servicePct else 0.0

    /** رسوم الخدمة على مبلغ — الدالة الوحيدة اللي بتحسبها: المفتاح شغال + النسبة > 0 + على الطاولات بس (مش سفري) */
    fun serviceFor(base: Double, onTables: Boolean = true): Double {
        val st = db.settings
        if (!st.serviceOn || !onTables || st.servicePct <= 0 || base <= 0) return 0.0
        if (st.serviceMinBill > 0.004 && base < st.serviceMinBill) return 0.0   // أقل من الحد الأدنى للفاتورة
        return Math.round(base * st.servicePct / 100.0 * 100.0) / 100.0
    }

    /** نسبة ضريبة خاصة بالصنف (٪). -1 = يورث نسبة المحل، 0 = معفى */
    fun setItemTax(itemId: String, pct: Double) = mutate { d ->
        d.copy(items = d.items.map { if (it.id == itemId) it.copy(taxPct = pct.coerceIn(-1.0, 100.0)) else it })
    }
    private fun withQty(i: Item, place: String, q: Int): Item = when (place) {
        "wh" -> i.copy(wqty = q); "van" -> i.copy(vqty = q); else -> i.copy(qty = q)
    }
    /** استلام بضاعة مباشر (شراء بنفسه، من غير طلب شراء): المخزون بيزيد فورًا. cost = سعر الوحدة (علبة أو قطعة) اختياري */
    // ---------- شيفت ----------
    fun openShiftOf(u: User): Shift? = db.shifts.lastOrNull { !it.closed && it.userId == u.id }

    /** الوردية المفتوحة دلوقتي (أي موظف) — أساس يوم العمل */
    fun anyOpenShift(): Shift? = db.shifts.lastOrNull { !it.closed }

    /**
     * يوم العمل: بيبدأ من أول وردية اتفتحت ويفضل لحد ما الورديات كلها تتقفل.
     * محل بيقفل ١ بالليل: الفواتير من ٥ عصر لـ ١ صبح كلها في يوم عمل واحد (يوم ١٧:٠٠).
     * مفيش وردية مفتوحة = النهارده.
     */
    /**
     * ساعة قفل اليوم: -1 = افتراضي حسب النشاط (٥ الصبح للبلايستيشن والكافيه، ٠ لغيره)،
     * والمدير يقدر يحددها من الإعدادات (٠ ل٢٣).
     */
    fun closeHour(): Int {
        val set = db.settings.dayCloseHour
        if (set in 0..23) return set
        return if (BusinessTypes.effective(db.settings) in setOf("play", "restaurant")) 5 else 0
    }

    // ---------- الضريبة (اختيارية) ----------
    /** نسبة الضريبة الشغالة: مقفولة = صفر، والفيب معفى دايمًا، والمدير بيفعّلها ويحدد النسبة */
    fun taxPct(): Double {
        val s = db.settings
        if (!s.taxEnabled) return 0.0
        if (BusinessTypes.effective(s) == "vape") return 0.0
        return s.taxPct.coerceIn(0.0, 100.0)
    }

    /**
     * نسبة الضريبة الفعلية لصنف: نسبة الصنف لو محددة (>= 0)، وإلا نسبة المحل.
     * النسبة الخاصة بتغلب نسبة المحل، والصنف المعفى (taxFree) نسبته صفر.
     */
    fun taxRateOf(itemId: String): Double {
        val it0 = db.items.firstOrNull { it.id == itemId }
        if (it0 != null && it0.taxFree) return 0.0
        val own = it0?.taxPct ?: -1.0
        return if (own >= 0.0) own.coerceIn(0.0, 100.0) else taxPct()
    }

    /** الضريبة على فاتورة. الترتيب: أصناف ← خصم ← خدمة ← ضريبة. الإرجاع بالقرشين. */
    fun taxOf(lines: List<SaleLine>, discount: Double, service: Double): Double {
        if (lines.isEmpty()) return 0.0
        if (taxPct() <= 0.0 && lines.none { taxRateOf(it.itemId) > 0.0 }) return 0.0
        val gross = lines.sumOf { it.total }
        if (gross <= 0.0) return 0.0
        val base = (gross - discount.coerceAtMost(gross) + service).coerceAtLeast(0.0)
        // نصيب كل سطر من الأساس بعد الخصم والخدمة: النسبة بتتطبق على نصيبه بنسبته هو
        val factor = base / gross
        var sum = 0.0
        lines.forEach { l ->
            val pct = taxRateOf(l.itemId)
            if (pct > 0.0) {
                val share = l.total * factor
                sum += if (db.settings.taxInclusive) share * pct / (100.0 + pct) else share * pct / 100.0
            }
        }
        return Math.round(sum * 100.0) / 100.0
    }

    /** الجزء اللي بيتزاد على الإجمالي: صفر لو الضريبة شاملة (جوه السعر)، أو قيمة الضريبة لو غير شاملة */
    fun taxAdd(lines: List<SaleLine>, discount: Double, service: Double): Double =
        if (db.settings.taxInclusive) 0.0 else taxOf(lines, discount, service)

    /** الضريبة على مبلغ جاهز (جلسة بلايستيشن أو بار): نفس النسبة ونفس التقريب */
    fun taxOnAmount(amount: Double): Double {
        val pct = taxPct()
        if (pct <= 0.0 || amount <= 0.0) return 0.0
        val v = if (db.settings.taxInclusive) amount * pct / (100.0 + pct) else amount * pct / 100.0
        return Math.round(v * 100.0) / 100.0
    }

    /** اللي بيتزاد على مبلغ جاهز: صفر لو شاملة */
    fun taxOnAmountAdd(amount: Double): Double = if (db.settings.taxInclusive) 0.0 else taxOnAmount(amount)

    /** سقف تحذيري للفكة المسجلة لكل كاشير (المدير بيعدّله من الإعدادات) */
    fun changeWarnCap(): Double = db.settings.changeWarnCap.coerceAtLeast(0.0)

    /** صف تقرير الفكة: كاشير واحد في يوم واحد */
    data class ChangeRow(val sellerId: String, val sellerName: String, val total: Double, val count: Int, val over: Boolean)

    /**
     * تقرير الفكة المسجلة: مجموع الفكة اللي رجعت للعملاء كاش لكل كاشير في اليوم.
     * ده باب خلفي محتمل للرصيد، فبيظهر للمدير يوميًا مع سقف تحذيري.
     */
    fun changeReport(day: String = workDay()): List<ChangeRow> {
        val cap = changeWarnCap()
        val mine = db.invoices.filter { it.status == "sale" && it.changeGiven > 0.004 && (it.workDay.ifBlank { it.ts.take(10) }) == day }
        return mine.groupBy { it.sellerId.ifBlank { it.sellerName } }.map { (k, list) ->
            val sum = Math.round(list.sumOf { it.changeGiven } * 100.0) / 100.0
            ChangeRow(k, list.last().sellerName.ifBlank { "—" }, sum, list.size, cap > 0 && sum > cap)
        }.sortedByDescending { it.total }
    }

    /** مدة المرتجع بالأيام (إعداد واحد للإيصال وشاشة المرتجع) */
    /** مدة المرتجع بالأيام. صفر = الاستبدال والإرجاع مقفولين (مش «يوم واحد») */
    fun returnDays(): Int = db.settings.returnDays.coerceIn(0, 365)
    fun returnsClosed(): Boolean = returnDays() == 0

    /** الوردية إجبارية قبل أي بيعة؟ الإعداد الصريح بيمشي، وإلا الافتراضي: سوبر ماركت بس. */
    fun shiftRequiredForSale(): Boolean =
        db.settings.shiftRequiredForSale ?: (BusinessTypes.effective(db.settings) == "super")

    /** سبب منع البيع لو الوردية إجبارية ومفيش وردية مفتوحة — null = البيع مسموح */
    fun saleShiftProblem(): String? =
        if (shiftRequiredForSale() && anyOpenShift() == null)
            "محتاج تفتح وردية الأول — الدرج لازم يكون مفتوح قبل أي بيعة، عشان الفلوس تتحاسب في القفلة."
        else null
    fun returnDaysDefective(): Int = db.settings.returnDaysDefective.coerceIn(0, 365)

    /** تواريخ الصلاحية شغالة؟ الإعداد الصريح بيمشي، وإلا الافتراضي: النشاط اللي أقسامه بتفسد بس (سوبر ماركت) */
    fun expiryOn(): Boolean =
        db.settings.expiryOn ?: pos.data.BizSchema.perishableOf(db.settings).isNotEmpty()

    /** سبب «معيب» — المدة بتتحسب من إعداد أيام المعيب، ومستقل عن مدة السليم */
    fun isDefectiveReason(reason: String): Boolean = reason.trim() == DEFECTIVE_RETURN_REASON
    fun returnAllowedDays(reason: String): Int = if (isDefectiveReason(reason)) returnDaysDefective() else returnDays()

    /** رفض المرتجع بسبب المدة، حسب السبب: رسالة مختلفة للمعيب المقفول، وللمعيب اللي عدّى، وللسليم اللي عدّى */
    fun returnAgeProblem(invTs: String, reason: String): String? {
        val defective = isDefectiveReason(reason)
        val allowed = returnAllowedDays(reason)
        val days = daysSinceTs(invTs).toInt()
        if (allowed <= 0) return if (defective) "استبدال المعيب مقفول من الإعدادات — مفيش مرتجع معيب"
                            else "الاستبدال والإرجاع مقفولين من الإعدادات — مفيش مرتجع"
        if (days > allowed) return if (defective) "المعيب مسموح خلال $allowed يوم بس — الفاتورة عدّى عليها $days يوم"
                              else "المرتجع مسموح خلال $allowed يوم بس — الفاتورة عدّى عليها $days يوم"
        return null
    }

    /** يوم العمل: قبل ساعة قفل اليوم لسه على يوم أمس، والوردية المفتوحة بتمسك يومها */
    fun workDay(): String {
        anyOpenShift()?.let { return it.startTs.take(10) }
        val h = closeHour()
        val now = Clock.now()
        return if (h > 0 && now.hour < h) now.toLocalDate().minusDays(1).toString() else now.toLocalDate().toString()
    }

    /**
     * يوم التقرير: نفس يوم العمل، وبعد ما الورديات تقفل (المحل قفل ١ بالليل مثلًا) بيفضل يوم آخر وردية
     * لحد ما المدير يقفل اليوم من «آخر اليوم» — عشان تقرير الليلة مايبقاش فاضي بعد قفل الوردية.
     */
    fun reportDay(): String {
        anyOpenShift()?.let { return it.startTs.take(10) }
        val last = db.shifts.lastOrNull { it.closed && it.endTs.isNotBlank() } ?: return workDay()
        val d = last.startTs.take(10)
        return if (last.endTs.take(10) == today() && db.settings.lastDayClose != d) d else workDay()
    }

    /** يوم الحركة في التقرير: يوم العمل اللي اتسجل وقتها، وإلا تاريخها (البيانات القديمة زي ما هي) */
    private fun dayKey(workDay: String, date: String): String = workDay.ifBlank { date }

    /** فيه وردية مفتوحة لموظف (مش مدير)؟ قفل البرنامج وقتها ممنوع — المدير مش بيتقفل عليه، بيدخل فلوس الدرج من الإعدادات */
    fun hasOpenEmployeeShift(): Boolean {
        val mgrs = db.users.filter { it.role == "manager" }.map { it.id }.toSet()
        return db.shifts.any { !it.closed && it.userId !in mgrs }
    }
    fun lastCounted(): Double = db.shifts.lastOrNull { it.closed && !it.auto }?.counted ?: 0.0
    /** بداية شيفت: بيرفض لو فيه وردية مفتوحة لموظف تاني (المدير يقفلها بعدّ الدرج من شاشة الورديات، مفيش قفل تلقائي من غير جرد).
     *  بيرجع null لو بدأ فعلًا، أو رسالة السبب. الفرق عن آخر عدّ بيتسجل في openDiff. */
    fun startShift(u: User, openFloat: Double): String? {
        beginWrite()?.let { return it }
        var err: String? = null
        mutate { d ->
            val other = d.shifts.lastOrNull { !it.closed && it.userId != u.id }
            if (other != null) { err = "وردية ${other.userName} لسه مفتوحة — المدير لازم يقفلها بعدّ الدرج الأول"; return@mutate d }
            val now = nowStamp()
            // شيفت قديم مفتوح لنفس الموظف (البرنامج اتقفل مثلًا): بيتقفل تلقائي من غير جرد
            val fixed = d.shifts.map { if (!it.closed) it.copy(closed = true, auto = true, endTs = now) else it }
            val last = d.shifts.lastOrNull { it.closed && !it.auto }?.counted ?: 0.0
            val diff = if (last > 0) Math.round((openFloat - last) * 100.0) / 100.0 else 0.0
            d.copy(shifts = fixed + Shift((d.shifts.maxOfOrNull { it.id } ?: 0L) + 1, u.id, u.name, now, openFloat, openDiff = diff))
        }
        return err ?: writeFailed()
    }
    /** أرقام شيفت من وقت البداية لوقت النهاية (الدرج واحد للمحل) */
    fun shiftFigures(start: String, end: String = nowStamp(), openFloat: Double): Shift {
        fun inW(ts: String) = ts.isNotBlank() && ts >= start && ts <= end
        val sales = db.invoices.filter { it.status == "sale" && inW(it.ts) }
        val byM = Pay.all.associateWith { m -> sales.sumOf { it.viaMethod(m) } }.filterValues { it != 0.0 }
        val cashSales = sales.sumOf { it.viaMethod(Pay.CASH) }
        val refunds = db.returns.filter { inW(it.ts) && it.refundMethod == Pay.CASH }.sumOf { it.refund }
        val coll = db.collections.filter { inW(it.ts) && it.method == Pay.CASH }.sumOf { it.amount }
        // القيد العكسي مابيتحسبش في الدرج: الدرج خرج منه المبلغ مرة واحدة وقت المصروف الأصلي،
        // والفلوس اللي رجعت بتتسجل إيداع باسم المدير اللي عكسه — عشان المتوقع في الوردية الجاية يفضل مظبوط.
        val exp = db.expenses.filter { inW(it.ts) && it.paidFrom == Pay.CASH && it.reversalOf == 0L }.sumOf { it.amount }
        val takes = db.cashTakes.filter { inW(it.ts) }.sumOf { it.amount }
        val deposits = db.drawerDeposits.filter { inW(it.ts) }.sumOf { it.amount }
        // ترحيل الباقي: الفكة المعلّقة فلوس في الدرج ومش حق المحل، فبتزود المتوقع لحد ما تتسلّم
        val carryIn = db.changeCarries.filter { it.kind == "pending" && inW(it.ts) }.sumOf { it.amount }
        val carryOut = db.changeCarries.filter { it.kind == "pending" && it.settled && inW(it.settledTs) }.sumOf { it.amount }
        val expected = Math.round((openFloat + cashSales - refunds + coll - exp - takes + deposits + carryIn - carryOut) * 100.0) / 100.0
        val dl = db.returns.filter { inW(it.ts) && it.failedDelivery }.sumOf { it.deliveryLoss }
        return Shift(0, "", "", start, openFloat, end, 0.0, expected, 0.0, false, false, cashSales, refunds, coll, exp, byM, sales.size, dl, cashTakes = takes, cashDeposits = deposits)
    }
    /** كل حركة كاش على الدرج في يوم: بالوقت، النوع، المبلغ بالإشارة، مين عملها، وأنهي وردية */
    fun drawerMoves(day: String): List<DrawerMove> {
        val out = ArrayList<DrawerMove>()
        fun shiftOf(ts: String): Shift? = db.shifts.filter { it.startTs.isNotBlank() && ts >= it.startTs && (it.endTs.isBlank() || ts <= it.endTs) }.maxByOrNull { it.startTs }
        fun tag(s: Shift?) = s?.userName ?: ""
        db.shifts.filter { it.startTs.take(10) == day }.forEach { out += DrawerMove(it.startTs, "فتح درج", "بداية شيفت", it.openFloat, it.userName, it.userName) }
        db.invoices.filter { it.status == "sale" && dayKey(it.workDay, it.ts.take(10)) == day }.forEach { inv ->
            val c = inv.viaMethod(Pay.CASH)
            if (c > 0.004) out += DrawerMove(inv.ts, "بيع", "فاتورة ${ltr("#${inv.id}")}", c, inv.sellerName, tag(shiftOf(inv.ts)))
        }
        db.collections.filter { dayKey(it.workDay, it.ts.take(10)) == day && it.method == Pay.CASH && it.amount > 0.004 }.forEach { c ->
            out += DrawerMove(c.ts, "تحصيل", "من ${c.customerName}", c.amount, c.by, tag(shiftOf(c.ts)))
        }
        db.returns.filter { dayKey(it.workDay, it.ts.take(10)) == day && it.refundMethod == Pay.CASH && it.refund > 0.004 }.forEach { r ->
            out += DrawerMove(r.ts, "مرتجع", "فاتورة ${ltr("#${r.invoiceId}")}", -r.refund, r.byName, tag(shiftOf(r.ts)))
        }
        // القيد العكسي مش حركة درج: بتبان كإيداع باسم المدير تحت
        db.expenses.filter { dayKey(it.workDay, it.ts.take(10)) == day && it.paidFrom == Pay.CASH && it.reversalOf == 0L }.forEach { e ->
            out += DrawerMove(e.ts, "مصروف", (if (e.type.isNotBlank()) e.type else "مصروف") + (if (e.note.isNotBlank()) " · ${e.note}" else ""), -e.amount, e.by, tag(shiftOf(e.ts)))
        }
        db.cashTakes.filter { dayKey(it.workDay, it.ts.take(10)) == day }.forEach { t ->
            out += DrawerMove(t.ts, "سحب إيراد", if (t.note.isNotBlank()) t.note else "سحب من الدرج", -t.amount, t.byName, tag(shiftOf(t.ts)))
        }
        db.drawerDeposits.filter { dayKey(it.workDay, it.ts.take(10)) == day }.forEach { dp ->
            out += DrawerMove(dp.ts, "إيداع", if (dp.note.isNotBlank()) dp.note else "إيداع في الدرج", dp.amount, dp.byName, tag(shiftOf(dp.ts)))
        }
        db.changeCarries.filter { it.kind == "pending" && it.settled && it.settledTs.take(10) == day }.forEach { c ->
            out += DrawerMove(c.settledTs, "تسليم فكة معلّقة", "فاتورة ${ltr("#${c.invoiceId}")}", -c.amount, c.settledByName, tag(shiftOf(c.settledTs)))
        }
        return out.sortedBy { it.ts }
    }
    fun closeShift(u: User, counted: Double, closer: User? = null, note: String = "", approver: User? = null): Shift? {
        val sh = openShiftOf(u) ?: return null
        // فرق في الدرج من غير سبب مكتوب = مرفوض (قاعدة أمر): الفرق يتسجل بسبب مش يتخفى
        if (shiftCloseProblem(u, counted, note, approver) != null) return null
        val f = shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        val done = sh.copy(endTs = f.endTs, counted = counted, expected = f.expected, variance = counted - f.expected, closed = true,
            cashSales = f.cashSales, cashRefunds = f.cashRefunds, collected = f.collected, drawerExp = f.drawerExp, byMethod = f.byMethod, salesCount = f.salesCount, deliveryLoss = f.deliveryLoss,
            closedBy = if (closer != null && closer.id != u.id) closer.name else "", note = note.trim(), cashTakes = f.cashTakes)
        // القفلة مش ناجحة غير لما الكتابة تحصل فعلًا: لو الترخيص قراءة فقط أو الحفظ فشل،
        // مفيش «اتقفل الشيفت» — الشاشة تفضل مفتوحة والوردية تفضل مفتوحة زي ما هي.
        val ok = mutate(commitBeforeDisplay = true) { d -> d.copy(shifts = d.shifts.map { if (it.id == sh.id) done else it }) }
        if (!ok) return null
        // فرق فوق الحد: القفلة عدّت بموافقة شخص تاني — بتتسجل في سجل الاستثناءات باسم اللي وافق
        val vDiff = Math.round((counted - f.expected) * 100.0) / 100.0
        if (shiftDiffNeedsApproval(vDiff)) logException("shift_diff", u.name, approver?.name ?: "",
            f.expected, counted, note.trim(), "وردية #${sh.id}")
        // قاعدة أمر: قفل الوردية مايقفلش الحضور — الانصراف بس عند تسجيل الخروج أو إغلاق البرنامج
        return done
    }
    /**
     * قاعدة أمر: قفلة وردية عليها فرق مايعتمدش من غير سبب مكتوب.
     * بيرجع رسالة المشكلة أو null لو القفلة مسموحة.
     */
    fun shiftCloseProblem(u: User, counted: Double, note: String, approver: User? = null): String? {
        val sh = openShiftOf(u) ?: return null
        val f = shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        val v = Math.round((counted - f.expected) * 100.0) / 100.0
        if (Math.abs(v) <= 0.004) return null
        // سبب الفرق اختياري (قرار أمر ١٨/١٢): الفرق مايمنعش القفلة، والملاحظة تفضل لو حب يكتبها.
        // اللي بيفضل إلزامي: موافقة شخص تاني على الفرق اللي فوق الحد.
        // حد الفرق: فوقه القفلة محتاجة موافقة شخص تاني بكوده، والموافقة بتتسجل في سجل الاستثناءات
        if (shiftDiffNeedsApproval(v)) {
            if (approver == null && !u.maySeeManagerFigures) return "قفل الشيفت محتاج موافقة شخص تاني بكوده"
            if (approver == null) return "الفرق " + money(Math.abs(v)) + " ج.م فوق حد " + money(db.settings.shiftDiffLimit) + " ج.م — محتاج موافقة شخص تاني بكوده"
            if (approver.id == u.id) return "مينفعش توافق على فرق ورديتك بنفسك — لازم شخص تاني"
            if (approvers(u.id).none { it.id == approver.id }) return "الكود ده مش لشخص معاه تيك «الموافقة على استثناء شخص تاني»"
        }
        return null
    }

    /** الفرق في الدرج محتاج موافقة شخص تاني؟ (بتحسب الفرق الحالي من العدّ اللي اتكتب) */
    fun shiftCloseNeedsApproval(u: User, counted: Double): Boolean {
        val sh = openShiftOf(u) ?: return false
        val f = shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        return shiftDiffNeedsApproval(Math.round((counted - f.expected) * 100.0) / 100.0)
    }

    /** حد الفرق في الدرج: صفر = مفيش حد (السلوك القديم بالظبط) */
    fun shiftDiffNeedsApproval(diff: Double): Boolean =
        db.settings.shiftDiffLimit > 0.004 && Math.abs(diff) > db.settings.shiftDiffLimit + 0.004

    fun setShiftDiffLimit(v: Double): Boolean = mutate { d ->
        d.copy(settings = d.settings.copy(shiftDiffLimit = Math.round(v.coerceAtLeast(0.0) * 100.0) / 100.0))
    }
    fun canReceive(u: User?): Boolean = u == null || u.role == "manager" || u.canReceive
    fun canSupReturn(u: User?): Boolean = u == null || u.role == "manager" || u.canSupReturn
    private fun isEmp(u: User?) = u != null && u.role != "manager"
    fun receiveGoods(lines0: List<GoodsLine>, place: String, supplier: String, payMethod: String, by: User?, supplierId: String = "", creditUse0: Double = 0.0, exchangeId: Long = 0L, paidNow0: Double = -1.0, cafe: Boolean = false): String? {
        beginWrite()?.let { return it }
        if (!canReceive(by)) return "مفيش صلاحية لاستلام البضاعة — كلم المدير يستلم بدالك"
        val lines = if (isEmp(by)) lines0.map { l -> l.copy(cost = (db.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0) * l.unit) } else lines0
        val creditUse = if (isEmp(by)) 0.0 else creditUse0
        val real = lines.filter { it.units > 0 }
        // صلاحية الدفعة: لو مكتوبة لازم تكون تاريخ صح (وبتتحفظ على الطبقة عشان FEFO)
        val perishable = pos.data.BizSchema.perishableOf(db.settings)
        real.forEach { l ->
            val it0 = db.items.firstOrNull { it.id == l.itemId }
            val nm = it0?.name ?: "صنف"
            dateProblem(l.expiry, allowFuture = true, what = "صلاحية «$nm»")?.let { return it }
            // الأقسام اللي بتفسد: التاريخ إجباري على الاستلام الجديد بس (الملف ٠٤ §٢.١).
            // قسم مش في القايمة، أو صنف من غير قسم = اختياري ومفيش رفض.
            val grp = it0?.group ?: ""
            if (expiryOn() && l.expiry.isBlank() && grp.isNotBlank() && grp in perishable) {
                return "قسم «$grp» بيطلب تاريخ صلاحية — بند «$nm» من غير تاريخ"
            }
        }
        if (real.isEmpty()) return "ضيف صنف وكمية"
        val total = real.sumOf { it.total }
        val cu = if (supplierId.isBlank()) 0.0 else minOf(creditUse, creditOf(supplierId), total).coerceAtLeast(0.0)
        val payNow = total - cu
        val paidNow = if (paidNow0 < 0) payNow else (Math.round(paidNow0 * 100.0) / 100.0).coerceIn(0.0, payNow)
        if (payNow - paidNow > 0.004 && supplierId.isBlank()) return "الدفع الجزئي محتاج مورد معروف عشان يتسجل آجل عليه"
        if (Pay.isCash(payMethod) && paidNow > 0.004) cashOutBlocked(paidNow, "المدفوع للمورد", "قلّل المدفوع، أو اختار «اتدفع من بره الدرج»، أو سجّله آجل.", needShift = false)?.let { return it }
        val names = real.joinToString("، ") { l -> db.items.firstOrNull { it.id == l.itemId }?.name ?: "" }
        val rest0 = payNow - paidNow
        val desc = real.map { l -> (db.items.firstOrNull { it.id == l.itemId }?.name ?: "") + " × " + fmtQ(l.units, l.scale) + (if (l.unit > 1) " علبة" else "") + (if (l.cost > 0) " (${money(l.cost)})" else "") } +
            (if (cu > 0) listOf("خصم من رصيد المورد ${money(cu)}") else emptyList()) +
            (if (rest0 > 0.004) listOf("آجل للمورد ${money(rest0)}") else emptyList())
        val payNowF = paidNow
        // عملية واحدة ذرّية: المخزون + سجل المشتريات + رصيد المورد + التبديل + المصروف يتسجلوا مع بعض أو لأ
        mutate { d ->
            val pid = (d.purchases.maxOfOrNull { it.id } ?: 0L) + 1
            // كل سطر بيتوزع: whUnits للمخزن والباقي للمحل (سطر من غير whUnits بيروح كله للمكان الافتراضي place)
            val addShop = HashMap<String, Int>(); val addWh = HashMap<String, Int>()
            real.forEach { l ->
                val pcs = l.units * l.unit
                val wh = if (l.whUnits <= 0 && place == "wh") pcs else (l.whUnits * l.unit).coerceIn(0, pcs)
                addWh[l.itemId] = (addWh[l.itemId] ?: 0) + wh
                addShop[l.itemId] = (addShop[l.itemId] ?: 0) + (pcs - wh)
            }
            val effPlace = if (addShop.values.sum() == 0) "wh" else if (addWh.values.sum() == 0) "shop" else "split"
            // طبقة تكلفة لكل سطر وصل (واتنين لو اتقسم محل/مخزن): التكلفة الفعلية للوحدة الصغرى، أو سعر الشراء الحالي لو السطر من غير تكلفة
            var layers = d.layers; var nextL = d.nextLayer
            real.forEach { l ->
                val pcs = l.units * l.unit
                val wh = if (l.whUnits <= 0 && place == "wh") pcs else (l.whUnits * l.unit).coerceIn(0, pcs)
                val perUnit = if (l.cost > 0) Math.round(l.cost / l.unit * 1000000.0) / 1000000.0 else (d.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0)
                val exp0 = l.expiry.trim()
                if (pcs - wh > 0) { layers = layers + CostLayer(nextL, l.itemId, nowStamp(), pcs - wh, pcs - wh, perUnit, "shop", exp0); nextL++ }
                if (wh > 0) { layers = layers + CostLayer(nextL, l.itemId, nowStamp(), wh, wh, perUnit, "wh", exp0); nextL++ }
            }
            val newBuy = if (isEmp(by)) emptyMap() else real.filter { it.cost > 0 }.associate { it.itemId to it.cost / it.unit }
            val newItems = d.items.map { i ->
                val ns = addShop[i.id] ?: 0; val nw = addWh[i.id] ?: 0
                if (ns == 0 && nw == 0) return@map i
                val w = i.copy(qty = i.qty + ns, wqty = i.wqty + nw)
                newBuy[i.id]?.let { w.copy(buyPrice = Math.round(it * 1000000.0) / 1000000.0, buyDate = today()) } ?: w
            }
            val purchase = Purchase(pid, nowStamp(), today(), effPlace, supplier.trim(), desc, total, if (payNowF > 0) payMethod else "", by?.name ?: "", supplierId = supplierId, paidNow = paidNow, cafe = cafe)
            val credits = if (cu > 0) d.supCredits + SupCredit((d.supCredits.maxOfOrNull { it.id } ?: 0L) + 1, today(), supplierId, -cu, "خصم من مشتريات ${ltr("#$pid")}") else d.supCredits
            val returns2 = if (exchangeId > 0) d.supplierReturns.map { if (it.id == exchangeId && it.status == "open") it.copy(status = "done") else it } else d.supplierReturns
            val expense = if (payNowF > 0) listOf(Expense(d.nextExpense, today(), "مشتريات بضاعة", payNowF, names, by?.name ?: "", payMethod, supplier.trim(), by?.id ?: "", nowStamp(), pid, workDay())) else emptyList()
            d.copy(items = newItems, purchases = d.purchases + purchase, supCredits = credits, supplierReturns = returns2,
                layers = layers, nextLayer = nextL,
                expenses = d.expenses + expense, nextExpense = d.nextExpense + expense.size)
        }
        return writeFailed()
    }

    /** نقل من المخزن للمحل */
    /** نقل من المخزن للمحل: طبقات التكلفة بتنتقل مع البضاعة بنفس تاريخها وسعرها */
    fun transfer(itemId: String, n: Int, by: User?, unit: Int = 1): Boolean {
        var ok = false
        mutate { d ->
            val it0 = d.items.firstOrNull { it.id == itemId } ?: return@mutate d
            if (n <= 0 || n > it0.wqty) return@mutate d
            ok = true
            val (ls, nextL) = fifoMove(d.layers, d.nextLayer, itemId, n, it0.buyPrice)
            d.copy(items = d.items.map { if (it.id == itemId) it.copy(qty = it.qty + n, wqty = it.wqty - n) else it },
                layers = ls, nextLayer = nextL,
                transfers = d.transfers + StockTransfer(d.transfers.size.toLong() + 1, nowStamp(), it0.id, it0.name, n, by?.name ?: "", unit, if (unit > 1) n / unit else n))
        }
        return ok
    }
    fun startCount(by: User?, group: String?, place: String = "shop"): StockCount {
        val sc = StockCount(db.nextCount, nowStamp(), by?.name ?: "", group ?: "", group == null, place, startQty = db.items.associate { it.id to qtyAt(it, place) })
        mutate { d -> d.copy(stocktake = sc, nextCount = d.nextCount + 1) }
        return sc
    }
    fun countScope(sc: StockCount): List<Item> = liveItems.filter { sc.all || it.group == sc.group }
    /** تسجيل العدّ الفعلي لصنف. null يمسح العدّ. بنحفظ اللي كان في النظام وقت العد عشان البيع بعد كده ما يبوّظش الفرق */
    fun setCount(itemId: String, counted: Int?) = mutate { d ->
        val sc = d.stocktake ?: return@mutate d
        val it0 = d.items.firstOrNull { it.id == itemId } ?: return@mutate d
        val e = if (counted == null) sc.entries - itemId else sc.entries + (itemId to CountEntry(counted, qtyAt(it0, sc.place)))
        d.copy(stocktake = sc.copy(entries = e))
    }
    /** هالك: بينقص من المحل، بمتوسط تكلفة الطبقات الفعلي */
    fun recordWaste(item: Item, qty: Int, reason: String, by: User?, place: String = "shop"): String? {
        beginWrite()?.let { return it }
        if (qty <= 0) return "اكتب الكمية"
        if (qty > qtyAt(item, place)) return "الكمية أكبر من اللي في المخزون (${item.stockText(qtyAt(item, place))})"
        mutate { d ->
            val (ls, avg) = fifoTake(d.layers, item.id, place, qty, item.buyPrice)
            val cost = Math.round(avg * qty / item.scale * 100.0) / 100.0
            d.copy(items = d.items.map { if (it.id == item.id) withQty(it, place, qtyAt(it, place) - qty) else it },
                layers = ls,
                wastes = d.wastes + Waste(d.wastes.size.toLong() + 1, nowStamp(), today(), item.id, item.name, qty, item.scale, item.unitWord, reason, cost, by?.name ?: ""))
        }
        return writeFailed()
    }
    /**
     * تحويل من المخزون للتصنيع: كمية من رصيد صنف بتخرج «رايحة للتصنيع».
     * بتنقص من المخزون بطبقات FIFO زي أي خصم، وبتتسجل بتحويل تصنيع بقيمتها.
     * **مش بيعة ومش مصروف**: مابتظهرش في المبيعات ولا في المصروفات ولا في تقرير الأرباح
     * (تكلفتها محسوبة في المخزون أصلاً)، وبتحسب كمدخل في حساب التصنيع بس.
     * صنف «معمول في المحل» مالوش رصيد أصلاً، فبيترفض.
     */
    fun transferToManufacturing(itemId: String, qty: Int, by: User?, note: String = ""): String? {
        beginWrite()?.let { return it }
        // التحويل للتصنيع للسوبر ماركت بس: هو النشاط اللي بيبيع الخامة نفسها بالتجزئة كمان.
        // البلايستيشن/الكافيه/المطعم بيجيبوا مشتريات من بره، ومفيش عندهم تحويلات (قرار أمر ١٧/١٢).
        if (BusinessTypes.effective(db.settings) != "super") return "السحب للتصنيع للسوبر ماركت بس"
        if (by == null || !by.allows("manu.pull")) return "السحب من المخزون للتصنيع محتاج صلاحية — المدير يفعّلها من الصلاحيات"
        val item = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        if (item.noStock) return "«${item.name}» معمول في المحل ومش ليه رصيد — التحويل بيكون من صنف في المخزون"
        if (qty <= 0) return "اكتب الكمية"
        if (qty > qtyAt(item, "shop")) return "الكمية أكبر من اللي في المحل (${item.stockText(qtyAt(item, "shop"))})"
        mutate { d ->
            val (ls, avg) = fifoTake(d.layers, item.id, "shop", qty, item.buyPrice)
            val cost = Math.round(avg * qty / item.scale * 100.0) / 100.0
            d.copy(items = d.items.map { if (it.id == item.id) withQty(it, "shop", qtyAt(it, "shop") - qty) else it },
                layers = ls,
                manuTransfers = d.manuTransfers + ManuTransfer(
                    id = d.manuTransfers.size.toLong() + 1, ts = nowStamp(), date = today(),
                    itemId = item.id, itemName = item.name, qty = qty, scale = item.scale,
                    unitWord = item.unitWord, cost = cost, byName = by?.name ?: "", note = note.trim(), workDay = workDay()))
        }
        return writeFailed()
    }

    /** المتبقي من سحب تصنيع بعد كل الإرجاعات اللي اتعملت عليه */
    fun manuRemaining(t: ManuTransfer): Int = t.qty - db.manuReturns.filter { it.transferId == t.id }.sumOf { it.qty }

    /**
     * إرجاع من التصنيع للمخزون: بياخد سحب تصنيع موجود بالذات، والكمية بحد أقصى المتبقي منه.
     * بيرجّع الرصيد للمحل بنفس تكلفة السحب، وبيسجل صف عكس مرتبط بالسحب (السحب الأصلي مايتمسحش).
     * تكلفة التصنيع في الحساب بتقل بمقدار اللي رجع (Reports.cafeAccount).
     */
    fun returnFromManufacturing(transferId: Long, qty: Int, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        if (BusinessTypes.effective(db.settings) != "super") return "الإرجاع من التصنيع للسوبر ماركت بس"
        if (by == null || !by.allows("manu.pull")) return "الإرجاع من التصنيع محتاج صلاحية السحب من المخزون للتصنيع — المدير يفعّلها من الصلاحيات"
        val t = db.manuTransfers.firstOrNull { it.id == transferId } ?: return "السحب مش موجود"
        if (qty <= 0) return "اكتب الكمية"
        val rem = manuRemaining(t)
        if (rem <= 0) return "السحب ده رجع كله قبل كده — مفيش متبقي"
        if (qty > rem) return "الكمية أكبر من المتبقي من السحب (${rem})"
        if (reason.isBlank()) return "اكتب سبب الإرجاع"
        val item = db.items.firstOrNull { it.id == t.itemId } ?: return "الصنف مش موجود"
        val unitCost = if (t.qty > 0) t.cost / t.qty else 0.0
        val cost = Math.round(unitCost * qty * 100.0) / 100.0
        mutate { d ->
            val cur = qtyAt(item, "shop")
            val nq = cur + qty
            val rc = fifoReconcile(d.layers, d.nextLayer, item.id, "shop", cur, nq, item.buyPrice)
            d.copy(
                items = d.items.map { if (it.id == item.id) withQty(it, "shop", nq) else it },
                layers = rc.first, nextLayer = rc.second,
                manuReturns = d.manuReturns + ManuReturn(
                    id = d.manuReturns.size.toLong() + 1, ts = nowStamp(), date = today(), transferId = t.id,
                    itemId = item.id, itemName = item.name, qty = qty, scale = item.scale, unitWord = item.unitWord,
                    cost = cost, byId = by?.id ?: "", byName = by?.name ?: "", reason = reason.trim(), workDay = workDay())
            )
        }
        return writeFailed()
    }

    /** الأصناف اللي بتتباع بالمتر */
    fun meterItems(): List<Item> = liveItems.filter { it.unitType == "m" }.sortedBy { it.name }
    /**
     * هامش كل مجموعة (ماركة) في فترة: (المجموعة، المبيعات، التكلفة).
     * التكلفة محسوبة بسعر الشراء الحالي للصنف، مش بتكلفة الطبقات وقت البيع.
     */
    fun brandMargin(fromIso: String, toIso: String): List<Triple<String, Double, Double>> {
        val acc = mutableMapOf<String, Pair<Double, Double>>()
        db.invoices.filter { it.status == "sale" && it.ts >= fromIso && it.ts <= toIso }.forEach { inv ->
            inv.lines.forEach { l ->
                val it0 = db.items.firstOrNull { it.id == l.itemId }
                val g = it0?.group?.ifBlank { "من غير مجموعة" } ?: "من غير مجموعة"
                val cost = (it0?.buyPrice ?: 0.0) * l.qty / l.scale.coerceAtLeast(1)
                val cur = acc[g] ?: (0.0 to 0.0)
                acc[g] = (cur.first + l.total) to (cur.second + cost)
            }
        }
        return acc.map { (g, v) -> Triple(g, Math.round(v.first * 100.0) / 100.0, Math.round(v.second * 100.0) / 100.0) }
            .sortedByDescending { it.second }
    }

    /** فاقد اللفات: هالك متسجل بسبب «فاقد لفة» في فترة */
    fun rollLosses(fromIso: String, toIso: String): List<Waste> =
        db.wastes.filter { it.reason.contains("لفة") && it.ts >= fromIso && it.ts <= toIso }

    /** شكل قراية واحدة من ملصق الميزان */
    data class ScaleRead(val prefix: String, val codeLen: Int, val valLen: Int, val item: Item, val milli: Int)
    /** نتيجة قراية ملصق حقيقي في الإعدادات: الشكل اللي الملصق بيتبعه + اللي اتقرا منه */
    data class ScaleGuess(val prefix: String, val codeLen: Int, val valLen: Int, val item: Item, val milli: Int)

    /** كود الصنف للمقارنة: الأصفار اللي على الشمال مش بتفرق («01234» = «1234») */
    private fun normCode(s: String): String = s.trim().trimStart('0').ifBlank { "0" }

    /** الصنف الموزون اللي كوده مطابق لكود الملصق */
    private fun scaleItem(code: String): Item? {
        if (code.isBlank() || code.all { it == '0' }) return null
        val n = normCode(code)
        return liveItems.firstOrNull { it.loose && it.barcode.isNotBlank() && normCode(it.barcode) == n }
    }

    /** قيمة الملصق (جرام أو قرش) → كمية بوحدة الصنف (مللي) */
    private fun scaleValueMilli(item: Item, v: Int): Int? {
        if (v <= 0) return null
        val milli = if (db.settings.scaleMode == "price")
            (if (item.salePrice > 0) Math.round(v / 100.0 / item.salePrice * item.scale).toInt() else 0)
        else v * item.scale / 1000
        return if (milli > 0) milli else null
    }

    /**
     * مفيش تخمين: الملصق إما يطابق التقسيم المضبوط بالحرف (مع رقم تحقق واحد اختياري في الآخر)،
     * أو يترفض. مفيش «أقرب قراية» ولا أرقام بتتقال على الأرض — أي رقمين زيادة أو أكتر = ملصق مرفوض،
     * وأي قرايتين مختلفتين تحت تقسيمين مسموحين = ملصق مرفوض (عمره ما يدّي صنف غلط).
     *
     * الأشكال المسموحة: الشكل المحفوظ في الإعدادات، وبعده بادئة رقمين (20-29) لو الملصق 13 رقم.
     */
    private fun scaleReads(q: String): List<ScaleRead> {
        if (q.length < 6 || !q.all { it.isDigit() }) return emptyList()
        val s = db.settings
        val layouts = LinkedHashSet<Triple<String, Int, Int>>()
        if (s.scalePrefix.isNotBlank()) layouts.add(Triple(s.scalePrefix, s.scaleCodeLen, s.scaleValLen))
        // بادئة رقمين (20-29): شكل بديل بس لما الملصق 13 رقم — نفس الطول القديم، ومابيخلطش مع الشكل المحفوظ
        if (q.length == 13 && q.startsWith("2")) {
            val vl = s.scaleValLen.coerceIn(1, 8)
            val cl = q.length - 2 - vl - 1   // بادئة رقمين + كود + قيمة + رقم تحقق واحد في الآخر
            if (cl in 1..8) layouts.add(Triple(q.substring(0, 2), cl, vl))
        }
        val out = ArrayList<ScaleRead>()
        for ((p, cl, vl) in layouts) {
            // التقسيم لازم يستهلك أرقام الملصق كلها: أي رقم مش داخل في الشكل = ملصق مرفوض
            // التقسيم لازم يغطي الملصق: مسموح صفر أو رقم واحد زيادة بس (رقم التحقق في آخر الملصق)،
            // أي رقمين أو أكتر مش داخلين في الشكل = ملصق مرفوض (كان بيقرا ملصقين مختلفين بنفس الوزن)
            if (!q.startsWith(p) || cl < 1 || vl < 1) continue
            val slack = q.length - (p.length + cl + vl)
            if (slack < 0 || slack > 1) continue
            val code = q.substring(p.length, p.length + cl)
            val v = q.substring(p.length + cl, p.length + cl + vl).toIntOrNull() ?: continue
            val item = scaleItem(code) ?: continue
            val milli = scaleValueMilli(item, v) ?: continue
            out += ScaleRead(p, cl, vl, item, milli)
        }
        return out
    }

    /** ملصق ميزان؟ (أرقام كلها وبطول ملصق الميزان) — عشان الملصق المرفوض مايروحش للإضافة السريعة كأنه باركود صنف */
    fun looksLikeScaleLabel(raw: String): Boolean {
        val q = raw.trim()
        if (!db.settings.looseItems) return false
        if (q.length < 8 || !q.all { it.isDigit() }) return false
        return q.length == 13 || q.startsWith(db.settings.scalePrefix)
    }

    /** باركود الميزان: بادئة + كود الصنف + قيمة (وزن بالجرام أو سعر بالقرش) حسب إعدادات الشكل.
     *  لو شكلين طلعوا صنفين مختلفين، بنرفض الملصق، عمره ما يدّي صنف غلط. */
    fun parseScale(raw: String): Pair<Item, Int>? {
        if (!db.settings.looseItems) return null
        val q = raw.trim()
        val reads = scaleReads(q)
        if (reads.map { it.item.id to it.milli }.distinct().size != 1) return null
        val r = reads.first()
        return r.item to r.milli
    }

    /** بياخد ملصق حقيقي من ميزان المحل ويستنتج شكله (البادئة وأرقام الكود والقيمة) من الأصناف المسجلة */
    fun scaleLabelGuess(raw: String): ScaleGuess? {
        val q = raw.trim()
        if (q.length != 13 || !q.all { it.isDigit() }) return null
        val found = ArrayList<ScaleGuess>()
        for (pl in 1..3) for (vl in 4..6) {
            val cl = 13 - 1 - pl - vl
            if (cl < 1 || cl > 8) continue
            val code = q.substring(pl, pl + cl)
            val v = q.substring(pl + cl, pl + cl + vl).toIntOrNull() ?: continue
            val item = scaleItem(code) ?: continue
            val milli = scaleValueMilli(item, v) ?: continue
            found += ScaleGuess(q.substring(0, pl), cl, vl, item, milli)
        }
        if (found.map { it.item.id to it.milli }.distinct().size != 1) return null
        // الترتيب: الشكل المحفوظ، وبعده بادئة رقمين (20-29) لأنها العُرف، وبعده أقصر بادئة
        return found.firstOrNull { it.prefix == db.settings.scalePrefix }
            ?: found.firstOrNull { it.prefix.length == 2 && it.prefix.startsWith("2") }
            ?: found.minByOrNull { it.prefix.length }
    }
    fun cancelCount() = mutate { d -> d.copy(stocktake = null) }

    // ---------- طلبات أصناف جديدة من الموبايل ----------
    var newItemsDirty = false
    /** استيراد طلب صنف جديد من درايف (لو الـ uuid مش موجود عندنا) */
    fun importNewItemDraft(x: NewItemDraft) {
        if (db.newItemDrafts.any { it.uuid == x.uuid }) return
        if (x.status != "pending") { mutate { d -> d.copy(newItemDrafts = d.newItemDrafts + x) }; return }
        mutate { d -> d.copy(newItemDrafts = d.newItemDrafts + x) }
        autoCreateFromDraft(x)
    }
    /** صنف جاي من الموبايل بيتعمل فورًا: بالاسم والباركود، وبالسعر والكمية والمكان والوحدة لو الموبايل بعتهم.
     *  الكمية بتتخزن بالوحدة الأساسية زي باقي البرنامج (كيلو/لتر = جرام/مل ×1000، متر = سم ×100) والوحدة بتتحط على الصنف.
     *  أي حقل ناقص أو صفر = نفس السلوك القديم بالحرف (سعر 0 + «محتاج إكمال»)، والطلب من غير وحدة = قطعة × 1.
     *  لو الباركود موجود عندنا بنربط بالصنف الموجود من غير تكرار ومن غير ما نلمس رصيده. */
    private fun autoCreateFromDraft(x: NewItemDraft) {
        val bc = x.barcode.trim()
        val existing = if (bc.isNotEmpty()) db.items.firstOrNull { !it.archived && (it.barcode == bc || it.packBarcode == bc) } else null
        val sell = if (x.sellPrice > 0) x.sellPrice else 0.0
        val buy = if (x.buyPrice > 0) x.buyPrice else 0.0
        val qty = if (x.qty > 0) Math.round(x.qty).toInt() else 0
        val inWarehouse = x.place.trim().lowercase() == "warehouse" || x.place.trim() == "مخزن"
        // وحدة الكمية اللي الموبايل سجل بيها — الكمية نفسها بالوحدة الأساسية، فالوحدة بس هي اللي بتتحط على الصنف
        val unit = unitTypeFromPhone(x.unitWord)
        val id = existing?.id ?: runCatching {
            addItem(x.name.ifBlank { "(صنف جديد)" }, "أخرى", sell, buy, today(), if (inWarehouse) 0 else qty, 2, bc)
        }.getOrNull()?.let { n ->
            // «محتاج إكمال» بتفضل شغالة لو سعر البيع لسه صفر (زي الأول) — بس أول ما الموبايل يبعت سعر بتبقى صنف كامل
            val withUnit = if (unit == "piece") n else n.copy(unitType = unit)
            val why = upsertItem(withUnit.copy(needsCompletion = sell <= 0, wqty = if (inWarehouse) qty else n.wqty))
            if (why != null && unit != "piece") {
                // الوحدة مرفوضة من مخطط نشاط المحل (نفس الباب اللي بيقفله upsertItem):
                // مانحطش الكمية «قطع» وهي مش قطع — الصنف بيتعمل من غير رصيد ومحتاج إكمال، والكمية والوحدة محفوظين في الطلب
                upsertItem(n.copy(needsCompletion = true, qty = 0, wqty = 0))
            }
            n.id
        } ?: return
        mutate { d -> d.copy(newItemDrafts = d.newItemDrafts.map { if (it.uuid == x.uuid && it.status == "pending") it.copy(status = "approved", decidedAt = nowStamp(), decidedBy = "تلقائي", createdItemId = id) else it }) }
        newItemsDirty = true
    }
    /** أي طلبات لسه pending (من إصدارات قديمة) بتتحول لأصناف دلوقتي */
    fun convertPendingDrafts() { db.newItemDrafts.filter { it.status == "pending" }.forEach { autoCreateFromDraft(it) } }
    /** اعتماد (بعد إنشاء الصنف) أو تجاهل. بيتكتب على درايف في المزامنة الجاية عشان الموبايل يعرف */
    fun markNewItemDraft(uuid: String, status: String, by: User?, createdItemId: String = "") {
        mutate { d -> d.copy(newItemDrafts = d.newItemDrafts.map { if (it.uuid == uuid && it.status == "pending") it.copy(status = status, decidedAt = nowStamp(), decidedBy = by?.name ?: "", createdItemId = createdItemId) else it }) }
        newItemsDirty = true
    }

    // ---------- جرد جاي من الموبايل ----------
    var countsDirty = false
    /** استيراد جرد جديد من درايف (لو الـ uuid مش موجود عندنا) */
    fun importMobileCount(c: MobileCount) = mutate { d ->
        if (d.mobileCounts.any { it.uuid == c.uuid }) d else d.copy(mobileCounts = d.mobileCounts + c)
    }
    /** مطابقة سطر جرد موبايل بصنف عندنا: بالمعرّف، ثم الباركود (قطعة أو علبة)، ثم الاسم — والاسم لو طابق أكتر من صنف بنعتبره غير متطابق */
    fun matchCountLine(l: MobileCountLine): Item? =
        liveItems.firstOrNull { it.id == l.itemId && l.itemId.isNotBlank() }
            ?: liveItems.firstOrNull { l.barcode.isNotBlank() && (it.barcode == l.barcode || it.packBarcode == l.barcode) }
            ?: liveItems.filter { l.name.isNotBlank() && it.name.trim() == l.name.trim() }.let { if (it.size == 1) it.first() else null }

    /** هل الصنف اتحرك (بيع/هالك/نقل/استلام/مرتجع/تعديل جرد) بعد وقت معين؟ بيستخدم لتحذير جرد الموبايل */
    fun movedAfter(itemId: String, ts: String): Boolean {
        if (ts.isBlank()) return false
        val t0 = normTs(ts)
        val d = db
        fun after(t: String) = normTs(t) > t0
        if (d.invoices.any { it.status == "sale" && after(it.ts) && it.lines.any { l -> l.itemId == itemId } }) return true
        if (d.wastes.any { after(it.ts) && it.itemId == itemId }) return true
        if (d.transfers.any { after(it.ts) && it.itemId == itemId }) return true
        if (d.adjustments.any { after(it.ts) && it.itemId == itemId }) return true
        if (d.layers.any { it.itemId == itemId && after(it.ts) }) return true
        val name = d.items.firstOrNull { it.id == itemId }?.name ?: return false
        if (d.purchases.any { after(it.ts) && it.lines.any { s -> s.contains(name) } }) return true
        return false
    }

    /** حركة صنف بعد وقت معين بالقطع: [اتباع، اتستلم، اتنقل، هالك] — لعرضها في مراجعة جرد الموبايل */
    fun movesSince(itemId: String, ts: String): IntArray {
        if (ts.isBlank()) return intArrayOf(0, 0, 0, 0)
        val t0 = normTs(ts); val d = db
        fun after(t: String) = normTs(t) > t0
        val sold = d.invoices.filter { it.status == "sale" && after(it.ts) }.sumOf { inv -> inv.lines.filter { it.itemId == itemId }.sumOf { it.pieces } }
        val recv = d.layers.filter { it.itemId == itemId && after(it.ts) }.sumOf { it.qtyInit }
        val wast = d.wastes.filter { it.itemId == itemId && after(it.ts) }.sumOf { it.qty }
        val mov = d.transfers.filter { it.itemId == itemId && after(it.ts) }.sumOf { Math.abs(it.qty) }
        return intArrayOf(sold, recv, mov, wast)
    }

    /** صافي حركة صنف في مكان (محل/مخزن) بعد وقت معين: استلام + مرتجع عميل للمحل + نقل داخل − بيع − هالك − نقل خارج ± تعديلات جرد */
    fun netMovesSince(itemId: String, place: String, ts: String): Int {
        if (ts.isBlank()) return 0
        val t0 = normTs(ts).take(19); val d = db
        fun after(t: String) = normTs(t).take(19) > t0
        val sold = if (place == "shop") d.invoices.filter { it.status == "sale" && after(it.ts) }.sumOf { inv -> inv.lines.filter { it.itemId == itemId }.sumOf { it.pieces } } else 0
        val rets = if (place == "shop") d.returns.filter { after(it.ts) }.sumOf { r -> r.lines.filter { it.itemId == itemId }.sumOf { it.pieces } } else 0
        val recv = d.layers.filter { it.itemId == itemId && it.place == place && after(it.ts) }.sumOf { it.qtyInit }
        val wast = if (place == "shop") d.wastes.filter { it.itemId == itemId && after(it.ts) }.sumOf { it.qty } else 0
        val tin = d.transfers.filter { it.itemId == itemId && it.to == place && after(it.ts) }.sumOf { Math.abs(it.qty) }
        val tout = d.transfers.filter { it.itemId == itemId && it.from == place && after(it.ts) }.sumOf { Math.abs(it.qty) }
        val adj = d.adjustments.filter { it.itemId == itemId && it.place == place && after(it.ts) }.sumOf { it.newQty - it.oldQty }
        return recv + rets + tin - sold - wast - tout + adj
    }

    /** العدّ بالوحدة الأساسية للصنف (جرام/مللي للموزون) */
    fun countedInt(item: Item, l: MobileCountLine): Int = Math.round(l.countedQty).toInt()

    /**
     * تطبيق جرد موبايل: بيخلي رصيد كل صنف متضمن = عدّه الفعلي (الفروقات اتراجعت قدام المدير).
     * apply: lineId → الكمية النهائية بالوحدة الأساسية؛ اللي مش فيها مش بيتغير. بتتنفذ مرة واحدة بس (idempotent).
     */
    fun applyMobileCount(uuid: String, by: User?, apply: Map<String, Int>, byName: String = "", rejected: List<String> = emptyList(),
                         reasons: Map<String, String> = emptyMap(), approvedBy: String = ""): Int {
        // نفس قاعدة اعتماد الجرد: فرق من غير سبب مكتوب مايتطبقش، وغير المدير محتاج موافقة
        if (mobileCountApplyProblem(uuid, apply, reasons, by, approvedBy) != null) return -1
        var n = 0
        val ok = mutate(commitBeforeDisplay = true) { d ->
            val i = d.mobileCounts.indexOfFirst { it.uuid == uuid }
            if (i < 0) return@mutate d
            val c = d.mobileCounts[i]
            if (c.status != "submitted") return@mutate d
            val adj = ArrayList<StockAdjust>()
            var matched = 0
            var layers = d.layers; var nextL = d.nextLayer
            val items = d.items.map { item ->
                val l = c.lines.firstOrNull { apply.containsKey(it.lineId) && matchCountLine(it)?.id == item.id }
                if (l == null) item else {
                    matched++
                    val cur = qtyAt(item, c.place)
                    // as-of: الرصيد الجديد = عدّ وقت الجرد + صافي حركة الصنف في المكان بعد وقت العدّ (countedAt فاضي = سلوك قديم: الرقم المطلق)
                    val nq = (apply[l.lineId] ?: cur) + netMovesSince(item.id, c.place, l.countedAt)
                    if (nq == cur) item else {
                        val why = (reasons[item.id] ?: "").trim().ifBlank { l.note.trim() }
                        adj.add(StockAdjust(d.adjustments.size.toLong() + adj.size + 1, nowStamp(), item.id, item.name, cur, nq, by?.name ?: byName, d.nextCount, c.place,
                            why, approvedBy.trim()))
                        val rc = fifoReconcile(layers, nextL, item.id, c.place, cur, nq, item.buyPrice)
                        layers = rc.first; nextL = rc.second
                        withQty(item, c.place, nq)
                    }
                }
            }
            n = adj.size
            val ts = nowStamp()
            d.copy(items = items, layers = layers, nextLayer = nextL, adjustments = d.adjustments + adj,
                mobileCounts = d.mobileCounts.toMutableList().also { it[i] = c.copy(status = "applied", reviewedAt = ts, appliedAt = ts, appliedBy = by?.name ?: byName, rev = c.rev + 1,
                    resMatched = matched, resUnmatched = c.lines.count { matchCountLine(it) == null }, resDiff = adj.size, resRejected = rejected) },
                nextCount = d.nextCount + 1)
        }
        if (ok) countsDirty = true
        // -1 = التطبيق ماتسجّلش (ترخيص قراءة فقط أو فشل حفظ)
        return if (ok) n else -1
    }
    /** تجاهل الجرد من غير ما يتطبق */
    fun dismissMobileCount(uuid: String, by: User?) = mutate { d ->
        val i = d.mobileCounts.indexOfFirst { it.uuid == uuid }
        if (i < 0) return@mutate d
        val c = d.mobileCounts[i]
        d.copy(mobileCounts = d.mobileCounts.toMutableList().also { it[i] = c.copy(status = "discarded", reviewedAt = nowStamp(), rev = c.rev + 1,
            resMatched = c.lines.count { matchCountLine(it) != null }, resUnmatched = c.lines.count { matchCountLine(it) == null }, resDiff = 0) })
    }.also { countsDirty = true }
    /** مسح ورقة جرد من السجل نهائيًا (مستنية أو مطبقة أو متجاهلة): مابيأثرش على المخزون خالص. بنفتكر الـ uuid عشان مترجعش من درايف ولا يتنفذ ليها اعتماد متأخر */
    fun deleteMobileCount(uuid: String) = mutate { d ->
        if (d.mobileCounts.none { it.uuid == uuid }) return@mutate d
        d.copy(mobileCounts = d.mobileCounts.filterNot { it.uuid == uuid },
            deletedCounts = (d.deletedCounts + uuid).takeLast(200))
    }.also { countsDirty = true }
    /** الفرق = العدّ الفعلي - اللي كان في النظام وقت العد */
    fun countDiff(e: CountEntry): Int = e.counted - e.sysAtCount

    /**
     * قاعدة أمر: اعتماد جرد فيه فرق مايعتمدش من غير سبب مكتوب لكل صنف مختلف،
     * ولو اللي بيعتمد مش مدير لازم موافقة مدير بكوده.
     * rows = (معرّف الصنف، الفرق، اسم الصنف). بيرجع رسالة المشكلة أو null لو الاعتماد مسموح.
     */
    private fun countReasonProblem(rows: List<Triple<String, Int, String>>, reasons: Map<String, String>, by: User?, approvedBy: String): String? {
        val diffs = rows.filter { it.second != 0 }
        if (diffs.isEmpty()) return null
        // سبب فرق الجرد بقى اختياري (قرار أمر ١٨/١٢). موافقة المدير على الفرق لسه إلزامية لغير المدير.
        if (by != null && by.role != "manager" && approvedBy.isBlank()) return "اعتماد جرد فيه فرق محتاج كود المدير"
        return null
    }

    /** نفس القاعدة على ورقة الجرد المحلية الشغالة */
    fun countApplyProblem(by: User?, reasons: Map<String, String> = emptyMap(), approvedBy: String = ""): String? {
        val sc = db.stocktake ?: return null
        val rows = sc.entries.map { (id, e) -> Triple(id, countDiff(e), db.items.firstOrNull { it.id == id }?.name ?: "صنف") }
        return countReasonProblem(rows, reasons, by, approvedBy)
    }

    /** نفس القاعدة على ورقة جرد جاية من الموبايل: السبب اللي المدير كتبه، وإلا ملاحظة السطر الجاية من الموبايل */
    fun mobileCountApplyProblem(uuid: String, apply: Map<String, Int>, reasons: Map<String, String> = emptyMap(), by: User? = null, approvedBy: String = ""): String? {
        val c = db.mobileCounts.firstOrNull { it.uuid == uuid } ?: return null
        if (c.status != "submitted") return null
        val rows = ArrayList<Triple<String, Int, String>>()
        val why = HashMap<String, String>(reasons)
        c.lines.filter { apply.containsKey(it.lineId) }.forEach { l ->
            val it0 = matchCountLine(l) ?: return@forEach
            val cur = qtyAt(it0, c.place)
            val nq = (apply[l.lineId] ?: cur) + netMovesSince(it0.id, c.place, l.countedAt)
            rows.add(Triple(it0.id, nq - cur, it0.name))
            if ((why[it0.id] ?: "").isBlank() && l.note.isNotBlank()) why[it0.id] = l.note
        }
        return countReasonProblem(rows, why, by, approvedBy)
    }
    /** تأكيد الجرد: بنزوّد/ننقّص الفرق على الكمية الحالية، فالمبيعات اللي حصلت بعد العدّ تفضل محسوبة */
    fun confirmCount(by: User?, reasons: Map<String, String> = emptyMap(), approvedBy: String = ""): Int {
        // الحاجز في المخزن نفسه: مفيش اعتماد جرد بفرق من غير سبب مكتوب، وغير المدير محتاج موافقة
        if (countApplyProblem(by, reasons, approvedBy) != null) return -1
        var n = 0
        val ok = mutate(commitBeforeDisplay = true) { d ->
            val sc = d.stocktake ?: return@mutate d
            var next = d.nextCount
            val adj = ArrayList<StockAdjust>()
            var layers = d.layers; var nextL = d.nextLayer
            val items = d.items.map { item ->
                val e = sc.entries[item.id]
                if (e == null) item else {
                    val diff = countDiff(e)
                    if (diff == 0) item else {
                        val cur = qtyAt(item, sc.place)
                        val nq = cur + diff
                        adj.add(StockAdjust(d.adjustments.size.toLong() + adj.size + 1, nowStamp(), item.id, item.name, cur, nq, by?.name ?: "", sc.id, sc.place,
                            (reasons[item.id] ?: "").trim(), approvedBy.trim()))
                        val rc = fifoReconcile(layers, nextL, item.id, sc.place, cur, nq, item.buyPrice)
                        layers = rc.first; nextL = rc.second
                        withQty(item, sc.place, nq)
                    }
                }
            }
            n = adj.size
            d.copy(items = items, layers = layers, nextLayer = nextL, adjustments = d.adjustments + adj, stocktake = null, nextCount = next)
        }
        // -1 = الاعتماد ماتسجّلش (ترخيص قراءة فقط أو فشل حفظ). صفر معناها «مفيش فروق» بس.
        return if (ok) n else -1
    }

    // ---------- جرد عشوائي ----------
    /** صنف عشوائي: بنبعد عن اللي اتجرد في آخر 14 يوم واللي اتخطّاه دلوقتي. لو كله اتجرد حديثًا بنختار من الباقي */
    fun spotPick(skipped: Set<String>, place: String = "shop"): Item? {
        val cutoff = java.time.LocalDateTime.now().minusDays(14).toString()
        val pool = liveItems.filter { it.id !in skipped }
        val fresh = pool.filter { (db.spotChecked[it.id + "|" + place] ?: "") < cutoff }
        return (fresh.ifEmpty { pool.sortedBy { db.spotChecked[it.id + "|" + place] ?: "" }.take(3) }).randomOrNull()
    }
    /** تسجيل نتيجة الجرد العشوائي. adjust=true بيضبط الكمية على العدّ الفعلي ويسجل التعديل */
    fun spotFinish(itemId: String, counted: Int, adjust: Boolean, by: User?, place: String = "shop") = mutate { d ->
        val item = d.items.firstOrNull { it.id == itemId } ?: return@mutate d
        val ts = nowStamp()
        val checked = d.spotChecked + ((itemId + "|" + place) to ts)
        val cur = qtyAt(item, place)
        if (!adjust || counted == cur) return@mutate d.copy(spotChecked = checked)
        val adj = StockAdjust(d.adjustments.size.toLong() + 1, ts, item.id, item.name, cur, counted, by?.name ?: "", 0, place)
        val rc = fifoReconcile(d.layers, d.nextLayer, itemId, place, cur, counted, item.buyPrice)
        d.copy(items = d.items.map { if (it.id == itemId) withQty(it, place, counted) else it }, layers = rc.first, nextLayer = rc.second, adjustments = d.adjustments + adj, spotChecked = checked)
    }

    // ---------- مسودة الفاتورة (حماية من انقطاع الكهربا: بتتحفظ مع كل تغيير وبتترجع عند فتح شاشة البيع) ----------
    // ---------- طاولات (مطاعم وكافيهات): طلب مفتوح لكل طاولة، بيتحفظ مع كل تغيير، ومبيدخلش الفواتير ولا اليومية إلا لما يتقفل ----------
    fun tablesN(): Int = if (db.settings.tableCount > 0) db.settings.tableCount else 8
    fun orderOf(table: Int): TableOrder? = db.tableOrders.firstOrNull { it.table == table }
    fun saveTableOrder(table: Int, lines: List<SaleLine>) = mutate { d ->
        val ex = d.tableOrders.firstOrNull { it.table == table }
        val rest = d.tableOrders.filterNot { it.table == table }
        // sentAt بيتنقل مع الطلب: لو الموظف رجع للطاولات بعد ما بعت للمطبخ، الطلب يفضل على شاشة المطبخ.
        // billAt بيتشال لما الطلب يتغيّر: حساب اتدفع/اتطبع وبعده اتضاف صنف = الطاولة رجعت «مشغولة» لوحدها.
        // المحطة مش جزء من «نفس السطور»: snapshot المحطة على التكت القديم مش بيخلي الطلب «اتغير»
        val sameLines = ex != null && ex.lines.map { it.copy(qty = 0, station = "") to it.qty } == lines.map { it.copy(qty = 0, station = "") to it.qty }
        d.copy(tableOrders = if (lines.isEmpty()) rest else (rest + TableOrder(table, ex?.ts ?: nowStamp(), lines.map { it.copy() }, ex?.sent ?: emptyMap(), ex?.sentAt ?: "",
            if (sameLines) ex?.billAt ?: "" else "")).sortedBy { it.table })
    }
    /** «الحساب»: العميل طلب الحساب — الطاولة بتتحول «في الحساب» لحد ما تتحصّل أو يتضاف صنف جديد */
    fun markTableBill(table: Int) = mutate { d ->
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table && it.billAt.isBlank()) it.copy(billAt = nowStamp()) else it })
    }
    /** مفتاح السطر للمطبخ: نفس الصنف بنفس السعر والوحدة = نفس السطر */
    fun lineKey(l: SaleLine): String = l.itemId + "|" + l.price + "|" + l.unit + "|" + l.mods.joinToString(",") { it.name } + "|" + l.size + "|" + l.color
    /** اللي لسه ما راحش للمطبخ: كل سطر بكميته ناقص اللي اتبعت قبل كده */
    /** ملاحظات المطبخ على الطلب: نص حر واحد، بيتطبع على تذكرة المطبخ. فاضي = مفيش ملاحظات */
    fun setTableNote(table: Int, note: String) = mutate { d ->
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table) it.copy(note = note.trim()) else it })
    }

    fun kitchenPending(table: Int): List<SaleLine> {
        val o = orderOf(table) ?: return emptyList()
        return o.lines.mapNotNull { l -> val q = l.qty - (o.sent[lineKey(l)] ?: 0); if (q > 0) l.copy(qty = q) else null }
    }
    /** بعد ما البرقية تطبع: كل اللي في الطلب بيتسجل «اتبعت» */
    fun markKitchenSent(table: Int) = mutate { d ->
        val o = d.tableOrders.firstOrNull { it.table == table } ?: return@mutate d
        val m = HashMap<String, Int>()
        o.lines.forEach { l -> m[lineKey(l)] = (m[lineKey(l)] ?: 0) + l.qty }
        // snapshot لمحطة كل سطر وقت الإرسال: تغيير محطة الصنف بعد كده مش بيحرّك تكت على النار
        // "kitchen" مش سلسلة فاضية: الفاضي معناه «مفيش snapshot» للتكتات القديمة
        val stations = o.lines.associate { lineKey(it) to (if (stationOf(it.itemId) == "bar") "bar" else "kitchen") }
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table)
            it.copy(sent = m, sentAt = nowStamp(), lines = it.lines.map { l -> l.copy(station = stations[lineKey(l)] ?: l.station) })
        else it })
    }
    /** الطلبات اللي عند المطبخ دلوقتي: اللي اتبعت ومحدش قال خلص */
    fun kitchenTickets(): List<TableOrder> = db.tableOrders.filter { it.sentAt.isNotBlank() && it.lines.isNotEmpty() }.sortedBy { it.sentAt }

    /** محطة الصنف: فاضي = مطبخ، "bar" = بار (شاشة المطبخ بتحط كل تكت في محطته) */
    fun stationOf(itemId: String): String = db.items.firstOrNull { it.id == itemId }?.station ?: ""

    /** محطة الصنف بتتحفظ من شاشة الأصناف. "" = مطبخ، "bar" = بار */
    fun setItemStation(itemId: String, station: String): String? {
        beginWrite()?.let { return it }
        if (db.items.none { it.id == itemId }) return "الصنف مش موجود"
        val v = if (station == "bar") "bar" else ""
        mutate { d -> d.copy(items = d.items.map { if (it.id == itemId) it.copy(station = v) else it }) }
        return writeFailed()
    }

    /** شاشة المطبخ: التكتات اللي لسه ما اتقدمتش للويتر (اتقدم = بيقفل ويخرج من الشاشة) */
    fun kitchenBoard(): List<TableOrder> = kitchenTickets().filter { it.servedAt.isBlank() }

    /** محطة السطر: المحطة المسجلة وقت الإرسال، ولو مفيش (تكت قديم) بنقرا محطة الصنف الحالية */
    fun stationOfLine(l: SaleLine): String =
        if (l.station.isNotBlank()) (if (l.station == "bar") "bar" else "") else stationOf(l.itemId)

    /** تكتات محطة معينة: التكت بيتحسب على المحطة لو فيه سطر واحد منها على الأقل */
    fun kitchenBoardByStation(station: String): List<TableOrder> {
        val st = if (station == "bar") "bar" else ""
        return kitchenBoard().filter { o -> o.lines.any { stationOfLine(it) == st } }
    }

    /** «طبّق على القسم كله»: كل أصناف القسم (غير المؤرشفة) تاخد نفس المحطة في عملية واحدة.
     *  بيرجع عدد الأصناف اللي اتغيرت — صفر لو مفيش حاجة اتغيرت أو الحفظ فشل (شوف lastWriteError). */
    fun setSectionStation(group: String, station: String): Int {
        val v = if (station == "bar") "bar" else ""
        var n = 0
        beginWrite()?.let { return 0 }
        mutate { d ->
            d.copy(items = d.items.map {
                if (!it.archived && it.group == group && it.station != v) { n++; it.copy(station = v) } else it
            })
        }
        return if (writeFailed() != null) 0 else n
    }

    fun markTicketStarted(table: Int) = mutate { d ->
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table && it.startedAt.isBlank()) it.copy(startedAt = nowStamp()) else it })
    }
    fun markTicketReady(table: Int) = mutate { d ->
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table) it.copy(readyAt = nowStamp()) else it })
    }
    /** الويتر استلم التكت: بيقفل ويخرج من شاشة المطبخ، والطلب بيفضل مفتوح على الطاولة */
    fun markTicketServed(table: Int) = mutate { d ->
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table) it.copy(servedAt = nowStamp()) else it })
    }
    /** المطبخ خلّص الطلب: يتشال من شاشة المطبخ والطلب يفضل مفتوح على الطاولة */
    fun kitchenDone(table: Int) = mutate { d ->
        d.copy(tableOrders = d.tableOrders.map { if (it.table == table) it.copy(sent = emptyMap(), sentAt = "") else it })
    }
    /** كام دقيقة عدّت من الوقت اللي اتكتب (وقت الإرسال للمطبخ) — بيرجع 0 لو الوقت مش مفهوم */
    /** معدل التحضير النهاردة لمحطة: متوسط وأطول مدة من الإرسال لحد «جاهز» (أو دلوقتي لو لسه) */
    fun prepStatToday(station: String): PrepStat {
        val today = nowStamp().take(10)
        val st = if (station == "bar") "bar" else ""
        val mine = db.tableOrders.filter { o ->
            o.sentAt.take(10) == today && o.lines.isNotEmpty() && o.lines.any { stationOfLine(it) == st }
        }
        val mins = mine.map { o -> if (o.readyAt.isNotBlank()) minutesSince(o.sentAt) - minutesSince(o.readyAt) else minutesSince(o.sentAt) }
        val served = db.tableOrders.filter { o -> o.servedAt.take(10) == today && o.servedAt.isNotBlank() }
            .map { o -> minutesSince(o.sentAt) - minutesSince(o.servedAt) }
        return PrepStat(mins.size, if (mins.isEmpty()) 0 else mins.sum() / mins.size, mins.maxOrNull() ?: 0,
            if (served.isEmpty()) 0 else served.sum() / served.size)
    }

    fun minutesSince(iso: String): Int = try {
        val t = LocalDateTime.parse(iso)
        java.time.Duration.between(t, LocalDateTime.now()).toMinutes().toInt().coerceAtLeast(0)
    } catch (e: Exception) { 0 }
    fun closeTable(table: Int) = mutate { d -> d.copy(tableOrders = d.tableOrders.filterNot { it.table == table }) }
    /** نقل الطلب لطاولة فاضية. بيرجع false لو الطاولة التانية مشغولة */
    fun moveTable(from: Int, to: Int): Boolean {
        if (to == from || orderOf(to) != null) return false
        val o = orderOf(from) ?: return false
        mutate { d -> d.copy(tableOrders = (d.tableOrders.filterNot { it.table == from || it.table == to } + o.copy(table = to)).sortedBy { it.table }) }
        return true
    }
    /** ضم طلب طاولة (from) على طلب طاولة (into): الأسطر المتطابقة بتتجمع. بيرجع الأسطر بعد الضم */
    fun mergeTables(into: Int, from: Int, current: List<SaleLine>): List<SaleLine> {
        val other = orderOf(from)?.lines ?: return current
        val out = ArrayList<SaleLine>(current)
        other.forEach { l ->
            val i = out.indexOfFirst { it.copy(qty = 0) == l.copy(qty = 0) }
            if (i >= 0) out[i] = out[i].copy(qty = out[i].qty + l.qty) else out += l
        }
        val sentSum = HashMap<String, Int>()
        listOfNotNull(orderOf(into), orderOf(from)).forEach { o -> o.sent.forEach { (k, v) -> sentSum[k] = (sentSum[k] ?: 0) + v } }
        val sentAt = orderOf(into)?.sentAt?.ifBlank { orderOf(from)?.sentAt ?: "" } ?: orderOf(from)?.sentAt ?: ""
        mutate { d -> d.copy(tableOrders = (d.tableOrders.filterNot { it.table == from || it.table == into } + TableOrder(into, orderOf(into)?.ts ?: orderOf(from)?.ts ?: nowStamp(), out, sentSum, sentAt)).sortedBy { it.table }) }
        return out
    }
    /**
     * تقسيم فاتورة ترابيزة بالأصناف: بيتحصل الجزء المختار كفاتورة لوحده مربوطة بنفس الترابيزة،
     * والباقي يفضل مفتوح على الترابيزة. بيرجع رقم الفاتورة، أو 0 لو مفيش حاجة اتحصلت.
     * مابيغيّرش أي حاجة لو الأصناف المطلوبة مش موجودة في الطلب بنفس الكمية.
     */
    fun tableSplitByItems(table: Int, payLines: List<SaleLine>, seller: User?, method: String = Pay.CASH, paid: Double = 0.0, source: String = ""): Long {
        val o = orderOf(table) ?: return 0
        if (payLines.isEmpty()) return 0
        val need = HashMap<String, Int>()
        payLines.forEach { need[lineKey(it)] = (need[lineKey(it)] ?: 0) + it.qty }
        val have = HashMap<String, Int>()
        o.lines.forEach { have[lineKey(it)] = (have[lineKey(it)] ?: 0) + it.qty }
        need.forEach { (k, q) -> if ((have[k] ?: 0) < q) return 0 }
        val id = sell(payLines, seller = seller, method = method, paid = paid, table = table, source = source)
        if (id == 0L) return 0
        val left = HashMap(need)
        val rest = ArrayList<SaleLine>()
        o.lines.forEach { l ->
            val k = lineKey(l)
            val take = (left[k] ?: 0).coerceAtMost(l.qty)
            if (take > 0) left[k] = left[k]!! - take
            val q = l.qty - take
            if (q > 0) rest += l.copy(qty = q)
        }
        saveTableOrder(table, rest)
        return id
    }

    // ---------- حجز الطاولات (بتاريخ ووقت وضيوف وعربون) ----------
    fun tableBookingsOn(date: String = today()): List<TableBooking> = db.tableBookings.filter { it.date == date }.sortedBy { it.time }
    /** حجز طاولة. العربون الكاش بيدخل الدرج بإيداع مسمّى. بيرجع رسالة الخطأ أو null */
    fun bookTable(table: Int, date: String, time: String, guests: Int, name: String, phone: String, note: String,
                  deposit: Double, method: String, by: User?): String? {
        beginWrite()?.let { return it }
        if (table < 1 || table > tablesN()) return "اختار رقم طاولة موجود"
        if (date.isBlank()) return "اكتب تاريخ الحجز"
        if (time.isBlank()) return "اكتب وقت الحجز"
        if (name.isBlank()) return "اكتب اسم العميل"
        val dep = Math.round(deposit.coerceAtLeast(0.0) * 100.0) / 100.0
        if (dep > 0.004 && method !in Pay.all) return "طريقة دفع العربون غلط"
        if (db.tableBookings.any { it.status == "booked" && it.table == table && it.date == date && it.time == time })
            return "الطاولة $table محجوزة في نفس الوقت ده"
        mutate { d ->
            var nd = d.copy(tableBookings = d.tableBookings + TableBooking(d.nextTableBooking, table, date.trim(), time.trim(),
                guests.coerceAtLeast(0), name.trim(), phone.trim(), note.trim(), dep, method, "booked", by?.name ?: "", by?.id ?: "", nowStamp()),
                nextTableBooking = d.nextTableBooking + 1)
            // كل جنيه بيدخل الدرج له سجل واسم — العربون الكاش إيداع مسمّى
            if (dep > 0.004 && Pay.isCash(method)) {
                nd = nd.copy(drawerDeposits = nd.drawerDeposits + DrawerDeposit(d.nextDrawerDeposit, nowStamp(), dep,
                    "عربون حجز طاولة $table — " + name.trim(), by?.id ?: "", by?.name ?: "", workDay()), nextDrawerDeposit = d.nextDrawerDeposit + 1)
            }
            nd
        }
        return writeFailed()
    }
    /** إلغاء حجز بسبب إلزامي، والعربون الكاش بيرجع بمصروف مربوط بالسبب (بعد بوابة الدرج) */
    fun cancelTableBooking(id: Long, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        val b = db.tableBookings.firstOrNull { it.id == id } ?: return "الحجز مش موجود"
        if (b.status != "booked") return "الحجز مش في حالة «محجوز»"
        if (reason.isBlank()) return "اكتب سبب الإلغاء (إلزامي)"
        val cashBack = b.deposit > 0.004 && Pay.isCash(b.depositMethod)
        if (cashBack) cashOutBlocked(b.deposit, "العربون اللي بيرجع")?.let { return it }
        mutate { d ->
            var nd = d.copy(tableBookings = d.tableBookings.map { if (it.id == id) it.copy(status = "cancelled", cancelReason = reason.trim()) else it })
            if (cashBack) {
                nd = nd.copy(expenses = nd.expenses + Expense(d.nextExpense, today(), "رد عربون حجز", b.deposit,
                    "إلغاء حجز طاولة ${b.table} — " + reason.trim(), by?.name ?: "", Pay.CASH, "", by?.id ?: "", nowStamp(), 0L, workDay()),
                    nextExpense = d.nextExpense + 1)
            }
            nd
        }
        return writeFailed()
    }
    /** العميل وصل: الحجز يتعلّم «وصل» ويرجع رقم الطاولة اللي تتفتح */
    /** العربون اتحصّل مرة واحدة: بيتعلّم على الحجز مع رقم الفاتورة اللي اتخصم فيها */
    fun markBookingDepositUsed(bookingId: Long, invoiceId: Long, applied: Double = -1.0): String? {
        beginWrite()?.let { return it }
        val b = db.tableBookings.firstOrNull { it.id == bookingId } ?: return "الحجز مش موجود"
        if (b.invoiceId > 0L) return null
        // اللي اتخصم فعلاً من الفاتورة بس — لو العربون أكبر من الحساب الباقي بيفضل مستحق للعميل ومش بيروح
        val used = if (applied < 0.0) b.deposit else Math.round(applied.coerceIn(0.0, b.deposit) * 100.0) / 100.0
        mutate { d -> d.copy(tableBookings = d.tableBookings.map {
            if (it.id != bookingId) it else it.copy(invoiceId = invoiceId, depositUsed = used)
        }) }
        return writeFailed()
    }

    /** باقي عربون الحجز اللي لسه مستحق للعميل (عربون أكبر من الحساب، أو حجز ما اتخصمش كله) */
    fun bookingDepositRest(bookingId: Long): Double {
        val b = db.tableBookings.firstOrNull { it.id == bookingId } ?: return 0.0
        return Math.round((b.deposit - b.depositUsed).coerceAtLeast(0.0) * 100.0) / 100.0
    }

    /** رد باقي عربون الحجز للعميل: مصروف مربوط بالحجز بعد بوابة الدرج، وبيتعلّم إنه اترد. */
    fun refundBookingDepositRest(bookingId: Long, by: User?): String? {
        beginWrite()?.let { return it }
        val b = db.tableBookings.firstOrNull { it.id == bookingId } ?: return "الحجز مش موجود"
        val rest = bookingDepositRest(bookingId)
        if (rest <= 0.004) return "مفيش باقي عربون على الحجز ده"
        cashOutBlocked(rest, "باقي عربون الحجز")?.let { return it }
        mutate { d ->
            var nd = d.copy(tableBookings = d.tableBookings.map { if (it.id != bookingId) it else it.copy(depositUsed = it.deposit) })
            nd = nd.copy(expenses = nd.expenses + Expense(d.nextExpense, today(), "رد باقي عربون حجز", rest,
                "حجز طاولة ${b.table} — " + b.name.trim(), by?.name ?: "", Pay.CASH, "", by?.id ?: "", nowStamp(), 0L, workDay()),
                nextExpense = d.nextExpense + 1)
            nd
        }
        return writeFailed()
    }
    /** عربون حجز لسه مااتخصمش على طاولة: بيرجع (الحجز، المبلغ) */
    fun bookingDepositOpen(bookingId: Long): Pair<TableBooking, Double>? {
        val b = db.tableBookings.firstOrNull { it.id == bookingId } ?: return null
        if (b.invoiceId > 0L) return null
        val rest = Math.round((b.deposit - b.depositUsed).coerceAtLeast(0.0) * 100.0) / 100.0
        if (rest <= 0.004) return null
        return b to rest
    }

    /** عربون حجز مفتوح على طاولة النهاردة: بيرجع (الحجز، المبلغ اللي لسه مااتخصمش) — بتستخدمه شاشة الطاولات
     *  عشان العربون يتخصم مهما كان باب فتح الطاولة. */
    fun bookingDepositForTable(table: Int): Pair<TableBooking, Double>? {
        if (table <= 0) return null
        val b = tableBookingsOn(today()).firstOrNull {
            it.table == table && it.status != "cancelled" && it.invoiceId == 0L && it.deposit > 0.004
        } ?: return null
        return bookingDepositOpen(b.id)
    }

    fun arriveTableBooking(id: Long): Int {
        val b = db.tableBookings.firstOrNull { it.id == id } ?: return 0
        if (b.status != "booked") return 0
        mutate { d -> d.copy(tableBookings = d.tableBookings.map { if (it.id == id) it.copy(status = "arrived") else it }) }
        return b.table
    }

    // ---------- وصفة الصنف وتكلفته ----------
    /** تكلفة الصنف من وصفته: مجموع (الكمية × تكلفة الوحدة) */
    fun recipeCost(item: Item): Double = Math.round(item.recipe.sumOf { it.qty * it.unitCost } * 100.0) / 100.0
    /** هامش الصنف % من سعر البيع (0 لو مفيش سعر أو مفيش وصفة) */
    fun itemMarginPct(item: Item): Double {
        if (item.salePrice <= 0.004) return 0.0
        val c = recipeCost(item)
        if (c <= 0.004) return 0.0
        return Math.round((item.salePrice - c) / item.salePrice * 1000.0) / 10.0
    }
    /** مقاسات المشروب: اسم + سعر، من غير تكرار الاسم. فاضي = الصنف بيرجع للسلوك القديم. بيرجع رسالة الخطأ أو null */
    fun setItemSizes(itemId: String, sizes: List<SizePrice>): String? {
        beginWrite()?.let { return it }
        if (db.items.none { it.id == itemId }) return "الصنف مش موجود"
        val clean = sizes.map { SizePrice(it.name.trim(), Math.round(it.price * 100.0) / 100.0) }
            .filter { it.name.isNotBlank() && it.price > 0.004 }
        if (clean.map { it.name }.distinct().size != clean.size) return "في مقاسين بنفس الاسم"
        mutate { d -> d.copy(items = d.items.map { if (it.id == itemId) it.copy(sizes = clean) else it }) }
        return writeFailed()
    }

    /** «تحديث أسعار الخامات»: تكلفة كل سطر خامة مربوطة بصنف في المخزون بتتحدّث من سعر شرائه.
     *  بيسيب أي سطر وحدته مختلفة (جم مقابل قطعة) للمراجعة اليدوية. بيرجع (اتحدّث، محتاج مراجعة). */
    fun refreshRecipeCosts(): Pair<Int, Int> {
        beginWrite()?.let { return 0 to 0 }
        var done = 0; var skipped = 0
        val byId = db.items.associateBy { it.id }
        mutate { d ->
            d.copy(items = d.items.map { it0 ->
                if (it0.recipe.isEmpty()) it0 else it0.copy(recipe = it0.recipe.map { l ->
                    val src = if (l.itemId.isBlank()) null else byId[l.itemId]
                    val sameUnit = src != null && (l.unit.isBlank() || l.unit == src.unitWord || (l.unit == "جم" && src.unitWord == "جرام"))
                    if (src != null && src.buyPrice > 0.004 && sameUnit) {
                        if (Math.abs(src.buyPrice - l.unitCost) > 0.004) { done++; l.copy(unitCost = src.buyPrice) } else l
                    } else { if (src != null && src.buyPrice > 0.004 && !sameUnit) skipped++; l }
                })
            })
        }
        return done to skipped
    }

    /** حفظ وصفة صنف: لازم اسم لكل سطر، والكمية أكبر من صفر. بيرجع رسالة الخطأ أو null */
    fun setRecipe(itemId: String, lines: List<RecipeLine>): String? {
        beginWrite()?.let { return it }
        val it0 = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        for (l in lines) {
            if (l.name.isBlank()) return "فيه سطر من غير اسم خامة"
            if (l.qty <= 0.0) return "كمية «" + l.name + "» لازم تكون أكبر من صفر"
            if (l.unitCost < 0.0) return "تكلفة «" + l.name + "» مش ممكن تكون سالبة"
        }
        mutate { d -> d.copy(items = d.items.map { if (it.id == it0.id) it.copy(recipe = lines) else it }) }
        return writeFailed()
    }
    /** صافي الوزن بعد خصم التارة (العلبة الفارغة): مش بيرجع أقل من صفر */
    fun netWeight(item: Item, grossG: Double): Double = (grossG - item.tareG.coerceAtLeast(0.0)).coerceAtLeast(0.0)

    // ---------- فيب: بوابة السن ----------
    /** النشاط فيب؟ البيع فيه بيتقفل من غير تأكيد إن العميل ١٨ سنة أو أكتر */
    fun ageGateRequired(): Boolean = BusinessTypes.effective(db.settings) == "vape"
    /** السن من سنة الميلاد (بتحسب بالسنين الكاملة) */
    fun ageFromYear(birthYear: Int, todayIso: String = today()): Int {
        val y = toIsoDate(todayIso).take(4).toIntOrNull() ?: return 0
        return if (birthYear <= 0) 0 else y - birthYear
    }
    /** العميل ١٨ سنة أو أكتر؟ (لو سنة الميلاد مش معروفة بنرجع false والكاشير لازم يتأكد بالكود) */
    fun ageOk(birthYear: Int, todayIso: String = today()): Boolean = ageFromYear(birthYear, todayIso) >= 18
    /** سبب منع البيع في الفيب لو السن مش متأكد منه (رسالة تظهر للكاشير) */
    fun ageGateProblem(ageCheckedBy: String): String? =
        if (ageGateRequired() && ageCheckedBy.isBlank())
            "البيع في الفيب ١٨ سنة وطالع: لازم تأكيد إن العميل ١٨ سنة أو أكتر قبل الفاتورة."
        else null

    // ---------- مقاسات كخصائص وأسعار الفئات (كهرباء وغيرها) ----------
    /** سعر الصنف حسب فئة العميل: زبون عادي / فني / مقاول */
    fun priceFor(item: Item, tier: String): Double = when (tier) {
        "tech" -> if (item.techPrice > 0.0) item.techPrice else item.salePrice
        "contractor" -> if (item.contractorPrice > 0.0) item.contractorPrice else item.salePrice
        "project" -> if (item.projectPrice > 0.0) item.projectPrice else item.salePrice
        else -> item.salePrice
    }
    /** بحث بالمقاس: مفتاح الخصيصة وقيمتها (مثلًا المقطع = 2) */
    fun searchBySpec(key: String, value: String, items: List<Item> = liveItems): List<Item> {
        val k = key.trim(); val v = value.trim()
        if (k.isBlank()) return emptyList()
        return items.filter { it.specs[k]?.contains(v, true) == true }
    }
    // ---------- وحدات الصنف بمعامل التحويل ----------
    /** تعديل وحدات الصنف — للمدير بس */
    fun setItemUnits(id: String, units: List<ItemUnit>, by: User?): String? {
        beginWrite()?.let { return it }
        if (by?.role != "manager") return "تعديل الوحدات للمدير بس"
        if (db.items.none { it.id == id }) return "الصنف مش موجود"
        val clean = units.filter { it.name.isNotBlank() && it.factor > 0 }.distinctBy { it.name.trim() }
        if (clean.isEmpty()) return "لازم وحدة واحدة على الأقل"
        if (clean.none { it.factor == 1 }) return "لازم تكون فيه وحدة أساسية بمعامل ١"
        mutate { d -> d.copy(items = d.items.map { if (it.id == id) it.copy(units = clean) else it }) }
        return writeFailed()
    }
    /** وحدات الصنف: المحفوظة، أو الافتراضية (قطعة + علبة لو فيه علبة) */
    fun unitsOf(item: Item): List<ItemUnit> =
        if (item.units.isNotEmpty()) item.units
        else listOf(ItemUnit(if (item.unitWord.isNotBlank()) item.unitWord else "قطعة", 1)) +
            (if (item.hasPack && item.perPack > 1) listOf(ItemUnit("علبة", item.perPack)) else emptyList())
    /** سعر الوحدة = سعر القطعة × معاملها */
    fun priceOfUnit(item: Item, unitName: String): Double {
        val u = unitsOf(item).firstOrNull { it.name == unitName } ?: return item.salePrice
        return Math.round(item.salePrice * u.factor * 100.0) / 100.0
    }
    /** تحويل كمية من وحدة لوحدة (null لو مش بتنقسم بالظبط) */
    fun convertQty(item: Item, qty: Int, from: String, to: String): Int? {
        val fu = unitsOf(item).firstOrNull { it.name == from } ?: return null
        val tu = unitsOf(item).firstOrNull { it.name == to } ?: return null
        val pcs = qty * fu.factor
        if (tu.factor <= 0 || pcs % tu.factor != 0) return null
        return pcs / tu.factor
    }

    /** بدايل الصنف: بيربط الصنف ببدايله (لو خلص يتباع مكانه) */
    fun setItemAlternatives(id: String, ids: List<String>): String? {
        beginWrite()?.let { return it }
        if (db.items.none { it.id == id }) return "الصنف مش موجود"
        val known = db.items.map { it.id }.toSet()
        val clean = ids.filter { it != id && it in known }.distinct()
        mutate { d -> d.copy(items = d.items.map { if (it.id == id) it.copy(altItemIds = clean) else it }) }
        return writeFailed()
    }
    fun alternativesOf(id: String): List<Item> =
        db.items.firstOrNull { it.id == id }?.altItemIds?.mapNotNull { a -> liveItems.firstOrNull { it.id == a } } ?: emptyList()
    /** البدايل المتاحة فعلًا في المحل */
    fun alternativesInStock(id: String): List<Item> = alternativesOf(id).filter { it.qty > 0 }

    /** كل مفاتيح المقاسات المستخدمة في المحل */
    fun specKeys(items: List<Item> = liveItems): List<String> = items.flatMap { it.specs.keys }.distinct().sorted()
    /** حفظ مقاسات وأسعار الفئات على صنف */
    fun setItemSpecs(id: String, specs: Map<String, String>, tech: Double, contractor: Double, rollMeters: Int = 0): String? {
        beginWrite()?.let { return it }
        if (db.items.none { it.id == id }) return "الصنف مش موجود"
        if (rollMeters < 0) return "متر اللفة مينفعش يكون أقل من صفر"
        mutate { d0 -> d0.copy(items = d0.items.map {
            if (it.id != id) it else it.copy(specs = specs.filter { e -> e.key.isNotBlank() && e.value.isNotBlank() },
                techPrice = tech.coerceAtLeast(0.0), contractorPrice = contractor.coerceAtLeast(0.0), rollSize = rollMeters)
        }) }
        return writeFailed()
    }

    // ---------- العربية كمخزن مستقل: تحميل ورجوع ----------
    /** نقل بين المحل والمخزن والعربية. بيرجع رسالة خطأ أو null لو نجح */
    fun vanTransfer(itemId: String, n: Int, from: String, to: String, by: User?, note: String = ""): String? {
        beginWrite()?.let { return it }
        if (n <= 0) return "اكتب الكمية"
        if (from == to) return "المكان اللي رايح له هو نفسه اللي جاي منه"
        val it0 = db.items.firstOrNull { it.id == itemId } ?: return "الصنف مش موجود"
        val have = qtyAt(it0, from)
        if (n > have) return "الكمية أكبر من اللي في " + placeName(from) + " (" + it0.stockText(have) + ")"
        mutate { d ->
            val (ls, nextL) = fifoMove(d.layers, d.nextLayer, itemId, n, it0.buyPrice)
            d.copy(items = d.items.map {
                if (it.id != itemId) it
                else withQty(withQty(it, from, qtyAt(it, from) - n), to, qtyAt(it, to) + n)
            }, layers = ls, nextLayer = nextL,
                transfers = d.transfers + StockTransfer(d.transfers.size.toLong() + 1, nowStamp(), it0.id, it0.name, n, by?.name ?: "", 1, n, from, to))
        }
        return writeFailed()
    }
    data class VanLineReq(val itemId: String, val qty: Int)
    /** ترحيل أمر تحميل أو رجوع: بيتحقق من كل السطور الأول، وبعدين بينفذ ويحفظ المستند مرة واحدة */
    fun postVanOrder(kind: String, from: String, to: String, lines: List<VanLineReq>, by: User?, note: String = ""): Pair<String?, Long?> {
        if (lines.isEmpty()) return "مفيش سطور في الأمر" to null
        if (from == to) return "المكان اللي رايح له هو نفسه اللي جاي منه" to null
        val d0 = db
        val need = mutableMapOf<String, Int>()
        lines.forEach { need[it.itemId] = (need[it.itemId] ?: 0) + it.qty }
        need.forEach { (id, q) ->
            if (q <= 0) return "فيه سطر بكمية صفر" to null
            val it0 = d0.items.firstOrNull { it.id == id } ?: return "الصنف مش موجود" to null
            if (q > qtyAt(it0, from)) return ("الكمية أكبر من اللي في " + placeName(from) + " — " + it0.name + ": " + it0.stockText(qtyAt(it0, from))) to null
        }
        val orderId = (d0.vanOrders.maxOfOrNull { it.id } ?: 0L) + 1
        mutate { d ->
            var ls = d.layers
            var nextL = d.nextLayer
            var items = d.items
            var tId = d.transfers.size.toLong() + 1
            val moves = mutableListOf<StockTransfer>()
            val orderLines = mutableListOf<VanOrderLine>()
            lines.filter { it.qty > 0 }.forEach { req ->
                val it0 = items.firstOrNull { it.id == req.itemId }
                if (it0 != null) {
                    val (l2, n2) = fifoMove(ls, nextL, it0.id, req.qty, it0.buyPrice)
                    ls = l2
                    nextL = n2
                    items = items.map { x -> if (x.id != it0.id) x else withQty(withQty(x, from, qtyAt(x, from) - req.qty), to, qtyAt(x, to) + req.qty) }
                    moves += StockTransfer(tId++, nowStamp(), it0.id, it0.name, req.qty, by?.name ?: "", 1, req.qty, from, to)
                    orderLines += VanOrderLine(it0.id, it0.name, req.qty, it0.scale, it0.unitWord, it0.buyPrice)
                }
            }
            d.copy(items = items, layers = ls, nextLayer = nextL, transfers = d.transfers + moves,
                vanOrders = d.vanOrders + VanOrder(orderId, nowStamp(), kind, from, to, by?.name ?: "", note, orderLines))
        }
        return null to orderId
    }
    fun vanOrder(id: Long): VanOrder? = db.vanOrders.firstOrNull { it.id == id }
    fun vanOrders(): List<VanOrder> = db.vanOrders.sortedByDescending { it.id }
    /** قيمة أمر التحميل بالتكلفة */
    fun vanOrderValue(o: VanOrder): Double = Math.round(o.lines.sumOf { it.qty * it.cost / it.scale.coerceAtLeast(1) } * 100.0) / 100.0

    /** رصيد العربية لصنف */
    fun vanQty(itemId: String): Int = db.items.firstOrNull { it.id == itemId }?.vqty ?: 0
    /** قيمة بضاعة العربية بسعر التكلفة */
    fun vanValue(): Double = Math.round(liveItems.sumOf { it.vqty * it.buyPrice } * 100.0) / 100.0
    /** كل اللي اتحرك للعربية أو منها */
    fun vanMoves(): List<StockTransfer> = db.transfers.filter { it.from == "van" || it.to == "van" }.sortedByDescending { it.id }

    // ---------- سجل السيريال المحلي: بيع وتركيب ورجوع ----------
    fun serialUnitsLive(): List<SerialUnit> = db.serialUnits.sortedByDescending { it.soldAt }
    fun serialUnit(serial: String): SerialUnit? = db.serialUnits.firstOrNull { it.serial == serial.trim() }
    /** تسجيل جهاز اتباع لعميل (سيريال + عميل) */
    fun addSerialUnit(serial: String, itemId: String, itemName: String, customerName: String, phone: String): String? {
        beginWrite()?.let { return it }
        val sn = serial.trim()
        if (sn.isBlank()) return "اكتب السيريال"
        if (db.serialUnits.any { it.serial == sn }) return "السيريال ده مسجل قبل كده"
        mutate { d0 -> d0.copy(serialUnits = d0.serialUnits + SerialUnit(serial = sn, itemId = itemId, itemName = itemName, customerName = customerName.trim(), phone = phone.trim(), soldAt = nowStamp())) }
        return writeFailed()
    }
    /** تركيب الجهاز في مكان: بيسجل التاريخ وأمر التركيب */
    fun installSerial(serial: String, where: String, workOrderNo: Long = 0): String? {
        beginWrite()?.let { return it }
        val u = serialUnit(serial) ?: return "السيريال مش مسجل — سجّله على العميل الأول"
        if (u.returned) return "الجهاز رجع للمخزن، مش هينفع يتركب"
        mutate { d0 -> d0.copy(serialUnits = d0.serialUnits.map { if (it.serial == u.serial) it.copy(installedAt = nowStamp(), installedWhere = where.trim(), workOrderNo = workOrderNo) else it }) }
        return writeFailed()
    }
    /** ضبط ضمان جهاز: الشهور من تاريخ التركيب (أو البيع، أو النهاردة) */
    fun setSerialWarranty(serial: String, months: Int): String? {
        beginWrite()?.let { return it }
        val u = serialUnit(serial) ?: return "السيريال مش مسجل"
        if (months < 0) return "الشهور مينفعش تكون أقل من صفر"
        val base = u.installedAt.ifBlank { u.soldAt.ifBlank { nowStamp() } }.take(10)
        val until = try {
            if (months <= 0) "" else java.time.LocalDate.parse(base).plusMonths(months.toLong()).toString()
        } catch (t: Throwable) { "" }
        mutate { d -> d.copy(serialUnits = d.serialUnits.map { if (it.serial == u.serial) it.copy(warrantyMonths = months, warrantyUntil = until) else it }) }
        return writeFailed()
    }
    /** الضمان لسه ساري؟ */
    fun serialWarrantyActive(serial: String): Boolean = serialUnit(serial)?.warrantyActive(today()) == true
    /** ضمان جهاز بيخلص في أول N يوم */
    fun warrantiesEnding(days: Int = 30): List<SerialUnit> {
        val limit = try { java.time.LocalDate.now().plusDays(days.toLong()).toString() } catch (t: Throwable) { today() }
        return db.serialUnits.filter { it.warrantyUntil.isNotBlank() && it.warrantyUntil >= today() && it.warrantyUntil <= limit }
            .sortedBy { it.warrantyUntil }
    }

    /** رجوع الجهاز من العميل */
    fun returnSerial(serial: String, note: String = ""): String? {
        beginWrite()?.let { return it }
        val u = serialUnit(serial) ?: return "السيريال مش مسجل"
        if (u.returned) return "الجهاز رجع قبل كده"
        mutate { d0 -> d0.copy(serialUnits = d0.serialUnits.map { if (it.serial == u.serial) it.copy(returnedAt = nowStamp(), note = if (note.isBlank()) it.note else note.trim()) else it }) }
        return writeFailed()
    }

    // ---------- عروض أسعار المشاريع (كاميرات) ----------
    fun quotesLive(): List<ProjectQuote> = db.quotes.sortedByDescending { it.createdAt }
    fun addQuote(q: ProjectQuote, by: User? = null): ProjectQuote {
        var made = q
        mutate { d0 ->
            val no = d0.nextQuoteNo
            made = q.copy(no = no, createdAt = if (q.createdAt.isBlank()) nowStamp() else q.createdAt, by = by?.name ?: q.by)
            d0.copy(quotes = d0.quotes + made, nextQuoteNo = no + 1)
        }
        return made
    }
    /** عرض سعر من سلة البيع: بيسجّل العرض بس — مفيش خصم مخزون ومفيش فاتورة ومفيش قفل للكاشير */
    fun quoteFromCart(lines: List<SaleLine>, customerName: String = "", phone: String = "", note: String = "", by: User? = null): ProjectQuote? {
        val ql = lines.map { QuoteLine(name = it.name, qty = it.qty.toDouble(), unit = it.unitWord.ifBlank { "قطعة" }, unitPrice = it.price, itemId = it.itemId) }
        if (ql.isEmpty()) return null
        return addQuote(ProjectQuote(customerName = customerName.trim(), phone = phone.trim(), lines = ql, note = note.trim()), by)
    }
    fun setQuoteStatus(id: String, status: String, by: User?): String? {
        beginWrite()?.let { return it }
        if (db.quotes.none { it.id == id }) return "عرض السعر مش موجود"
        if (status !in listOf("draft", "accepted", "installed", "canceled")) return "حالة مش معروفة"
        mutate { d0 -> d0.copy(quotes = d0.quotes.map { if (it.id == id) it.copy(status = status) else it }) }
        return writeFailed()
    }
    /** تحويل عرض السعر لأمر تركيب: الأجهزة والكابل والتركيب بينزلوا في الأعمال، والعرض بيتعلّم مقبول */
    fun quoteToWorkOrder(id: String, tech: String, dueAt: String, by: User?): Pair<WorkOrder?, String?> {
        val q = db.quotes.firstOrNull { it.id == id } ?: return null to "عرض السعر مش موجود"
        if (q.status == "installed") return null to "العرض اتحول لأمر شغل قبل كده"
        val works = q.lines.joinToString("، ") { it.name + " × " + it.qty + " " + it.unit } +
            (if (q.installFee > 0) " · تركيب " + q.installFee + " ج.م" else "") +
            (if (q.servicesFee > 0) " · خدمات " + q.servicesFee + " ج.م" else "")
        val made = addWorkOrder(
            WorkOrder(
                kind = "install",
                customerName = q.customerName, phone = q.phone,
                address = q.address, technician = tech, dueAt = dueAt,
                works = works, workWarrantyMonths = 12
            ), by
        )
        if (made.no <= 0) return null to (writeBlockReason() ?: writeFailed() ?: "أمر الشغل ماتعملش — حاول تاني")
        val e = setQuoteStatus(id, "accepted", by)
        if (e != null) return made to ("أمر الشغل اتسجل، بس عرض السعر ماتأكدش: " + e)
        return made to null
    }

    /** أمر تركيب بضغطة من فاتورة بيع: مربوط بالعميل والأصناف والسيريالات، وبقيمة مصنعية */
    fun invoiceToWorkOrder(inv: Invoice, tech: String, dueAt: String, installFee: Double, by: User?): Pair<WorkOrder?, String?> {
        beginWrite()?.let { return null to it }
        if (db.workOrders.any { it.sourceInvoiceId == inv.id }) return null to "الفاتورة دي ليها أمر تركيب قبل كده"
        val fee = Math.round(installFee.coerceAtLeast(0.0) * 100.0) / 100.0
        val works = inv.lines.joinToString("، ") { l ->
            l.name + " × " + l.qty + (if (l.serials.isNotEmpty()) " (سيريال " + l.serials.joinToString("، ") + ")" else "")
        }
        val made = addWorkOrder(WorkOrder(
            kind = "install",
            customerName = inv.customerName.ifBlank { "عميل فاتورة #" + inv.id },
            phone = inv.deliveryPhone,
            technician = tech.trim(), dueAt = dueAt.trim(),
            works = works, items = inv.lines,
            value = fee, sourceInvoiceId = inv.id
        ), by)
        if (made.no <= 0) return null to (writeBlockReason() ?: writeFailed() ?: "أمر التركيب ماتعملش — حاول تاني")
        return made to null
    }

    // ---------- أوامر التركيب والشغل الخارجي وعقود الصيانة (كاميرات) ----------
    val workOrderStatuses = listOf("new", "scheduled", "onway", "working", "done", "canceled")
    fun workOrderStatusLabel(s: String): String = when (s) {
        "new" -> "جديد"
        "scheduled" -> "اتحدد ميعاده"
        "onway" -> "في الطريق"
        "working" -> "بيشتغل"
        "done" -> "خلص"
        "canceled" -> "ملغي"
        else -> s
    }
    fun workOrdersLive(): List<WorkOrder> = db.workOrders.sortedByDescending { it.createdAt }
    fun addWorkOrder(o: WorkOrder, by: User? = null): WorkOrder {
        var made = o
        mutate { d0 ->
            val no = d0.nextWorkOrderNo
            made = o.copy(no = no, createdAt = if (o.createdAt.isBlank()) nowStamp() else o.createdAt, by = by?.name ?: o.by)
            d0.copy(workOrders = d0.workOrders + made, nextWorkOrderNo = no + 1)
        }
        return made
    }
    /** تغيير حالة أمر الشغل: بيسجل وقت الوصول والخروج والتقرير */
    fun setWorkOrderStatus(id: String, status: String, by: User?, arrived: Boolean = false, left: Boolean = false, report: String = ""): String? {
        beginWrite()?.let { return it }
        val o = db.workOrders.firstOrNull { it.id == id } ?: return "أمر الشغل مش موجود"
        if (status !in workOrderStatuses) return "حالة مش معروفة"
        // الإقفال بيتعمل بتحصيل أو بسبب مكتوب — مفيش أمر بيتقفل بالسكوت ووراه شغل اتعمل
        if (status == "done") return "الإقفال بيتعمل من «خلص الشغل — تحصيل» أو «اقفل من غير تحصيل» بسبب"
        if (!o.open && status != "canceled") return "أمر الشغل مقفول (" + workOrderStatusLabel(o.status) + ")"
        val t = nowStamp()
        mutate { d0 ->
            d0.copy(workOrders = d0.workOrders.map { x ->
                if (x.id != id) x else x.copy(
                    status = status,
                    arrivedAt = if (arrived && x.arrivedAt.isBlank()) t else x.arrivedAt,
                    leftAt = if (left) t else x.leftAt,
                    report = if (report.isNotBlank()) report else x.report
                )
            })
        }
        return writeFailed()
    }
    /** أوامر الشغل المتأخرة: ميعادها عدّى ولسه مفتوحة */
    fun workOrdersLate(): List<WorkOrder> = db.workOrders.filter { it.open && it.dueAt.isNotBlank() && it.dueAt.take(10) < today() }
    fun workOrdersForTech(tech: String): List<WorkOrder> =
        db.workOrders.filter { it.technician.trim() == tech.trim() && it.open }.sortedBy { it.dueAt.ifBlank { "9999" } }
    /** قيمة أمر الشغل ونسبة عمولة الفني */
    /** إقفال أمر الشغل بتحصيل: قيمة الشغل = فاتورة بيع حقيقية + قيد في الدرج والتقرير. العمولة بتتحسب من المحصّل. */
    fun collectWorkOrder(id: String, amount0: Double, method: String, by: User?, report: String = ""): Pair<Long, String?> {
        beginWrite()?.let { return 0L to it }
        val o = db.workOrders.firstOrNull { it.id == id } ?: return 0L to "أمر الشغل مش موجود"
        if (o.status == "canceled") return 0L to "الأمر ملغي"
        if (o.invoiceId > 0L) return 0L to "الأمر ده اتحصّل وفاتورته رقم " + o.invoiceId
        val amount = Math.round(amount0.coerceAtLeast(0.0) * 100.0) / 100.0
        if (amount <= 0.004) return 0L to "اكتب قيمة الشغل اللي اتحصّلت"
        if (method !in Pay.all) return 0L to "اختار طريقة الدفع"
        val kindLabel = when (o.kind) { "install" -> "تركيب"; "service" -> "صيانة"; "external" -> "شغل خارجي"; else -> o.kind }
        val label = kindLabel + " — أمر " + o.no + (if (o.customerName.isNotBlank()) " · " + o.customerName else "")
        val line = SaleLine(itemId = "", name = label, price = amount, qty = 1, cost = 0.0)
        val inv = sell(lines = listOf(line), seller = by, method = method, paid = if (Pay.isCash(method)) amount else 0.0)
        if (inv <= 0L) return 0L to (writeBlockReason() ?: writeFailed() ?: "الفاتورة ماتعملتش — حاول تاني")
        mutate { d -> d.copy(workOrders = d.workOrders.map {
            if (it.id != id) it else it.copy(status = "done", invoiceId = inv, collected = amount,
                leftAt = if (it.leftAt.isBlank()) nowStamp() else it.leftAt,
                report = if (report.isNotBlank()) report else it.report)
        }) }
        return inv to writeFailed()
    }

    /** إقفال أمر شغل من غير تحصيل (ضمان أو شغل ما اتحصّلش): سبب إلزامي، مفيش فاتورة ومفيش عمولة،
     *  والسبب بيتكتب في تقرير الأمر مع مين وامتى. بيرجع رسالة الخطأ أو null. */
    fun closeWorkOrderFree(id: String, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        val o = db.workOrders.firstOrNull { it.id == id } ?: return "أمر الشغل مش موجود"
        if (o.status == "canceled") return "الأمر ملغي"
        if (o.status == "done") return "الأمر مقفول خلاص"
        if (o.invoiceId > 0L) return "الأمر ده اتحصّل وفاتورته رقم " + o.invoiceId
        val why = reason.trim()
        if (why.length < 4) return "اكتب سبب الإقفال من غير تحصيل (٤ حروف على الأقل)"
        val stamp = nowStamp().replace('T', ' ').take(16)
        mutate { d -> d.copy(workOrders = d.workOrders.map {
            if (it.id != id) it else it.copy(
                status = "done", collected = 0.0,
                leftAt = if (it.leftAt.isBlank()) nowStamp() else it.leftAt,
                report = listOf(it.report.trim(), "إقفال من غير تحصيل: " + why + " — " + (by?.name ?: "من غير مستخدم") + " " + stamp)
                    .filter { s -> s.isNotBlank() }.joinToString(" · ")
            )
        }) }
        return writeFailed()
    }

    fun setWorkOrderValue(id: String, value: Double, pct: Double): String? {
        beginWrite()?.let { return it }
        if (db.workOrders.none { it.id == id }) return "أمر الشغل مش موجود"
        mutate { d0 -> d0.copy(workOrders = d0.workOrders.map { if (it.id == id) it.copy(value = Math.round(value.coerceAtLeast(0.0) * 100.0) / 100.0, commissionPct = pct.coerceIn(0.0, 100.0)) else it }) }
        return writeFailed()
    }
    /** عمولة كل فني في فترة من أوامر الشغل اللي خلصت */
    fun techCommissions(fromIso: String, toIso: String): Map<String, Double> {
        val f = toIsoDate(fromIso); val t = toIsoDate(toIso)
        return db.workOrders
            // العمولة من المحصّل بس: أمر اتقفل من غير فلوس مفيش عليه عمولة، وقيمة مكتوبة مش فلوس دخلت الدرج
            .filter { it.status == "done" && it.collected > 0.004 && it.commissionPct > 0 && it.createdAt.take(10) >= f && it.createdAt.take(10) <= t }
            .groupBy { if (it.technician.isBlank()) "من غير فني" else it.technician }
            .mapValues { (_, v) -> Math.round(v.sumOf { it.collected * it.commissionPct / 100.0 } * 100.0) / 100.0 }
    }

    /** إنشاء عقد صيانة: لو ليه سعر بيتحصّل فاتورة حقيقية وقيد في الدرج والتقرير. مفيش عقد بسعر من غير فلوس. */
    fun addContract(c: MaintenanceContract, by: User? = null, method: String = Pay.CASH): Pair<String?, Long> {
        beginWrite()?.let { return it to 0L }
        if (c.customerName.isBlank()) return "اكتب اسم العميل" to 0L
        if (c.startDate.isBlank()) return "اكتب تاريخ بداية العقد" to 0L
        val price = Math.round(c.price.coerceAtLeast(0.0) * 100.0) / 100.0
        if (price > 0.004 && method !in Pay.all) return "اختار طريقة الدفع" to 0L
        var inv = 0L
        if (price > 0.004) {
            val line = SaleLine(itemId = "", name = "عقد صيانة " + c.months + " شهر — " + c.customerName.trim(), price = price, qty = 1, cost = 0.0)
            inv = sell(lines = listOf(line), seller = by, method = method, paid = if (Pay.isCash(method)) price else 0.0)
            if (inv <= 0L) return (writeBlockReason() ?: writeFailed() ?: "الفاتورة ماتعملتش — حاول تاني") to 0L
        }
        mutate { d0 -> d0.copy(maintenanceContracts = d0.maintenanceContracts + c.copy(startDate = toIsoDate(c.startDate), invoiceId = inv,
            byName = by?.name ?: "", byId = by?.id ?: "", ts = if (c.ts.isBlank()) nowStamp() else c.ts)) }
        return writeFailed() to inv
    }
    /** عدد أجهزة العقد وزياراته المتضمنة: اختياري، و٠ = مش محدد (الشاشة بتعرض «—» مش صفر) */
    fun setContractShape(id: String, devices: Int, visitsIncluded: Int): String? {
        beginWrite()?.let { return it }
        if (db.maintenanceContracts.none { it.id == id }) return "العقد مش موجود"
        mutate { d0 -> d0.copy(maintenanceContracts = d0.maintenanceContracts.map {
            if (it.id == id) it.copy(devices = devices.coerceAtLeast(0), visitsIncluded = visitsIncluded.coerceAtLeast(0)) else it
        }) }
        return writeFailed()
    }

    fun contractsLive(): List<MaintenanceContract> = db.maintenanceContracts.filter { it.active }.sortedBy { it.renewDate }
    /** عقود محتاجة تجديد خلال عدد أيام (تنبيه قبل التجديد) */
    fun contractsDue(days: Int = 30): List<MaintenanceContract> {
        val limit = java.time.LocalDate.now().plusDays(days.toLong()).toString()
        return contractsLive().filter { it.renewDate.isNotBlank() && it.renewDate <= limit }
    }
    /** تجديد عقد: بينقل بدايته لليوم ويسجله */
    /** تجديد العقد: بيمد التاريخ وبيسجل التحصيل — تجديد من غير فلوس مرفوض. */
    fun renewContract(id: String, by: User?, method: String = Pay.CASH): Pair<String?, Long> {
        beginWrite()?.let { return it to 0L }
        val c = db.maintenanceContracts.firstOrNull { it.id == id } ?: return "العقد مش موجود" to 0L
        val price = Math.round(c.price.coerceAtLeast(0.0) * 100.0) / 100.0
        if (price > 0.004 && method !in Pay.all) return "اختار طريقة الدفع" to 0L
        var inv = 0L
        if (price > 0.004) {
            val line = SaleLine(itemId = "", name = "تجديد عقد صيانة " + c.months + " شهر — " + c.customerName.trim(), price = price, qty = 1, cost = 0.0)
            inv = sell(lines = listOf(line), seller = by, method = method, paid = if (Pay.isCash(method)) price else 0.0)
            if (inv <= 0L) return (writeBlockReason() ?: writeFailed() ?: "الفاتورة ماتعملتش — حاول تاني") to 0L
        }
        val stamp = nowStamp()
        val rec = ContractRenewal(ts = stamp, byName = by?.name ?: "", amount = price, invoiceId = inv, method = method)
        mutate { d0 -> d0.copy(maintenanceContracts = d0.maintenanceContracts.map { if (it.id == id) it.copy(startDate = today(), active = true,
            invoiceId = if (inv > 0L) inv else it.invoiceId, lastRenewedTs = stamp, lastRenewedByName = by?.name ?: "",
            renewals = it.renewals + rec) else it }) }
        return writeFailed() to inv
    }

    // ---------- فيب: عمر الكويل وتنبيه التغيير ----------
    /** تسجيل إن العميل اشترى كويل — منه بنحسب ميعاد التغيير الجاي */
    fun recordCoilSale(coilId: String, customerKey: String, customerName: String = "") {
        if (customerKey.isBlank()) return
        val c = db.coils.firstOrNull { it.id == coilId } ?: return
        mutate { d0 -> d0.copy(coilSales = d0.coilSales + CoilSale(coilId = c.id, coilName = c.name, customerKey = customerKey.trim(), customerName = customerName.trim(), ts = nowStamp())) }
    }
    fun lastCoilSale(customerKey: String): CoilSale? =
        db.coilSales.filter { it.customerKey == customerKey.trim() }.maxByOrNull { it.ts }
    /** ميعاد تغيير الكويل للعميل (آخر كويل + عمره) — بيرجع null لو مالوش سجل */
    fun coilChangeDue(customerKey: String): Pair<CoilSale, String>? {
        val last = lastCoilSale(customerKey) ?: return null
        val life = db.coils.firstOrNull { it.id == last.coilId }?.lifeDays ?: 14
        val day = last.ts.take(10)
        val due = runCatching { java.time.LocalDate.parse(day).plusDays(life.toLong()).toString() }.getOrNull() ?: return null
        return last to due
    }
    /** العملاء اللي كويلهم خلص أو قرب يخلص */
    fun coilChangeAlerts(): List<Triple<String, CoilSale, String>> {
        val t = today()
        val keys = db.coilSales.map { it.customerKey }.distinct()
        return keys.mapNotNull { k ->
            val d = coilChangeDue(k) ?: return@mapNotNull null
            if (d.second <= t) Triple(k, d.first, d.second) else null
        }.sortedBy { it.third }
    }

    // ---------- فيب: السوائل والصلاحية ----------
    fun liquidsLive(): List<VapeLiquid> = db.vapeLiquids.sortedBy { it.expiry.ifBlank { "9999" } }
    fun addVapeLiquid(l: VapeLiquid): String? {
        beginWrite()?.let { return it }
        if (l.name.isBlank()) return "اكتب اسم السائل"
        if (l.bottleMl <= 0.0) return "اكتب حجم الزجاجة بالمل"
        if (l.expiry.isBlank()) return "اكتب تاريخ الانتهاء — مينفعش سائل من غير تاريخ"
        mutate { d0 -> d0.copy(vapeLiquids = d0.vapeLiquids + l.copy(expiry = toIsoDate(l.expiry), madeDate = toIsoDate(l.madeDate))) }
        return writeFailed()
    }
    fun removeVapeLiquid(id: String) = mutate { d0 -> d0.copy(vapeLiquids = d0.vapeLiquids.filter { it.id != id }) }
    /** السوائل اللي هتنتهي خلال عدد أيام */
    fun liquidsExpiring(days: Int): List<VapeLiquid> {
        val limit = java.time.LocalDate.now().plusDays(days.toLong()).toString()
        val t = today()
        return liquidsLive().filter { it.expiry.isNotBlank() && it.expiry >= t && it.expiry <= limit }
    }
    fun liquidsExpired(): List<VapeLiquid> = liquidsLive().filter { it.expiry.isNotBlank() && it.expiry < today() }
    /** ينفع يتباع؟ بيرجع سبب المنع أو null (منع بيع المنتهي) */
    fun liquidBlock(id: String): String? {
        val l = db.vapeLiquids.firstOrNull { it.id == id } ?: return null
        if (l.expiry.isNotBlank() && l.expiry < today()) return "«" + l.name + "» منتهي الصلاحية (" + dmy(l.expiry) + ") — مينفعش يتباع"
        return null
    }
    /** نفس السائل بترتيب الأقدم انتهاءً (FEFO) */
    fun liquidFefo(name: String): List<VapeLiquid> =
        db.vapeLiquids.filter { it.name.trim() == name.trim() }.sortedBy { it.expiry.ifBlank { "9999" } }

    // ---------- فيب: جدول توافق الكويلات ----------
    fun coilsLive(): List<Coil> = db.coils.sortedBy { it.brand + " " + it.model }
    fun addCoil(c: Coil): String? {
        beginWrite()?.let { return it }
        if (c.name.isBlank()) return "اكتب اسم الكويل"
        if (c.ohm <= 0.0) return "اكتب مقاومة الكويل بالأوم"
        mutate { d0 -> d0.copy(coils = d0.coils + c) }
        return writeFailed()
    }
    fun updateCoil(c: Coil): String? {
        beginWrite()?.let { return it }
        if (c.name.isBlank()) return "اكتب اسم الكويل"
        mutate { d0 -> d0.copy(coils = d0.coils.map { if (it.id == c.id) c else it }) }
        return writeFailed()
    }
    fun removeCoil(id: String) = mutate { d0 -> d0.copy(coils = d0.coils.filter { it.id != id }) }
    /** الكويلات اللي بتركب على موديل جهاز معين */
    fun coilsFor(deviceModel: String): List<Coil> {
        val m = deviceModel.trim()
        if (m.isBlank()) return emptyList()
        return coilsLive().filter { c -> c.devices.any { it.trim() == m } }
    }
    /** الأجهزة اللي الكويل بيركب عليها */
    fun devicesFor(coilId: String): List<String> = db.coils.firstOrNull { it.id == coilId }?.devices ?: emptyList()
    /** الكويل متوافق مع الأجهزة اللي في الفاتورة؟ بيرجع سبب الرفض أو null */
    fun coilMismatch(coilId: String, deviceModels: List<String>): String? {
        val c = db.coils.firstOrNull { it.id == coilId } ?: return "الكويل مش مسجل في جدول التوافق"
        if (deviceModels.isEmpty()) return null
        val ok = deviceModels.any { m -> c.devices.any { it.trim() == m.trim() } }
        if (ok) return null
        return "الكويل «" + c.name + "» مش متوافق مع " + deviceModels.joinToString("، ") + " — الموديل مختلف"
    }

    // ---------- التوصيل ----------
    /** حالات طلب التوصيل بالترتيب */
    val deliveryStatuses = listOf("new", "ready", "onway", "delivered", "returned")
    fun deliveryStatusLabel(s: String): String = when (s) {
        "new" -> "جديد"
        "ready" -> "جاهز"
        "onway" -> "في الطريق"
        "delivered" -> "اتسلم"
        "returned" -> "مرتجع"
        else -> s
    }
    fun deliveriesLive(): List<DeliveryOrder> = db.deliveries.sortedByDescending { it.createdAt }
    fun deliveriesByStatus(s: String): List<DeliveryOrder> = deliveriesLive().filter { it.status == s }
    /** السعر المقترح لمنطقة — اقتراح بس، مش ثابت ولا إجباري */
    fun deliverySuggest(area: String): Double = db.settings.deliveryAreaFees[area] ?: 0.0
    /** إضافة طلب توصيل جديد: بيدّيه رقم ووقت */
    fun addDelivery(o: DeliveryOrder, by: User? = null): DeliveryOrder {
        var made = o
        mutate { d0 ->
            val no = d0.nextDeliveryNo
            made = o.copy(no = no, createdAt = if (o.createdAt.isBlank()) nowStamp() else o.createdAt, by = by?.name ?: o.by)
            d0.copy(deliveries = d0.deliveries + made, nextDeliveryNo = no + 1)
        }
        return made
    }
    /** تغيير حالة الطلب: بيسجل وقت الخروج والتسليم والرجوع. بيرجع رسالة الخطأ أو null */
    fun setDeliveryStatus(id: String, status: String, by: User?, rep: String = ""): String? {
        beginWrite()?.let { return it }
        val o = db.deliveries.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (status !in deliveryStatuses) return "حالة مش معروفة"
        if (!o.open) return "الطلب مقفول (" + deliveryStatusLabel(o.status) + ") ومش بيتغير"
        if (status == "onway" && rep.isBlank() && o.repName.isBlank()) return "حدد المندوب أو العربية قبل الخروج"
        val t = nowStamp()
        mutate { d0 ->
            d0.copy(deliveries = d0.deliveries.map { x ->
                if (x.id != id) x else x.copy(
                    status = status,
                    repName = if (rep.isNotBlank()) rep else x.repName,
                    outAt = if (status == "onway" && x.outAt.isBlank()) t else x.outAt,
                    deliveredAt = if (status == "delivered") t else x.deliveredAt,
                    returnedAt = if (status == "returned") t else x.returnedAt
                )
            })
        }
        return writeFailed()
    }
    /** أداء كل مندوب في فترة: المتسلم والمرتجع والرسوم */
    fun repStats(fromIso: String, toIso: String): Map<String, RepStat> {
        val f = toIsoDate(fromIso); val t = toIsoDate(toIso)
        val list = db.deliveries.filter { it.createdAt.take(10) >= f && it.createdAt.take(10) <= t }
        return list.groupBy { if (it.repName.isBlank()) "من غير مندوب" else it.repName }
            .mapValues { (_, v) ->
                RepStat(
                    delivered = v.count { it.status == "delivered" },
                    returned = v.count { it.status == "returned" },
                    fees = Math.round(v.filter { it.status == "delivered" || it.status == "returned" }.sumOf { it.fee } * 100.0) / 100.0
                )
            }
    }

    /** أسعار المناطق: اقتراح بيتعرض للكاشير، مش إجباري ولا ثابت */
    fun setDeliveryAreaFee(area: String, fee: Double) {
        val a = area.trim()
        if (a.isBlank()) return
        val f = Math.round(fee.coerceAtLeast(0.0) * 100.0) / 100.0
        mutate { d0 -> d0.copy(settings = d0.settings.copy(deliveryAreaFees = d0.settings.deliveryAreaFees + (a to f))) }
    }
    fun removeDeliveryAreaFee(area: String) {
        mutate { d0 -> d0.copy(settings = d0.settings.copy(deliveryAreaFees = d0.settings.deliveryAreaFees - area)) }
    }

    /** خروج البضاعة مع المندوب: بتخرج من المخزون لـ«في الطريق» لحد توقيع المستلم (الجملة) */
    fun dispatchDeliveryStock(id: String, by: User?): String? {
        beginWrite()?.let { return it }
        val o = db.deliveries.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (o.dispatched) return "البضاعة خرجت قبل كده"
        if (o.items.isEmpty()) return "الطلب مالوش أصناف — التوصيل بالبضاعة محتاج بنود"
        val miss = o.items.firstOrNull { l ->
            val it0 = db.items.firstOrNull { it.id == l.itemId }
            it0 == null || (!it0.noStock && it0.qty < l.qty * l.scale.coerceAtLeast(1))
        }
        if (miss != null) return "«" + miss.name + "» مش متوفر بالكمية دي في المخزن"
        mutate { d0 ->
            val items = d0.items.map { i ->
                val l = o.items.filter { it.itemId == i.id }
                if (l.isEmpty() || i.noStock) i
                else {
                    val take = l.sumOf { it.qty * it.scale.coerceAtLeast(1) }
                    i.copy(qty = (i.qty - take).coerceAtLeast(0), transitQty = i.transitQty + take)
                }
            }
            d0.copy(items = items, deliveries = d0.deliveries.map { if (it.id == id) it.copy(dispatched = true) else it })
        }
        return writeFailed()
    }

    /** توقيع المستلم: البضاعة بتخرج من «في الطريق» وتتحسب مبيعات */
    fun settleDeliveryStock(id: String, by: User?): String? {
        beginWrite()?.let { return it }
        val o = db.deliveries.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (!o.dispatched) return "البضاعة لسه ما خرجتش"
        if (o.stockSettled) return "الطلب اتقفل مخزنيًا قبل كده"
        mutate { d0 ->
            val items = d0.items.map { i ->
                val l = o.items.filter { it.itemId == i.id }
                if (l.isEmpty() || i.noStock) i
                else {
                    val q = l.sumOf { it.qty * it.scale.coerceAtLeast(1) }
                    i.copy(transitQty = (i.transitQty - q).coerceAtLeast(0), soldCount = i.soldCount + l.sumOf { it.qty })
                }
            }
            d0.copy(items = items, deliveries = d0.deliveries.map { if (it.id == id) it.copy(stockSettled = true) else it })
        }
        return writeFailed()
    }

    /** رجوع البضاعة مع المندوب: بترجع للمخزون تاني */
    fun returnDeliveryStock(id: String, by: User?): String? {
        beginWrite()?.let { return it }
        val o = db.deliveries.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (!o.dispatched) return "البضاعة لسه ما خرجتش"
        if (o.stockSettled) return "الطلب اتقفل مخزنيًا قبل كده"
        mutate { d0 ->
            val items = d0.items.map { i ->
                val l = o.items.filter { it.itemId == i.id }
                if (l.isEmpty() || i.noStock) i
                else {
                    val q = l.sumOf { it.qty * it.scale.coerceAtLeast(1) }
                    i.copy(transitQty = (i.transitQty - q).coerceAtLeast(0), qty = i.qty + q)
                }
            }
            d0.copy(items = items, deliveries = d0.deliveries.map { if (it.id == id) it.copy(stockSettled = true) else it })
        }
        return writeFailed()
    }

    /** اللي مع كل مندوب كاش من الطلبات المتسلمة (تحصيل عند الاستلام) ولسه ما اتقفلش */
    fun repCash(): Map<String, Double> = db.deliveries
        .filter { it.status == "delivered" && it.payment == "cod" && !it.settled }
        .groupBy { if (it.repName.isBlank()) "من غير مندوب" else it.repName }
        .mapValues { (_, v) -> Math.round(v.sumOf { it.total } * 100.0) / 100.0 }

    // ---------- شرائح أسعار الجملة وحد الائتمان ----------
    fun tierNames(): List<String> = if (db.settings.tierNames.size == 4) db.settings.tierNames else listOf("تجزئة", "نص جملة", "جملة", "جملة خاصة")
    fun setTierName(index: Int, name: String): String? {
        beginWrite()?.let { return it }
        if (index !in 0..3) return "الشريحة غلط"
        if (name.isBlank()) return "اكتب اسم الشريحة"
        val names = tierNames().toMutableList()
        names[index] = name.trim()
        mutate { d -> d.copy(settings = d.settings.copy(tierNames = names)) }
        return writeFailed()
    }
    /** سعر الصنف لشريحة: 0 = تجزئة، والباقي بيرجع لسعر التجزئة لو الشريحة مش متسعّرة */
    fun priceForTier(item: Item, tier: Int): Double {
        if (tier !in 1..3) return item.salePrice
        val p = item.tierPrices.getOrNull(tier - 1) ?: 0.0
        return if (p > 0.0) p else item.salePrice
    }
    fun customerTier(customerId: String): Int = db.customers.firstOrNull { it.id == customerId }?.tier ?: 0
    fun priceForCustomer(item: Item, customerId: String): Double = priceForTier(item, customerTier(customerId))
    fun setCustomerTier(id: String, tier: Int): String? {
        beginWrite()?.let { return it }
        if (tier !in 0..3) return "الشريحة لازم تكون من ٠ لـ ٣"
        if (db.customers.none { it.id == id }) return "العميل مش موجود"
        mutate { d -> d.copy(customers = d.customers.map { if (it.id == id) it.copy(tier = tier) else it }) }
        return writeFailed()
    }
    fun setItemTierPrices(id: String, prices: List<Double>): String? {
        beginWrite()?.let { return it }
        if (db.items.none { it.id == id }) return "الصنف مش موجود"
        mutate { d -> d.copy(items = d.items.map { if (it.id == id) it.copy(tierPrices = prices.take(3).map { p -> p.coerceAtLeast(0.0) }) else it }) }
        return writeFailed()
    }
    /** تحذير حد الائتمان: رسالة لو التجاوز، أو null لو مسموح (البيع بيتم والمدير هو اللي يسمح) */
    fun creditWarning(customerId: String, extra: Double): String? {
        val c = db.customers.firstOrNull { it.id == customerId } ?: return null
        if (c.limit <= 0.0) return null
        val bal = balanceAsOf(customerId, nowStamp())
        if (bal + extra <= c.limit + 0.001) return null
        return "العميل " + c.name + " عدّى حد الائتمان: عليه " + String.format(java.util.Locale.ROOT, "%.2f", bal) + " والحد " + String.format(java.util.Locale.ROOT, "%.2f", c.limit) + " — البيع هيكمّل، ده تحذير بس"
    }

    // ---------- P0-4: المحافظ الإلكترونية (درج مستقل) ----------
    fun walletNames(): List<Pair<String, String>> = listOf("vodafone" to "فودافون كاش", "instapay" to "إنستاباي", "bank" to "بنك/تحويل بنكي")
    fun walletLabel(w: String): String = walletNames().firstOrNull { it.first == w }?.second ?: w
    fun walletMovesOf(date: String = reportDay()): List<WalletMove> =
        db.walletMoves.filter { dayKey(it.workDay, it.ts.take(10)) == date }.sortedByDescending { it.id }

    /**
     * رصيد المحفظة: مبيعات وتحصيلات بالطريقة + إيداعات وعمولات − سحوبات − مصروفات مدفوعة منها.
     * الدرج الكاش مابيدخلش في الحساب ده خالص. date فاضي = الرصيد كله من أول ما بدأت.
     */
    fun walletBalance(wallet: String, date: String = ""): Double {
        val sales = (if (date.isBlank()) db.invoices.filter { it.status != "return" } else salesOf(date))
            .sumOf { it.viaMethod(wallet) + it.commVia(wallet) }
        val colls = (if (date.isBlank()) db.collections.filter { it.kind == "collect" || it.kind == "overpay" } else collectionsOf(date))
            .filter { it.method == wallet }.sumOf { it.amount }
        val moves = (if (date.isBlank()) db.walletMoves else walletMovesOf(date)).filter { it.wallet == wallet }
        val exp = (if (date.isBlank()) db.expenses else expensesOf(date)).filter { it.paidFrom == wallet }.sumOf { it.amount }
        val bal = sales + colls + moves.filter { it.kind == "deposit" }.sumOf { it.amount + it.commission } -
            moves.filter { it.kind == "withdraw" }.sumOf { it.amount } - exp
        return Math.round(bal * 100.0) / 100.0
    }

    /** حركة محفظة: إيداع عندنا أو سحب للعميل. مابيلمسش الدرج ولا بيطلب وردية كاش */
    fun walletMove(wallet: String, kind: String, amount: Double, commission: Double = 0.0,
                   customerName: String = "", phone: String = "", by: User?, note: String = ""): String? {
        beginWrite()?.let { return it }
        if (by == null || !by.allows("wallet.drawer")) return "المحافظ الإلكترونية مش مسموحة لك — كلم المدير"
        if (walletNames().none { it.first == wallet }) return "اختار المحفظة"
        if (kind != "deposit" && kind != "withdraw") return "نوع الحركة غلط"
        val amt = Math.round(amount * 100.0) / 100.0
        val comm = Math.round(commission.coerceAtLeast(0.0) * 100.0) / 100.0
        if (amt <= 0.004) return "اكتب المبلغ"
        if (kind == "withdraw") {
            val bal = walletBalance(wallet)
            if (amt > bal + 0.004) return "اللي في " + walletLabel(wallet) + " " + money(bal) + " ج.م بس — ناقص " + money(amt - bal) + " ج.م"
        }
        mutate { d ->
            val id = (d.walletMoves.maxOfOrNull { it.id } ?: 0L) + 1
            d.copy(walletMoves = d.walletMoves + WalletMove(id, nowStamp(), wallet, kind, amt, comm,
                customerName.trim(), phone.trim(), by?.name ?: "", note.trim(), workDay()))
        }
        return writeFailed()
    }

    // ---------- P0-4: شراء مستعمل من عميل ----------
    fun usedBuys(): List<UsedBuy> = db.usedBuys.sortedByDescending { it.id }

    /** شراء جهاز مستعمل: بيانات البائع والجهاز، والمبلغ بيخرج من الدرج كمصروف «شراء مستعمل»، والجهاز يدخل المخزون ناقص سعر */
    fun buyUsed(sellerName: String, sellerPhone: String, sellerIdNo: String, itemName: String, imei: String,
                condition: String, amount: Double, by: User?, note: String = "", paidFrom: String = Pay.CASH): Pair<String, String?> {
        beginWrite()?.let { return "" to it }
        if (by == null || !by.allows("scrap.buy")) return "" to "شراء المستعمل مش مسموحلك — كلم المدير"
        if (sellerName.isBlank()) return "" to "اكتب اسم البائع"
        if (sellerPhone.isBlank()) return "" to "اكتب تليفون البائع"
        if (itemName.isBlank()) return "" to "اكتب اسم الجهاز"
        val amt = Math.round(amount * 100.0) / 100.0
        if (amt <= 0.004) return "" to "اكتب سعر الشراء"
        val desc = "شراء مستعمل — " + itemName.trim() + (if (imei.isBlank()) "" else " · " + imei.trim()) + " من " + sellerName.trim()
        addExpense("شراء مستعمل", amt, desc + (if (note.isBlank()) "" else " · " + note), by, paidFrom, sellerName.trim())?.let { return "" to it }
        val expId = db.expenses.lastOrNull()?.id ?: 0L
        val it0 = runCatching { addItem(itemName.trim(), "أخرى", 0.0, amt, today(), 1, 1, barcode = imei.trim()) }.getOrNull() ?: return "خطأ" to lastGuard
        upsertItem(it0.copy(needsCompletion = true))
        var id = 0L
        mutate { d ->
            id = (d.usedBuys.maxOfOrNull { it.id } ?: 0L) + 1
            d.copy(usedBuys = d.usedBuys + UsedBuy(id, nowStamp(), today(), sellerName.trim(), sellerPhone.trim(), sellerIdNo.trim(),
                itemName.trim(), imei.trim(), condition.trim(), amt, by?.name ?: "", workDay(), expId, it0.id))
        }
        writeFailed()?.let { return "" to it }
        return id.toString() to null
    }

    // ---------- شراء كسر الذهب من العملاء ----------
    /** شراء كسر: بيتسجل باسم البائع، والمبلغ بيخرج من الدرج كمصروف «شراء كسر» */
    fun buyScrap(sellerName: String, sellerPhone: String, sellerIdNo: String, karat: Int, weightG: Double,
                 gramPrice: Double, by: User?, note: String = "", paidFrom: String = Pay.CASH): String? {
        beginWrite()?.let { return it }
        if (sellerName.isBlank()) return "اكتب اسم البائع"
        weightProblem(weightG, "وزن الكسر")?.let { return it }
        if (weightG <= 0) return "اكتب الوزن بالجرام"
        if (badNum(gramPrice) || gramPrice <= 0) return "اكتب سعر الجرام"
        karatProblem(karat)?.let { return it }
        val amount = Math.round(weightG * gramPrice * 100.0) / 100.0
        val err = addExpense("شراء كسر", amount, "كسر عيار " + karat + " — " + sellerName.trim() + (if (note.isBlank()) "" else " · " + note), by, paidFrom, sellerName.trim())
        if (err != null) return err
        val expId = db.expenses.lastOrNull()?.id ?: 0L
        mutate { d -> d.copy(scrapBuys = d.scrapBuys + ScrapBuy((d.scrapBuys.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(),
            sellerName.trim(), sellerPhone.trim(), sellerIdNo.trim(), karat, weightG, gramPrice, amount, note.trim(), by?.name ?: "", workDay(), false, expId)) }
        return writeFailed()
    }
    // ---------- هالك الذهب بالجرام ورصيد الجرامات لكل عيار ----------
    fun goldWastes(): List<GoldWaste> = db.goldWastes.sortedByDescending { it.id }

    /** تسجيل هالك ذهب بالجرام: العيار والوزن والسبب إلزاميين، والصلاحية مطلوبة */
    fun recordGoldWaste(karat: Int, weightG: Double, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        karatProblem(karat)?.let { return it }
        if (badNum(weightG)) return "وزن الهالك مش رقم صحيح"
        weightProblem(weightG, "وزن الهالك")?.let { return it }
        if (weightG <= 0) return "اكتب وزن الهالك بالجرام"
        if (reason.isBlank()) return "اكتب سبب الهالك — مفيش هالك من غير سبب مكتوب"
        if (by != null && !by.allows("gold.waste")) return "تسجيل هالك الذهب مش مسموحلك — كلم المدير"
        mutate { d -> d.copy(goldWastes = d.goldWastes + GoldWaste((d.goldWastes.maxOfOrNull { it.id } ?: 0L) + 1,
            nowStamp(), workDay(), karat, weightG, reason.trim(), by?.name ?: "")) }
        return writeFailed()
    }

    /** إجمالي هالك الجرامات لعيار (أو للكل لو 0) */
    fun goldWasteGrams(karat: Int = 0): Double = Math.round(db.goldWastes.filter { karat <= 0 || it.karat == karat }
        .sumOf { it.weightG } * 1000.0) / 1000.0

    /**
     * رصيد الجرامات لكل عيار مقابل الجرد:
     * وزن القطع اللي النظام شايفها في المحل، وكسر المحل اللي لسه مااتسلمش، وهالك الجرامات المسجل،
     * واللي اتعده فعلًا في ورقة الجرد الشغالة (لو فيه جرد شغال) والفرق.
     * الجرامات بتتحسب من وزن القطعة × الكمية، فبتفضل صح مهما كانت وحدة الصنف.
     */
    fun goldGramBalance(): List<GoldKaratRow> {
        val sc = db.stocktake
        val karats = sortedSetOf<Int>()
        val stock = HashMap<Int, Double>()
        val counted = HashMap<Int, Double>()
        val hasCount = HashMap<Int, Boolean>()
        liveItems.filter { it.isGold }.forEach { i ->
            val k = i.karat; karats.add(k)
            stock[k] = (stock[k] ?: 0.0) + qtyAt(i, "shop").toDouble() / i.scale * i.weightG
            val e = sc?.entries?.get(i.id)
            if (e != null) { counted[k] = (counted[k] ?: 0.0) + e.counted.toDouble() / i.scale * i.weightG; hasCount[k] = true }
        }
        val scrap = scrapByKarat(); karats.addAll(scrap.keys)
        val waste = db.goldWastes.groupBy { it.karat }.mapValues { (_, v) -> v.sumOf { it.weightG } }; karats.addAll(waste.keys)
        fun r3(v: Double) = Math.round(v * 1000.0) / 1000.0
        return karats.map { k -> GoldKaratRow(k, r3(stock[k] ?: 0.0), r3(scrap[k] ?: 0.0), r3(waste[k] ?: 0.0),
            r3(counted[k] ?: 0.0), hasCount[k] == true) }
    }

    fun scrapBuys(): List<ScrapBuy> = db.scrapBuys.sortedByDescending { it.id }
    /** الكسر اللي لسه مااتسلمش للمورد: الوزن الكلي ولكل عيار */
    fun scrapOpenWeight(): Double = Math.round(db.scrapBuys.filter { !it.settledToSupplier }.sumOf { it.weightG } * 1000.0) / 1000.0
    fun scrapByKarat(): Map<Int, Double> = db.scrapBuys.filter { !it.settledToSupplier }
        .groupBy { it.karat }.mapValues { (_, v) -> Math.round(v.sumOf { it.weightG } * 1000.0) / 1000.0 }
    /** تسليم الكسر للمورد: بيعلّم السطور مسلّمة ويسجل الفرق في الوزن */
    fun settleScrapToSupplier(supplier: String, deliveredWeight: Double, by: User?): String? {
        beginWrite()?.let { return it }
        val open = db.scrapBuys.filter { !it.settledToSupplier }
        if (open.isEmpty()) return "مفيش كسر مفتوح"
        if (deliveredWeight <= 0) return "اكتب الوزن اللي اتسلم"
        mutate { d -> d.copy(scrapBuys = d.scrapBuys.map { if (it.settledToSupplier) it else it.copy(settledToSupplier = true) }) }
        return writeFailed()
    }

    // ---------- خط سير المندوبين ----------
    fun dayName(d: java.time.DayOfWeek): String = when (d) {
        java.time.DayOfWeek.SATURDAY -> "السبت"; java.time.DayOfWeek.SUNDAY -> "الحد"
        java.time.DayOfWeek.MONDAY -> "الاتنين"; java.time.DayOfWeek.TUESDAY -> "الثلاث"
        java.time.DayOfWeek.WEDNESDAY -> "الأربع"; java.time.DayOfWeek.THURSDAY -> "الخميس"
        else -> "الجمعة"
    }
    fun todayDayName(): String = try { dayName(java.time.LocalDate.now().dayOfWeek) } catch (t: Throwable) { "" }
    fun delegateRoutes(): List<DelegateRoute> = db.delegateRoutes.sortedBy { it.delegate }
    fun routeFor(delegate: String): DelegateRoute? = db.delegateRoutes.firstOrNull { it.delegate == delegate.trim() }
    /** حفظ خط سير مندوب: أيام ومناطق. لو مفيش أيام بيرجع رسالة */
    fun setDelegateRoute(delegate: String, days: List<String>, areas: List<String>, note: String, by: User?): String? {
        beginWrite()?.let { return it }
        val d = delegate.trim()
        if (d.isBlank()) return "اكتب اسم المندوب"
        if (days.isEmpty()) return "اختار يوم مرور واحد على الأقل"
        val row = DelegateRoute((db.delegateRoutes.maxOfOrNull { it.id } ?: 0L) + 1, d, days.distinct(), areas.filter { it.isNotBlank() }, note.trim(), true, by?.name ?: "", nowStamp())
        mutate { dd ->
            val exists = dd.delegateRoutes.any { it.delegate == d }
            dd.copy(delegateRoutes = if (exists) dd.delegateRoutes.map { if (it.delegate == d) row.copy(id = it.id) else it } else dd.delegateRoutes + row)
        }
        return writeFailed()
    }
    fun removeDelegateRoute(delegate: String) {
        mutate { dd -> dd.copy(delegateRoutes = dd.delegateRoutes.filter { it.delegate != delegate.trim() }) }
    }
    /** مين بيغطي النهاردة */
    fun routesToday(): List<DelegateRoute> = delegateRoutes().filter { it.active && todayDayName() in it.days }

    // ---------- أمانة: بضاعة مع مندوب أو فني بتتسوّى كاش ورجوع ----------
    data class ConsignReq(val itemId: String, val qty: Int)
    /** تسليم أمانة: البضاعة بتخرج من المخزون ومعاها تكلفتها، والمستند بيتسجل باسم اللي خدها */
    fun giveConsignment(holder: String, lines: List<ConsignReq>, by: User?, from: String = "shop", note: String = ""): Pair<String?, Long?> {
        val h = holder.trim()
        if (h.isBlank()) return "اكتب اسم اللي هياخد الأمانة" to null
        if (lines.isEmpty()) return "مفيش سطور في الأمانة" to null
        val need = mutableMapOf<String, Int>()
        lines.forEach { need[it.itemId] = (need[it.itemId] ?: 0) + it.qty }
        need.forEach { (id, q) ->
            if (q <= 0) return "فيه سطر بكمية صفر" to null
            val it0 = db.items.firstOrNull { it.id == id } ?: return "الصنف مش موجود" to null
            if (q > qtyAt(it0, from)) return ("الكمية أكبر من اللي في " + placeName(from) + " — " + it0.name + ": " + it0.stockText(qtyAt(it0, from))) to null
        }
        val cid = (db.consignments.maxOfOrNull { it.id } ?: 0L) + 1
        mutate { d ->
            var items = d.items
            var ls = d.layers
            var nextL = d.nextLayer
            val cl = mutableListOf<VanOrderLine>()
            lines.filter { it.qty > 0 }.forEach { r ->
                val it0 = items.firstOrNull { it.id == r.itemId }
                if (it0 != null) {
                    val (l2, n2) = fifoMove(ls, nextL, it0.id, r.qty, it0.buyPrice)
                    ls = l2
                    nextL = n2
                    items = items.map { x -> if (x.id != it0.id) x else withQty(x, from, qtyAt(x, from) - r.qty) }
                    cl += VanOrderLine(it0.id, it0.name, r.qty, it0.scale, it0.unitWord, it0.buyPrice)
                }
            }
            d.copy(items = items, layers = ls, nextLayer = nextL,
                consignments = d.consignments + Consignment(cid, nowStamp(), h, from, cl, false, "", emptyMap(), 0.0, by?.name ?: "", "", note.trim()))
        }
        return null to cid
    }
    fun consignment(id: Long): Consignment? = db.consignments.firstOrNull { it.id == id }
    fun consignmentsOpen(): List<Consignment> = db.consignments.filter { !it.settled }.sortedByDescending { it.id }
    fun consignments(): List<Consignment> = db.consignments.sortedByDescending { it.id }
    /** اللي لسه مع المندوب من الأمانة (بالقطع) */
    fun consignmentOutstanding(c: Consignment): Int =
        c.lines.sumOf { it.qty } - c.returnedQty.values.sum()
    /** قيمة الأمانة بسعر التكلفة */
    fun consignmentValue(c: Consignment): Double =
        Math.round(c.lines.sumOf { it.qty * it.cost / it.scale.coerceAtLeast(1) } * 100.0) / 100.0
    /** تسوية أمانة: اللي رجع بيتحط تاني في المخزون بتكلفته، والكاش بيتحول إيداع في الدرج */
    fun settleConsignment(id: Long, returned: Map<String, Int>, cash: Double, by: User?, note: String = ""): String? {
        beginWrite()?.let { return it }
        val c = consignment(id) ?: return "الأمانة مش موجودة"
        if (c.settled) return "الأمانة دي متسوّاة خلاص"
        val cashV = Math.round(cash * 100.0) / 100.0
        if (cashV < 0) return "الكاش مينفعش يكون أقل من صفر"
        val back = returned.filter { e -> e.value > 0 }
        back.forEach { (iid, q) ->
            val line = c.lines.firstOrNull { it.itemId == iid }
            if (line == null) return "الصنف " + iid + " مش في الأمانة دي"
            if (q > line.qty) return "الرجوع أكبر من اللي خده " + line.itemName
        }
        mutate { d ->
            var items = d.items
            var ls = d.layers
            var nextL = d.nextLayer
            back.forEach { (iid, q) ->
                val it0 = items.firstOrNull { it.id == iid }
                if (it0 != null) {
                    items = items.map { x -> if (x.id != iid) x else withQty(x, c.from, qtyAt(x, c.from) + q) }
                    ls = ls + CostLayer(nextL, iid, nowStamp(), q, q, c.lines.firstOrNull { it.itemId == iid }?.cost ?: it0.buyPrice, c.from)
                    nextL += 1
                }
            }
            d.copy(items = items, layers = ls, nextLayer = nextL,
                drawerDeposits = if (cashV > 0) d.drawerDeposits + DrawerDeposit(d.nextDrawerDeposit, nowStamp(), cashV,
                    "تحصيل أمانة — " + c.holder + (if (note.isBlank()) "" else " · " + note), by?.id ?: "", by?.name ?: "", workDay()) else d.drawerDeposits,
                nextDrawerDeposit = if (cashV > 0) d.nextDrawerDeposit + 1 else d.nextDrawerDeposit,
                consignments = d.consignments.map {
                    if (it.id != id) it else it.copy(settled = true, settledAt = nowStamp(), returnedQty = back, cash = cashV, settledBy = by?.name ?: "")
                })
        }
        return writeFailed()
    }

    // ---------- عهدة نقدية للمندوب ----------
    /** رصيد العهدة اللي مع المندوب */
    fun repFloatBalance(rep: String): Double {
        val r = rep.trim()
        val out = db.repFloats.filter { it.rep == r && it.kind == "out" }.sumOf { it.amount }
        val back = db.repFloats.filter { it.rep == r && it.kind == "in" }.sumOf { it.amount }
        return Math.round((out - back) * 100.0) / 100.0
    }
    fun repFloats(rep: String? = null): List<RepFloat> =
        db.repFloats.filter { rep == null || it.rep == rep.trim() }.sortedByDescending { it.id }
    /** تسليم عهدة للمندوب: بتخرج من الدرج كمصروف «عهدة مندوب»، فبتخضع لنفس بوابات الدرج */
    fun giveRepFloat(rep: String, amount: Double, by: User?, note: String = ""): String? {
        beginWrite()?.let { return it }
        val r = rep.trim()
        if (r.isBlank()) return "اكتب اسم المندوب"
        if (amount <= 0) return "اكتب المبلغ"
        val err = addExpense("عهدة مندوب", amount, "عهدة لـ " + r + (if (note.isBlank()) "" else " · " + note), by, Pay.CASH, r)
        if (err != null) return err
        val expId = db.expenses.lastOrNull()?.id ?: 0L
        mutate { d -> d.copy(repFloats = d.repFloats + RepFloat((d.repFloats.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), r, amount, "out", by?.name ?: "", note.trim(), expId)) }
        return writeFailed()
    }
    /** رجوع عهدة من المندوب: بتتحول إيداع في الدرج، وبتنقص من العهدة اللي معاه */
    fun returnRepFloat(rep: String, amount: Double, by: User?, note: String = ""): String? {
        beginWrite()?.let { return it }
        val r = rep.trim()
        if (r.isBlank()) return "اكتب اسم المندوب"
        if (amount <= 0) return "اكتب المبلغ"
        val have = repFloatBalance(r)
        if (amount > have + 0.001) return "العهدة اللي مع " + r + " هي " + String.format(java.util.Locale.ROOT, "%.2f", have) + " ج.م بس"
        mutate { d ->
            d.copy(drawerDeposits = d.drawerDeposits + DrawerDeposit(d.nextDrawerDeposit, nowStamp(), amount,
                    "رجوع عهدة — " + r + (if (note.isBlank()) "" else " · " + note), by?.id ?: "", by?.name ?: "", workDay()),
                nextDrawerDeposit = d.nextDrawerDeposit + 1,
                repFloats = d.repFloats + RepFloat((d.repFloats.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), r, amount, "in", by?.name ?: "", note.trim(), 0L))
        }
        return writeFailed()
    }
    /** عمولة المندوب على التحصيل في فترة (نسبة من الإعدادات) */
    fun repCommission(rep: String, fromIso: String, toIso: String): Double {
        val pct = db.settings.repCommissionPct
        if (pct <= 0.0) return 0.0
        val r = rep.trim()
        val collected = db.deliveries.filter {
            it.status == "delivered" && it.payment == "cod" &&
                (if (it.repName.isBlank()) "من غير مندوب" else it.repName) == r &&
                it.deliveredAt >= fromIso && it.deliveredAt <= toIso
        }.sumOf { it.total }
        return Math.round(collected * pct / 100.0 * 100.0) / 100.0
    }

    /** تقفيل درج مندوب مع ورديته: بيسجل المبلغ وبيعلّم طلباته مقفولة. بيرجع رسالة للكاشير */
    fun settleRepCash(rep: String, by: User?): String {
        val orders = db.deliveries.filter {
            it.status == "delivered" && it.payment == "cod" && !it.settled &&
                (if (it.repName.isBlank()) "من غير مندوب" else it.repName) == rep
        }
        if (orders.isEmpty()) return "مفيش فلوس مستحقة على المندوب ده"
        val ids = orders.map { it.id }.toSet()
        val amount = Math.round(orders.sumOf { it.total } * 100.0) / 100.0
        val ok = mutate { d0 ->
            d0.copy(
                deliveries = d0.deliveries.map { if (it.id in ids) it.copy(settled = true) else it },
                repSettlements = d0.repSettlements + RepSettlement(
                    rep = rep, amount = amount, orders = orders.size, ts = nowStamp(), by = by?.name ?: ""
                )
            )
        }
        if (!ok) return writeFailed() ?: "درج المندوب ماتقفلش — حاول تاني"
        return "اتقفل درج " + rep + " على " + String.format(java.util.Locale.ROOT, "%.2f", amount) + " ج.م (" + orders.size + " طلب)"
    }

    /** طلب توصيل لطلب مسبق (حلويات): ميعاد التوصيل مربوط بميعاد التسليم، والباقي بيتحصّل عند الاستلام */
    fun addPreorderDelivery(p: Preorder, fee: Double, rep: String, by: User?): DeliveryOrder {
        val due = if (p.dueDate.isBlank()) "" else toIsoDate(p.dueDate) + "T" + (if (p.dueTime.isBlank()) "00:00" else p.dueTime) + ":00"
        return addDelivery(
            DeliveryOrder(
                customerName = p.customer,
                address = DeliveryAddress(phone = p.phone),
                fee = fee.coerceAtLeast(0.0),
                repName = rep,
                payment = "cod",
                subtotal = Math.round((p.total - p.deposit).coerceAtLeast(0.0) * 100.0) / 100.0,
                note = "طلب مسبق رقم " + p.id,
                dueAt = due,
                preorderId = p.id
            ), by
        )
    }
    /** تعديل رسوم التوصيل على طلب مفتوح (الكاشير بيغيّرها أو يخليها صفر) */
    fun setDeliveryFee(id: String, fee: Double, by: User?): String? {
        beginWrite()?.let { return it }
        val o = db.deliveries.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (!o.open) return "الطلب مقفول، الرسوم مش بتتغير"
        val f = Math.round(fee.coerceAtLeast(0.0) * 100.0) / 100.0
        mutate { d0 -> d0.copy(deliveries = d0.deliveries.map { if (it.id == id) it.copy(fee = f) else it }) }
        return writeFailed()
    }

    /** تقرير التوصيل لفترة: عدد الطلبات، المتسلم والمرتجع، الرسوم المحصلة، ولكل مندوب */
    fun deliveryReport(fromIso: String, toIso: String): DeliveryReport {
        val f = toIsoDate(fromIso); val t = toIsoDate(toIso)
        val list = db.deliveries.filter { it.createdAt.take(10) >= f && it.createdAt.take(10) <= t }
        // الرسوم بتتحصل على المتسلم والمرتجع (قرار: الطلب المرتجع رسومه بتتحصل عليه)
        val charged = list.filter { it.status == "delivered" || it.status == "returned" }
        val perRep = charged.groupBy { if (it.repName.isBlank()) "من غير مندوب" else it.repName }
            .mapValues { (_, v) -> Math.round(v.sumOf { it.fee } * 100.0) / 100.0 }
        return DeliveryReport(
            count = list.size,
            delivered = list.count { it.status == "delivered" },
            returned = list.count { it.status == "returned" },
            fees = Math.round(charged.sumOf { it.fee } * 100.0) / 100.0,
            perRep = perRep
        )
    }

    // ---------- الطلبات المسبقة (حلويات) ----------
    /** الطلبات اللي لسه شغالة: مرتبة بميعاد التسليم، والملغي برّه */
    fun preordersLive(): List<Preorder> = db.preorders.filter { it.status != "canceled" }
        .sortedWith(compareBy({ it.dueDate }, { it.dueTime }))
    fun preordersByStatus(st: String): List<Preorder> = preordersLive().filter { it.status == st }
    fun preorderTotal(lines: List<PreorderLine>): Double = Math.round(lines.sumOf { it.price * it.qty } * 100.0) / 100.0
    /** طلب مسبق جديد: العميل والميعاد والأصناف إلزاميين، والعربون الكاش بيدخل الدرج بإيداع مسمّى */
    fun addPreorder(customer: String, phone: String, dueDate: String, dueTime: String, lines: List<PreorderLine>,
                    deposit: Double, method: String, note: String, by: User?): String? {
        beginWrite()?.let { return it }
        if (customer.isBlank()) return "اكتب اسم العميل"
        if (dueDate.isBlank()) return "اكتب تاريخ التسليم"
        if (dueTime.isBlank()) return "اكتب ساعة التسليم"
        if (lines.isEmpty()) return "ضيف صنف واحد على الأقل"
        val dep = Math.round(deposit.coerceAtLeast(0.0) * 100.0) / 100.0
        if (dep > 0.004 && method !in Pay.all) return "طريقة دفع العربون غلط"
        val total = preorderTotal(lines)
        if (dep > total + 0.004) return "العربون أكبر من إجمالي الطلب"
        mutate { d ->
            var nd = d.copy(preorders = d.preorders + Preorder(d.nextPreorder, customer.trim(), phone.trim(), dueDate.trim(), dueTime.trim(),
                lines, total, dep, method, note.trim(), "new", by?.name ?: "", by?.id ?: "", nowStamp()),
                nextPreorder = d.nextPreorder + 1)
            if (dep > 0.004 && Pay.isCash(method)) {
                nd = nd.copy(drawerDeposits = nd.drawerDeposits + DrawerDeposit(d.nextDrawerDeposit, nowStamp(), dep,
                    "عربون طلب مسبق — " + customer.trim(), by?.id ?: "", by?.name ?: "", workDay()), nextDrawerDeposit = d.nextDrawerDeposit + 1)
            }
            nd
        }
        return writeFailed()
    }
    /** تحريك حالة الطلب: جديد ← تحت التنفيذ ← جاهز ← اتسلم. التسليم بيسجل وقته */
    fun setPreorderStatus(id: Long, status: String, by: User?): String? {
        beginWrite()?.let { return it }
        val p = db.preorders.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (p.status == "canceled") return "الطلب ملغي"
        if (p.status == "delivered") return "الطلب اتسلم خلاص"
        if (status !in setOf("new", "working", "ready", "delivered")) return "حالة غير معروفة"
        mutate { d -> d.copy(preorders = d.preorders.map { if (it.id == id) it.copy(status = status, deliveredTs = if (status == "delivered") nowStamp() else it.deliveredTs) else it }) }
        return writeFailed()
    }
    /** المتبقي على الطلب المسبق = الإجمالي − العربون − اللي اتحصّل بعد كده */
    fun preorderRest(p: Preorder): Double =
        Math.round((p.total - p.deposit - p.collected).coerceAtLeast(0.0) * 100.0) / 100.0

    /** تحصيل مبلغ على طلب مسبق (كامل أو جزئي): فاتورة بيع حقيقية + قيد في الدرج والتقرير في نفس اللحظة.
     *  لو فضل متبقي والكاشير ما أكّدش إنه هيتحصّل بعدين، العملية بترفض والمتبقي بيفضل ظاهر على الطلب.
     *  بيرجع (رقم الفاتورة أو 0، رسالة خطأ أو null). */
    fun collectPreorderBalance(id: Long, amount0: Double, method: String, by: User?, closeWithRemaining: Boolean = false): Pair<Long, String?> {
        beginWrite()?.let { return 0L to it }
        val p = db.preorders.firstOrNull { it.id == id } ?: return 0L to "الطلب مش موجود"
        if (p.status == "canceled") return 0L to "الطلب ملغي"
        val rest = preorderRest(p)
        if (rest <= 0.004) {
            if (p.status == "delivered") return 0L to "الطلب اتسلم خلاص ومفيش متبقي"
            setPreorderStatus(id, "delivered", by)?.let { return 0L to it }
            return 0L to null
        }
        val amount = Math.round(amount0.coerceAtLeast(0.0) * 100.0) / 100.0
        if (amount <= 0.004) return 0L to "اكتب المبلغ اللي اتحصّل"
        if (amount > rest + 0.005) return 0L to "المبلغ أكبر من المتبقي (" + rest + " ج.م)"
        if (method !in Pay.all) return 0L to "اختار طريقة الدفع"
        val left = Math.round((rest - amount) * 100.0) / 100.0
        if (left > 0.004 && !closeWithRemaining) return 0L to "فضل متبقي " + left + " ج.م — حصّله أو أكّد إنه هيتحصّل بعدين"
        // تكلفة الطلب من أسعار شراء أصنافه — عشان الربح ميتضخمش
        val costTot = p.lines.sumOf { l -> (db.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0) * l.qty }
        val costShare = if (p.total > 0.004) Math.round(costTot * (amount / p.total) * 100.0) / 100.0 else 0.0
        val line = SaleLine(itemId = "", name = "تحصيل طلب مسبق رقم " + p.id, price = amount, qty = 1, cost = costShare)
        val inv = sell(lines = listOf(line), seller = by, method = method, paid = if (Pay.isCash(method)) amount else 0.0)
        if (inv <= 0L) return 0L to (writeBlockReason() ?: writeFailed() ?: "الفاتورة ماتعملتش — حاول تاني")
        val done = left <= 0.004 || closeWithRemaining
        mutate { d -> d.copy(preorders = d.preorders.map {
            if (it.id != id) it else it.copy(
                collected = Math.round((it.collected + amount) * 100.0) / 100.0,
                invoiceId = inv,
                status = if (done) "delivered" else it.status,
                deliveredTs = if (done) nowStamp() else it.deliveredTs
            )
        }) }
        return inv to writeFailed()
    }

    /** إلغاء طلب مسبق بسبب إلزامي، والعربون الكاش بيرجع بمصروف مربوط بالسبب (بعد بوابة الدرج) */
    fun cancelPreorder(id: Long, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        val p = db.preorders.firstOrNull { it.id == id } ?: return "الطلب مش موجود"
        if (p.status == "canceled") return "الطلب ملغي خلاص"
        if (p.status == "delivered") return "الطلب اتسلم — مينفعش يتلغي"
        if (reason.isBlank()) return "اكتب سبب الإلغاء (إلزامي)"
        val cashBack = p.deposit > 0.004 && Pay.isCash(p.depositMethod)
        if (cashBack) cashOutBlocked(p.deposit, "العربون اللي بيرجع")?.let { return it }
        mutate { d ->
            var nd = d.copy(preorders = d.preorders.map { if (it.id == id) it.copy(status = "canceled", cancelReason = reason.trim()) else it })
            if (cashBack) {
                nd = nd.copy(expenses = nd.expenses + Expense(d.nextExpense, today(), "رد عربون طلب مسبق", p.deposit,
                    "إلغاء طلب مسبق ${p.id} — " + reason.trim(), by?.name ?: "", Pay.CASH, "", by?.id ?: "", nowStamp(), 0L, workDay()),
                    nextExpense = d.nextExpense + 1)
            }
            nd
        }
        return writeFailed()
    }

    // أرقام الطاولات لحد 99 بس: من 100 وطالع محجوزة لطلبات السفري
    fun addTable() { if (tablesN() < 99) mutate { d -> d.copy(settings = d.settings.copy(tableCount = tablesN() + 1)) } }
    /** عدد الطاولات من الإعدادات: من 1 لـ 99، ومش بينزل تحت أعلى طاولة مفتوحة دلوقتي. بيرجع العدد اللي اتطبق */
    fun setTables(n: Int): Int {
        val open = db.tableOrders.filter { it.table < TAKE_FROM }.maxOfOrNull { it.table } ?: 0
        val v = n.coerceIn(1, 99).coerceAtLeast(open)
        if (v != tablesN()) mutate { d -> d.copy(settings = d.settings.copy(tableCount = v)) }
        return v
    }
    fun cartDraftOf(userId: String): CartDraft? = db.cartDrafts.firstOrNull { it.userId == userId }

    /** سطر اتغير سعره وقت إرجاع المسودة: الاسم، السعر القديم، السعر الحالي */
    data class PriceChange(val name: String, val from: Double, val to: Double)

    /**
     * إعادة تسعير سلة محفوظة على أسعار النهاردة.
     *
     * العيب اللي بيمنعه: المسودة كانت بترجع بسعرها وقت الحفظ (`cartDrafts`)، والفاتورة
     * بتتحسب من أسعار السطور (`sell` → `lines.sumOf { it.total }`). يعني سلة اتسابت مفتوحة
     * قبل تغيير سعر الجرام كانت بتتقفل بسعر امبارح. القاعدة: الفاتورة دايمًا بسعر الصنف
     * الحالي، والفرق بيظهر للمستخدم قبل الدفع مش بيتخبى.
     *
     * مفيش تغيير = نفس السطور بالظبط (نفس المرجع، مش نسخة).
     */
    fun repriceDraft(lines: List<SaleLine>, priceNow: (Item) -> Double = { it.salePrice }): Pair<List<SaleLine>, List<PriceChange>> {
        val changes = ArrayList<PriceChange>()
        var touched = false
        val out = lines.map { l ->
            val item = db.items.firstOrNull { it.id == l.itemId } ?: return@map l
            // الذهب بيتسعّر بسعر جرام النهاردة، مش بسعر القايمة
            val now = when {
                item.isGold -> goldPriceOf(item)
                l.size.isNotBlank() -> item.sizes.firstOrNull { it.name == l.size }?.price ?: return@map l
                else -> priceNow(item)
            }
            if (now <= 0.0 || Math.abs(now - l.price) < 0.005) l
            else {
                touched = true
                changes += PriceChange(l.name, l.price, now)
                l.copy(price = now, priceBefore = 0.0)
            }
        }
        return (if (touched) out else lines) to changes
    }

    fun saveCartDraft(userId: String, userName: String, lines: List<SaleLine>) = mutate { d ->
        val rest = d.cartDrafts.filterNot { it.userId == userId }
        d.copy(cartDrafts = if (lines.isEmpty()) rest else rest + CartDraft(userId, userName, nowStamp(), lines.map { it.copy() }))
    }

    // ---------- مصروفات ----------
    fun addExpense(type: String, amount: Double, note: String, by: User?, paidFrom: String = Pay.CASH, paidTo: String = "", cafe: Boolean = false): String? {
        beginWrite()?.let { return it }
        // أي فلوس بتخرج من الدرج لازم تكون موجودة فيه فعلًا
        if (Pay.isCash(paidFrom)) cashOutBlocked(amount, "المصروف")?.let { return it }
        mutate { d ->
            d.copy(expenses = d.expenses + Expense(d.nextExpense, today(), type.trim(), amount, note.trim(), by?.name ?: "", paidFrom, paidTo.trim(), by?.id ?: "", nowStamp(), 0L, workDay(), cafe = cafe), nextExpense = d.nextExpense + 1)
        }
        return writeFailed()
    }
    /** يوم المصروف لسه مفتوح؟ (وردية مفتوحة، والمصروف على نفس يوم العمل) — غير كده المسح ممنوع، يتعمل عكس */
    fun expenseDayOpen(e: Expense): Boolean = anyOpenShift() != null && dayKey(e.workDay, e.date) == workDay()

    /** اتعمل عكس للمصروف ده؟ */
    fun reversedExpense(id: Long): Expense? = db.expenses.firstOrNull { it.reversalOf == id }

    private fun logExpense(d: Db, e: Expense, action: String, by: User?, mgr: String, reason: String): Db {
        val log = ExpenseLog((d.expenseLog.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), e.id, action, e.amount, e.type,
            by?.id ?: "", by?.name ?: "", mgr, reason.trim(), workDay())
        return d.copy(expenseLog = d.expenseLog + log)
    }

    /** المدير المسؤول: اللي مسجل دخول مدير، أو بكود مدير. الكود بيتحقق هنا جوه المخزن مش في الشاشة */
    private fun managerFor(by: User?, managerPin: String): User? =
        if (by != null && by.role == "manager") by else tryManagerPin(managerPin)

    /**
     * مسح مصروف — مسموح بس لو يومه لسه مفتوح (وردية مفتوحة على نفس يوم العمل)، وبكود مدير،
     * وبيسجل مين مسحه وامتى. مصروف في وردية/يوم مقفول: ممنوع يتمسح، يتعمل «عكس المصروف».
     */
    fun deleteExpense(id: Long, by: User? = null, managerPin: String = ""): String? {
        beginWrite()?.let { return it }
        val e = db.expenses.firstOrNull { it.id == id } ?: return "المصروف مش موجود"
        if (e.reversalOf != 0L) return "القيد العكسي مايتمسحش — ده أثر مصروف اتقفل يومه"
        if (!expenseDayOpen(e)) return "يوم المصروف اتقفل — مفيش مسح. اعمل «عكس المصروف» بسبب"
        val mgr = managerFor(by, managerPin) ?: return "كود المدير غلط"
        mutate { d -> logExpense(d.copy(expenses = d.expenses.filterNot { it.id == id }), e, "delete", by ?: mgr, mgr.name, "") }
        return writeFailed()
    }

    /**
     * عكس مصروف في وردية/يوم مقفول: قيد جديد بالمبلغ بالسالب، بسبب إلزامي، باسم المدير — والأصل بيفضل ظاهر.
     */
    fun reverseExpense(id: Long, reason: String, by: User? = null, managerPin: String = ""): String? {
        beginWrite()?.let { return it }
        val e = db.expenses.firstOrNull { it.id == id } ?: return "المصروف مش موجود"
        if (e.reversalOf != 0L) return "ده قيد عكسي أصلاً — مايتعكش تاني"
        // سداد المورد مربوط بدفعة سداد على حساب المورد — عكسه لوحده بيكدب حساب المورد
        if (e.type.trim() == "سداد مورد") return "سداد المورد مايتعكش من هنا — ارجعه من حساب المورد عشان الدفعة والرصيد يتصلحوا مع بعض"
        if (reversedExpense(id) != null) return "المصروف ده اتعمله عكس قبل كده"
        if (reason.isBlank()) return "اكتب سبب العكس (إلزامي)"
        val mgr = managerFor(by, managerPin) ?: return "كود المدير غلط"
        var err: String? = null
        mutate { d ->
            if (d.expenses.any { it.reversalOf == id }) { err = "المصروف ده اتعمله عكس قبل كده"; return@mutate d }
            // القيد العكسي بيتسجل على يوم المصروف الأصلي — عشان يبان جنبه في نفس تقرير اليوم ويصحّح مجموعه
            val rev = Expense(d.nextExpense, today(), e.type, -e.amount,
                "عكس مصروف ${ltr("#$id")}: ${reason.trim()}", by?.name ?: mgr.name, e.paidFrom, e.paidTo, by?.id ?: "", nowStamp(), 0L, dayKey(e.workDay, e.date), id)
            var nd = d.copy(expenses = d.expenses + rev, nextExpense = d.nextExpense + 1)
            // كل جنيه بيدخل الدرج له سجل واسم: الفلوس اللي رجعت للدرج بتتسجل إيداع باسم المدير اللي عكسه
            if (e.paidFrom == Pay.CASH) {
                val dep = DrawerDeposit(d.nextDrawerDeposit, nowStamp(), e.amount, "عكس مصروف ${ltr("#$id")}: ${reason.trim()}", by?.id ?: "", by?.name ?: mgr.name, dayKey(e.workDay, e.date), id)
                nd = nd.copy(drawerDeposits = nd.drawerDeposits + dep, nextDrawerDeposit = nd.nextDrawerDeposit + 1)
            }
            logExpense(nd, e, "reverse", by ?: mgr, mgr.name, reason)
        }
        return err ?: writeFailed()
    }

    /**
     * بوابة المدير لأي تصدير أو استيراد (Excel): بتتراجع قبل أي ملف يتكتب أو يتقرأ، جوه طبقة البيانات
     * نفسها عشان مفيش مسار يعديها. بترجع رسالة الخطأ، أو null لو الكود صح.
     */
    fun managerGate(pin: String): String? = if (tryManagerPin(pin) != null) null else "كود المدير غلط"

    // ---------- سجل الاستثناءات ----------
    /** يسجّل استثناء (خصم فوق الحد، مخزون سالب، مرتجع، استكمال مسودة، فرق وردية).
     *  السجل محدود بـ٢٠٠٠ صف — الاستثناءات قليلة بطبيعتها، والحد بيمنع إن الملف يكبر بلا نهاية. */
    fun logException(kind: String, askedBy: String, approvedBy: String, before: Double, after: Double, reason: String, doc: String = ""): Boolean =
        mutate { d ->
            val e = ExceptionLog(
                id = d.nextExc, ts = nowStamp(), kind = kind, askedBy = askedBy, approvedBy = approvedBy,
                before = Math.round(before * 100.0) / 100.0, after = Math.round(after * 100.0) / 100.0,
                reason = reason, doc = doc
            )
            d.copy(exceptions = (d.exceptions + e).takeLast(2000), nextExc = d.nextExc + 1)
        }

    /** آخر الاستثناءات، الأحدث الأول، بفلتر نوع وتاريخ (اختياريين) */
    fun exceptionList(kind: String = "", fromDate: String = ""): List<ExceptionLog> =
        db.exceptions.asReversed().filter { (kind.isBlank() || it.kind == kind) && (fromDate.isBlank() || it.ts >= fromDate) }

    /**
     * صفحة من الاستثناءات، الأحدث الأول: بترجع صفوف الصفحة والعدد الكلي مع بعض.
     * الشاشة بتطلب صفحة صفحة، فالسجل مايتحمّلش كله في الذاكرة ولا بيترسم مرة واحدة.
     */
    fun exceptionPage(kind: String = "", fromTs: String = "", toTs: String = "", offset: Int = 0, limit: Int = 60, includeShiftDiff: Boolean = true): Pair<List<ExceptionLog>, Int> {
        val hit = db.exceptions.sortedByDescending { it.ts }.filter {
            (includeShiftDiff || it.kind != "shift_diff") && (kind.isBlank() || it.kind == kind) && (fromTs.isBlank() || it.ts >= fromTs) && (toTs.isBlank() || it.ts <= toTs)
        }
        return hit.drop(offset.coerceAtLeast(0)).take(limit.coerceAtLeast(1)) to hit.size
    }

    /** اللي معاهم تيك الموافقة على استثناء شخص تاني — غير صاحب الطلب نفسه */
    fun approvers(userId: String): List<User> =
        db.users.filter { it.id != userId && (it.role == "manager" || it.perms.contains("approve.other")) }

    /**
     * الخصم للمدير بس (قرار عمرو ٢٤ ديسمبر): الموظف مالهوش خصم خالص، لا على سطر ولا على فاتورة.
     * المدير بيخصم لحد قيمة السطر، والحد الرقمي (discountLimit) لو اتحط بيحتاج موافقة شخص تاني فوقه.
     */
    fun canDiscount(u: User): Boolean = u.role == "manager"

    /** الخصم محتاج موافقة شخص تاني؟ (الموظف محتاج مدير دايماً، والمدير محتاج موافقة فوق حده لو محدد) */
    fun discountNeedsApproval(u: User, amount: Double): Boolean =
        !canDiscount(u) || (u.discountLimit > 0.004 && amount > u.discountLimit + 0.004)

    /** سجل المسح/العكس لمصروف، أو السجل كله */
    fun expenseHistory(id: Long = 0): List<ExpenseLog> =
        db.expenseLog.filter { id == 0L || it.expenseId == id }.sortedByDescending { it.id }
    fun expensesOf(date: String = reportDay()): List<Expense> = db.expenses.filter { dayKey(it.workDay, it.date) == date }.sortedByDescending { it.id }
    fun expensesTotal(date: String = reportDay()): Double = expensesOf(date).sumOf { it.amount }
    /** المصروفات اللي طالعة من الدرج بس */
    fun drawerExpenses(date: String = reportDay()): Double = expensesOf(date).filter { it.paidFrom == Pay.CASH }.sumOf { it.amount }
    /** سحوبات الإيراد من الدرج (المدير) */
    fun addCashTake(amount: Double, note: String, by: User): String? {
        beginWrite()?.let { return it }
        if (amount <= 0.0) return "اكتب مبلغ صحيح أكبر من صفر"
        cashOutBlocked(amount, "السحب")?.let { return it }
        mutate { d -> d.copy(cashTakes = d.cashTakes + CashTake(d.nextCashTake, nowStamp(), amount, note.trim(), by.id, by.name, workDay()), nextCashTake = d.nextCashTake + 1) }
        return writeFailed()
    }
    fun cashTakesOf(date: String = reportDay()): List<CashTake> = db.cashTakes.filter { dayKey(it.workDay, it.ts.take(10)) == date }.sortedByDescending { it.id }
    fun drawerCashTakes(date: String = reportDay()): Double = cashTakesOf(date).sumOf { it.amount }
    /** الكاش المفروض يكون في الدرج دلوقتي: آخر عدّة مؤكدة + حركة الكاش من ساعتها */
    fun drawerNow(): Double {
        val last = db.shifts.lastOrNull { it.closed && !it.auto }
        val base = last?.counted ?: 0.0
        val start = last?.endTs ?: ""
        val float = if (last == null) db.shifts.lastOrNull { !it.closed }?.openFloat ?: 0.0 else 0.0
        return base + float + shiftFigures(start, nowStamp(), 0.0).expected
    }

    /**
     * بوابة الكاش: أي مبلغ خارج من الدرج لازم يكون متاح فيه فعلًا.
     * مفيش وردية مفتوحة = مفيش درج أتحاسب عليه، فبنرفض بدل ما نسجّل رقم مش حقيقي.
     */
    fun cashOutBlocked(amount: Double, what: String = "المبلغ", alt: String = "قلّل المبلغ، أو اختار «اتدفع من بره الدرج».", needShift: Boolean = true): String? {
        val amt = Math.round(amount * 100.0) / 100.0
        if (amt <= 0.004) return null
        if (needShift && anyOpenShift() == null) return "مفيش وردية مفتوحة، فمفيش درج أتحاسب عليه. افتح وردية الأول. $alt"
        if (anyOpenShift() == null) return null   // مفيش درج بيتحاسب أصلاً (استلام بضاعة): مابنوقفش الشغل
        val now = Math.round(drawerNow() * 100.0) / 100.0
        if (amt > now + 0.004) {
            val short = Math.round((amt - now) * 100.0) / 100.0
            return "اللي في الدرج ${money(now)} ج.م بس، و$what ${money(amt)} ج.م — ناقص ${money(short)} ج.م. $alt"
        }
        return null
    }
    fun expensesVia(method: String, date: String = reportDay()): Double = expensesOf(date).filter { it.paidFrom == method }.sumOf { it.amount }
    /** مصروفات سجلها مدير تاني ومشفتهاش */
    fun unseenExpenses(userId: String): Int { val seen = db.expSeen[userId] ?: 0L; return db.expenses.count { it.id > seen && it.byId != userId } }
    fun markExpensesSeen(userId: String) { val last = db.expenses.maxOfOrNull { it.id } ?: 0L; if ((db.expSeen[userId] ?: 0L) < last) mutate { d -> d.copy(expSeen = d.expSeen + (userId to last)) } }
    val expensePayees: List<String> get() = (db.expenses.asReversed().map { it.paidTo } + db.users.map { it.name }).filter { it.isNotBlank() }.distinct()
    /** مصروفات من غير مشتريات البضاعة (دي ليها صفحة لوحدها) */
    fun expensesOnly(date: String = reportDay()): List<Expense> = expensesOf(date).filter { it.purchaseId == 0L }
    fun creditOf(supplierId: String): Double = db.supCredits.filter { it.supplierId == supplierId }.sumOf { it.amount }

    // ---------- ترحيل الباقي: الفكة اللي مش بتترد كاش ----------
    fun changeCarries(): List<ChangeCarry> = db.changeCarries.sortedByDescending { it.id }
    fun changeCarriesOf(day: String = reportDay()): List<ChangeCarry> =
        db.changeCarries.filter { dayKey(it.workDay, it.ts.take(10)) == day }
    /** اللي لسه معلّق على المحل ولسه مااتسلّمش */
    fun pendingChangeCarries(): List<ChangeCarry> = db.changeCarries.filter { it.kind == "pending" && !it.settled }.sortedByDescending { it.id }

    /** ملخص ترحيل الباقي: رصيد على العملاء + معلّق لسه + اللي اتسلّم النهاردة */
    fun changeCarrySummary(day: String = reportDay()): ChangeCarrySum {
        fun r2(v: Double) = Math.round(v * 100.0) / 100.0
        val rows = changeCarriesOf(day)
        val credit = rows.filter { it.kind == "credit" }
        val pend = rows.filter { it.kind == "pending" }
        val done = db.changeCarries.filter { it.kind == "pending" && it.settled && it.settledTs.take(10) == day }
        return ChangeCarrySum(
            credit = r2(credit.sumOf { it.amount }), creditCount = credit.size,
            pending = r2(pend.filter { !it.settled }.sumOf { it.amount }), pendingCount = pend.count { !it.settled },
            settled = r2(done.sumOf { it.amount }), settledCount = done.size
        )
    }

    /**
     * ترحيل الباقي: الفكة مش بتترد كاش — يا رصيد على العميل، يا معلّقة على المحل لحد ما يجي ياخدها.
     * المبلغ بالقرش بالظبط: مفيش تقريب.
     */
    fun carryChange(invoiceId: Long, amount0: Double, kind: String, customerId: String = "", by: User? = null, note: String = ""): String? {
        beginWrite()?.let { return it }
        val amount = Math.round(amount0 * 100.0) / 100.0
        if (amount <= 0.004) return "مفيش باقي يترحّل"
        if (amount > 100_000) return "المبلغ كبير بشكل غريب"
        if (kind == "credit") {
            if (customerId.isBlank()) return "اختار العميل اللي هيتسجل باسمه الرصيد"
            addAdvance(customerId, amount, Pay.CASH, by, "change", "فكة فاتورة ${ltr("#$invoiceId")}")?.let { return it }
        } else if (kind != "pending") return "نوع الترحيل مش معروف"
        val c = if (customerId.isNotBlank()) customerById(customerId) else null
        mutate { d -> d.copy(
            changeCarries = d.changeCarries + ChangeCarry(d.nextChangeCarry, nowStamp(), workDay(), invoiceId, amount, kind,
                c?.id ?: "", c?.name ?: "", by?.name ?: "", note.trim()),
            nextChangeCarry = d.nextChangeCarry + 1) }
        return writeFailed()
    }

    /** تسليم الفكة المعلّقة للعميل: بتخرج من الدرج، وبتتسجل بمين وامتى */
    fun settleChangeCarry(id: Long, by: User?): String? {
        beginWrite()?.let { return it }
        val c = db.changeCarries.firstOrNull { it.id == id } ?: return "الترحيل مش موجود"
        if (c.kind != "pending") return "ده رصيد على العميل — بيتصرف من شاشة العميل"
        if (c.settled) return "الترحيل ده اتسلّم قبل كده"
        if (by != null && !by.allows("customers")) return "تسليم الفكة المعلّقة مش مسموحلك — كلم المدير"
        cashOutBlocked(c.amount, "تسليم الفكة")?.let { return it }
        mutate { d -> d.copy(changeCarries = d.changeCarries.map { if (it.id == id) it.copy(settledTs = nowStamp(), settledByName = by?.name ?: "") else it }) }
        return writeFailed()
    }

    /**
     * تدقيق الكاش: بيدوّر على أي فلوس اتحركت في اليوم من غير تفسير مكتوب أو من غير اسم.
     * فاضي = كل حركة ليها صاحب وسبب. مش فاضي = الأسطر اللي محتاجة تفسير.
     */
    fun cashAudit(day: String = reportDay(), includeShiftDiff: Boolean = true): List<CashAuditRow> {
        val out = ArrayList<CashAuditRow>()
        // وردية مقفولة بفرق من غير سبب مكتوب
        if (includeShiftDiff) db.shifts.filter { it.startTs.take(10) == day && it.closed && !it.auto }.forEach { sh ->
            if (Math.abs(sh.variance) > 0.004 && sh.note.isBlank())
                out += CashAuditRow("red", "وردية ${sh.userName}: ${if (sh.variance < 0) "عجز" else "زيادة"} ${money(Math.abs(sh.variance))} ج.م من غير سبب مكتوب", sh.userName, sh.endTs)
        }
        // مصروف طلع من الدرج من غير اسم
        expensesOf(day).filter { it.paidFrom == Pay.CASH && it.reversalOf == 0L }.forEach { e ->
            if (e.by.isBlank()) out += CashAuditRow("warn", "مصروف من الدرج ${money(e.amount)} ج.م من غير اسم", e.by, e.ts)
            if (e.type.isBlank()) out += CashAuditRow("warn", "مصروف ${money(e.amount)} ج.م من غير نوع", e.by, e.ts)
        }
        // مرتجع كاش من غير اسم أو من غير سبب
        returnRecs(day).filter { it.refundMethod == Pay.CASH && it.refund > 0.004 }.forEach { r ->
            if (r.byName.isBlank()) out += CashAuditRow("warn", "مرتجع كاش ${money(r.refund)} ج.م من غير اسم", r.byName, r.ts)
            if (r.reason.isBlank()) out += CashAuditRow("warn", "مرتجع ${money(r.amount)} ج.م من غير سبب مكتوب", r.byName, r.ts)
        }
        // سحب إيراد من غير سبب
        cashTakesOf(day).forEach { t ->
            if (t.note.isBlank()) out += CashAuditRow("warn", "سحب إيراد ${money(t.amount)} ج.م من غير سبب", t.byName, t.ts)
            if (t.byName.isBlank()) out += CashAuditRow("warn", "سحب إيراد ${money(t.amount)} ج.م من غير اسم", t.byName, t.ts)
        }
        // إيداع في الدرج من غير اسم
        db.drawerDeposits.filter { dayKey(it.workDay, it.ts.take(10)) == day }.forEach { d ->
            if (d.byName.isBlank()) out += CashAuditRow("warn", "إيداع في الدرج ${money(d.amount)} ج.م من غير اسم", d.byName, d.ts)
        }
        // تسليم فكة معلّقة من غير اسم
        db.changeCarries.filter { it.kind == "pending" && it.settled && it.settledTs.take(10) == day }.forEach { c ->
            if (c.settledByName.isBlank()) out += CashAuditRow("warn", "تسليم فكة ${money(c.amount)} ج.م من غير اسم", c.settledByName, c.settledTs)
        }
        return out.sortedBy { if (it.sev == "red") 0 else 1 }
    }

    /** سجل الكاش: كل حركة في الدرج في اليوم بالوقت والنوع والمبلغ ومين عملها */
    fun cashLog(day: String = reportDay()): List<DrawerMove> = drawerMoves(day)

    // ---------- مستحقات الموردين (احنا علينا) ----------
    /** المدفوع على فاتورة شراء من دفعات السداد */
    fun paidOf(purchaseId: Long): Double = db.supPayments.filter { it.purchaseId == purchaseId }.sumOf { it.amount }
    /** الباقي المستحق على فاتورة شراء (القديمة paidNow = null متعتبرة مسددة) */
    fun owedOn(p: Purchase): Double = if (p.kind.isNotBlank() || p.paidNow == null) 0.0
        else (Math.round((p.total - p.paidNow - paidOf(p.id)) * 100.0) / 100.0).coerceAtLeast(0.0)
    /** إجمالي المستحق لمورد: فواتيره المتبعة ناقص دفعات «على الحساب» (المربوطة بفاتورة بتنقص منها مباشرة) */
    fun owedTo(supplierId: String): Double {
        val tracked = db.purchases.filter { it.supplierId == supplierId }.sumOf { owedOn(it) }
        val onAccount = db.supPayments.filter { it.supplierId == supplierId && it.purchaseId == 0L }.sumOf { it.amount }
        return (Math.round((tracked - onAccount) * 100.0) / 100.0).coerceAtLeast(0.0)
    }

    /** سداد لمورد: كامل أو جزئي، على فاتورة معينة أو على الحساب. بيتسجل مصروف عشان الدرج يفضل مظبوط. المدير بس. الزيادة على المستحق بتتسجل رصيد لنا عند المورد. */
    fun paySupplier(s: Supplier, purchaseId: Long, amount0: Double, method: String, by: User?): String? {
        beginWrite()?.let { return it }
        if (by != null && !by.allows("suppliers")) return "مش مسموحلك تسدد للمورد"
        val amount = Math.round(amount0 * 100.0) / 100.0
        if (amount <= 0.004) return "اكتب مبلغ صحيح"
        if (Pay.isCash(method)) cashOutBlocked(amount, "السداد", "قلّل المبلغ، أو سدّد بتحويل.")?.let { return it }
        val max = if (purchaseId > 0) owedOn(db.purchases.firstOrNull { it.id == purchaseId } ?: return "الفاتورة مش موجودة") else owedTo(s.id)
        val settle = minOf(amount, max)
        val extra = Math.round((amount - settle) * 100.0) / 100.0
        mutate { d ->
            var dd = d
            if (settle > 0.004) dd = dd.copy(supPayments = dd.supPayments + SupPayment((dd.supPayments.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), today(), s.id, s.name, purchaseId, settle, method, by?.name ?: "", by?.id ?: ""))
            if (extra > 0.004) dd = dd.copy(supCredits = dd.supCredits + SupCredit((dd.supCredits.maxOfOrNull { it.id } ?: 0L) + 1, today(), s.id, extra, "زيادة سداد"))
            val exp = Expense(dd.nextExpense, today(), "سداد مورد", amount, "دفعة لـ ${s.name}" + (if (purchaseId > 0) " · فاتورة شراء ${ltr("#$purchaseId")}" else " (على الحساب)") + (if (extra > 0.004) " · منها ${money(extra)} رصيد لنا عنده" else ""), by?.name ?: "", method, s.name, by?.id ?: "", nowStamp(), 0L, workDay())
            dd.copy(expenses = dd.expenses + exp, nextExpense = dd.nextExpense + 1)
        }
        return writeFailed()
    }
    /** سداد مورد من شاشة المصروفات: لازم مورد حقيقي من القايمة. بيتسجل دفعة سداد على حسابه (بينقص المستحق) + مصروف عشان الدرج يفضل مظبوط. الزيادة على المستحق بتتسجل رصيد لنا عنده. متاح للموظف زي تسجيل المصروف نفسه. */
    fun paySupplierExpense(s: Supplier, amount0: Double, note: String, method: String, by: User?): String? {
        beginWrite()?.let { return it }
        val amount = Math.round(amount0 * 100.0) / 100.0
        if (amount <= 0.004) return "اكتب مبلغ صحيح"
        if (Pay.isCash(method)) cashOutBlocked(amount, "السداد", "قلّل المبلغ، أو سدّد بتحويل.")?.let { return it }
        val owed = owedTo(s.id)
        val settle = minOf(amount, owed)
        val extra = Math.round((amount - settle) * 100.0) / 100.0
        mutate { d ->
            var dd = d
            if (settle > 0.004) dd = dd.copy(supPayments = dd.supPayments + SupPayment((dd.supPayments.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), today(), s.id, s.name, 0L, settle, method, by?.name ?: "", by?.id ?: ""))
            if (extra > 0.004) dd = dd.copy(supCredits = dd.supCredits + SupCredit((dd.supCredits.maxOfOrNull { it.id } ?: 0L) + 1, today(), s.id, extra, "زيادة سداد من المصروفات"))
            val exp = Expense(dd.nextExpense, today(), "سداد مورد", amount, (note.trim().ifBlank { "دفعة لـ ${s.name} (على الحساب)" }) + (if (extra > 0.004) " · منها ${money(extra)} رصيد لنا عنده" else ""), by?.name ?: "", method, s.name, by?.id ?: "", nowStamp(), 0L, workDay())
            dd.copy(expenses = dd.expenses + exp, nextExpense = dd.nextExpense + 1)
        }
        return writeFailed()
    }
    fun openExchanges(supplierId: String): List<SupplierReturn> = db.supplierReturns.filter { it.supplierId == supplierId && it.settle == "exchange" && it.status == "open" }
    fun closeExchange(id: Long) = mutate { d -> d.copy(supplierReturns = d.supplierReturns.map { if (it.id == id && it.status == "open") it.copy(status = "done") else it }) }
    fun returnOf(id: Long): SupplierReturn? = db.supplierReturns.firstOrNull { it.id == id }

    /** مرتجع لمورد: المخزون بينقص فورًا. settle: cash (فلوس للدرج/تحويل) أو exchange (تبديل معلّق) أو credit (رصيد عند المورد) */
    fun returnToSupplier(sp: Supplier, lines: List<GoodsLine>, place: String, reason: String, settle: String, method: String, amount: Double, by: User?): String? {
        beginWrite()?.let { return it }
        if (!canSupReturn(by)) return "مفيش صلاحية لمرتجع الموردين — كلم المدير يعمله"
        val real = lines.filter { it.units > 0 }
        if (real.isEmpty()) return "ضيف صنف وكمية"
        val need = real.groupBy { it.itemId }.mapValues { (_, v) -> v.sumOf { it.units * it.unit } }
        for ((id, n) in need) {
            val i = db.items.firstOrNull { it.id == id } ?: return "الصنف مش موجود"
            if (qtyAt(i, place) < n) return "${i.name}: الموجود ${i.stockText(qtyAt(i, place))} بس"
        }
        if (settle != "exchange" && amount <= 0) return "اكتب المبلغ"
        if (settle == "cash" && method.isBlank()) return "اختار الفلوس راجعة فين"
        val amt = if (settle == "exchange") 0.0 else amount
        val desc = real.map { l -> (db.items.firstOrNull { it.id == l.itemId }?.name ?: "") + " × " + fmtQ(l.units, l.scale) + (if (l.unit > 1) " علبة" else "") }
        val m = if (settle == "cash") method else ""
        // عملية واحدة ذرّية: المخزون + المرتجع + سجل المشتريات + (المصروف أو رصيد المورد) مع بعض أو لأ
        mutate { d ->
            val rid = (d.supplierReturns.maxOfOrNull { it.id } ?: 0L) + 1
            val pid = (d.purchases.maxOfOrNull { it.id } ?: 0L) + 1
            val newItems = d.items.map { i -> val n = need[i.id] ?: return@map i; withQty(i, place, qtyAt(i, place) - n) }
            // خصم FIFO من طبقات المكان اللي بيرجع منه
            var layers = d.layers
            need.forEach { (iid, n) ->
                val fb = d.items.firstOrNull { it.id == iid }?.buyPrice ?: 0.0
                layers = fifoTake(layers, iid, place, n, fb).first
            }
            val expense = if (settle == "cash") listOf(Expense(d.nextExpense, today(), "مرتجع لمورد", -amt, sp.name, by?.name ?: "", method, sp.name, by?.id ?: "", nowStamp(), pid, workDay())) else emptyList()
            val credits = if (settle == "credit") d.supCredits + SupCredit((d.supCredits.maxOfOrNull { it.id } ?: 0L) + 1, today(), sp.id, amt, "مرتجع ${ltr("#$rid")}") else d.supCredits
            d.copy(
                items = newItems,
                layers = layers,
                supplierReturns = d.supplierReturns + SupplierReturn(rid, nowStamp(), today(), sp.id, sp.name, place, desc, reason, settle, amt, m, if (settle == "exchange") "open" else "done", by?.name ?: ""),
                purchases = d.purchases + Purchase(pid, nowStamp(), today(), place, sp.name, listOf("مرتجع ($reason): " + desc.joinToString("، ")), -amt, m, by?.name ?: "", "return", rid),
                expenses = d.expenses + expense, nextExpense = d.nextExpense + expense.size,
                supCredits = credits)
        }
        return writeFailed()
    }
    fun purchasesList(): List<Purchase> = db.purchases.sortedByDescending { it.id }.take(100)

    // ---------- ترتيب الموظفين (الشهر الحالي) ----------
    /** مبيعات كل بائع من أول الشهر لآخره، ناقص المرتجعات اللي اترجعت في الشهر ده على فواتيره. بيرجع (اسم، إجمالي، عدد فواتير) */
    fun monthRanking(month: String = today().take(7)): List<Triple<String, Double, Int>> {
        val inv = db.invoices.filter { it.status == "sale" && it.ts.startsWith(month) }
        val sellerOf = db.invoices.associate { it.id to sellerKey(it) }
        val rets = db.returns.filter { it.date.startsWith(month) }.groupBy { sellerOf[it.invoiceId] ?: "غير معروف" }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val keys = (inv.map { sellerKey(it) } + rets.keys).distinct()
        return keys.map { k -> Triple(sellerLabel(k), inv.filter { sellerKey(it) == k }.sumOf { it.total } - (rets[k] ?: 0.0), inv.count { sellerKey(it) == k }) }
            .sortedByDescending { it.second }
    }
    val expenseTypes: List<String> get() = db.expenses.asReversed().map { it.type }.filter { it.isNotBlank() }.distinct()

    // ---------- موردين وطلبات شراء ----------
    fun upsertSupplier(sp: Supplier) = mutate { d ->
        val ex = d.suppliers.any { it.id == sp.id }
        d.copy(suppliers = if (ex) d.suppliers.map { if (it.id == sp.id) sp else it } else d.suppliers + sp)
    }
    /** استيراد مورد جديد من الموبايل: idempotent بالـ uuid، ولو فيه مورد بنفس الاسم والتليفون بيتربط من غير تكرار. بيرجع id المورد. */
    @Synchronized fun importNewSupplier(uuid: String, name: String, phone: String, note: String): String? {
        beginWrite()?.let { return it }
        if (uuid.isBlank() || name.isBlank()) return writeFailed()
        db.importedSuppliers[uuid]?.let { return it }
        // مورد اتعمل من طلب توريد وصل قبل ملف المورد (id = uuid بتاع الموبايل): بيتربط من غير تكرار
        db.suppliers.firstOrNull { it.id == uuid }?.let { found ->
            mutate { d -> d.copy(importedSuppliers = d.importedSuppliers + (uuid to found.id)) }
            return found.id
        }
        val ph = phone.filter { it.isDigit() }
        val ex = db.suppliers.firstOrNull { it.name.trim() == name.trim() && it.phone.filter { c -> c.isDigit() } == ph }
        val id = ex?.id ?: run {
            val sp = Supplier(uuid, name.trim(), phone.trim(), note.trim())
            upsertSupplier(sp); sp.id
        }
        mutate { d -> d.copy(importedSuppliers = d.importedSuppliers + (uuid to id)) }
        return id
    }
    fun newSupplier(name: String, phone: String, notes: String): Supplier {
        val sp = Supplier(UUID.randomUUID().toString().substring(0, 8), name.trim(), phone.trim(), notes.trim())
        upsertSupplier(sp); return sp
    }
    fun deleteSupplier(id: String) = mutate { d -> d.copy(suppliers = d.suppliers.filterNot { it.id == id }) }
    fun openOrders(): List<PurchaseOrder> = db.orders.filter { it.open }.sortedByDescending { it.id }
    fun pendingOrders(): List<PurchaseOrder> = openOrders()
    fun doneOrders(): List<PurchaseOrder> = db.orders.filter { !it.open }.sortedByDescending { it.id }.take(30)
    fun pendingCount(supplierId: String) = db.orders.count { it.supplierId == supplierId && it.open }
    fun orderByUuid(u: String): PurchaseOrder? = if (u.isBlank()) null else db.orders.firstOrNull { it.uuid == u }

    fun createOrder(sp: Supplier, lines: List<OrderLine>, draft: Boolean = false, note: String = ""): PurchaseOrder {
        val now = nowStamp()
        val real = lines.filter { it.qty > 0 }.map { if (it.lineId.isBlank()) it.copy(lineId = java.util.UUID.randomUUID().toString().take(8)) else it }
        // الرقم القصير بيتخصص من عدّاد مشترك مع الموبايل: الطلب العادي وقت إنشائه، والمسودة أول ما تتبعت
        val num = if (draft) "" else backup.allocatePoNumber().toString()
        val o = PurchaseOrder(db.nextOrder, sp.id, sp.name, sp.phone, today(), real, if (draft) "draft" else "pending",
            uuid = java.util.UUID.randomUUID().toString(), number = num, note = note.trim(), rev = 1, updatedAt = now, sentAt = if (draft) "" else now)
        mutate { d -> d.copy(orders = d.orders + o, nextOrder = d.nextOrder + 1) }
        return o
    }
    /** مسودة اتبعتت للمورد — هنا بيتحصل على رقمها القصير لو لسه معندهاش */
    fun markOrderSent(id: Long) {
        val cur = db.orders.firstOrNull { it.id == id } ?: return
        if (cur.status != "draft") return
        val num = cur.number.ifBlank { backup.allocatePoNumber().toString() }
        mutate { d -> d.copy(orders = d.orders.map { if (it.id == id && it.status == "draft") it.copy(status = "pending", sentAt = nowStamp(), number = num, rev = it.rev + 1, updatedAt = nowStamp()) else it }) }
    }
    /** رقم الطلب الفعلي للـ PDF/واتساب: الموجود، أو رقم جديد من العدّاد لو الطلب لسه من غير رقم */
    fun ensurePoNumber(o: PurchaseOrder): String {
        if (o.number.isNotBlank()) return o.number
        val num = backup.allocatePoNumber().toString()
        mutate { d -> d.copy(orders = d.orders.map { if (it.id == o.id && it.number.isBlank()) it.copy(number = num, rev = it.rev + 1, updatedAt = nowStamp()) else it }) }
        return num
    }
    fun cancelOrder(id: Long) = mutate { d -> d.copy(orders = d.orders.map { if (it.id == id && it.open) it.copy(status = "canceled", rev = it.rev + 1, updatedAt = nowStamp()) else it }) }

    /** استلام: got = الكمية اللي وصلت المرة دي (بوحدة السطر)، و whNow = جزء كل سطر رايح للمخزن من الاستلام ده. الطلب بيبقى partial لحد ما كل سطر يكمل. المخزون بيزيد بالفرق بس (applied) */
    fun receiveOrder(id: Long, got: Map<String, Int>, place: String = "shop", closeAnyway: Boolean = false, actual: Map<String, Double> = emptyMap(), whNow: Map<String, Int> = emptyMap()) = mutate { d ->
        val o = d.orders.firstOrNull { it.id == id && (it.status == "pending" || it.status == "partial") } ?: return@mutate d
        val lines = o.lines.map { l -> val g = got[l.itemId]; if (g == null) l else l.copy(receivedQty = (l.receivedQty + g.coerceAtLeast(0)), actualPrice = actual[l.itemId] ?: l.actualPrice) }
        applyReceipt(d, o, lines, place, closeAnyway, whNow)
    }

    /** بتحسب الفرق بين اللي اتسجل وصل واللي اتضاف للمخزون، وتزوّده (محل/مخزن حسب whNow)، وتحدّث حالة الطلب */
    private fun applyReceipt(d: Db, o: PurchaseOrder, lines0: List<OrderLine>, place: String, closeAnyway: Boolean, whNow: Map<String, Int> = emptyMap()): Db {
        val addShop = HashMap<String, Int>(); val addWh = HashMap<String, Int>()
        val newBuy = HashMap<String, Double>()
        val lines = lines0.map { l ->
            val diff = l.receivedQty - l.applied
            if (diff > 0) {
                val u = l.unit.coerceAtLeast(1)
                val whU = (whNow[l.itemId] ?: if (place == "wh") diff else 0).coerceIn(0, diff)
                addWh[l.itemId] = (addWh[l.itemId] ?: 0) + whU * u
                addShop[l.itemId] = (addShop[l.itemId] ?: 0) + (diff - whU) * u
                if (l.actualPrice > 0) newBuy[l.itemId] = l.actualPrice / u
                l.copy(applied = l.receivedQty)
            } else l
        }
        val all = lines.all { it.receivedQty >= it.qty }
        val st = if (all || closeAnyway) "received" else if (lines.any { it.receivedQty > 0 }) "partial" else o.status
        // طبقات التكلفة للكميات اللي اتطبقت دلوقتي
        var layers = d.layers; var nextL = d.nextLayer
        val newLayerIds = ArrayList<Long>(); val recItems = ArrayList<ReceiptItem>()
        lines0.forEach { l ->
            val diff = l.receivedQty - l.applied
            if (diff > 0) {
                val u = l.unit.coerceAtLeast(1)
                val whU = (whNow[l.itemId] ?: if (place == "wh") diff else 0).coerceIn(0, diff)
                val perUnit = newBuy[l.itemId] ?: (d.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0)
                val shopPcs = (diff - whU) * u; val whPcs = whU * u
                if (shopPcs > 0) { layers = layers + CostLayer(nextL, l.itemId, nowStamp(), shopPcs, shopPcs, perUnit, "shop"); newLayerIds += nextL; nextL++ }
                if (whPcs > 0) { layers = layers + CostLayer(nextL, l.itemId, nowStamp(), whPcs, whPcs, perUnit, "wh"); newLayerIds += nextL; nextL++ }
                recItems += ReceiptItem(l.itemId, l.name, diff, u, shopPcs, whPcs)
            }
        }
        val items = d.items.map { i ->
            val ns = addShop[i.id] ?: 0; val nw = addWh[i.id] ?: 0
            if (ns == 0 && nw == 0) return@map i
            val w = i.copy(qty = i.qty + ns, wqty = i.wqty + nw)
            newBuy[i.id]?.let { b -> w.copy(buyPrice = Math.round(b * 1000000.0) / 1000000.0, buyDate = today()) } ?: w
        }
        // دين المورد: اللي وصل دلوقتي بيتسجل فاتورة شراء آجل كاملة على المورد (السداد بعدين من سداد المورد)
        var purchases = d.purchases
        var recPurchaseId = 0L
        val payable = lines0.filter { it.receivedQty - it.applied > 0 }
        if (o.supplierId.isNotBlank() && payable.isNotEmpty()) {
            val tot = payable.sumOf { l -> (l.receivedQty - l.applied) * (if (l.actualPrice > 0) l.actualPrice else l.price) }
            val tot2 = Math.round(tot * 100.0) / 100.0
            if (tot2 > 0.004) {
                val desc = payable.map { l -> l.name + " × " + (l.receivedQty - l.applied) + (if (l.unit > 1) " علبة" else "") + " (" + money(if (l.actualPrice > 0) l.actualPrice else l.price) + ")" } +
                    listOf("طلب شراء ${o.id}", "آجل للمورد ${money(tot2)}")
                val eff = if (addShop.values.sum() == 0) "wh" else if (addWh.values.sum() == 0) "shop" else "split"
                recPurchaseId = (purchases.maxOfOrNull { it.id } ?: 0L) + 1
                purchases = purchases + Purchase(recPurchaseId, nowStamp(), today(), eff, o.supplierName, desc, tot2, "", "", supplierId = o.supplierId, paidNow = 0.0)
            }
        }
        val receipts = if (recItems.isEmpty()) d.receipts else d.receipts + ReceiptRec(d.nextReceipt, o.id, nowStamp(), recItems, newLayerIds, recPurchaseId)
        return d.copy(items = items, layers = layers, nextLayer = nextL, purchases = purchases, receipts = receipts, nextReceipt = if (recItems.isEmpty()) d.nextReceipt else d.nextReceipt + 1, orders = d.orders.map {
            if (it.id == o.id) it.copy(status = st, lines = lines, receivedDate = if (st == "received") today() else it.receivedDate, place = place, rev = it.rev + 1, updatedAt = nowStamp()) else it
        })
    }

    /** بعد ما نكتب rev جديد على درايف: نثبته عندنا من غير ما نلمس أي حاجة تانية */
    fun setOrderRev(uuid: String, rev: Int, at: String = nowStamp()) = mutate { d ->
        d.copy(orders = d.orders.map { if (it.uuid == uuid) it.copy(rev = rev, updatedAt = at) else it })
    }

    /** تسجيل تليفون المورد على الطلب (سؤال مرة واحدة قبل أول إرسال واتساب) */
    fun setOrderPhone(id: Long, phone: String) = mutate { d ->
        d.copy(orders = d.orders.map { if (it.id == id) it.copy(supplierPhone = phone, rev = it.rev + 1, updatedAt = nowStamp()) else it })
    }

    /** تحديد/تغيير مورد طلب (مثلًا مسودة جاية من الموبايل من غير مورد) */
    fun setOrderSupplier(id: Long, sp: Supplier) = mutate { d ->
        d.copy(orders = d.orders.map {
            if (it.id == id) it.copy(supplierId = sp.id, supplierName = sp.name, supplierPhone = sp.phone, rev = it.rev + 1, updatedAt = nowStamp()) else it
        })
    }

    /** استبدال طلب من الموبايل (بعد ما نقرأه من درايف) وتطبيق اللي وصل على المخزون */
    fun importOrder(remote: PurchaseOrder) = mutate { d ->
        val ex = d.orders.firstOrNull { it.uuid == remote.uuid }
        if (ex == null) {
            // المورد مش موجود محليًا واسمه جاي في الطلب: بنعمله بنفس id بتاع الموبايل عشان الطلب يتربط
            val supKnown = remote.supplierId.isNotBlank() && d.suppliers.any { it.id == remote.supplierId }
            val d0 = if (!supKnown && remote.supplierName.isNotBlank())
                d.copy(suppliers = d.suppliers + Supplier(remote.supplierId.ifBlank { java.util.UUID.randomUUID().toString().substring(0, 8) }, remote.supplierName.trim(), remote.supplierPhone.trim()))
            else d
            val o = remote.copy(id = d0.nextOrder, lines = remote.lines.map { it.copy(applied = 0) }, supplierId = if (!supKnown && remote.supplierName.isNotBlank() && remote.supplierId.isBlank()) d0.suppliers.last().id else remote.supplierId)
            val d2 = d0.copy(orders = d0.orders + o, nextOrder = d0.nextOrder + 1)
            // المسودة مش طلب حقيقي: مفيش مخزون يتلمس
            if (o.status != "draft" && o.lines.any { it.receivedQty > 0 }) applyReceipt(d2, o, o.lines, "shop", o.status == "received") else d2
        } else {
            // اللي اتطبق فعلًا عندنا بيفضل (applied محلي)، الباقي من الموبايل
            val lines = remote.lines.map { rl -> rl.copy(applied = ex.lines.firstOrNull { it.lineId == rl.lineId }?.applied ?: 0) }
            val o = ex.copy(lines = lines, status = remote.status, note = remote.note, sentAt = remote.sentAt, rev = remote.rev, updatedAt = remote.updatedAt, number = remote.number.ifBlank { ex.number },
                receivedDate = remote.receivedDate)
            val d2 = d.copy(orders = d.orders.map { if (it.id == ex.id) o else it })
            if (o.status != "draft" && lines.any { it.receivedQty > it.applied }) applyReceipt(d2, o, lines, ex.place, o.status == "received") else d2
        }
    }

    // ---------- بيع ----------
    /**
     * قاعدة أمر: مفيش بيع بمخزون سالب.
     * بيرجع رسالة المشكلة لأول صنف مش متاح (بالمخزون الفعلي مش المحجوز)، أو null لو كله متاح.
     */
    /** أقل قص للسلك بالمتر: متر واحد (١٠٠ سم). الأمتار بتتخزن بالسنتيمتر */
    fun minCutCm(): Int = 100

    /** أقل من حد القص؟ بيرجع سبب للكاشير، أو null لو كله سليم */
    fun minCutProblem(lines: List<SaleLine>): String? {
        lines.forEach { l ->
            val it0 = db.items.firstOrNull { it.id == l.itemId } ?: return@forEach
            if (it0.unitType == "m" && l.pieces in 1 until minCutCm())
                return "أقل قص في «" + it0.name + "» متر واحد — الكمية " + fmtQ(l.pieces, it0.scale) + " " + it0.unitWord
        }
        return null
    }

    /** رصيد مكوّنات الخلطة: كل مكوّن لازم يكفي وزنه، وإلا رسالة واضحة ومفيش بيع */
    fun mixStockProblem(lines: List<SaleLine>): String? {
        if (!pos.data.BizSchema.stockOn(db.settings)) return null
        val need = LinkedHashMap<String, Int>()
        lines.forEach { l -> l.mix.forEach { p -> need[p.itemId] = (need[p.itemId] ?: 0) + p.qty } }
        need.forEach { (id, n) ->
            val it0 = db.items.firstOrNull { it.id == id } ?: return@forEach
            if (it0.noStock || it0.tillCreated) return@forEach
            val have = available(id)
            if (n > have) return "مكوّن «" + it0.name + "» رصيده مش كفاية: مطلوب " + fmtQ(n, it0.scale) + " والمتاح " + fmtQ(have, it0.scale)
        }
        return null
    }

    fun stockSaleProblem(lines: List<SaleLine>): String? {
        // نشاط مالوش مخزون (الذهب): مفيش فحص رصيد أصلًا — مش فحص بيرجع صفر
        if (!pos.data.BizSchema.stockOn(db.settings)) return null
        val need = LinkedHashMap<String, Int>()
        lines.forEach { l ->
            val it0 = db.items.firstOrNull { it.id == l.itemId } ?: return@forEach
            // صنف اتعمل من الكاشير (tillCreated) بيتاع من غير فحص رصيد — قاعدة C11 بشكل أضيق
            if (it0.noStock || it0.tillCreated) return@forEach
            need[l.itemId] = (need[l.itemId] ?: 0) + l.pieces
        }
        need.forEach { (id, n) ->
            val it0 = db.items.firstOrNull { it.id == id } ?: return@forEach
            // المتاح = كمية المحل ناقص المحجوز في الفواتير المعلقة، مش الكمية الخام —
            // قبل كده فاتورتين في نفس الوقت كانوا يبيعوا نفس القطعة المحجوزة
            val have = available(id)
            if (n > have) return "«" + it0.name + "» في المخزون " + it0.stockText(have.coerceAtLeast(0)) + " والمطلوب " + it0.stockText(n)
        }
        return null
    }

    fun sell(lines: List<SaleLine>, seller: User? = null, offer: Offer? = null, method: String = Pay.CASH, paid: Double = 0.0, commission: Double = 0.0, customerId: String = "", overrideBy: String = "", delivery: Boolean = false, deliveryFee: Double = 0.0, deliveryPhone: String = "", deliveryName: String = "", owed: Double = 0.0, splits: List<PayPart> = emptyList(), balanceUsed: Double = 0.0, service: Double = 0.0, table: Int = 0, source: String = "", stockAlreadyOut: Boolean = false, manualDiscount: Double = 0.0, prepaid: Double = 0.0,
                        stockOverrideBy: String = "", stockOverrideReason: String = "", ageCheckedBy: String = "", changeGiven: Double = -1.0): Long {
        if (lines.isEmpty()) return 0
        // أي رقم مش منطقي في السطور (سعر/كمية/خصم/مدفوع) بيرفض الفاتورة كلها، والسبب بيظهر للكاشير
        if (sellNumProblem(lines, paid, owed, manualDiscount, service) != null) return 0
        // الوردية إجبارية (سوبر ماركت افتراضيًا): مفيش بيعة على درج مقفول.
        // الفواتير القديمة اللي اتعملت من غير وردية مش بتتلمس — الشرط على الجديد بس.
        if (saleShiftProblem() != null) return 0
        // قاعدة أمر: مفيش بيع بمخزون سالب. الاستثناء بكود مدير وسبب مكتوب، وبيتسجل على الفاتورة.
        if (minCutProblem(lines) != null) return 0
        if (!stockAlreadyOut && (stockOverrideBy.isBlank() || stockOverrideReason.trim().length < 4)) {
            if (mixStockProblem(lines) != null) return 0
            if (stockSaleProblem(lines) != null) return 0
        }
        // بوابة السن في الفيب: مفيش بيع من غير تأكيد إن العميل ١٨ سنة أو أكتر، ومفيش استثناء
        if (ageGateRequired() && ageCheckedBy.isBlank()) return 0
        // ترخيص منتهي أو ملف مش مقروء = مفيش فاتورة، والكاشير بيشوف رسالة الفشل
        if (beginWrite() != null) { writeBlocked = true; try { pos.licence.Licence.onBlocked?.invoke() } catch (_: Throwable) {}; return 0 }
        val svc = Math.round(service.coerceAtLeast(0.0) * 100.0) / 100.0
        val balUse = Math.round(balanceUsed.coerceAtLeast(0.0) * 100.0) / 100.0
        if (balUse > 0.004) {
            // الرصيد بيتخصم من رصيد العميل الحقيقي بس، وجوه الآجل المسجّل على الفاتورة (مش فوقه)، ومع كاش أو دفع مقسّم بس
            if (customerById(customerId) == null || balUse > custCredit(customerId) + 0.005 || owed + 0.005 < balUse) return 0
            if (splits.isEmpty() && !Pay.isCash(method)) return 0
        }
        // حماية: مفيش بيع كاش بمبلغ أقل من الفاتورة (الفرق بيبقى آجل، مش كاش ناقص)
        val md = Math.round(manualDiscount.coerceAtLeast(0.0) * 100.0) / 100.0
        // الضريبة (لو مفعّلة وغير شاملة) جزء من المطلوب من العميل، فالدفع المقسّم والآجل بيتقاسوا على الإجمالي بعدها
        val taxNeed = taxAdd(lines, discountFor(offer, lines) + md, svc)
        val needAmt = lines.sumOf { it.total } - discountFor(offer, lines) - md + svc + taxNeed
        val sp = splits.filter { it.amount > 0.004 }.map { PayPart(it.method, Math.round(it.amount * 100.0) / 100.0, if (Pay.isCash(it.method)) 0.0 else Math.round(it.commission.coerceAtLeast(0.0) * 100.0) / 100.0, it.ref.trim(), it.person) }
        // الفاتورة واحدة، وكل نصيب مسجل بطريقته ورقم فرده — والعدد بيتحفظ على الفاتورة
        val personsIn = sp.mapNotNull { if (it.person > 0) it.person else null }.maxOrNull() ?: 0
        val owedIn = if (sp.isNotEmpty() || Pay.isCash(method)) Math.round(owed.coerceAtLeast(0.0) * 100.0) / 100.0 else 0.0
        // مدفوع قبل الفاتورة (عربون حجز طاولة): الفلوس اتسجلت في الدرج وقت الحجز، فبتقلل المطلوب دلوقتي ومش بتتحسب تاني
        val preIn = Math.round(prepaid.coerceAtLeast(0.0).coerceAtMost((needAmt - owedIn).coerceAtLeast(0.0)) * 100.0) / 100.0
        if (splits.isNotEmpty()) {
            // دفع مقسّم: كل سطر طريقة معروفة (مش آجل)، ومجموع الأسطر + الآجل = الفاتورة بالظبط
            if (sp.isEmpty() || sp.any { it.method == Pay.CREDIT || it.method !in Pay.all }) return 0
            if (Math.abs(sp.sumOf { it.amount } + owedIn + preIn - needAmt) > 0.011) return 0
            if (owedIn > 0.004 && customerById(customerId) == null) return 0
        } else if (owedIn > 0.004) {
            // دفع جزء والباقي آجل: لازم عميل موجود، والباقي مش أكتر من الفاتورة، واللي اتدفع يغطي الباقي من الفاتورة
            if (customerById(customerId) == null) return 0
            if (owedIn > needAmt + 0.005) return 0
            if (paid + 0.005 < needAmt - owedIn - preIn + (if (delivery) deliveryFee else 0.0)) return 0
        } else if (Pay.isCash(method) && paid > 0) {
            // المطلوب كاش = الإجمالي ناقص اللي مدفوع قبل الفاتورة (عربون/قيمة استبدال) — مش الإجمالي كامل
            if (paid + 0.005 < needAmt - owedIn - preIn + (if (delivery) deliveryFee.coerceAtLeast(0.0) else 0.0)) return 0
        }
        var invoiceId = 0L
        mutate { d ->
            val id = d.nextInvoice
            invoiceId = id
            // تكلفة FIFO: خصم من طبقات المحل الأقدم تاريخًا، ومتوسط التكلفة الفعلي بيتسجل على السطر (ثابت بعد كده)
            // الهالك التلقائي (wastePct) بيتخصم من الطبقات هو كمان بتكلفته الفعلية، عشان الطبقات تفضل = الرصيد
            // سطر الخلطة مالوش صنف: الرصيد بيتخصم من مكوّناته بوزن كل واحد
            val pcs0 = if (stockAlreadyOut) emptyMap<String, Int>() else {
                val m = HashMap<String, Int>()
                lines.filter { it.mix.isEmpty() }.forEach { l -> m[l.itemId] = (m[l.itemId] ?: 0) + l.pieces }
                lines.forEach { l -> l.mix.forEach { p -> m[p.itemId] = (m[p.itemId] ?: 0) + p.qty } }
                m
            }
            var layers = d.layers
            val fifoCost = HashMap<String, Double>()
            val wasteQty = HashMap<String, Int>()
            val wasteCost = HashMap<String, Double>()
            pcs0.forEach { (iid, n) ->
                val item = d.items.firstOrNull { it.id == iid }
                val fb = item?.buyPrice ?: 0.0
                val (ls, avg) = fifoTake(layers, iid, "shop", n, fb)
                layers = ls; fifoCost[iid] = avg
                val w = if (item != null && item.loose && item.wastePct > 0) Math.round(n * item.wastePct / 100.0).toInt() else 0
                if (w > 0) {
                    val (ls2, avg2) = fifoTake(layers, iid, "shop", w, fb)
                    layers = ls2; wasteQty[iid] = w; wasteCost[iid] = avg2
                }
            }
            val lines = lines.map { l ->
                if (l.mix.isNotEmpty()) {
                    // تكلفة الوحدة الصغرى لسطر الخلطة = مجموع تكلفة المكوّنات ÷ وزن السطر
                    val partsCost = l.mix.sumOf { p ->
                        val c = if (stockAlreadyOut) (d.items.firstOrNull { it.id == p.itemId }?.buyPrice ?: 0.0) else (fifoCost[p.itemId] ?: 0.0)
                        c * p.qty / p.scale.coerceAtLeast(1)
                    }
                    val units = l.qty.toDouble() / l.scale.coerceAtLeast(1)
                    l.copy(cost = if (units > 0) Math.round(partsCost / units * 100.0) / 100.0 else 0.0)
                }
                else if (stockAlreadyOut) l.copy(cost = (d.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0))
                else l.copy(cost = fifoCost[l.itemId] ?: (d.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0))
            }
            val gross = lines.sumOf { it.total }
            val discount = (discountFor(offer, lines) + md).coerceAtMost(gross)
            // الترتيب: أصناف ← خصم ← خدمة ← ضريبة ← إجمالي (التوصيل بيتسجل لوحده وبيتحصل مع الفاتورة)
            val taxAmt = taxOf(lines, discount, svc)
            val total = gross - discount + svc + (if (db.settings.taxInclusive) 0.0 else taxAmt)
            // اللي على العميل = الإجمالي + التوصيل. بيتسجل في الفاتورة الجديدة بس، والـtotal بيفضل إيراد المحل
            val grand = Math.round((total + (if (delivery) deliveryFee.coerceAtLeast(0.0) else 0.0)) * 100.0) / 100.0
            val mEff = if (sp.isNotEmpty()) sp.maxByOrNull { it.amount }!!.method else method
            val credit = mEff == Pay.CREDIT
            val cust = if (customerId.isNotBlank()) d.customers.firstOrNull { it.id == customerId } else null
            val comm = if (sp.isNotEmpty()) sp.sumOf { it.commission } else if (Pay.isCash(method) || credit) 0.0 else Math.round(commission.coerceAtLeast(0.0) * 100.0) / 100.0
            // نفس قاعدة pcs0: مكوّنات الخلطة بتتخصم بوزنها من رصيدها هي، وسطر الخلطة نفسه مالوش صنف
            val pcs = HashMap<String, Int>().also { m ->
                lines.filter { it.mix.isEmpty() }.forEach { l -> m[l.itemId] = (m[l.itemId] ?: 0) + l.pieces }
                lines.forEach { l -> l.mix.forEach { p -> m[p.itemId] = (m[p.itemId] ?: 0) + p.qty } }
            }
            val autoW = ArrayList<Waste>()
            val items = if (stockAlreadyOut) d.items else d.items.map { item ->
                val n = pcs[item.id]
                if (n == null) item else {
                    val w = wasteQty[item.id] ?: 0
                    if (w > 0) autoW.add(Waste(d.wastes.size.toLong() + autoW.size + 1, nowStamp(), today(), item.id, item.name, w, item.scale, item.unitWord,
                        "هالك متوقع (تلقائي)", Math.round((wasteCost[item.id] ?: fifoCost[item.id] ?: item.buyPrice) * w / item.scale * 100.0) / 100.0, ""))
                    val cells = lines.filter { it.itemId == item.id && (it.size.isNotBlank() || it.color.isNotBlank()) }
                        .groupBy { it.size to it.color }.mapValues { (_, v) -> v.sumOf { it.pieces } }
                    val vs = if (cells.isEmpty() || item.variants.isEmpty()) item.variants else item.variants.map { v ->
                        val take = cells[v.size to v.color] ?: 0
                        if (take > 0) v.copy(qty = (v.qty - take).coerceAtLeast(0)) else v
                    }
                    if (item.noStock) item.copy(soldCount = item.soldCount + n)
                    else item.copy(qty = item.qty - n - w, variants = vs, soldCount = item.soldCount + n)
                }
            }
            // الكهربا: البيع بالمتر بيقص من اللفة الأقل متبقيًا الأول (تقليل الأطراف)، فيفضل متبقي اللفات = المخزون
            var rolls2 = d.rolls
            lines.filter { it.scale > 1 && (d.items.firstOrNull { x -> x.id == it.itemId }?.unitType == "m") }.forEach { l ->
                var need = l.pieces
                val order = rolls2.filter { it.itemId == l.itemId && it.isOpen }.sortedBy { it.remainingCm }.map { it.id }
                order.forEach { rid ->
                    if (need > 0) {
                        val r = rolls2.firstOrNull { it.id == rid } ?: return@forEach
                        val take = minOf(r.remainingCm, need)
                        if (take > 0) { need -= take; rolls2 = rolls2.map { if (it.id == rid) it.copy(usedCm = it.usedCm + take) else it } }
                    }
                }
            }
            val balApplied = if (credit) 0.0 else minOf(balUse, owedIn, total)   // الرصيد بيتخصم تلقائي لأنه جوه owed: صافي الحساب (balanceOf) بيقل بنفس المبلغ
            // سجل خصم السطر: أي خصم على أي سطر بيتسجل بمين عمله وإمتى وكام وعلى أنهي فاتورة — سلوك الخصم نفسه مااتغيرش
            val discRows = lines.filter { it.discount > 0.004 }.mapIndexed { i, l ->
                val amt = Math.round(l.discount * 100.0) / 100.0            // مبلغ الخصم
                val afterTot = Math.round(l.total * 100.0) / 100.0           // إجمالي السطر بعد الخصم
                val beforeTot = Math.round((afterTot + amt) * 100.0) / 100.0 // إجمالي السطر قبل الخصم
                ExceptionLog(
                    id = d.nextExc + i, ts = nowStamp(), kind = "discount",
                    askedBy = seller?.name ?: "", approvedBy = "",
                    before = beforeTot, after = afterTot, amount = amt,
                    reason = "خصم على سطر", doc = "فاتورة #" + id + " · " + l.name
                )
            }
            d.copy(
                layers = layers,
                exceptions = (d.exceptions + discRows).takeLast(2000),
                nextExc = d.nextExc + discRows.size,
                rolls = rolls2,
                wastes = d.wastes + autoW,
                nextInvoice = id + 1,
                nextTxn = d.nextTxn + (if (sp.isNotEmpty()) sp.size else 1),
                items = items,
                invoices = d.invoices + Invoice(
                    id = id, ts = nowStamp(), lines = lines, total = total,
                    sellerName = seller?.name ?: "", sellerId = seller?.id ?: "", offerName = offer?.name ?: "", discount = discount, service = svc, table = table, source = source.trim(),
                    payMethod = mEff, paid = if (credit) 0.0 else (if (sp.isNotEmpty()) sp.filter { Pay.isCash(it.method) }.sumOf { it.amount } else paid), commission = comm, owed = if (credit) 0.0 else minOf(owedIn, total), balanceUsed = if (credit) 0.0 else minOf(balUse, owedIn, total), parts = sp, persons = personsIn,
                    customerId = cust?.id ?: "", customerName = cust?.name ?: "", overrideBy = overrideBy,
                    stockOverrideBy = stockOverrideBy.trim(), stockOverrideReason = stockOverrideReason.trim(),
                    ageCheckedBy = ageCheckedBy.trim(),
                    tax = taxAmt, taxAdded = if (db.settings.taxInclusive) 0.0 else taxAmt,
                    changeGiven = if (changeGiven >= 0) changeGiven else {
                        val cashIn = if (sp.isNotEmpty()) sp.filter { Pay.isCash(it.method) }.sumOf { it.amount } else if (Pay.isCash(mEff)) paid else 0.0
                        val dueNow = total - (if (credit) 0.0 else minOf(owedIn, total)) - preIn + (if (delivery) deliveryFee.coerceAtLeast(0.0) else 0.0)
                        (cashIn - dueNow).coerceAtLeast(0.0)
                    },
                    delivery = delivery, deliveryFee = if (delivery) Math.round(deliveryFee.coerceAtLeast(0.0) * 100.0) / 100.0 else 0.0,
                    grandTotal = grand,
                    deliveryPhone = if (delivery) deliveryPhone.trim() else "", deliveryName = if (delivery) deliveryName.trim() else "",
                    workDay = workDay(), prepaid = preIn,
                ),
                txns = if (sp.isNotEmpty()) d.txns + sp.mapIndexed { i, p -> Txn(
                    id = d.nextTxn + i, ts = nowStamp(), invoiceId = id, kind = "payment", method = p.method,
                    amount = p.amount, commission = p.commission, total = p.amount + p.commission,
                    seller = seller?.name ?: "", lines = 1, workDay = workDay()) }
                else if (credit || total - minOf(owedIn, total) - preIn <= 0.004) d.txns else d.txns + Txn(
                    id = d.nextTxn, ts = nowStamp(), invoiceId = id, kind = "payment", method = mEff,
                    amount = total - minOf(owedIn, total) - preIn, commission = comm, total = total - minOf(owedIn, total) - preIn + comm,
                    seller = seller?.name ?: "", lines = 1, workDay = workDay()
                )
            )
        }
        // بيع المصفوفة (مقاس/لون) بيطلّع تيكيت تلقائي، وسعر التيكيت هو الحاكم
        if (invoiceId > 0L) issueClothesTickets(invoiceId, seller)
        return invoiceId
    }


    // ---------- رصيد العميل: balanceOf الصافي، موجب = عليه، سالب = له رصيد ----------
    fun custCredit(customerId: String): Double = (-balanceOf(customerId)).coerceAtLeast(0.0).let { Math.round(it * 100.0) / 100.0 }
    /** إضافة رصيد لعميل (دفعة مقدمة من المدير، أو باقي فاتورة العميل سابه). الفلوس النقدية بتدخل الدرج في يومها (تحصيل) والرصيد التزام مش إيراد. */
    fun addAdvance(customerId: String, amount0: Double, method: String, by: User?, kind: String = "advance", note: String = ""): String? {
        beginWrite()?.let { return it }
        val c = customerById(customerId) ?: return "العميل مش موجود"
        if (kind == "advance" && by != null && !by.allows("customers")) return "مش مسموحلك تضيف رصيد"
        val amount = Math.round(amount0 * 100.0) / 100.0
        if (amount <= 0.004) return "اكتب مبلغ"
        if (amount > 1_000_000) return "المبلغ كبير بشكل غريب"
        mutate { d -> d.copy(
            collections = d.collections + DebtPayment(d.nextCollection, c.id, c.name, nowStamp(), today(), amount, method, by?.name ?: "", kind, note, workDay = workDay()),
            nextCollection = d.nextCollection + 1) }
        return writeFailed()
    }
    /** تسوية رصيد (خصم) بحركة عكسية: المدير بس، بسبب. مابتدخلش ولا بتطلّع من الدرج. */
    fun adjustCredit(customerId: String, amount0: Double, by: User?, reason: String): String? {
        beginWrite()?.let { return it }
        val c = customerById(customerId) ?: return "العميل مش موجود"
        if (by == null || !by.allows("customers")) return "مش مسموحلك تعمل تسوية"
        if (reason.isBlank()) return "اكتب السبب"
        val amount = Math.round(amount0 * 100.0) / 100.0
        if (amount <= 0.004 || amount > custCredit(customerId) + 0.009) return "المبلغ أكبر من رصيد العميل"
        // تسوية = رصيد بيتشال من غير حركة فلوس: بنسجلها كمرتجع رصيد سالب؟ لا. بنسجل صرف الرصيد نقدًا من الدرج (العميل خد فلوسه).
        mutate { d -> d.copy(
            collections = d.collections + DebtPayment(d.nextCollection, c.id, c.name, nowStamp(), today(), -amount, Pay.CASH, by.name, "refund", reason.trim(), workDay = workDay()),
            nextCollection = d.nextCollection + 1) }
        return writeFailed()
    }
    /** كشف حساب العميل: كل الحركات بالترتيب مع الرصيد الجاري (موجب عليه، سالب له) */
    data class StmtLine(val ts: String, val text: String, val amount: Double, val running: Double)
    fun statement(customerId: String): List<StmtLine> {
        val ev = ArrayList<Triple<String, String, Double>>()
        db.invoices.filter { it.customerId == customerId && it.status == "sale" && it.onCredit > 0.004 }.forEach { ev += Triple(it.ts, "فاتورة ${ltr("#${it.id}")} " + (if (it.balanceUsed > 0.004) "(منها ${money(it.balanceUsed)} من الرصيد)" else "(آجل)"), it.onCredit) }
        db.collections.filter { it.customerId == customerId }.forEach {
            ev += Triple(it.ts, when (it.kind) { "advance" -> "دفعة مقدمة"; "applied" -> "استخدام رصيد ${it.note}"; "returncredit" -> "رصيد من ${it.note}"; "change" -> it.note.ifBlank { "فكة فاتورة" }; "refund" -> "صرف رصيد" + (if (it.note.isNotBlank()) " (${it.note})" else ""); "overpay" -> "زيادة تحصيل فاتورة ${ltr("#${it.invoiceId}")}"; "collect" -> if (it.invoiceId > 0) "تحصيل فاتورة ${ltr("#${it.invoiceId}")}" else "تحصيل"; else -> "تحصيل" }, -it.amount)
        }
        db.returns.filter { it.customerId == customerId && it.creditReduced > 0.004 }.forEach { ev += Triple(it.ts, "مرتجع فاتورة ${ltr("#${it.invoiceId}")}", -it.creditReduced) }
        var run = 0.0
        return ev.sortedBy { it.first }.map { run += it.third; StmtLine(it.first, it.second, it.third, Math.round(run * 100.0) / 100.0) }
    }
    // باركود العميل: 8 أرقام تبدأ بـ99، مش مكرر مع عميل ولا صنف
    fun customerByBarcode(code: String): Customer? = if (code.isBlank()) null else db.customers.firstOrNull { it.barcode == code.trim() }
    fun ensureCustomerBarcode(customerId: String): String {
        writeBlockReason()?.let { return "" }
        val c = customerById(customerId) ?: return ""
        if (c.barcode.isNotBlank()) return c.barcode
        synchronized(lock) {
            var code: String
            do { code = "99" + (100000 + java.util.Random().nextInt(900000)).toString() } while (db.customers.any { it.barcode == code } || barcodeTaken(code))
            upsertCustomer(c.copy(barcode = code))
            return code
        }
    }

    // ---------- إلغاء فاتورة بيع (تصحيح مسجّل، مش مسح) ----------
    fun voidOf(invId: Long): VoidRec? = db.voids.firstOrNull { it.invoiceId == invId }
    /** إلغاء كامل للفاتورة: بيرجّع الكميات للمخزون (بطبقات التكلفة الأصلية) ويعكس الفلوس بنفس طريقة الدفع، ويسجل «ملغية» باسم المدير مع السبب. المدير بس. */
    fun voidInvoice(invId: Long, by: User?, reason: String): String? = synchronized(lock) {
        beginWrite()?.let { return it }
        if (by == null || !by.allows("void")) return "مش مسموحلك تلغي فاتورة"
        if (reason.isBlank()) return "اكتب سبب الإلغاء"
        val inv = db.invoices.firstOrNull { it.id == invId && it.status == "sale" } ?: return "الفاتورة مش موجودة"
        if (voidOf(invId) != null) return "الفاتورة دي اتلغت قبل كده"
        if (failedDelivery(invId)) return "الفاتورة دي فشل توصيل ومتسجلة قبل كده"
        val picks = inv.lines.mapNotNull { l -> val q = returnableQty(inv, l); if (q > 0) l.copy(qty = q) else null }
        if (picks.isEmpty()) return "الفاتورة دي اترجعت كلها قبل كده"
        val refundM = when {
            inv.parts.isNotEmpty() -> inv.parts.maxByOrNull { it.amount }!!.method
            inv.payMethod == Pay.CREDIT -> Pay.CASH
            else -> inv.payMethod
        }
        val before = db.returns.size
        val err = returnItems(invId, picks, refundM, by, reason = "إلغاء فاتورة: ${reason.trim()}")
        if (err != null) return err
        val rid = db.returns.lastOrNull { it.invoiceId == invId }?.id ?: 0L
        val amt = db.returns.drop(before).sumOf { it.amount }
        mutate { d -> d.copy(voids = d.voids + VoidRec((d.voids.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), invId, by.name, reason.trim(), Math.round(amt * 100.0) / 100.0, rid)) }
        return writeFailed()
    }

    // ---------- التراجع عن استلام توريد غلط ----------
    /** آخر استلام لطلب لسه ما اتراجعش عنه */
    fun lastReceiptOf(orderId: Long): ReceiptRec? = db.receipts.lastOrNull { it.orderId == orderId && !it.reversed }
    /** بيرجع null لو ينفع، أو سبب المنع (اتباع منه، اتدفع للمورد...) */
    fun canReverseReceipt(rec: ReceiptRec): String? {
        if (rec.reversed) return "الاستلام ده اتراجع عنه قبل كده"
        for (id in rec.layerIds) {
            val l = db.layers.firstOrNull { it.id == id } ?: return "جزء من الكمية اتباع أو اتنقل، مش هينفع التراجع. اعمل مرتجع للمورد."
            if (l.qtyLeft != l.qtyInit) return "جزء من الكمية اتباع أو اتخصم (هالك/مرتجع/نقل)، مش هينفع التراجع. اعمل مرتجع للمورد."
        }
        val p = db.purchases.firstOrNull { it.id == rec.purchaseId }
        if (p != null && ((p.paidNow ?: 0.0) > 0.004 || paidOf(p.id) > 0.004)) return "اتدفع للمورد من الفاتورة دي، مش هينفع التراجع. اعمل مرتجع للمورد."
        for (it in rec.items) {
            val item = db.items.firstOrNull { x -> x.id == it.itemId } ?: return "الصنف ${it.name} اتمسح"
            if (item.qty < it.shopPcs || item.wqty < it.whPcs) return "مخزون ${it.name} أقل من اللي اتسجل في الاستلام (اتباع أو اتعدّل)، مش هينفع التراجع."
        }
        return null
    }
    /** تراجع مسجّل باسم المدير: بينقص المخزون والطبقات، بيلغي دين المورد من الاستلام ده، وبيرجّع الطلب لمرحلة قبل الاستلام. */
    fun reverseReceipt(receiptId: Long, by: User?, reason: String): String? = synchronized(lock) {
        beginWrite()?.let { return it }
        if (by == null || !by.allows("suppliers")) return "مش مسموحلك تتراجع عن استلام"
        if (reason.isBlank()) return "اكتب السبب"
        val rec = db.receipts.firstOrNull { it.id == receiptId } ?: return "الاستلام مش موجود"
        canReverseReceipt(rec)?.let { return it }
        mutate { d ->
            val items = d.items.map { i -> val r = rec.items.firstOrNull { it.itemId == i.id }; if (r == null) i else i.copy(qty = i.qty - r.shopPcs, wqty = i.wqty - r.whPcs) }
            val layers = d.layers.filterNot { it.id in rec.layerIds }
            val purchases = d.purchases.map { if (it.id == rec.purchaseId && rec.purchaseId != 0L) it.copy(kind = "reversed", total = 0.0, lines = it.lines + "تراجع عن الاستلام بواسطة ${by.name}: ${reason.trim()}") else it }
            val orders = d.orders.map { o ->
                if (o.id != rec.orderId) o else {
                    val lines = o.lines.map { l ->
                        val r = rec.items.firstOrNull { it.itemId == l.itemId && it.unit == l.unit.coerceAtLeast(1) }
                        if (r == null) l else l.copy(receivedQty = (l.receivedQty - r.units).coerceAtLeast(0), applied = (l.applied - r.units).coerceAtLeast(0))
                    }
                    val st = if (lines.any { it.receivedQty > 0 }) "partial" else "pending"
                    o.copy(lines = lines, status = st, receivedDate = "", rev = o.rev + 1, updatedAt = nowStamp())
                }
            }
            d.copy(items = items, layers = layers, purchases = purchases, orders = orders,
                receipts = d.receipts.map { if (it.id == receiptId) it.copy(reversed = true, reversedAt = nowStamp(), reversedBy = by.name, reason = reason.trim()) else it })
        }
        return writeFailed()
    }

    /** تعليق سلة: الاسم اختياري (لو فاضي «سلة N»)، ومين علّقها بيتسجل، وسطر في cartLog */
    fun hold(lines: List<SaleLine>, name: String = "", by: User? = null): Boolean {
        if (lines.isEmpty()) return true
        return mutate { d ->
            val nm = name.trim().ifBlank { "سلة " + (d.invoices.count { it.status == "held" } + 1) }
            val id = d.nextInvoice
            val total = lines.sumOf { it.total }
            val rec = Invoice(id, nowStamp(), lines, total, "held",
                sellerName = by?.name ?: "", sellerId = by?.id ?: "", customerName = nm)
            d.copy(
                nextInvoice = d.nextInvoice + 1,
                invoices = d.invoices + rec,
                cartLog = d.cartLog + CartLogRow(d.nextCartLog, nowStamp(), "hold", id, nm, total, lines.size, by?.name ?: ""),
                nextCartLog = d.nextCartLog + 1
            )
        }
    }

    /** القطع المحجوزة في فواتير معلقة (متاحة تاني أول ما الفاتورة تتكمل أو تتلغي) */
    fun reserved(itemId: String): Int = db.invoices.filter { it.status == "held" }.sumOf { inv -> inv.lines.filter { it.itemId == itemId }.sumOf { it.pieces } }
    /** المتاح للبيع في المحل = كمية المحل - المحجوز */
    fun available(itemId: String): Int {
        val it0 = db.items.firstOrNull { it.id == itemId } ?: return 0
        if (it0.noStock) return 999999
        return it0.qty - reserved(itemId)
    }
    fun heldInvoices(): List<Invoice> = db.invoices.filter { it.status == "held" }.sortedBy { it.id }

    /** إلغاء سلة معلقة: بتتشال وبتتسجل في السجل — القطع بترجع متاحة */
    fun dropHeld(id: Long, by: User? = null) = mutate { d ->
        val inv = d.invoices.firstOrNull { it.id == id && it.status == "held" }
        d.copy(
            invoices = d.invoices.filterNot { it.id == id && it.status == "held" },
            cartLog = if (inv == null) d.cartLog else d.cartLog + CartLogRow(d.nextCartLog, nowStamp(), "drop", id, inv.customerName, inv.total, inv.lines.size, by?.name ?: ""),
            nextCartLog = if (inv == null) d.nextCartLog else d.nextCartLog + 1
        )
    }

    /** استكمال سلة معلقة من أي كاشير: بترجع بنودها للسلة، والصف بيتشال، وسطر في السجل */
    fun resumeHeld(id: Long, by: User? = null): Invoice? {
        val inv = db.invoices.firstOrNull { it.id == id && it.status == "held" } ?: return null
        mutate { d ->
            d.copy(
                invoices = d.invoices.filterNot { it.id == id && it.status == "held" },
                cartLog = d.cartLog + CartLogRow(d.nextCartLog, nowStamp(), "resume", id, inv.customerName, inv.total, inv.lines.size, by?.name ?: ""),
                nextCartLog = d.nextCartLog + 1
            )
        }
        return inv
    }

    /** سجل السلات المعلقة — الأحدث الأول */
    fun cartLogAll(): List<CartLogRow> = db.cartLog.sortedByDescending { it.id }

    // ---------- الصلاحيات: كتالوج مقفول بالنشاط + سجل تغيير ----------
    /** كتالوج الصلاحيات اللي ليها معنى في النشاط الحالي (اللي مش مذكور في الخريطة يظهر في كل الأنشطة) */
    fun permsForActivity(biz: String = BusinessTypes.effective(db.settings)): List<Pair<String, String>> =
        Perm.all.filter { (k, _) -> Perm.applies(k, biz) }

    /** فتح/قفل صلاحية لموظف، وبيسجل مين غيّرها وامتى — سجل إضافة بس */
    fun setPerm(userId: String, key: String, on: Boolean, by: User? = null): Boolean {
        val u = db.users.firstOrNull { it.id == userId } ?: return false
        val label = Perm.all.firstOrNull { it.first == key }?.second ?: key
        val was = u.perms.contains(key)
        if (was == on) return true
        mutate { d ->
            d.copy(
                users = d.users.map { if (it.id == userId) it.copy(perms = if (on) (it.perms + key).distinct() else it.perms - key) else it },
                permLog = (d.permLog + PermLogRow(d.nextPermLog, nowStamp(), by?.name ?: "", u.name, key, label, on)).takeLast(1000),
                nextPermLog = d.nextPermLog + 1
            )
        }
        return writeFailed() == null
    }

    /** تسجيل تغيير صلاحية قديمة (أعلام الحساب) في نفس السجل */
    fun logPermChange(userName: String, key: String, label: String, on: Boolean, by: User? = null): Boolean =
        mutate { d ->
            d.copy(
                permLog = (d.permLog + PermLogRow(d.nextPermLog, nowStamp(), by?.name ?: "", userName, key, label, on)).takeLast(1000),
                nextPermLog = d.nextPermLog + 1
            )
        }.let { writeFailed() == null }

    /** سجل تغيير الصلاحيات — الأحدث الأول، وفلتر باسم الموظف لو اتحدد */
    fun permLogOf(userName: String = ""): List<PermLogRow> =
        db.permLog.asReversed().filter { userName.isBlank() || it.userName == userName }

    /**
     * أرقام تقرير نص الوردية (X) الإضافية — قراءة بس ومابتتخزنش ومابتدخلش التقفيل:
     * إجمالي المبيعات كل الطرق، كل طريقة بعدد فواتيرها ومبلغها، الآجل، المرتجعات، الخصومات.
     */
    fun xSales(start: String, end: String = nowStamp()): XSales {
        fun inW(ts: String) = ts.isNotBlank() && ts >= start && ts <= end
        fun r2(v: Double) = Math.round(v * 100.0) / 100.0
        val sales = db.invoices.filter { it.status == "sale" && inW(it.ts) }
        val on = enabledMethods()
        val methods = Pay.all
            .filter { m -> on.contains(m) || sales.any { s0 -> s0.viaMethod(m) > 0.004 } }
            .map { m ->
                val invs = sales.filter { s0 -> s0.viaMethod(m) > 0.004 }
                MethodTotal(m, invs.size, r2(invs.sumOf { s0 -> s0.viaMethod(m) }), r2(invs.sumOf { s0 -> s0.commVia(m) }))
            }
        val creditInvs = sales.filter { it.onCredit > 0.004 }
        val rets = db.returns.filter { inW(it.ts) && !it.failedDelivery && it.refund > 0.004 }
        return XSales(
            totalSales = r2(sales.sumOf { it.total }),
            invoiceCount = sales.size,
            methods = methods,
            creditAmount = r2(creditInvs.sumOf { it.onCredit }),
            creditCount = creditInvs.size,
            returnsCount = rets.size,
            returnsTotal = r2(rets.sumOf { it.refund }),
            discounts = r2(sales.sumOf { it.discount + it.lines.sumOf { l -> l.discount } }),
            deliveryTotal = r2(sales.filter { it.delivery }.sumOf { it.deliveryFee })
        )
    }

    // ---------- سجل العمليات ----------
    fun txnsOf(date: String = reportDay()): List<Txn> = db.txns.filter { dayKey(it.workDay, it.ts.take(10)) == date }

    /** سطور الشهر الحالي — دي اللي بتتحسب على حد السطور */
    fun monthLines(date: String = today()): Int =
        db.txns.filter { it.ts.startsWith(date.take(7)) }.sumOf { it.lines }

    fun monthCommission(date: String = today()): Double =
        db.txns.filter { it.ts.startsWith(date.take(7)) }.sumOf { it.commission }

    // ---------- أسعار ----------
    fun applyRaise(groups: Set<String>, percent: Double, round5: Boolean = db.settings.roundTo5): Int {
        var changed = 0
        val ok = mutate(commitBeforeDisplay = true) { d ->
            val items = d.items.map { item ->
                if (item.group !in groups) item else {
                    val np = raisedPrice(item.salePrice, percent, round5)
                    // العلبة بتترفع بنفس النسبة، بس سعرها مايعدّيش سعر القطعة الجديد × العدد
                    val npack = if (item.hasPack && item.packPrice > 0)
                        raisedPrice(item.packPrice, percent, round5).coerceAtMost(np * item.perPack)
                    else item.packPrice
                    if (np != item.salePrice || npack != item.packPrice) changed++
                    item.copy(salePrice = np, packPrice = npack)
                }
            }
            d.copy(items = items)
        }
        // -1 = الأسعار ماتحفظتش (ترخيص قراءة فقط أو فشل حفظ) — مفيش «اترفعت الأسعار»
        return if (ok) changed else -1
    }

    // ---------- اليوم ----------
    fun dayInvoices(date: String = reportDay()): List<Invoice> =
        db.invoices.filter { dayKey(it.workDay, it.ts.take(10)) == date }

    fun salesOf(date: String = reportDay()): List<Invoice> =
        dayInvoices(date).filter { it.status == "sale" }

    fun returnsOf(date: String = reportDay()): List<Invoice> =
        dayInvoices(date).filter { it.status == "return" }
    fun returnCount(date: String = reportDay()): Int = returnsOf(date).size + returnRecs(date).size

    fun revenueOf(date: String = reportDay()): Double = salesOf(date).sumOf { it.total } - returnRecs(date).sumOf { it.amount }

    // ---------- مرتجعات (جزئي أو كلي) ----------
    fun returnRecs(date: String = reportDay()): List<ReturnRec> = db.returns.filter { dayKey(it.workDay, it.date) == date }
    /** اللي اترجع قبل كده من السطر ده */
    fun returnedPieces(invId: Long, line: SaleLine): Int =
        db.returns.filter { it.invoiceId == invId }.flatMap { it.lines }.filter {
            it.itemId == line.itemId && (if (line.unit > 1) (it.unit == line.unit || (it.unit == 1 && it.fromUnit == line.unit)) else (it.unit == 1 && it.fromUnit == 0))
        }.sumOf { it.pieces }
    /** القطع اللي لسه تترجع من السطر ده (علبة = عدد قطعها) */
    fun returnablePieces(inv: Invoice, line: SaleLine): Int = line.pieces - returnedPieces(inv.id, line)
    /** عدد الوحدات (علب للسطر بتاع علب) اللي لسه تترجع */
    fun returnableQty(inv: Invoice, line: SaleLine): Int = returnablePieces(inv, line) / line.unit.coerceAtLeast(1)
    fun fullyReturned(inv: Invoice): Boolean = inv.lines.all { returnablePieces(inv, it) <= 0 }
    /** قيمة المرتجع بنصيبه من الخصم */
    fun returnValue(inv: Invoice, picks: List<SaleLine>): Double {
        val gross = inv.total - inv.taxAdded + inv.discount - inv.service
        val ratio = if (gross > 0) inv.total / gross else 1.0
        return Math.round(picks.sumOf { it.total } * ratio * 100.0) / 100.0
    }
    /** فاتورة آجل: المرتجع بيقلل اللي على العميل (مش أقل من صفر)، والباقي يتردّ. بيرجع (اتخصم من الدين، يتردّ) */
    fun creditSplit(inv: Invoice, amount: Double): Pair<Double, Double> {
        if (inv.customerId.isBlank()) return 0.0 to amount
        if (inv.payMethod != Pay.CREDIT && inv.owed <= 0.004) return 0.0 to amount
        val cap = if (inv.payMethod == Pay.CREDIT) Double.MAX_VALUE else (inv.owed - db.returns.filter { it.invoiceId == inv.id }.sumOf { it.creditReduced }).coerceAtLeast(0.0)
        val red = minOf(amount, cap, balanceOf(inv.customerId).coerceAtLeast(0.0) + inv.balanceUsed)
        val r = Math.round(red * 100.0) / 100.0
        return r to Math.round((amount - r) * 100.0) / 100.0
    }
    /** مجموع فلوس المرتجعات المتردة للموظف في شيفته المفتوح (الحد التراكمي بيتحسب عليها + المرتجع الحالي) */
    fun empShiftRefunds(u: User?): Double {
        if (u == null) return 0.0
        val sh = openShiftOf(u) ?: return 0.0
        return db.returns.filter { !it.failedDelivery && it.byName == u.name && it.ts >= sh.startTs }.sumOf { it.refund }
    }
    /** الكاش اللي خرج من الدرج في مرتجعات النهاردة (أيًا كانت طريقة دفع الفاتورة) */
    fun drawerRefunds(date: String = reportDay()): Double = returnRecs(date).filter { it.refundMethod == Pay.CASH }.sumOf { it.refund }
    fun refundsVia(method: String, date: String = reportDay()): Double = returnRecs(date).filter { it.refundMethod == method }.sumOf { it.refund }
    fun returnedOrig(method: String, date: String = reportDay()): Double = returnRecs(date).filter { it.origMethod == method }.sumOf { it.amount }

    fun returnItems(invId: Long, picks: List<SaleLine>, refundMethod: String, by: User?, overrideAmount: Double? = null, failedDelivery: Boolean = false, deliveryLoss: Double = 0.0, reason: String = "", damaged: Boolean = false, overrideBy: String = "", enforceAge: Boolean = true): String? {
        beginWrite()?.let { return it }
        val inv = db.invoices.firstOrNull { it.id == invId && it.status == "sale" } ?: return "الفاتورة مش موجودة"
        val real = picks.filter { it.qty > 0 }
        if (real.isEmpty()) return "اختار كمية الأول"
        // المدة: المعيب له مدته، وغيره له مدة السليم — والقرار في طبقة البيانات مش في الشاشة بس.
        // مسار الاستبدال (exchangeItems) عنده سياسته الخاصة (مدة + كود مدير)، فبيمرّر enforceAge=false
        // عشان مايتقفلش بالقاعدة دي مرتين.
        if (!failedDelivery && enforceAge) returnAgeProblem(inv.ts, reason)?.let { return it }
        // الملابس: التيكيت شرط، والمدة من تاريخ التيكيت، والرد استبدال أو رصيد على العميل — مفيش كاش
        clothesReturnProblem(inv.id, refundMethod)?.let { return it }
        for ((k, g) in real.groupBy { it.itemId to (if (it.fromUnit > 0) it.fromUnit else it.unit) }) {
            val l = inv.lines.firstOrNull { it.itemId == k.first && it.unit == k.second } ?: return "صنف مش في الفاتورة"
            if (g.sumOf { it.pieces } > returnablePieces(inv, l)) return "كمية المرتجع أكبر من اللي اتباع"
        }
        val remaining = Math.max(0.0, inv.total - db.returns.filter { it.invoiceId == inv.id }.sumOf { it.amount })
        if (overrideAmount != null && (overrideAmount < 0 || overrideAmount > remaining + 0.001)) return "مبلغ المرتجع لازم يكون من صفر لحد اللي لسه متبقي من الفاتورة (${money(remaining)} ج.م)"
        if (failedDelivery) {
            if (!inv.delivery) return "الفاتورة دي مش توصيل"
            if (failedDelivery(inv.id)) return "فشل التوصيل اتسجل قبل كده"
            for (l in inv.lines) {
                val got = real.filter { it.itemId == l.itemId && (if (it.fromUnit > 0) it.fromUnit else it.unit) == l.unit }.sumOf { it.pieces }
                if (got != returnablePieces(inv, l)) return "فشل التوصيل لازم يرجّع كل الأصناف المتبقية"
            }
            if (deliveryLoss < 0) return "مبلغ المندوب غلط"
        }
        val amount = Math.round((overrideAmount ?: Math.min(returnValue(inv, real), remaining)) * 100.0) / 100.0
        val (red, refund) = creditSplit(inv, amount)
        // استبدال: قيمة الأصناف الراجعة بتتحول للفاتورة الجديدة، فمفيش فلوس بتخرج من الدرج في الحركة دي
        val noMoney = refundMethod == "exchange"
        val refundEff = if (noMoney) 0.0 else refund
        // مرتجع كاش بيمشي من الدرج: لازم يكون فيه
        if (!noMoney && Pay.isCash(refundMethod) && refundEff > 0.004) cashOutBlocked(refundEff, "المرتجع", "قلّل المبلغ، أو رد بفيزا/فودافون أو رصيد للعميل.")?.let { return it }
        // مرتجع كرصيد: الفلوس مابتخرجش من الدرج، بتتحفظ رصيد للعميل (لازم الفاتورة تكون على عميل)
        val toBalance = refundMethod == "balance" && refundEff > 0.004
        if (refundMethod == "balance" && inv.customerId.isBlank()) return "الفاتورة مش على عميل، مينفعش رصيد"
        // ضوابط الموظف: سبب إجباري، والمرتجعات التراكمية في الشيفت فوق حد معين محتاجة موافقة مدير
        if (isEmp(by) && !failedDelivery) {
            if (reason.isBlank()) return "اكتب سبب المرتجع الأول"
            val cum = refundEff + empShiftRefunds(by)
            if (cum > db.settings.returnPinLimit && overrideBy.isBlank()) return "مرتجعاتك في الشيفت ده هتعدّي ${money(db.settings.returnPinLimit)} ج.م — محتاج موافقة المدير بكوده"
        }
        mutate { d ->
            val pcs = real.groupBy { it.itemId }.mapValues { (_, v) -> v.sumOf { it.pieces } }
            // تالف: مابيرجعش للمخزون، بيتسجل هالك بتكلفته
            // المرتجع بيرجع للخلية بتاعتها كمان (مقاس/لون)، مش لكمية الصنف بس
            val cells = real.filter { it.size.isNotBlank() || it.color.isNotBlank() }
                .groupBy { it.size to it.color }.mapValues { (_, v) -> v.sumOf { it.pieces } }
            fun backVariants(item: pos.data.Item): List<pos.data.Variant> =
                if (cells.isEmpty() || item.variants.isEmpty()) item.variants else item.variants.map { v ->
                    val b = cells[v.size to v.color] ?: 0
                    if (b > 0) v.copy(qty = v.qty + b) else v
                }
            val items = if (damaged) d.items.map { item -> val n = pcs[item.id]; if (n == null) item else item.copy(soldCount = (item.soldCount - n).coerceAtLeast(0)) }
                else d.items.map { item -> val n = pcs[item.id]; if (n == null) item else item.copy(qty = item.qty + n, variants = backVariants(item), soldCount = (item.soldCount - n).coerceAtLeast(0)) }
            // المرتجع السليم بيرجع للمحل بطبقة تكلفة بسعر تكلفة سطر البيع الأصلي
            var layers = d.layers; var nextL = d.nextLayer
            if (!damaged) real.forEach { l ->
                val c = if (l.cost >= 0) l.cost else (d.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0)
                layers = layers + CostLayer(nextL, l.itemId, nowStamp(), l.pieces, l.pieces, c, "shop"); nextL++
            }
            val wasteAdd = if (!damaged) emptyList() else real.map { l ->
                val item = d.items.firstOrNull { it.id == l.itemId }
                Waste((d.wastes.maxOfOrNull { it.id } ?: 0L) + 1 + real.indexOf(l), nowStamp(), today(), l.itemId, l.name, l.pieces, item?.scale ?: 1, item?.unitWord ?: "",
                    "مرتجع تالف فاتورة ${ltr("#$invId")}" + (if (reason.isNotBlank()) " ($reason)" else ""), Math.round(lineCost(l) * 100.0) / 100.0, by?.name ?: "")
            }
            val loss = if (failedDelivery) Math.round(deliveryLoss * 100.0) / 100.0 else 0.0
            val rec = ReturnRec(d.returns.size.toLong() + 1, nowStamp(), today(), inv.id, real, amount, inv.payMethod, red, refundEff, refundMethod, inv.customerId, by?.name ?: "", failedDelivery, loss, reason.trim(), damaged, overrideBy, workDay())
            val exp = if (loss > 0) listOf(Expense(d.nextExpense, today(), "توصيل فاشل", loss, "فاتورة ${ltr("#${inv.id}")}", by?.name ?: "", Pay.CASH, "مندوب التوصيل", by?.id ?: "", nowStamp(), 0L, workDay())) else emptyList()
            val balColl = if (toBalance) listOf(DebtPayment(d.nextCollection, inv.customerId, inv.customerName, nowStamp(), today(), Math.round(refund * 100.0) / 100.0, "balance", by?.name ?: "", "returncredit", "مرتجع فاتورة ${ltr("#${inv.id}")}", workDay = workDay())) else emptyList()
            d.copy(collections = d.collections + balColl, nextCollection = d.nextCollection + balColl.size, items = items, returns = d.returns + rec, nextTxn = d.nextTxn + 1, expenses = d.expenses + exp, nextExpense = d.nextExpense + exp.size,
                layers = layers, nextLayer = nextL,
                wastes = d.wastes + wasteAdd,
                txns = if (refundEff <= 0 || toBalance) d.txns else d.txns + Txn(id = d.nextTxn, ts = nowStamp(), invoiceId = inv.id, kind = "return", method = refundMethod,
                    amount = -refundEff, commission = 0.0, total = -refundEff, seller = by?.name ?: inv.sellerName, lines = 1, workDay = workDay()))
        }
        return writeFailed()
    }

    // ---------- تيكيت الملابس: بيع المصفوفة بيطلّع تيكيت، والتيكيت هو الحاكم ----------
    fun clothesTickets(): List<ClothesTicket> = db.clothesTickets.sortedByDescending { it.id }
    fun clothesTicketsOf(day: String = reportDay()): List<ClothesTicket> = db.clothesTickets.filter { dayKey(it.workDay, it.ts.take(10)) == day }
    fun clothesTicketOf(invoiceId: Long): List<ClothesTicket> = db.clothesTickets.filter { it.invoiceId == invoiceId }
    fun clothesTicketNo(no: String): ClothesTicket? = db.clothesTickets.firstOrNull { it.no.trim().equals(no.trim(), true) }

    /** سطر عليه مقاس أو لون = قطعة ملابس بتطلع تيكيت */
    private fun isClothesLine(l: SaleLine): Boolean = l.size.isNotBlank() || (l.color.isNotBlank() && l.color != "بدون")

    /**
     * إصدار تيكيتات فاتورة: تيكيت لكل سطر مقاس/لون، سعره هو اللي اتحاسب عليه،
     * وفرقه عن سعر النظام بيتسجل عشان يتنبّه عليه في تقفيل اليوم.
     */
    fun issueClothesTickets(invoiceId: Long, by: User? = null): Int {
        val inv = db.invoices.firstOrNull { it.id == invoiceId } ?: return 0
        val lines = inv.lines.filter { isClothesLine(it) && it.qty > 0 }
        if (lines.isEmpty()) return 0
        val have = db.clothesTickets.filter { it.invoiceId == invoiceId }.map { it.itemId + "|" + it.size + "|" + it.color }.toSet()
        var n = 0
        mutate { d ->
            var next = d.nextClothesTicket
            val add = ArrayList<ClothesTicket>()
            lines.forEach { l ->
                if ((l.itemId + "|" + l.size + "|" + l.color) in have) return@forEach
                val item = d.items.firstOrNull { it.id == l.itemId }
                val cellPrice = item?.variants?.firstOrNull { v -> v.size == l.size && v.color == l.color }?.price ?: 0.0
                val list = if (cellPrice > 0) cellPrice else (item?.salePrice ?: l.price)
                val diff = Math.round((l.price - list) * 100.0) / 100.0
                add.add(ClothesTicket(next, "T-" + next, nowStamp(), inv.workDay.ifBlank { inv.ts.take(10) }, inv.id, l.itemId, l.name,
                    l.size, l.color, l.qty, l.price, list, diff, inv.sellerName, inv.customerId, inv.customerName, 0, by?.name ?: ""))
                next++
                n++
            }
            if (add.isEmpty()) d else d.copy(clothesTickets = d.clothesTickets + add, nextClothesTicket = next)
        }
        return n
    }

    /** التيكيتات اللي فيها فرق بين سعر التيكيت وسعر النظام — تنبيه لازم يبان */
    fun clothesTicketDiffs(day: String = reportDay()): List<ClothesTicket> = clothesTicketsOf(day).filter { it.hasDiff }

    /**
     * حكم مرتجع الملابس: التيكيت شرط، والمدة من تاريخ التيكيت، والرد استبدال أو رصيد على العميل — مفيش كاش.
     * بيرجع نص المشكلة (أو null لو تمام) — نفس أسلوب باقي الحواجز.
     */
    fun clothesReturnProblem(invoiceId: Long, method: String): String? {
        val inv = db.invoices.firstOrNull { it.id == invoiceId } ?: return "الفاتورة مش موجودة"
        if (inv.lines.none { isClothesLine(it) }) return null      // مش ملابس: القواعد العادية
        val tickets = clothesTicketOf(invoiceId)
        if (tickets.isEmpty()) return "مرتجع الملابس محتاج تيكيت الفاتورة — من غير التيكيت مفيش مرتجع"
        if (method == "exchange") return null
        if (method != "balance") return "مرتجع الملابس استبدال أو رصيد على العميل — مفيش كاش ولا تحويل"
        val t = tickets.minByOrNull { it.ts } ?: return null
        return clothesReturnAgeProblem(clothesTicketAgeDays(t))
    }

    /** عمر التيكيت بالأيام من يوم بيعه */
    fun clothesTicketAgeDays(t: ClothesTicket): Int {
        val soldDay = t.workDay.ifBlank { t.ts.take(10) }
        return try {
            java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(soldDay), java.time.LocalDate.parse(today())).toInt()
        } catch (_: Throwable) { 0 }
    }

    /** المدة المسموحة للمرتجع: نفس مدة المرتجع في الإعدادات، وبعدها مفيش مرتجع */
    fun clothesReturnAgeProblem(days: Int): String? =
        if (returnsClosed()) "الاستبدال والإرجاع مقفولين من الإعدادات — مفيش مرتجع"
        else if (days > returnDays()) "عدّى " + returnDays() + " يوم على التيكيت ($days يوم) — مفيش مرتجع" else null

    /** تقفيل يوم الملابس: تيكيتات اليوم والفرق والمرتجعات والرصيد والاستبدال، وفواتير فيها مقاسات من غير تيكيت */
    fun clothesDayClose(day: String = reportDay()): ClothesDayClose {
        val ts = clothesTicketsOf(day)
        val sizedInv = db.invoices.filter { it.status == "sale" && dayKey(it.workDay, it.ts.take(10)) == day && it.lines.any { l -> isClothesLine(l) } }
        val withTicket = db.clothesTickets.map { it.invoiceId }.toSet()
        val recs = returnRecs(day).filter { r -> db.invoices.firstOrNull { it.id == r.invoiceId }?.lines?.any { isClothesLine(it) } == true }
        fun r2(v: Double) = Math.round(v * 100.0) / 100.0
        return ClothesDayClose(
            day = day, tickets = ts.size, pieces = ts.sumOf { it.qty }, total = r2(ts.sumOf { it.price * it.qty }),
            diffTickets = ts.count { it.hasDiff }, diffTotal = r2(ts.filter { it.hasDiff }.sumOf { it.diff * it.qty }),
            returns = recs.size, returnedValue = r2(recs.sumOf { it.amount }),
            creditGiven = r2(recs.filter { it.refundMethod == "balance" }.sumOf { it.refund }),
            exchanges = recs.count { it.refundMethod == "exchange" },
            cashRefunds = recs.count { it.refundMethod != "exchange" && it.refundMethod != "balance" },
            invoicesWithSizes = sizedInv.size, invoicesWithoutTicket = sizedInv.count { it.id !in withTicket }
        )
    }

    // ---------- لفات الكهربا (سلك بالمتر) ----------
    fun rollsOf(itemId: String): List<Roll> = db.rolls.filter { it.itemId == itemId }.sortedBy { it.id }
    fun openRolls(itemId: String): List<Roll> = rollsOf(itemId).filter { it.isOpen }
    /** إجمالي المتبقي في اللفات المفتوحة (سنتيمتر) */
    fun rollsRemainingCm(itemId: String): Int = openRolls(itemId).sumOf { it.remainingCm }
    /** الفرق بين مخزون الصنف ومجموع اللفات: صفر = مطابق، موجب = أمتار في المخزون مش متسجلة على لفة */
    fun rollMismatchCm(itemId: String): Int {
        val it0 = db.items.firstOrNull { it.id == itemId } ?: return 0
        return it0.qty - rollsRemainingCm(itemId)
    }

    /** لفة جديدة: بتسجل طولها، والمخزون نفسه بيتزود من الاستلام/الشراء زي العادة */
    fun addRoll(itemId: String, meters: Double, label: String = "", by: User? = null): String? {
        beginWrite()?.let { return it }
        if (db.items.none { it.id == itemId }) return "الصنف مش موجود"
        val cm = Math.round(meters.coerceAtLeast(0.0) * 100.0).toInt()
        if (cm <= 0) return "اكتب طول اللفة بالمتر"
        mutate { d ->
            val id = d.rolls.maxOfOrNull { it.id } ?: 0L
            d.copy(rolls = d.rolls + Roll(id + 1, itemId, label.trim(), cm, 0, 0, false, nowStamp(), by?.name ?: ""))
        }
        return writeFailed()
    }

    /** هالك قص من لفة (أطراف): بينزل من اللفة ومن المخزون، وبيتسجل هالك باسم اللي سجّله */
    fun rollWaste(rollId: Long, meters: Double, reason: String, by: User?): String? {
        beginWrite()?.let { return it }
        val r = db.rolls.firstOrNull { it.id == rollId } ?: return "اللفة مش موجودة"
        if (!r.isOpen) return "اللفة دي مقفولة"
        val cm = Math.round(meters.coerceAtLeast(0.0) * 100.0).toInt()
        if (cm <= 0) return "اكتب الأمتار"
        if (cm > r.remainingCm) return "أكبر من المتبقي في اللفة (" + r.remainingText + ")"
        var err: String? = null
        mutate { d ->
            val item = d.items.firstOrNull { it.id == r.itemId }
            if (item == null) { err = "الصنف مش موجود"; return@mutate d }
            val w = d.wastes + Waste((d.wastes.maxOfOrNull { it.id } ?: 0L) + 1, nowStamp(), today(), item.id, item.name, cm, item.scale, item.unitWord,
                if (reason.isBlank()) "هالك قص" else reason.trim(), Math.round(item.buyPrice * cm / item.scale * 100.0) / 100.0, by?.name ?: "")
            d.copy(
                rolls = d.rolls.map { if (it.id == rollId) it.copy(wasteCm = it.wasteCm + cm) else it },
                items = d.items.map { if (it.id == item.id) it.copy(qty = (it.qty - cm).coerceAtLeast(0)) else it },
                wastes = w
            )
        }
        return err ?: writeFailed()
    }

    /** كام يوم عدّوا من تاريخ (نص ISO) للنهاردة — مدة الاستبدال */
    fun daysSinceTs(ts: String): Long = try {
        ChronoUnit.DAYS.between(LocalDate.parse(ts.take(10)), LocalDate.now())
    } catch (e: Throwable) { 0L }

    /**
     * استبدال عميل: حركتين — مرتجع للأصناف القديمة وبيعة للأصناف الجديدة، والفرق بس هو اللي بيتحرك في الدرج.
     * جوّه مدة الاستبدال (من الإعدادات) أي موظف يقدر؛ بعد المدة لازم كود مدير، والاسم بيتسجل على المرتجع.
     * بيرجع (رقم فاتورة البيع الجديدة، رسالة الخطأ).
     */
    fun exchangeItems(oldInvId: Long, picks: List<SaleLine>, newLines: List<SaleLine>, seller: User?, method: String = Pay.CASH, paid: Double = 0.0,
                      managerCode: String = "", customerId: String = "", reason: String = ""): Pair<Long, String?> {
        val inv = db.invoices.firstOrNull { it.id == oldInvId && it.status == "sale" } ?: return 0L to "الفاتورة مش موجودة"
        val real = picks.filter { it.qty > 0 }
        if (real.isEmpty()) return 0L to "اختار الأصناف الراجعة الأول"
        if (newLines.isEmpty()) return 0L to "اختار الأصناف الجديدة الأول"
        val days = daysSinceTs(inv.ts)
        var mgr = ""
        if (returnsClosed()) return 0L to "الاستبدال والإرجاع مقفولين من الإعدادات"
        if (days > returnDays()) {
            val m = managerByApprovalPin(managerCode) ?: return 0L to "الاستبدال بعد ${returnDays()} يوم محتاج كود مدير"
            mgr = m.name
        }
        val oldValue = returnValue(inv, real)
        val newTotal = Math.round(newLines.sumOf { it.total } * 100.0) / 100.0
        val diff = Math.round((newTotal - oldValue) * 100.0) / 100.0
        val why = if (reason.isBlank()) "استبدال" else "استبدال: " + reason.trim()
        // الجديد أغلى أو يساوي: القيمة بتتحول للفاتورة الجديدة (مفيش كاش خارج)، والعميل بيدفع الفرق بس
        // الجديد أرخص: القديم بيتردّ كاش/تحويل زي أي مرتجع، والجديد بيتحصل بكامل سعره — الصافي = الفرق
        val retErr = if (diff >= 0) returnItems(oldInvId, real, "exchange", seller, reason = why, overrideBy = mgr, enforceAge = false)
                     else returnItems(oldInvId, real, if (Pay.isCash(method)) Pay.CASH else method, seller, reason = why, overrideBy = mgr, enforceAge = false)
        if (retErr != null) return 0L to retErr
        val pre = if (diff >= 0) Math.min(oldValue, newTotal) else 0.0
        val cashIn = if (diff >= 0) diff else newTotal
        val id = sell(newLines, seller = seller, method = method, paid = cashIn, prepaid = pre, customerId = customerId, source = "exchange")
        if (id <= 0L) return 0L to "فاتورة الاستبدال ما اتعملتش — راجع طريقة الدفع والمبلغ (المطلوب ${money(cashIn)} ج.م)"
        return id to null
    }

    /** تكلفة سطر: السعر اللي اتسجل وقت البيع، ولو الفاتورة القديمة بسعر الشراء الحالي */
    fun lineCost(l: SaleLine): Double =
        (if (l.cost >= 0) l.cost else (db.items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0)) * l.pieces / l.scale

    /** الربح التقديري = إجمالي الفاتورة (بعد الخصم وقبل الرسوم) − تكلفة سطورها.
     *  مجموع السطور مش إجمالي الفاتورة: أي خصم على الفاتورة كان بيخلي الربح أكبر من المبيعات. */
    fun profitOf(date: String = reportDay()): Double {
        val p = salesOf(date).sumOf { inv -> inv.total - inv.taxAdded - inv.lines.sumOf { l -> lineCost(l) } } -
            returnRecs(date).sumOf { r -> r.amount - r.lines.sumOf { l -> lineCost(l) } }
        return Math.round(p * 100.0) / 100.0
    }

    /** توصيل: رسوم الفواتير اللي اتسلمت (مش اللي فشلت) */
    fun failedDelivery(invId: Long): Boolean = db.returns.any { it.invoiceId == invId && it.failedDelivery }
    fun deliveryFeesOf(date: String = reportDay()): Double = salesOf(date).filter { it.delivery && !failedDelivery(it.id) }.sumOf { it.deliveryFee }
    fun deliveryCountOf(date: String = reportDay()): Int = salesOf(date).count { it.delivery && !failedDelivery(it.id) }
    fun failedDeliveriesOf(date: String = reportDay()): List<ReturnRec> = returnRecs(date).filter { it.failedDelivery }

    fun closeDay(viewer: User? = null): File? = try {
        val day = reportDay()
        val report = buildDayReport(viewer)
        val f = File(dir, if (viewer.maySeeManagerFigures) "day-$day.txt" else "day-sales-$day.txt")
        f.writeText(report)
        mutate { d -> d.copy(settings = d.settings.copy(lastDayClose = day)) }
        f
    } catch (t: Throwable) { null }

    fun buildDayReport(viewer: User? = null): String {
        val sb = StringBuilder()
        val sales = salesOf()
        val returns = returnsOf()
        sb.appendLine("${AppInfo.NAME} — تقرير يوم ${fmtDate(reportDay())}")
        sb.appendLine("========================")
        sb.appendLine("عدد الفواتير: ${sales.size}")
        sb.appendLine("إجمالي المبيعات: ${money(revenueOf())} ج.م")
        if (viewer.maySeeManagerFigures) sb.appendLine("الربح التقديري: ${money(profitOf())} ج.م")
        sb.appendLine("مرتجعات: ${returnCount()}" + (if (returnRecs().isNotEmpty()) " (${money(returnRecs().sumOf { it.amount })} ج.م)" else ""))
        if (deliveryCountOf() > 0) sb.appendLine("توصيل: ${deliveryCountOf()} فاتورة، رسوم ${money(deliveryFeesOf())} ج.م للمندوب (خارج المبيعات)")
        failedDeliveriesOf().forEach { sb.appendLine("توصيل فاشل: فاتورة ${ltr("#${it.invoiceId}")} — مصروف ${money(it.deliveryLoss)} ج.م للمندوب") }
        val disc = sales.sumOf { it.discount }
        if (disc > 0) sb.appendLine("إجمالي الخصومات: ${money(disc)} ج.م")
        sb.appendLine()
        sb.appendLine("عمليات الكاش:")
        var cashInDrawer = 0.0
        var transfers = 0.0
        var cashCount = 0
        var transferCount = 0
        methodTotals().forEach { mt ->
            if (Pay.isCash(mt.method)) { cashInDrawer += mt.total; cashCount += mt.count }
            else { transfers += mt.total; transferCount += mt.count }
        }
        sb.appendLine(" - عدد الفواتير: $cashCount")
        sb.appendLine(" - الإجمالي: ${money(cashInDrawer)} ج.م")
        val dref = drawerRefunds()
        if (returnRecs().isNotEmpty()) sb.appendLine(" - مرتجعات اتردّ كاش من الدرج: ${money(dref)} ج.م")
        sb.appendLine(" - الكاش اللي في الدرج: ${money(cashInDrawer)} ج.م")
        val colls = collectionsOf()
        if (colls.isNotEmpty()) {
            sb.appendLine(" - تحصيل ديون كاش دخل الدرج: ${money(collectedVia(Pay.CASH))} ج.م")
        }
        val exps = expensesOf()
        if (exps.isNotEmpty()) {
            sb.appendLine(" - مصروفات اليوم من الدرج: ${money(drawerExpenses())} ج.م")
            sb.appendLine(" - الصافي في الدرج بعد المصروفات: ${money(cashInDrawer + collectedVia(Pay.CASH) - drawerExpenses())} ج.م")
            sb.appendLine()
            sb.appendLine("المصروفات:")
            exps.forEach { sb.appendLine(" - ${it.type}: ${money(it.amount)} ج.م (${if (it.paidFrom == Pay.CASH) "من الدرج" else Pay.label(it.paidFrom)})" +
                (if (it.paidTo.isNotBlank()) " لـ ${it.paidTo}" else "") + (if (it.note.isNotBlank()) " - ${it.note}" else "")) }
        }
        val cs = creditSalesOf()
        if (cs.isNotEmpty() || colls.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("الآجل:")
            if (cs.isNotEmpty()) sb.appendLine(" - مبيعات آجل: ${money(cs.sumOf { it.onCredit })} ج.م (${cs.size} فاتورة)")
            cs.forEach { sb.appendLine("    · ${it.customerName}: ${money(it.onCredit)} ج.م${if (it.owed > 0) " (جزء من فاتورة ${ltr("#${it.id}")})" else ""}") }
            colls.forEach { sb.appendLine(" - تحصيل من ${it.customerName}: ${money(it.amount)} ج.م (${if (it.method == Pay.CASH) "الدرج" else Pay.label(it.method)})") }
            sb.appendLine(" - إجمالي اللي على العملاء دلوقتي: ${money(totalOwed())} ج.م")
        }
        sb.appendLine()
        sb.appendLine("عمليات التحويل:")
        if (transferCount == 0) sb.appendLine(" - مفيش تحويلات النهاردة")
        methodTotals().filterNot { Pay.isCash(it.method) }.forEach { mt ->
            sb.appendLine(" - ${Pay.label(mt.method)} (${mt.count} فاتورة): ${money(mt.total)} ج.م")
        }
        sb.appendLine(" - إجمالي التحويلات: ${money(transfers)} ج.م")
        val comm = commissionOf()
        sb.appendLine()
        sb.appendLine("العمولات (منفصلة عن المبيعات):")
        if (comm <= 0) {
            sb.appendLine(" - مفيش عمولات النهاردة")
        } else {
            methodTotals().filter { !Pay.isCash(it.method) && it.commission > 0 }.forEach { mt ->
                sb.appendLine(" - ${Pay.label(mt.method)}: ${money(mt.commission)} ج.م")
            }
            sb.appendLine(" - إجمالي العمولات: ${money(comm)} ج.م")
            sb.appendLine(" - المفروض في المحفظة/البنك: ${money(transfers + comm)} ج.م")
        }
        sb.appendLine()
        val txns = txnsOf()
        if (txns.isNotEmpty()) {
            sb.appendLine("سجل عمليات الدفع (${txns.size} عملية — سطور الشهر: ${monthLines()})")
            txns.forEach { t ->
                sb.appendLine(" - ${fmtTime(t.ts)} · فاتورة ${ltr("#${t.invoiceId}")} · ${Pay.label(t.method)}" +
                    " · ${money(t.amount)} ج.م" +
                    (if (t.commission != 0.0) " + عمولة ${money(t.commission)} = ${money(t.total)} ج.م" else "") +
                    (if (t.kind == "return") " (مرتجع)" else "") +
                    (if (t.seller.isNotBlank()) " · ${t.seller}" else ""))
            }
            sb.appendLine()
        }
        sb.appendLine("الأصناف المباعة:")
        val sold = sales.flatMap { it.lines }.groupBy { it.fullLabel }
        sold.forEach { (name, lines) ->
            val q = lines.sumOf { it.qty }
            val t = lines.sumOf { it.total }
            sb.appendLine(" - $name × $q = ${money(t)}")
        }
        sb.appendLine()
        sb.appendLine("أصناف خلصت أو قربت تخلص:")
        liveItems.filter { it.low }.forEach { sb.appendLine(" - ${it.name} (باقي ${it.stockText(it.qty)})") }
        return sb.toString()
    }

    fun setBrandMode(m: String) = mutate { d -> d.copy(settings = d.settings.copy(brandMode = m)) }
    fun setLogo(b64: String) = mutate { d -> d.copy(settings = d.settings.copy(logoPng = b64)) }
    fun setDark(on: Boolean) = setDisplayPref(darkMode = on)

    fun setScale(s: Float) = setDisplayPref(uiScale = s)

    /**
     * تفضيلات العرض (تكبير الواجهة والوضع الداكن) مش بيانات محل، فقفل الكتابة بتاع الترخيص مابيمنعهمش:
     * حد قافل الترخيص لسه محتاج يكبّر الخط عشان يشوف الشاشة.
     * الاستثناء مقفول على الحقلين دول بالظبط: الأساس هو الملف اللي على القرص زي ما هو، والحقلين بس
     * بيتغيّروا من الذاكرة. أي تعديل تاني في الذاكرة — حتى لو حصل — مش بيوصل الملف من هنا،
     * لأننا مابنكتبش نسخة الذاكرة، بنكتب نسخة القرص بعد ما نلمس فيها الحقلين.
     */
    private fun setDisplayPref(uiScale: Float? = null, darkMode: Boolean? = null): Boolean {
        if (loadFailed) return false   // ملف مش مقروء: مفيش كتابة فوقه من أي طريق
        synchronized(lock) {
            val st = db.settings
            val prefs = st.copy(uiScale = uiScale ?: st.uiScale, darkMode = darkMode ?: st.darkMode)
            db = db.copy(settings = prefs)
            val onDisk = try { json.decodeFromString(Db.serializer(), file.readText()) } catch (_: Throwable) { null }
            val base = onDisk ?: db
            save(base.copy(settings = base.settings.copy(uiScale = prefs.uiScale, darkMode = prefs.darkMode)))
            return saveError.isEmpty()
        }
    }
    fun setRound5(b: Boolean) = mutate { d -> d.copy(settings = d.settings.copy(roundTo5 = b)) }
}

/** حصيلة تقرير التوصيل لفترة */
data class DeliveryReport(
    val count: Int = 0, val delivered: Int = 0, val returned: Int = 0,
    val fees: Double = 0.0, val perRep: Map<String, Double> = emptyMap()
)

/** أداء مندوب في فترة */
data class RepStat(val delivered: Int = 0, val returned: Int = 0, val fees: Double = 0.0)

/**
 * أرضية النشاط: أقدم يوم ممكن يكون نشاط حقيقي في البرنامج (بداية شهر أول إصدار).
 * أي تاريخ قبلها بيتجاهل في أنكور التجربة — ملفات التمبلت والنسخ التجريبية فيها تواريخ قديمة.
 */
/**
 * أرضية حساب التجربة: أي تاريخ نشاط أقدم من كده بيتقصّ عليه ومش بيتحسب.
 *
 * **ليه موجودة:** التجربة بتبدأ من أقدم نشاط في بيانات المحل (`earliestActivitySec`) عشان
 * مسح `licence.json` أو تنزيل نسخة قديمة مايبدأش ٣٠ يوم جداد. لكن ملفات التمبلت والنسخ
 * التجريبية القديمة فيها تواريخ من ٢٠٢٤/٢٠٢٥، ولو حسبناها كان أي محل جديد هيتولد بتجربة
 * خلصت من يوم ما فتح. فالأرضية دي بتقصّ التواريخ دي وتبدأ العدّ من أول تاريخ حقيقي بعدها.
 *
 * **متشيلهاش من غير ما تعرف ده** — شيلها معناه إن أي بيانات مستوردة قديمة تحرق تجربة المحل.
 * ثابتة في الكود، مش تاريخ النهاردة، عشان مايتغيرش معاها سلوك النسخ القديمة.
 */
val LICENCE_ACTIVITY_FLOOR: java.time.LocalDate = java.time.LocalDate.of(2026, 11, 1)

/**
 * الأيام اللي فيها أثر حقيقي إن المحل استخدم البرنامج: بيع، وردية، بلايستيشن،
 * استلام بضاعة، مرتجع مورد، أمر شغل، حضور موظف. مش لازم يبقى فيه بيع —
 * محل رفع بضاعة ووصّل أوامر شغل واستخدم البرنامج ده محل مستخدم، مش محل جديد.
 */
fun licenceActivityDays(d: Db): List<String> = buildList {
    d.invoices.forEach { add(it.ts.take(10)) }
    d.shifts.forEach { add(it.startTs.take(10)) }
    d.psSessions.forEach { add(it.startTs.take(10)) }
    d.purchases.forEach { add((if (it.date.isNotBlank()) it.date else it.ts).take(10)) }
    d.supplierReturns.forEach { add((if (it.date.isNotBlank()) it.date else it.ts).take(10)) }
    d.workOrders.forEach { add((if (it.createdAt.isNotBlank()) it.createdAt else it.dueAt).take(10)) }
    d.attendance.forEach { add(it.date.take(10)) }
}.filter { it.length == 10 }
