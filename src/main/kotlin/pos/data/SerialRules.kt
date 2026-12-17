package pos.data

/**
 * قاعدة واحدة لخانة «بيتطلب سيريال» على الصنف.
 * الخانة هي اللي بيقراها البيع — مش اسم القسم ولا اسم المجموعة —
 * والدالة دي بتحدد بس القيمة الافتراضية للصنف الجديد وللأصناف القديمة مرة واحدة.
 */
object SerialRules {
    /** أقسام معروفة إن كل صنف فيها جهاز بسيريال */
    private val serialGroups = setOf("موبايلات", "كاميرات", "أجهزة تسجيل")

    /** أنواع أجهزة بتتطلب سيريال حتى لو قسمها مش من اللي فوق */
    private val serialKinds = setOf("كاميرا", "NVR", "DVR", "هارد")

    /** القيمة الافتراضية للخانة: صنف جديد في قسم «موبايلات» أو نوعه جهاز = بيتطلب سيريال */
    fun autoFlag(group: String, deviceKind: String = ""): Boolean =
        group.trim() in serialGroups || deviceKind.trim() in serialKinds
}
