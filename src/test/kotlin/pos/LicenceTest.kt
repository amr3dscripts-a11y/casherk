package pos

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import pos.licence.LicPhase
import pos.licence.Licence
import pos.licence.LicState
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** الترخيص: التوقيع أوفلاين، والحالات، وباب واحد للاتجاه (مسح الملف مايرجّعش لـ«مفعلش ولا مرة») */
class LicenceTest {

    private val b64 = Base64.getUrlEncoder().withoutPadding()
    private fun s(b: ByteArray) = b64.encodeToString(b)

    private fun rawFromDer(der: ByteArray): ByteArray {
        var i = 0
        assertEquals(0x30, der[i].toInt()); i++
        var len = der[i].toInt() and 0xff; i++
        if (len and 0x80 != 0) { val n = len and 0x7f; len = 0; repeat(n) { len = (len shl 8) or (der[i].toInt() and 0xff); i++ } }
        fun int(): ByteArray {
            assertEquals(0x02, der[i].toInt()); i++
            val l = der[i].toInt() and 0xff; i++
            var v = der.copyOfRange(i, i + l); i += l
            var k = 0
            while (k < v.size - 1 && v[k] == 0.toByte()) k++
            v = v.copyOfRange(k, v.size)
            val out = ByteArray(32)
            System.arraycopy(v, 0, out, 32 - v.size, v.size)
            return out
        }
        val r = int(); val ss = int()
        return r + ss
    }

    private fun sign(payload: String, kp: java.security.KeyPair): String {
        val p64 = s(payload.toByteArray(Charsets.UTF_8))
        val sg = Signature.getInstance("SHA256withECDSA")
        sg.initSign(kp.private)
        sg.update(p64.toByteArray(Charsets.US_ASCII))
        return p64 + "." + s(rawFromDer(sg.sign()))
    }

    private fun payload(exp: Long, fp: String, email: String, kid: String = "casherk-licence-1") =
        """{"v":1,"lid":"lic-1","shop_name":"سوير ماركت النور","shop_email":"$email","fingerprint":"$fp","iat":1700000000,"exp":$exp,"grace_days":7,"kid":"$kid"}"""

    @Test fun `توكن سليم بيتقرا والتوقيع صح`() {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        Licence.resetForTest(LicState(email = "shop@example.com", fingerprint = "fp-12345678"), hasData = true)
        val t = sign(payload(2000000000L, "fp-12345678", "shop@example.com"), kp)
        val p = Licence.verifyToken(t, kp.public)
        assertNotNull(p)
        assertEquals("lic-1", p!!.lid)
        assertEquals(2000000000L, p.exp)
        assertEquals(7, p.graceDays)
    }

    @Test fun `توكن متلاعب فيه بيترفض`() {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        Licence.resetForTest(LicState(email = "shop@example.com", fingerprint = "fp-12345678"), hasData = true)
        val good = sign(payload(2000000000L, "fp-12345678", "shop@example.com"), kp)
        val parts = good.split(".")
        val bad = s(payload(2100000000L, "fp-12345678", "shop@example.com").toByteArray()) + "." + parts[1]
        assertNull(Licence.verifyToken(bad, kp.public))
        assertNull(Licence.verifyToken(good.dropLast(4), kp.public))
    }

    @Test fun `توكن جهاز تاني أو إيميل تاني بيترفض`() {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        Licence.resetForTest(LicState(email = "shop@example.com", fingerprint = "fp-12345678"), hasData = true)
        assertNull(Licence.verifyToken(sign(payload(2000000000L, "fp-99999999", "shop@example.com"), kp), kp.public))
        assertNull(Licence.verifyToken(sign(payload(2000000000L, "fp-12345678", "other@example.com"), kp), kp.public))
        assertNull(Licence.verifyToken(sign(payload(2000000000L, "fp-12345678", "shop@example.com", kid = "old-key"), kp), kp.public))
    }

