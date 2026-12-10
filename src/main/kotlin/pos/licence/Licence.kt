package pos.licence

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pos.AppInfo
import pos.data.dataDir
import java.io.File
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import java.util.UUID

/**
 * ترخيص Odycash على جهاز المحل.
 *
 * القواعد اللي بنمشي عليها (اتفقت مع أمرو):
 * 1) جهاز فيه بيانات وماعملش تفعيل ولا مرة: شغال بالكامل، وفيه شريط «نسخة غير مفعّلة» للأبد، مفيش عدّاد ومفيش قفل.
 * 2) جهاز اتعمل عليه تفعيل مرة: لو الترخيص خلص أو اتلغى، بيتحسب من exp + grace_days. مسح الملف المحلي
 *    مابيرجّعوش لـ«مفعلش ولا مرة» — بيرجع PENDING أو GRACE، يعني الشريط مش باب خلفي.
 * 3) القفل (قراءة فقط) بييجي من السيرفر بس (revoked/expired) أو من انتهاء المدة، ومابيمسحش ولا بيخفي بيانات أبدًا.
 * 4) التوقيع بيتشاف على الجهاز بالمفتاح العام المثبّت، فالتوكن شغال أوفلاين. مابننسألش السيرفر عن المفتاح.
 */
@Serializable
data class LicState(
    val email: String = "",              // إيميل حساب جوجل اللي المحل سجل بيه (lowercase)
    val name: String = "",               // اسم المحل اللي اتكتب في شاشة التفعيل
    val fingerprint: String = "",        // بصمة الجهاز: بتتولد مرة وبتتحفظ، عمرها ما بتتحسب من حاجة بتتغير
    val token: String = "",              // آخر توكن اتشاف بنجاح
    val expFloor: Long = 0L,             // أعلى exp اتشاف — أرضية، عشان تغيير ساعة الجهاز مايمدّدش الترخيص
    val graceDays: Int = 7,
    val lastCheckAt: Long = 0L,
    val requestId: String = "",          // رقم الطلب المعلق اللي السيرفر رجّعه
    val activatedOnce: Boolean = false,  // اتوصلنا بتوكن سليم مرة واحدة على الأقل (بيتكتب في مكانين)
    val lastSeenLocal: Long = 0L,        // آخر تاريخ شافه البرنامج (ثانية): بيكشف رجوع ساعة الجهاز لورا
    val clockOffset: Long = 0L,          // فرق ساعة الجهاز عن السيرفر (iat) بعد آخر تحقق ناجح
    val graceStart: Long = 0L,           // بداية مهلة التحقق لو التوكن المحلي ضاع بعد التفعيل
    val trialStart: Long = 0L            // بداية التجربة (٣٠ يوم) — بتتكتب في الملف وفي بيانات المحل، والأقدم هو اللي يمشي
)

/** حالة الترخيص زي ما الشاشة بتعرضها */
enum class LicPhase {
    SETUP,        // جهاز جديد مفيش فيه بيانات: شاشة التفعيل بس
    TRIAL,        // فيه بيانات وماتفعّلش ولا مرة: شغال بالكامل + شريط
    ACTIVE,       // مفعّل وساري
    GRACE,        // الترخيص خلص بس لسه في مهلة السماح
    PENDING,      // مستني موافقة الإدارة
    CLOCK,        // ساعة الجهاز رجعت لورا: قراءة فقط لحد ما تتظبط أو ينجح تحقق من السيرفر
    READ_ONLY,    // قراءة فقط (خلاص عدّت المهلة أو التوكن بايظ)
    EXPIRED,      // السيرفر قال expired
    REVOKED,      // السيرفر قال revoked
    INVALID       // التوكن مش سليم أو مش بتاع الجهاز ده
}

/** اللي جوه التوكن بعد ما التوقيع يتشاف */
data class LicPayload(
    val v: Int,
    val lid: String,
    val shopName: String,
    val shopEmail: String,
    val fingerprint: String,
    val iat: Long,
    val exp: Long,
    val graceDays: Int,
    val kid: String
)

