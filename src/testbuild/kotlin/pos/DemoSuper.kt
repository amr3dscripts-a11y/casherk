package pos

import pos.data.Item
import pos.data.Pay
import pos.data.SaleLine
import pos.data.Store
import pos.data.User
import pos.data.today

/**
 * بيانات تجربة السوبر ماركت — نسخة الاختبار بس (المجلد ده مش بيتكومبايل في نسخة العميل).
 *
 * قواعد الأمان:
 *  - بيانات التجربة بتتحمّل على محل **فاضي** بس. لو فيه أي صنف أو فاتورة أو عميل أو وردية أو حساب، التحميل بيترفض.
 *  - المسح درجتين، والاتنين بيكتبوا ملف علامة (demo-shop.txt) بيتشال مع المسح.
 *  - مفيش أي دالة هنا بتتنادى من نسخة العميل: الملف نفسه مش موجود في بنائها.
 */
object DemoSuper {
    const val SHOP = "سوبر ماركت النور"
    const val MANAGER_USER = "amr"
    const val MANAGER_PIN = "1111"
    const val CASHIER_USER = "oday"
    const val CASHIER_PIN = "2222"

    private fun flag(store: Store) = java.io.File(store.dir, "demo-shop.txt")
    fun isDemo(store: Store): Boolean = flag(store).exists()
    private fun mark(store: Store) { runCatching { flag(store).writeText("super") } }
    private fun unmark(store: Store) { runCatching { flag(store).delete() } }

    /** المحل فاضي؟ مفيش أصناف ولا فواتير ولا عملاء ولا ورديات ولا حسابات */
    fun isEmptyShop(store: Store): Boolean =
        store.db.items.isEmpty() && store.db.invoices.isEmpty() && store.db.customers.isEmpty() &&
            store.db.shifts.isEmpty() && store.db.users.isEmpty()

    private data class DItem(
        val name: String, val group: String, val sale: Double, val buy: Double,
        val qty: Double,                 // بالوحدة اللي هي: كيلو / لتر / قطعة
        val unit: String = "piece",      // piece | kg | l
        val lowAt: Int = 5, val barcode: String = "",
        val perPack: Int = 1, val packPrice: Double = 0.0, val packBarcode: String = "",
        val noStock: Boolean = false
    )

    private val rows = listOf(
        // بالكيلو
        DItem("أرز مصري", "بقالة جافة", 38.0, 26.6, 60.0, "kg", 10, "200101"),
        DItem("سكر", "بقالة جافة", 35.0, 24.5, 40.0, "kg", 10, "200102"),
        DItem("لحمة بلدي", "لحوم ودواجن", 380.0, 300.0, 15.0, "kg", 3, "200103"),
        DItem("فراخ", "لحوم ودواجن", 120.0, 95.0, 20.0, "kg", 4, "200104"),
        DItem("جبنة رومي", "ألبان وأجبان", 320.0, 250.0, 8.0, "kg", 2, "200105"),
        DItem("طماطم", "خضار وفاكهة", 12.0, 8.0, 25.0, "kg", 5, "200106"),
        DItem("موز", "خضار وفاكهة", 25.0, 18.0, 15.0, "kg", 4, "200107"),
        // باللتر
        DItem("لبن", "ألبان وأجبان", 45.0, 36.0, 40.0, "l", 12, "200201"),
        DItem("زيت", "زيوت وسمن", 85.0, 70.0, 30.0, "l", 8, "200202"),
        DItem("عصير مانجا", "مشروبات", 30.0, 22.0, 20.0, "l", 6, "200203"),
        // بالقطعة
        DItem("شاي ٢٥٠ جم", "شاي وقهوة", 95.0, 72.0, 30.0, lowAt = 6, barcode = "200301"),
        DItem("بيبسي ١.٥ ل", "مشروبات", 22.0, 15.4, 48.0, lowAt = 12, barcode = "200302",
            perPack = 6, packPrice = 120.0, packBarcode = "2003026"),
        DItem("مياه ١.٥ ل", "مشروبات", 10.0, 6.0, 60.0, lowAt = 15, barcode = "200303"),
        DItem("شيبسي", "سناكس وبسكويت", 15.0, 10.0, 50.0, lowAt = 12, barcode = "200304"),
        DItem("مناديل ورق", "مستلزمات منزل وورقيات", 30.0, 21.0, 20.0, lowAt = 6, barcode = "200305"),
        DItem("صابون سائل", "منظفات", 65.0, 48.0, 18.0, lowAt = 5, barcode = "200306"),
        DItem("معجون أسنان", "عناية شخصية", 55.0, 40.0, 22.0, lowAt = 6, barcode = "200307"),
        DItem("تونة معلبة", "مجمدات", 48.0, 35.0, 24.0, lowAt = 6, barcode = "200308"),
        // معمول في المحل: من غير مخزون
        DItem("عيش بلدي", "مخبوزات", 2.0, 0.0, 0.0, noStock = true, lowAt = 0, barcode = "200401")
    )

    private fun line(it: Item, qty: Double, price: Double = it.salePrice, unit: Int = 1): SaleLine {
        val scale = if (it.unitType == "kg" || it.unitType == "l") 1000 else 1
        val q = if (scale == 1000) Math.round(qty * 1000).toInt() else qty.toInt()
        val word = when (it.unitType) { "kg" -> "كيلو"; "l" -> "لتر"; else -> "" }
        return SaleLine(it.id, it.name, price, q, unit, scale, word, cost = it.buyPrice)
    }

