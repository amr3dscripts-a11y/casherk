package pos.ui

import androidx.compose.runtime.Composable
import pos.data.Store

/**
 * نسخة العميل: مفيش تغيير لنوع النشاط بعد أول مرة، ولا كود مالك، ولا أي طريقة للوصول.
 * الشاشة الحقيقية بتتبني في نسخة الاختبار بس (src/testbuild) — الملف ده بيتبني في نسخة العميل بس.
 */
@Composable
fun OwnerTypeSwitchDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    // مفيش حاجة هنا بقصد: نسخة العميل مابتوصلهاش أصلاً
}
