package pos

import pos.data.Store

/**
 * نسخة العميل: مفيش بيانات معاينة ولا بيانات تجربة — لا أصناف ولا نصوص ولا دالة بتحمّل حاجة.
 * النسخة الحقيقية في مجلد نسخة الاختبار (src/testbuild) ومابتدخلش البناء العادي خالص،
 * فملف العميل مافيهوش أي أثر ليها. الدوال الفاضية دي عشان نداءات الشاشة تفضل شغالة.
 */
object Preview {
    const val SHOP = ""
    const val USER = ""
    const val PIN = ""
    const val CASHIER_USER = ""
    const val CASHIER_PIN = ""

    fun seed(store: Store) {}

    fun reset(store: Store): Boolean = false
}