    /** تحميل بيانات تجربة السوبر ماركت. بترجع رسالة خطأ أو null لو تم */
    fun seed(store: Store): String? {
        if (!isEmptyShop(store)) return "المحل فيه بيانات بالفعل — بيانات التجربة بتتحمّل على محل فاضي بس. امسح الأول."
        store.completeSetup(SHOP, MANAGER_USER, MANAGER_USER, MANAGER_PIN)
        val mgr = store.db.users.firstOrNull { it.role == "manager" } ?: return "مقدرتش أعمل حساب المدير"
        store.upsertUser(
            User(id = "u-oday", name = CASHIER_USER, role = "employee", pin = CASHIER_PIN,
                username = CASHIER_USER, canCustReturn = true)
        )
        val cashier = store.db.users.firstOrNull { it.username == CASHIER_USER } ?: mgr

        store.updateSettings { st ->
            st.copy(
                businessType = "super",
                shopPhone = "01000000000",
                payByBiz = mapOf("super" to listOf(Pay.CASH, Pay.VODAFONE, Pay.INSTAPAY, Pay.VISA)),
                scalePrefix = "20", scaleCodeLen = 5, scaleValLen = 6, scaleMode = "price",
                returnDays = 14, returnDaysDefective = 30,
                taxEnabled = false,
                setupDone = true, firstSaleSeen = true
            )
        }

        rows.forEach { r ->
            val q = if (r.unit == "piece") r.qty.toInt() else Math.round(r.qty * 1000).toInt()
            val made = store.addItem(r.name, r.group, r.sale, r.buy, today(), q, r.lowAt, r.barcode,
                r.perPack, r.packPrice, r.packBarcode, r.noStock)
            if (r.unit != "piece") store.upsertItem(made.copy(unitType = r.unit))
        }

        val cCash = store.newCustomer("محمود سيد", "01012345678")
        val cCredit = store.newCustomer("أم خالد", "01098765432", 5000.0)
        val cBig = store.newCustomer("مطعم البركة", "01122334455", 15000.0)
        store.newCustomer("سامح علي", "01233445566")

        val byName = { n: String -> store.liveItems.firstOrNull { it.name == n } }
        store.startShift(cashier, 1000.0)

        // ١) فاتورة كاش مختلطة: وزن + قطعة
        byName("أرز مصري")?.let { ar ->
            byName("بيبسي ١.٥ ل")?.let { pep ->
                byName("شيبسي")?.let { ch ->
                    val ls = listOf(line(ar, 2.0), line(pep, 2.0), line(ch, 2.0))
                    val total = ls.sumOf { it.price * it.qty / it.scale }
                    store.sell(ls, seller = cashier, method = Pay.CASH, paid = total)
                }
            }
        }
        // ٢) فاتورة بالعلبة (باركود الكرتونة)
        byName("بيبسي ١.٥ ل")?.let { pep ->
            val box = SaleLine(pep.id, pep.name, 120.0, 1, 6, 1, "علبة", cost = pep.buyPrice * 6)
            store.sell(listOf(box), seller = cashier, method = Pay.CASH, paid = 120.0)
        }
        // ٣) دفع جزء: ٥ كيلو فراخ + ٢ زيت على مطعم البركة
        byName("فراخ")?.let { fr ->
            byName("زيت")?.let { zo ->
                val ls = listOf(line(fr, 5.0), line(zo, 2.0))
                val total = ls.sumOf { it.price * it.qty / it.scale }
                val paid = 500.0
                store.sell(ls, seller = cashier, method = Pay.CASH, paid = paid, customerId = cBig.id, owed = total - paid)
            }
        }
        // ٤) فودافون كاش
        byName("شاي ٢٥٠ جم")?.let { tea ->
            byName("مياه ١.٥ ل")?.let { water ->
                val ls = listOf(line(tea, 1.0), line(water, 1.0))
                val total = ls.sumOf { it.price * it.qty / it.scale }
                store.sell(ls, seller = cashier, method = Pay.VODAFONE, paid = total)
            }
        }
        // ٥) فاتورة توصيل
        byName("مناديل ورق")?.let { mn ->
            val ls = listOf(line(mn, 2.0))
            val total = ls.sumOf { it.price * it.qty / it.scale }
            store.sell(ls, seller = cashier, method = Pay.CASH, paid = total + 15.0,
                delivery = true, deliveryFee = 15.0, deliveryPhone = "01098765432", deliveryName = "أم خالد")
        }
        // ٦) فاتورة آجل كامل على عميل بحد
        byName("جبنة رومي")?.let { ch ->
            byName("تونة معلبة")?.let { tu ->
                val ls = listOf(line(ch, 1.0), line(tu, 2.0))
                val total = ls.sumOf { it.price * it.qty / it.scale }
                store.sell(ls, seller = mgr, method = Pay.CASH, paid = 0.0, customerId = cCredit.id, owed = total)
            }
        }

        store.addExpense("أكياس بلاستيك", 50.0, "أكياس بلاستيك", mgr, Pay.CASH)
        if (cCash.id.isBlank()) return "مشكلة في العميل التجريبي"
        mark(store)
        return null
    }

    /** مسح شامل + إعادة تحميل بيانات التجربة من الأول */
    fun reseed(store: Store): String? {
        if (!store.wipeForPreview()) return "مقدرناش نمسح البيانات"
        unmark(store)
        return seed(store)
    }

    /** مسح كل حاجة والرجوع لأول تشغيل (محل حقيقي من الأول) */
    fun wipeAll(store: Store): Boolean {
        val ok = store.wipeForPreview()
        if (ok) unmark(store)
        return ok
    }
}
