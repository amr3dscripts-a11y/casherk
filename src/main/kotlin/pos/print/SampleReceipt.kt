package pos.print

import pos.data.Invoice
import pos.data.SaleLine
import java.awt.image.BufferedImage

/** فاتورة وهمية للمعاينة بس — مش بتتسجل ولا بتتطبع، بتتعرض في الإعدادات عشان تشوف الشكل قبل الطباعة */
object SampleReceipt {
    fun invoice(): Invoice {
        val ts = pos.data.nowStamp()
        val lines = listOf(
            SaleLine(itemId = "1", name = "تيشيرت قطن مقاس L", price = 250.0, qty = 2, cost = 150.0),
            SaleLine(itemId = "2", name = "كوب سيراميك", price = 120.0, qty = 1, cost = 70.0)
        )
        val total = lines.sumOf { it.price * it.qty }
        return Invoice(id = 1042, ts = ts, lines = lines, total = total, sellerName = "أحمد", paid = total)
    }

    fun preview(shopName: String, logo: BufferedImage?, brandMode: String, opts: PrintOpts): BufferedImage =
        Receipt.render(invoice(), shopName, logo = logo, brandMode = brandMode, opts = opts)
}
