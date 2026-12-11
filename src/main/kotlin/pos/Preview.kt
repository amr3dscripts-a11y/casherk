package pos

import pos.data.Pay
import pos.data.Store
import pos.data.today

/**
 * نسخة المعاينة: بيانات تجربة جاهزة + «امسح البيانات وابدأ من الأول».
 * كل ده بيشتغل بس في بناء المعاينة (BuildFlags.PREVIEW) — نسخة العميل مابتلمسوش.
 */
object Preview {
    const val SHOP = "محل التجربة"
    const val USER = "manager"
    const val PIN = "1234"

    private val items = listOf(
        // الاسم، المجموعة، سعر البيع، سعر الشراء، الكمية، أقل حد
        listOf("أرز مصري ١ ك", "بقالة جافة", "38", "26.6", "60", "10"),
        listOf("سكر ١ ك", "بقالة جافة", "35", "24.5", "80", "10"),
        listOf("شاي ٢٥٠ جم", "شاي وقهوة", "95", "72", "30", "6"),
        listOf("لبن ١ ل", "ألبان وأجبان", "45", "36", "40", "12"),
        listOf("جبنة بيضاء ٥٠٠ جم", "ألبان وأجبان", "120", "95", "25", "6"),
        listOf("زيت ١ ل", "زيوت وسمن", "85", "70", "35", "8"),
        listOf("بيبسي ١.٥ ل", "مشروبات", "22", "15.4", "48", "12"),
        listOf("مياه ١.٥ ل", "مشروبات", "10", "6", "60", "15"),
        listOf("شيبسي", "سناكس وبسكويت", "15", "10", "50", "12"),
        listOf("مناديل ورق", "مستلزمات منزل وورقيات", "30", "21", "20", "6"),
        listOf("صابون سائل", "منظفات", "65", "48", "18", "5"),
        listOf("معجون أسنان", "عناية شخصية", "55", "40", "22", "6")
    )

    /** بيانات تجربة: محل سوبر ماركت فيه أصناف وأسعار وعميل — الشيك مفتوح للسوبر ماركت والجملة بس */
    fun seed(store: Store) {
        if (store.db.users.isEmpty()) store.completeSetup(SHOP, "مدير التجربة", USER, PIN)
        store.updateSettings {
            it.copy(
                businessType = it.businessType.ifBlank { "super" },
                // نسخة المعاينة جاهزة من أول لحظة: مفيش معالج أول تشغيل ولا ملخص «شغلك جاهز»
                setupDone = true,
                firstSaleSeen = true,
                payByBiz = mapOf(
                    "super" to listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA, Pay.CHEQUE),
                    "wholesale" to listOf(Pay.CASH, Pay.CHEQUE)
                )
            )
        }
        if (store.db.items.isEmpty()) {
            items.forEach { r ->
                store.addItem(r[0], r[1], r[2].toDouble(), r[3].toDouble(), today(), r[4].toInt(), r[5].toInt(), "")
            }
        }
        if (store.db.customers.isEmpty()) store.newCustomer("عمرو", "01000000001")
    }

    /** مسح وبدء من الأول */
    fun reset(store: Store): Boolean {
        val ok = store.wipeForPreview()
        if (ok) seed(store)
        return ok
    }
}