    @Test fun `جهاز فيه بيانات ومفعلش ولا مرة شغال ٣٠ يوم وبعدها قراءة فقط`() {
        // القاعدة القديمة كانت «شغال للأبد»؛ أمرو غيّرها لتجربة ٣٠ يوم بأنكور ثابت
        Licence.resetForTest(LicState(), hasData = true, nowSec = 1000L)
        assertEquals(LicPhase.TRIAL, Licence.evaluate(hasData = true, nowSec = 1000L))
        assertEquals(LicPhase.TRIAL, Licence.evaluate(hasData = true, nowSec = 1000L + 29 * 86400L))
        assertFalse(Licence.readOnly)
        assertEquals(LicPhase.READ_ONLY, Licence.evaluate(hasData = true, nowSec = 1000L + 31 * 86400L))
        assertTrue(Licence.readOnly)
    }

    @Test fun `جهاز جديد مفيش فيه بيانات شاشة تفعيل`() {
        Licence.resetForTest(LicState(), hasData = false)
        assertEquals(LicPhase.SETUP, Licence.evaluate(hasData = false, nowSec = 1000L))
    }

    @Test fun `مفعل وساري وبعده مهلة وبعدها قراءة فقط`() {
        val now = 1_700_000_000L
        Licence.resetForTest(LicState(activatedOnce = true, expFloor = now + 10 * 86400L), hasData = true)
        assertEquals(LicPhase.ACTIVE, Licence.evaluate(hasData = true, nowSec = now))
        assertEquals(LicPhase.GRACE, Licence.evaluate(hasData = true, nowSec = now + 12 * 86400L))
        assertEquals(LicPhase.READ_ONLY, Licence.evaluate(hasData = true, nowSec = now + 20 * 86400L))
        assertTrue(Licence.readOnly)
    }

    @Test fun `مسح التوكن بعد التفعيل مايرجّعش لحالة مفعلش ولا مرة`() {
        val now = 1_700_000_000L
        Licence.resetForTest(LicState(activatedOnce = true, token = "", expFloor = 0L), hasData = true, nowSec = now)
        assertEquals(LicPhase.GRACE, Licence.evaluate(hasData = true, nowSec = now))
        assertEquals(LicPhase.READ_ONLY, Licence.evaluate(hasData = true, nowSec = now + 8 * 86400L))
    }

    @Test fun `السيرفر لما يقول موقوف الحالة قراءة فقط`() {
        Licence.resetForTest(LicState(activatedOnce = true, expFloor = 9_000_000_000L), hasData = true)
        assertEquals(LicPhase.REVOKED, Licence.evaluate(hasData = true, serverPhase = LicPhase.REVOKED, nowSec = 1000L))
        assertTrue(Licence.readOnly)
    }

    // ---------- التجربة ٣٠ يوم ----------
    @Test fun `التجربة بتبدأ من أول تشغيل على جهاز فيه بيانات`() {
        val now = 1_800_000_000L
        Licence.resetForTest(LicState(), hasData = true, nowSec = now)
        assertEquals(LicPhase.TRIAL, Licence.phase)
        assertEquals(now, Licence.state.trialStart)
    }

    @Test fun `مسح ملف الترخيص مايبدأش تجربة جديدة`() {
        val now = 1_800_000_000L
        val start = now - 29 * 86400L
        Licence.resetForTest(LicState(), hasData = true, nowSec = now, shopTrialStart = start)
        Licence.adoptShopActivation(false, 0L, 0L, {}, {}, shopTrialStart = start, trialSink = {})
        assertEquals(LicPhase.TRIAL, Licence.evaluate(hasData = true, nowSec = now))
        assertEquals(start, Licence.state.trialStart)
    }

    @Test fun `٣٠ يوم ويوم = قراءة فقط بسبب التجربة`() {
        val now = 1_800_000_000L
        Licence.resetForTest(LicState(trialStart = now - 31 * 86400L), hasData = true, nowSec = now)
        assertEquals(LicPhase.READ_ONLY, Licence.phase)
        assertTrue(Licence.blockReason().contains("التجربة خلصت"))
    }

