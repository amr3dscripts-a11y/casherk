package pos

import pos.ui.outsideCardTap
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * ضغطة واحدة ما تعملش حاجتين: لو لوحة الأرقام فاتحة في نافذة، الضغطة بره الكارت تقفل اللوحة بس.
 * من غير القاعدة دي الضغطة كانت بتقفل النافذة وتنفذ نفسها على الشاشة اللي وراها (تفتح جلسة على جهاز تاني).
 */
class KeyboardTapTest {
    @Test fun tapOutsideCardClosesOnlyTheKeyboardWhenItIsOpen() {
        var kb = 0; var dlg = 0
        outsideCardTap(true, { kb++ }, { dlg++ })
        assertEquals(1, kb, "اللوحة مااتقفلتش")
        assertEquals(0, dlg, "النافذة اتقفلت واللوحة فاتحة — الضغطة هتعدي للشاشة اللي وراها")
    }

    @Test fun tapOutsideCardClosesTheDialogWhenNoKeyboardIsOpen() {
        var kb = 0; var dlg = 0
        outsideCardTap(false, { kb++ }, { dlg++ })
        assertEquals(0, kb)
        assertEquals(1, dlg)
    }
}
