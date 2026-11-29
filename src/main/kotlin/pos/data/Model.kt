package pos.data

import kotlinx.serialization.Serializable
import pos.AppInfo

@Serializable
data class Item(
    val id: String,
    val name: String,
    val group: String = "أخرى",
    val salePrice: Double = 0.0,
    val buyPrice: Double = 0.0,
    val buyDate: String = "",
    val qty: Int = 0,
    val lowAt: Int = 2,
    val code: String = "",
    val soldCount: Int = 0,
    val barcode: String = "",
    val archived: Boolean = false   // اتمسح من المخزون بس ليه فواتير قديمة
) {
    val low: Boolean get() = qty <= lowAt
    val belowCost: Boolean get() = buyPrice > 0 && salePrice < buyPrice
}

@Serializable
data class SaleLine(
    val itemId: String,
    val name: String,
    val price: Double,
    val qty: Int
) {
    val total: Double get() = price * qty
}

@Serializable
data class Invoice(
    val id: Long,
    val ts: String,
    val lines: List<SaleLine>,
    val total: Double,
    val status: String = "sale",   // sale | held | return
    val sellerName: String = "",
    val offerName: String = "",
    val discount: Double = 0.0,
    val payMethod: String = "cash",  // cash | vodafone | instapay | visa
    val paid: Double = 0.0,          // اللي اتدفع كاش (لحساب الباقي)
    val commission: Double = 0.0     // عمولة التحويل — منفصلة عن سعر البيع
) {
    /** اللي العميل بيدفعه فعليًا: الفاتورة + عمولة التحويل */
    val chargeTotal: Double get() = total + commission
}

/**
 * سطر في سجل العمليات.
 * كل عملية دفع بتتسجل هنا كسطر واحد، والسطر ده هو اللي بيتحسب
 * ضمن حد السطور الشهري لما كاشيرك يتدمج مع فودا شوب.
 */
@Serializable
data class Txn(
    val id: Long,
    val ts: String,
    val invoiceId: Long = 0,
    val kind: String = "payment",   // payment | return
    val method: String = Pay.CASH,
    val amount: Double = 0.0,       // قيمة الفاتورة
    val commission: Double = 0.0,   // عمولة التحويل
    val total: Double = 0.0,        // amount + commission
    val seller: String = "",
    val lines: Int = 1              // عدد السطور اللي بتتخصم من حد الشهر
)

@Serializable
data class User(
    val id: String,
    val name: String,
    val role: String = "employee",  // manager | employee
    val pin: String = "",
    val username: String = ""   // اسم الدخول (مميّز لكل حساب)
)

@Serializable
data class Offer(
    val id: String,
    val name: String,
    val kind: String = "percent",   // percent | amount
    val value: Double = 0.0,
    val startDate: String = "",
    val endDate: String = "",
    val active: Boolean = true,
    val scope: String = "all",              // all | items | groups
    val itemIds: List<String> = emptyList(),
    val groups: List<String> = emptyList()
) {
    val scopeLabel: String
        get() = when (scope) {
            "items" -> "أصناف محددة"
            "groups" -> "مجموعات محددة"
            else -> "كل الفاتورة"
        }
}

/** صنف راكد مع اقتراح خصم بيفضل فوق تكلفة الشراء */
data class SlowItem(
    val item: Item,
    val soldInWindow: Int,
    val days: Int,
    val suggestedPercent: Double
)

@Serializable
data class Settings(
    val shopName: String = AppInfo.NAME,
    val uiScale: Float = 1f,
    val darkMode: Boolean = false,
    val lastDayClose: String = "",
    val roundTo5: Boolean = true,
    val payCash: Boolean = true,
    val payVodafone: Boolean = true,
    val payInstapay: Boolean = true,
    val payVisa: Boolean = true,
    val groups: List<String> = listOf("كفرات", "شواحن", "شاشات", "سماعات", "إكسسوارات", "أخرى"),
    val commDefault: Map<String, Double> = emptyMap()   // آخر عمولة مستخدمة لكل طريقة دفع
)

@Serializable
data class Db(
    val version: Int = 1,
    val nextCode: Int = 1,
    val nextInvoice: Long = 1,
    val items: List<Item> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val settings: Settings = Settings(),
    val users: List<User> = emptyList(),
    val offers: List<Offer> = emptyList(),
    val txns: List<Txn> = emptyList(),
    val nextTxn: Long = 1
)

/** طرق الدفع */
object Pay {
    const val CASH = "cash"
    const val VODAFONE = "vodafone"
    const val INSTAPAY = "instapay"
    const val VISA = "visa"

    val all = listOf(CASH, VODAFONE, INSTAPAY, VISA)

    fun label(m: String): String = when (m) {
        CASH -> "كاش"
        VODAFONE -> "فودافون كاش"
        INSTAPAY -> "إنستاباي"
        VISA -> "فيزا"
        else -> m
    }

    fun short(m: String): String = when (m) {
        CASH -> "كاش"
        VODAFONE -> "فودافون كاش"
        INSTAPAY -> "إنستاباي"
        VISA -> "فيزا"
        else -> m
    }

    /** الكاش بيدخل الدرج، والباقي تحويل أو ماكينة */
    fun isCash(m: String): Boolean = m == CASH

    /** وصف مختصر لمكان الفلوس */
    fun kind(m: String): String = when (m) {
        CASH -> "في الدرج"
        VISA -> "ماكينة"
        else -> "تحويل"
    }
}

data class MethodTotal(val method: String, val count: Int, val total: Double, val commission: Double = 0.0)

/** حساب موظف واحد في اليوم */
data class SellerTotal(
    val name: String,
    val count: Int,
    val total: Double,
    val cash: Double,
    val transfers: Double,
    val commission: Double
)