object Licence {
    /** مدة التجربة قبل ما الجهاز اللي مافيهوش تفعيل يبقى قراءة فقط */
    const val TRIAL_DAYS = 30

    // المفتاح العام المثبّت (ECDSA P-256). ممنوع يتغير إلا مع نشر مفتاح جديد على السيرفر.
    private const val KID = "casherk-licence-1"
    private const val PUB_X = "x_1MBAw3macG-9QeiQaRH8r56lxL3kvEep8SAS0RJkA"
    private const val PUB_Y = "wLllRk5XodE7JJeJahrdaZqbwNRwX7zx5sUdo9Z4HV4"

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val b64u: Base64.Decoder = Base64.getUrlDecoder()
    private val b64uEnc: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()

    private fun file() = File(dataDir(), "licence.json")
    private fun marker() = File(dataDir(), ".od-c")

    @Volatile private var st: LicState = LicState()

    /** الحالة اللي الشاشة بتقراها — Compose state عشان أي تغيير يعمل recompose */
    var phase by mutableStateOf(LicPhase.TRIAL)
        internal set

    /** كتابة بداية السماح في بيانات المحل (0 = امسحها). قاعدة البيانات هي الأصل، وبتتظبط من App */
    private var shopGraceSink: ((Long) -> Unit)? = null
    /** آخر تاريخ محفوظ في بيانات المحل + طريقة تحديثه (نسخة قاعدة البيانات بتعيش بعد مسح ملف الترخيص) */
    private var shopSeen: Long = 0L
    private var shopSeenSink: ((Long) -> Unit)? = null
    /** بداية التجربة في بيانات المحل (بتعيش بعد مسح licence.json) */
    private var shopTrial: Long = 0L
    private var shopTrialSink: ((Long) -> Unit)? = null
    /** التجربة خلصت؟ (عشان سبب القفل يبقى «التجربة خلصت» مش «الترخيص منتهي») */
    private var trialOver = false
    /** مين اللي حدّد بداية التجربة اللي اتمسك بها — بيتكتب في السجل */
    private var trialFrom = ""
    /** للاختبارات: مسار بديل لأنكور الخارجي (بدل LOCALAPPDATA والريجستري) */
    internal var extDirOverride: File? = null
    /** للاختبارات: الأنكور الخارجي مقفول إلا لو الاختبار فتحه بمجلد مؤقت */
    internal var extEnabled = true

    // أنكور تاني بره مجلد البرنامج وبره بيانات المحل: ملف في LOCALAPPDATA + قيمة في الريجستري.
    // الغرض إن مسح مجلد البرنامج أو مجلد البيانات مايرجّعش التجربة من الأول. بيتقرا كتلميح
    // وبيتدمج بنفس قاعدة «الأقدم بيفوز»، مش مصدر وحيد.
    private fun extDir(): File = extDirOverride ?: File(
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home"), "OdyCash"
    )
    private fun extFile() = File(extDir(), "trial-anchor.txt")

    private fun regRead(): Long = try {
        val p = ProcessBuilder("reg", "query", "HKCU\\Software\\OdyCash", "/v", "TrialAnchor")
            .redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        Regex("TrialAnchor\\s+REG_\\w+\\s+(\\d+)").find(out)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    } catch (_: Throwable) { 0L }

    private fun regWrite(sec: Long) { try {
        ProcessBuilder("reg", "add", "HKCU\\Software\\OdyCash", "/v", "TrialAnchor", "/t", "REG_SZ", "/d", sec.toString(), "/f")
            .redirectErrorStream(true).start().waitFor()
    } catch (_: Throwable) {} }

