package pos

import pos.data.Pay
import pos.data.Store
import pos.data.today

/**
 * نسخة المعاينة: بيانات تجربة جاهزة + «امسح البيانات وابدأ من الأول».
 * كل ده بيشتغل بس في بناء المعاينة (BuildFlags.PREVIEW) — نسخة العميل مابتلمسوش.
 */
object Preview {
    // نفس هوية محل التجربة اللي أمر طلبها: حسابين مش واحد — المدير والكاشير —
    // عشان يجرّب موديل الكاشير (يدخل بالاسم والكود وكل حاجة بتتسجل عليه)
    const val SHOP = "سوبر ماركت النور"
    const val USER = "amr"
    const val PIN = "1111"
    const val CASHIER_USER = "oday"
    const val CASHIER_PIN = "2222"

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

    // ---------- أصناف تجربة لكل نشاط: المحل لازم يتفتح بأصنافه هو، مش بأصناف السوبر ماركت ----------
    private fun seedClothes(store: Store) {
        listOf(
            // الاسم، المجموعة، سعر البيع، سعر الشراء، المقاسات، الألوان، كمية الخانة
            listOf("تيشيرت قطن", "رجالي", "275", "190", "M,L,XL", "أسود,أبيض,كحلي", "4"),
            listOf("بنطلون جينز", "رجالي", "650", "430", "30,32,34", "أزرق,أسود", "3"),
            listOf("قميص كلاسيك", "رجالي", "480", "320", "M,L,XL", "أبيض,أزرق", "3"),
            listOf("فستان سواريه", "حريمي", "1800", "1200", "S,M,L", "أحمر,أسود", "2"),
            listOf("حذاء رياضي", "أحذية", "900", "600", "40,41,42", "أبيض,أسود", "2"),
            listOf("شنطة يد", "شنط", "550", "350", "مقاس واحد", "بيج,أسود", "3")
        ).forEach { r ->
            val it0 = store.addItem(r[0], r[1], r[2].toDouble(), r[3].toDouble(), today(), 0, 2, "")
            val sizes = r[4].split(","); val colors = r[5].split(","); val per = r[6].toInt()
            store.setMatrix(it0.id, sizes, colors)
            sizes.forEach { sz -> colors.forEach { c -> store.setVariantQty(it0.id, sz, c, per, r[2].toDouble()) } }
        }
    }

    private fun seedGold(store: Store) {
        store.updateSettings { it.copy(goldPrice24 = it.goldPrice24.takeIf { p -> p > 0 } ?: 5200.0) }
        listOf(
            // الاسم، المجموعة، العيار، الوزن بالجرام
            listOf("خاتم ذهب", "خواتم", "21", "4.250"),
            listOf("سلسلة ذهب", "سلاسل", "21", "8.500"),
            listOf("أسورة ذهب", "أسورة", "18", "6.100"),
            listOf("حلق ذهب", "حلقان", "21", "2.750"),
            listOf("سبيكة ٥ جم", "سبائك", "24", "5.000")
        ).forEach { r ->
            val it0 = store.addItem(r[0], r[1], 0.0, 0.0, today(), 2, 0, "")
            store.setItemGold(it0.id, r[2].toInt(), r[3].toDouble(), 60.0)
        }
    }

    private fun seedSimple(store: Store, rows: List<List<String>>) {
        rows.forEach { r -> store.addItem(r[0], r[1], r[2].toDouble(), r[3].toDouble(), today(), r[4].toInt(), r[5].toInt(), "") }
    }

    private fun seedElectric(store: Store) = seedSimple(store, listOf(
        listOf("لمبة ليد ٩ وات", "لمبات وإضاءة", "95", "62", "40", "8"),
        listOf("سلك ٢ مم", "أسلاك وكابلات", "22", "15", "100", "20"),
        listOf("مفتاح كهرباء", "مفاتيح وبريزات", "45", "28", "35", "8"),
        listOf("دشمة ٣٢ أمبير", "قواطع ولوحات", "180", "120", "12", "4"),
        listOf("مشترك ٤ مخرج", "مفاتيح وبريزات", "130", "85", "18", "5")
    ))

