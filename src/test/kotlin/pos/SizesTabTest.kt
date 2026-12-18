package pos

import pos.data.Store
import pos.data.User
import pos.ui.sizesTabOn
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * تاب «المقاسات والألوان» بتاع الملابس بس.
 *
 * الغلطة اللي التست ده بيمسكها: قايمة الموظف في App.kt كانت بتفتح التاب
 * بمجرد ما يكون معاه صلاحية «تقارير»، من غير أي شرط على نوع النشاط — فكان
 * بيظهر في سوبر ماركت وبقالة وموبايلات. قايمة المدير كانت متقيّدة صح، والفرق
 * بين القايستين هو اللي خلّى العيب يعدّي.
 */
class SizesTabTest {
    private val staff = User(id = "u-e", name = "موظف", role = "employee", perms = listOf("reports"))
    private val noReports = User(id = "u-e2", name = "موظف", role = "employee")
    private val manager = User(id = "u-m", name = "مدير", role = "manager")

    private fun settings(type: String, loose: Boolean = false) =
        Store(Files.createTempDirectory("sizestab").toFile()).db.settings.copy(businessType = type, looseItems = loose)

    @Test fun aSupermarketEmployeeWithReportsDoesNotGetTheSizesTab() {
        assertFalse(sizesTabOn(settings("super"), staff), "تاب المقاسات ظهر لموظف في سوبر ماركت")
        assertFalse(sizesTabOn(settings("general"), staff), "تاب المقاسات ظهر لموظف في بقالة")
        assertFalse(sizesTabOn(settings("mobile"), staff), "تاب المقاسات ظهر لموظف في موبايلات")
    }

    @Test fun aClothesEmployeeWithReportsGetsIt() {
        assertTrue(sizesTabOn(settings("clothes"), staff), "تاب المقاسات ناقص من موظف ملابس معاه تقارير")
        assertTrue(sizesTabOn(settings("clothes"), manager), "تاب المقاسات ناقص من المدير في الملابس")
    }

    @Test fun clothesWithoutReportsOrWithLooseItemsHasNoSizesTab() {
        assertFalse(sizesTabOn(settings("clothes"), noReports), "موظف ملابس من غير تقارير شاف تاب المقاسات")
        assertFalse(sizesTabOn(settings("clothes", loose = true), manager), "محل ملابس بأصناف سايبة شاف تاب المقاسات")
    }
}