    /** أقدم أنكور موجود بره (ملف أو ريجستري)، أو 0 */
    private fun extRead(): Long {
        if (!extEnabled && extDirOverride == null) return 0L
        val f = try { if (extFile().isFile) extFile().readText().trim().toLongOrNull() ?: 0L else 0L } catch (_: Throwable) { 0L }
        val r = regRead()
        return listOf(f, r).filter { it > 0 }.minOrNull() ?: 0L
    }

    /** بيكتب الأنكور بره لو مفيش واحد أو اللي موجود متأخر عنه — الأقدم هو اللي يفضل */
    private fun extWrite(sec: Long) {
        if (sec <= 0 || (!extEnabled && extDirOverride == null)) return
        try {
            val cur = extFile().let { if (it.isFile) it.readText().trim().toLongOrNull() ?: 0L else 0L }
            if (cur <= 0 || sec < cur) { extDir().mkdirs(); extFile().writeText(sec.toString()) }
        } catch (_: Throwable) {}
        val r = regRead()
        if (r <= 0 || sec < r) regWrite(sec)
    }

    /** سطر في سجل الترخيص — كل قفل بيقول مين اللي قفله */
    internal fun logLine(msg: String) { try {
        File(dataDir(), "licence-log.txt").appendText(java.time.LocalDateTime.now().toString() + "  " + msg + "\n")
    } catch (_: Throwable) {} }

    /**
     * نشاط قديم في البيانات (فواتير/ورديات/جلسات) أقدم من بداية التجربة الحالية:
     * يعني البيانات دي جاية من تركيب قديم، فالتجربة مابتتبردش من الأول — البداية بترجع لأقدم نشاط.
     */
    fun adoptEarliestActivity(sec: Long) {
        if (sec <= 0) return
        val cur = maxOf(st.trialStart, shopTrial)
        if (cur in 1..sec) return
        st = st.copy(trialStart = sec); save()
        shopTrial = sec
        try { shopTrialSink?.invoke(sec) } catch (_: Throwable) {}
        extWrite(sec)
        trialFrom = "نشاط قديم في البيانات"
    }

    /**
     * أنكور الترخيص من بيانات المحل. بيتنادى قبل كل evaluate.
     * لو قاعدة البيانات فيها بداية سماح أقدم، هي اللي تتاخد؛ ولو الملف أقدم، قاعدة البيانات تاخدها.
     * كده مسح licence.json مايبدأش أسبوع سماح جديد، والتجربة ليها نهاية معروفة.
     */
    fun adoptShopActivation(
        shopActivated: Boolean, shopGrace: Long, seen: Long, sink: (Long) -> Unit, seenSink: (Long) -> Unit,
        shopTrialStart: Long = 0L, trialSink: (Long) -> Unit = {}
    ) {
        shopGraceSink = sink
        shopSeenSink = seenSink
        shopTrialSink = trialSink
        if (shopTrialStart > 0) shopTrial = if (shopTrial > 0) minOf(shopTrial, shopTrialStart) else shopTrialStart
        if (seen > shopSeen) shopSeen = seen
        if (shopActivated && !st.activatedOnce) { st = st.copy(activatedOnce = true); save(); markMarker() }
        val mine = st.graceStart
        when {
            mine > 0 && (shopGrace == 0L || mine < shopGrace) -> try { sink(mine) } catch (_: Throwable) {}
            shopGrace > 0 && (mine == 0L || shopGrace < mine) -> { st = st.copy(graceStart = shopGrace); save() }
        }
        // بداية التجربة: الأقدم هو اللي يمشي — مسح licence.json أو استرجاع نسخة قديمة مايبدأش ٣٠ يوم جداد
        val myTrial = st.trialStart
        when {
            myTrial > 0 && (shopTrial == 0L || myTrial < shopTrial) -> { shopTrial = myTrial; try { shopTrialSink?.invoke(myTrial) } catch (_: Throwable) {} }
            shopTrial > 0 && (myTrial == 0L || shopTrial < myTrial) -> { st = st.copy(trialStart = shopTrial); save() }
        }
    }