    @Test fun `ساعة رجعت لورا ماتمددش التجربة`() {
        val now = 1_800_000_000L
        val start = now - 29 * 86400L
        Licence.resetForTest(LicState(trialStart = start, lastSeenLocal = now), hasData = true, nowSec = now)
        assertEquals(LicPhase.TRIAL, Licence.phase)
        assertEquals(LicPhase.CLOCK, Licence.evaluate(hasData = true, nowSec = now - 3 * 86400L))
    }

    @Test fun `جهاز جديد من غير بيانات بيوصل للإعداد وبعدين ٣٠ يوم`() {
        val now = 1_800_000_000L
        Licence.resetForTest(LicState(), hasData = false, nowSec = now)
        assertEquals(LicPhase.SETUP, Licence.phase)
        assertEquals(0L, Licence.state.trialStart)
        assertEquals(LicPhase.TRIAL, Licence.evaluate(hasData = true, nowSec = now))
        assertEquals(now, Licence.state.trialStart)
    }

    @Test fun `كود المالك بيفك حجب الساعة بس وبيفضل مفكوك`() {
        val now = 1_800_000_000L
        Licence.resetForTest(LicState(trialStart = now, lastSeenLocal = now + 40 * 86400L), hasData = true, nowSec = now)
        assertEquals(LicPhase.CLOCK, Licence.phase)
        assertTrue(Licence.clearClockByOwner(now))
        assertEquals(LicPhase.TRIAL, Licence.phase)
        assertEquals(LicPhase.TRIAL, Licence.evaluate(hasData = true, nowSec = now + 60))
    }

    @Test fun `كود المالك مابيفكش تجربة خلصت ولا ترخيص ملغي`() {
        val now = 1_800_000_000L
        Licence.resetForTest(LicState(trialStart = now - 40 * 86400L), hasData = true, nowSec = now)
        assertEquals(LicPhase.READ_ONLY, Licence.phase)
        assertFalse(Licence.clearClockByOwner(now))
        assertEquals(LicPhase.READ_ONLY, Licence.phase)
        Licence.resetForTest(LicState(activatedOnce = true, expFloor = now - 40 * 86400L), hasData = true, nowSec = now)
        assertTrue(Licence.phase == LicPhase.READ_ONLY || Licence.phase == LicPhase.GRACE)
        assertFalse(Licence.clearClockByOwner(now))
    }

    // ---------- الأنكور بره البرنامج (ثغرة التجربة المتكررة) ----------
    @Test fun `أنكور بره مجلد البرنامج بيمنع تجربة جديدة لو الملف اتمسح`() {
        val now = 1_800_000_000L
        val dir = java.nio.file.Files.createTempDirectory("ody-anchor").toFile()
        try {
            dir.resolve("trial-anchor.txt").writeText((now - 40 * 86400L).toString())
            Licence.extDirOverride = dir
            Licence.extEnabled = true
            Licence.resetForTest(LicState(), hasData = true, nowSec = now)
            Licence.extEnabled = true
            Licence.extDirOverride = dir
            assertEquals(LicPhase.READ_ONLY, Licence.evaluate(hasData = true, nowSec = now))
            assertTrue(Licence.blockReason().contains("التجربة خلصت"))
        } finally {
            Licence.extDirOverride = null
            Licence.extEnabled = false
            dir.deleteRecursively()
        }
    }

    @Test fun `نشاط قديم في البيانات بيرجّع بداية التجربة ومابيديش ٣٠ يوم جداد`() {
        val now = 1_800_000_000L
        Licence.resetForTest(LicState(), hasData = true, nowSec = now)
        assertEquals(LicPhase.TRIAL, Licence.phase)
        Licence.adoptEarliestActivity(now - 40 * 86400L)
        assertEquals(LicPhase.READ_ONLY, Licence.evaluate(hasData = true, nowSec = now))
        assertEquals(now - 40 * 86400L, Licence.state.trialStart)
    }
}
