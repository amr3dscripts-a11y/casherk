package pos

import pos.ui.minsText
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * مدة الحضور: العربية بتقلب الأرقام حوالين الحروف.
 *
 * العيب اللي التست بيمسكه: ٤٥ دقيقة كانت بتتعرض «س 0 45 د» بدل «45 د» —
 * والرقم ده فلوس، الموظف بيتحاسب عليه.
 */
class AttendanceMinsTest {

    /** ١) ٤٥ دقيقة = «45 د» من غير جزء ساعات */
    @Test fun fortyFiveMinutesHasNoEmptyHoursPart() {
        assertEquals("45 د", minsText(45))
    }

    /** ٢) صفر = «0 د» */
    @Test fun zeroIsZeroMinutes() {
        assertEquals("0 د", minsText(0))
    }

    /** ٣) ساعتين و٥ دقايق: الرقمين في مكانهم (بعد شيل علامات الاتجاه) */
    @Test fun twoHoursAndFiveMinutesKeepTheirNumbers() {
        assertEquals("2 س 5 د", minsText(125).replace("\u200E", ""))
    }

    /** ٤) ٥٩ دقيقة لسه من غير ساعات، و٦٠ تبدأ تعرض ساعة */
    @Test fun theHourPartStartsExactlyAtSixty() {
        assertEquals("59 د", minsText(59))
        assertEquals("1 س 0 د", minsText(60).replace("\u200E", ""))
    }

    /** ٥) سالب = شرطة، مش رقم غلط */
    @Test fun negativeIsADash() {
        assertEquals("—", minsText(-5))
    }
}