    /** اللي بيتنادى لو المستخدم حاول يكتب في وضع القراءة فقط (عشان الشاشة تقول السبب) */
    var onBlocked: (() -> Unit)? = null

    /** آخر رسالة خطأ للعرض في شاشة التفعيل */
    var lastError by mutableStateOf("")
        private set

    /** مستني موافقة: رقم الطلب */
    var pendingId by mutableStateOf("")
        private set

    val readOnly: Boolean get() = phase == LicPhase.READ_ONLY || phase == LicPhase.EXPIRED ||
        phase == LicPhase.REVOKED || phase == LicPhase.INVALID || phase == LicPhase.CLOCK

    val state: LicState get() = st
    fun email(): String = st.email
    fun name(): String = st.name

    /** exp المعروض في الإعدادات (0 = مفيش) */
    fun expiresAt(): Long = st.expFloor

    fun load() {
        try {
            if (file().isFile) st = json.decodeFromString(LicState.serializer(), file().readText())
        } catch (_: Throwable) { st = LicState() }
        if (st.fingerprint.isBlank()) { st = st.copy(fingerprint = UUID.randomUUID().toString()); save() }
        if (marker().isFile) st = st.copy(activatedOnce = true)
        pendingId = st.requestId
        // لو التوكن المحلي اتمسح بعد ما الجهاز اتفعّل، العلامة دي بتمنع الرجوع لـ«مفعلش ولا مرة»
        if (st.activatedOnce) markMarker()
    }

    private fun save() { try { file().parentFile?.mkdirs(); file().writeText(json.encodeToString(LicState.serializer(), st)) } catch (_: Throwable) {} }
    private fun markMarker() { try { marker().writeText("1") } catch (_: Throwable) {} }

    fun setShop(name: String, email: String) {
        st = st.copy(name = name.trim(), email = email.trim().lowercase())
        save()
    }

    /** بيتنادى من الإعدادات بعد أي تفعيل ناجح: العلامة بتتكتب في ملف الترخيص وفي بيانات المحل */
    fun markActivated(alsoInShop: () -> Unit) {
        st = st.copy(activatedOnce = true)
        save(); markMarker()
        try { alsoInShop() } catch (_: Throwable) {}
    }

    /** بصمة الجهاز للطلب */
    fun fingerprint(): String = st.fingerprint
    /** التوكن الحالي — بيستخدمه سجل السيريال المشترك في الهيدر */
    internal fun token(): String = st.token