    private fun seedPlay(store: Store) = seedSimple(store, listOf(
        listOf("مشروب غازي", "مشروبات", "25", "15", "40", "10"),
        listOf("شاي", "مشروبات", "15", "5", "60", "12"),
        listOf("قهوة تركي", "مشروبات", "30", "9", "50", "12"),
        listOf("ساندوتش جبنة", "سناكس", "35", "20", "20", "5"),
        listOf("شيبس", "سناكس", "20", "12", "30", "8")
    ))

    /** كاميرات مراقبة: أجهزة وتركيبات وصيانة — محل الكاميرات يتفتح بأصنافه هو، مش بأصناف السوبر ماركت */
    private fun seedCamera(store: Store) = seedSimple(store, listOf(
        listOf("كاميرا مراقبة ٢ ميجا", "كاميرات", "850", "620", "24", "4"),
        listOf("كاميرا ٥ ميجا", "كاميرات", "1250", "900", "12", "3"),
        listOf("جهاز تسجيل ٨ قنوات", "أجهزة تسجيل", "2400", "1800", "6", "2"),
        listOf("هارد ١ تيرا", "أجهزة تسجيل", "1100", "820", "8", "2"),
        listOf("كابل ٣+١", "كابلات ومحولات", "12", "8", "300", "50"),
        listOf("محول ١٢ فولت", "كابلات ومحولات", "95", "60", "30", "8"),
        listOf("تركيب كاميرا", "تركيب", "150", "0", "0", "0"),
        listOf("صيانة وضبط", "صيانة", "120", "0", "0", "0")
    ))

    private fun seedMobile(store: Store) = seedSimple(store, listOf(
        listOf("شاحن ٢٠ وات", "شواحن وكابلات", "350", "220", "20", "5"),
        listOf("كابل تايب سي", "شواحن وكابلات", "120", "70", "30", "8"),
        listOf("جراب سيليكون", "كفرات وجرابات", "150", "90", "25", "6"),
        listOf("سماعة بلوتوث", "إكسسوارات", "650", "420", "12", "3"),
        listOf("كارت شحن ١٠٠", "كروت وشحن", "100", "97", "40", "10")
    ))

    private fun seedRestaurant(store: Store) = seedSimple(store, listOf(
        listOf("كشري وسط", "أكل", "60", "30", "30", "5"),
        listOf("شاورما فراخ", "أكل", "95", "55", "25", "5"),
        listOf("كولا ٣٣٠", "مشروبات باردة", "20", "10", "60", "12"),
        listOf("شاي بالنعناع", "مشروبات ساخنة", "15", "4", "60", "12"),
        listOf("أم علي", "حلويات", "45", "20", "15", "4")
    ))

    /** بيانات تجربة: أصناف وأسعار وعميل من نفس نشاط المحل — الشيك مفتوح للسوبر ماركت والجملة بس */
    fun seed(store: Store) {
        if (store.db.users.isEmpty()) store.completeSetup(SHOP, "مدير التجربة", USER, PIN)
        // الكاشير: حساب تاني بكوده، عشان تجربة موديل الكاشير
        if (store.db.users.none { it.username == CASHIER_USER })
            store.upsertUser(pos.data.User("u-" + CASHIER_USER, "أودي", "cashier", CASHIER_PIN, CASHIER_USER))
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
            when (store.db.settings.businessType) {
                "clothes" -> seedClothes(store)
                "gold" -> seedGold(store)
                "electric" -> seedElectric(store)
                "play" -> seedPlay(store)
                "mobile", "spare" -> seedMobile(store)
                "restaurant" -> seedRestaurant(store)
                "camera" -> seedCamera(store)
                else -> items.forEach { r ->
                    store.addItem(r[0], r[1], r[2].toDouble(), r[3].toDouble(), today(), r[4].toInt(), r[5].toInt(), "")
                }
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
