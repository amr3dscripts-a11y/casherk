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
    val soldCount: Int = 0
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
    val status: String = "sale"   // sale | held | return
)

@Serializable
data class Settings(
    val shopName: String = AppInfo.NAME,
    val uiScale: Float = 1f,
    val lastDayClose: String = "",
    val roundTo5: Boolean = true
)

@Serializable
data class Db(
    val version: Int = 1,
    val nextCode: Int = 1,
    val nextInvoice: Long = 1,
    val items: List<Item> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val settings: Settings = Settings()
)