    /**
     * بيحسب الحالة من غير شبكة. hasData = المحل فيه بيانات (أصناف/فواتير/مستخدمين).
     * بيتنادى في أول تشغيل، وبعد كل تحقق، وعند تغيير التاريخ.
     */
    fun evaluate(hasData: Boolean, serverPhase: LicPhase? = null, nowSec: Long = System.currentTimeMillis() / 1000): LicPhase {
        // ساعة رجعت لورا؟ بنقارن بأكبر تاريخ شفناه (في الملف أو في بيانات المحل). الفرق المسموح ساعة،
        // عشان تصليح ساعة الجهاز بالغلط مايقفلش محل شغال.
        val seenBefore = maxOf(st.lastSeenLocal, shopSeen)
        if (seenBefore > 0 && nowSec + 3600L < seenBefore) { phase = LicPhase.CLOCK; return LicPhase.CLOCK }
        // التجربة بتتقاس بالساعة المعدّلة (نفس تعديل الـexp) مش بساعة الجهاز الخام
        val adjNow = nowSec + st.clockOffset
        val exp = maxOf(st.expFloor, verifyToken(st.token)?.exp ?: 0L)
        val p: LicPhase = when {
            serverPhase == LicPhase.REVOKED -> LicPhase.REVOKED
            exp > 0L && nowSec < exp -> LicPhase.ACTIVE
            exp > 0L && nowSec < exp + st.graceDays * 86400L -> LicPhase.GRACE
            exp > 0L -> LicPhase.READ_ONLY
            serverPhase == LicPhase.EXPIRED -> LicPhase.EXPIRED
            serverPhase == LicPhase.PENDING -> LicPhase.PENDING
            // جهاز جديد بعت طلب ولسه مستني الموافقة: شاشة الانتظار (لو مفيش بيانات)
            st.requestId.isNotBlank() && !hasData -> LicPhase.PENDING
            st.activatedOnce -> {
                // اتفعّل قبل كده والتوكن مش موجود/مش متحقق: مهلة تحقق، وبعدها قراءة فقط. مش «مفعلش ولا مرة».
                val start = if (st.graceStart > 0) st.graceStart else nowSec
                if (st.graceStart == 0L) {
                    st = st.copy(graceStart = start); save()
                    // بداية السماح بتتكتب في بيانات المحل كمان، عشان مسح ملف الترخيص مايعيدهاش
                    try { shopGraceSink?.invoke(start) } catch (_: Throwable) {}
                }
                if (nowSec < start + st.graceDays * 86400L) LicPhase.GRACE else LicPhase.READ_ONLY
            }
            hasData -> {
                // أول تشغيل للبناء ده على جهاز فيه بيانات وماتفعّلش: التجربة بتبدأ من هنا
                var start = maxOf(st.trialStart, shopTrial)
                // تلميح من بره البرنامج: لو فيه أنكور أقدم، هو اللي يمشي (والأقدم بيتكتب في كل الأماكن)
                val ext = extRead()
                if (ext > 0 && (start <= 0L || ext < start)) { start = ext; trialFrom = "أنكور بره البرنامج" }
                if (start <= 0L) {
                    start = adjNow
                    trialFrom = "أول تشغيل"
                }
                if (start != st.trialStart) { st = st.copy(trialStart = start); save() }
                if (start != shopTrial) {
                    shopTrial = start
                    try { shopTrialSink?.invoke(start) } catch (_: Throwable) {}
                }
                extWrite(start)
                if (adjNow < start + TRIAL_DAYS * 86400L) LicPhase.TRIAL else LicPhase.READ_ONLY
            }
            else -> LicPhase.SETUP
        }
        val nowTrialOver = p == LicPhase.READ_ONLY && st.trialStart > 0 && exp <= 0L && !st.activatedOnce
        if (nowTrialOver && !trialOver) {
            logLine("trial blocked; start=" + st.trialStart + " source=" + trialFrom.ifBlank { "ملف/قاعدة المحل" })
        }
        trialOver = nowTrialOver
        val was = phase
        phase = p
        // آخر تاريخ بيتحفظ كل ٥ دقايق أو لما الحالة تتغير — مش مع كل تكة
        if (p != LicPhase.CLOCK && nowSec > st.lastSeenLocal) {
            val moved = nowSec - st.lastSeenLocal
            st = st.copy(lastSeenLocal = nowSec)
            if (moved >= 300 || p != was) save()
            if (nowSec - shopSeen >= 3600) { try { shopSeenSink?.invoke(nowSec) } catch (_: Throwable) {} }
        }
        return p
    }

    /** سبب القفل بكلام الكاشير — كل سبب معاه الخطوة اللي بعدها */
    fun blockReason(): String = when {
        phase == LicPhase.CLOCK ->
            "ساعة الجهاز رجعت لورا، فالبرنامج في وضع القراءة لحد ما تتظبط. ظبط تاريخ ووقت الويندوز، أو اتصل بالدعم."
        phase == LicPhase.READ_ONLY && trialOver ->
            "التجربة خلصت — فعّل الترخيص من شاشة الترخيص."
        phase == LicPhase.READ_ONLY ->
            "البرنامج في وضع القراءة لأن الترخيص منتهي — مفيش أي تعديل بيتحفظ. جدّد الترخيص من شاشة الترخيص الأول."
        phase == LicPhase.EXPIRED -> "الترخيص انتهى — جدّد من شاشة الترخيص."
        phase == LicPhase.REVOKED -> "الترخيص ملغي — اتصل بالدعم عشان يتظبط."
        phase == LicPhase.INVALID -> "ملف الترخيص مش سليم على الجهاز ده — فعّل من شاشة الترخيص تاني."
        else -> "الترخيص موقوف — مفيش أي تعديل بيتحفظ"
    }

    /**
     * فك حجب الساعة بكود المالك — حجب الساعة بس.
     * ساعة الجهاز لو طلعت للمستقبل (CMOS بايظ) واتظبطت بعدها، كل فحص يبقى «رجوع لورا» والحجب مايتفكش لوحده،
     * والمحل يقعد قراءة فقط للأبد من غير نت. الدالة دي بترجّع أنكور آخر تاريخ للوقت الحالي، وبعدها الحالة بتتحسب
     * من الأول: ترخيص ملغي أو منتهي أو تجربة خلصت بيفضلوا مقفولين زي ما هما.
     */
    fun clearClockByOwner(nowSec: Long = System.currentTimeMillis() / 1000): Boolean {
        if (phase != LicPhase.CLOCK) return false
        // سطر في السجل كل مرة: عشان يبان في المحل لو حصلت أكتر من مرة (ساعة الجهاز بايظة)
        try {
            File(dataDir(), "licence-log.txt").appendText(
                java.time.LocalDateTime.now().toString() + "  clock block cleared by owner code; lastSeen was " +
                    java.time.Instant.ofEpochSecond(maxOf(st.lastSeenLocal, shopSeen)).toString() + "\n"
            )
        } catch (_: Throwable) {}
        st = st.copy(lastSeenLocal = nowSec)
        shopSeen = nowSec
        save()
        try { shopSeenSink?.invoke(nowSec) } catch (_: Throwable) {}
        evaluate(hasData = true, nowSec = nowSec)
        return true
    }

    /** تحقق ناجح من السيرفر: بنظبط الفرق ونمسح حجب الساعة */
    fun clearClockBlock(serverIat: Long, nowSec: Long = System.currentTimeMillis() / 1000) {
        st = st.copy(clockOffset = serverIat - nowSec, lastSeenLocal = nowSec)
        save()
        if (phase == LicPhase.CLOCK) phase = LicPhase.TRIAL
    }

    /** التحقق من التوكن أوفلاين: بيرجع المحتوى لو التوقيع والجهاز والإيميل صح، وإلا null */
    fun verifyToken(token: String, pub: java.security.PublicKey? = null): LicPayload? {
        val t = token.trim()
        val dot = t.indexOf('.')
        if (dot <= 0 || dot == t.length - 1) return null
        val payloadB64 = t.substring(0, dot)
        val sigB64 = t.substring(dot + 1)
        val sig = try { b64u.decode(sigB64) } catch (_: Throwable) { return null }
        if (sig.size != 64) return null
        val ok = try {
            val s = Signature.getInstance("SHA256withECDSA")
            s.initVerify(pub ?: publicKey())
            s.update(payloadB64.toByteArray(Charsets.US_ASCII))
            s.verify(derSig(sig))
        } catch (_: Throwable) { return null }
        if (!ok) return null
        val obj = try { json.parseToJsonElement(String(b64u.decode(payloadB64), Charsets.UTF_8)).jsonObject } catch (_: Throwable) { return null }
        fun s(k: String) = obj[k]?.jsonPrimitive?.content ?: ""
        fun n(k: String) = obj[k]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
        val p = LicPayload(
            v = (obj["v"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1),
            lid = s("lid"), shopName = s("shop_name"), shopEmail = s("shop_email"),
            fingerprint = s("fingerprint"), iat = n("iat"), exp = n("exp"),
            graceDays = (obj["grace_days"]?.jsonPrimitive?.content?.toIntOrNull() ?: 7), kid = s("kid")
        )
        if (p.kid != KID) return null
        if (st.fingerprint.isNotBlank() && p.fingerprint != st.fingerprint) return null
        if (st.email.isNotBlank() && !p.shopEmail.equals(st.email, ignoreCase = true)) return null
        if (p.exp <= 0L) return null
        return p
    }

    /** المفتاح العام المثبّت في البرنامج */
    fun publicKey(): java.security.PublicKey {
        val params = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
        val point = ECPoint(BigInteger(1, b64u.decode(PUB_X)), BigInteger(1, b64u.decode(PUB_Y)))
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, params))
    }

    /** ECDSA في JCA بيطلب DER، والتوكن فيه r||s خام (64 بايت) — التحويل هنا */
    internal fun derSig(raw: ByteArray): ByteArray {
        require(raw.size == 64) { "signature must be 64 bytes" }
        fun int(b: ByteArray): ByteArray {
            var i = 0
            while (i < b.size - 1 && b[i] == 0.toByte()) i++
            var v = b.copyOfRange(i, b.size)
            if (v[0].toInt() and 0x80 != 0) v = byteArrayOf(0) + v
            return v
        }
        val r = int(raw.copyOfRange(0, 32)); val s = int(raw.copyOfRange(32, 64))
        val body = byteArrayOf(0x02, r.size.toByte()) + r + byteArrayOf(0x02, s.size.toByte()) + s
        return byteArrayOf(0x30, body.size.toByte()) + body
    }

    /** حفظ توكن اتشاف صح: بيحدّث الأرضية والعلامة والحالة */
    fun acceptToken(token: String, p: LicPayload, alsoInShop: () -> Unit) {
        st = st.copy(
            token = token.trim(), expFloor = maxOf(st.expFloor, p.exp), graceDays = p.graceDays.coerceIn(0, 365),
            name = if (st.name.isBlank()) p.shopName else st.name,
            email = if (st.email.isBlank()) p.shopEmail.lowercase() else st.email,
            lastCheckAt = System.currentTimeMillis(), graceStart = 0L, requestId = "",
            // تحقق ناجح = ساعة الجهاز اتظبطت من السيرفر: بنمسح حجب الساعة ونأكد آخر تاريخ
            clockOffset = p.iat - System.currentTimeMillis() / 1000,
            lastSeenLocal = System.currentTimeMillis() / 1000
        )
        save()
        // توكن جديد ساري = مفيش سماح. القبول ده هو المكان الوحيد اللي بيمسح الأنكور
        try { shopGraceSink?.invoke(0L) } catch (_: Throwable) {}
        if (!st.activatedOnce) markActivated(alsoInShop)
        pendingId = ""
        evaluate(hasData = true)
    }

    fun setPending(requestId: String) {
        st = st.copy(requestId = requestId, lastCheckAt = System.currentTimeMillis())
        save(); pendingId = requestId
        phase = LicPhase.PENDING
    }

    fun setServerPhase(p: LicPhase) { phase = p; if (p == LicPhase.PENDING) pendingId = st.requestId }

    fun noteCheck() { st = st.copy(lastCheckAt = System.currentTimeMillis()); save() }

    fun error(msg: String) { lastError = msg }
    fun clearError() { lastError = "" }

    /** للأختبارات: تصفير الحالة من غير لمس الملفات */
    internal fun resetForTest(s: LicState, hasData: Boolean, nowSec: Long = System.currentTimeMillis() / 1000, shopTrialStart: Long = 0L) {
        st = s; shopSeen = 0; shopTrial = shopTrialStart; extEnabled = false
        evaluate(hasData, nowSec = nowSec)
        // الاختبارات بتحسب بأوقات مختلفة، فأنكور الساعة ميتسجلش هنا (وإلا أول evaluate صغير يبقى CLOCK)
        st = st.copy(lastSeenLocal = s.lastSeenLocal)
    }
}
