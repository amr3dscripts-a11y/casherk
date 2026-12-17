package pos.data

/**
 * صلاحية كل تاب في مكان واحد.
 *
 * قبل كده كل تاب كان له شرط مكتوب بالإيد في شاشة (App.kt)، والقايمة كانت بتتفلتر بشرط تاني،
 * فلما الاتنين ما يتفقوش كان المستخدم يدوس على حاجة ويتهبّط في شاشة البيع أو في شاشة فاضية
 * من غير أي رسالة. الملف ده هو المصدر الوحيد: القايمة والرسم والرسالة كلهم بيقروا منه.
 */
object TabAccess {

    /**
     * @param label اسم الشاشة اللي المستخدم يعرفه
     * @param perm اسم الصلاحية المطلوبة (زي ما هي في شاشة الصلاحيات)، أو null لو الشاشة مفتوحة للكل
     * @param mgrOnly المدير بس اللي يفتحها
     * @param open مفتوحة لأي مستخدم
     */
    data class Rule(
        val label: String,
        val perm: String? = null,
        val mgrOnly: Boolean = false,
        val open: Boolean = false
    )

    val rules: Map<String, Rule> = linkedMapOf(
        "sale" to Rule("البيع", open = true),
        "receive" to Rule("استلام الموردين"),
        "ps" to Rule("البلايستيشن", open = true),
        "repairs" to Rule("صيانة الموبايلات", open = true),
        "serial" to Rule("السجل المشترك", open = true),
        "serialunits" to Rule("سجل السيريال", open = true),
        "preorders" to Rule("الطلبات المسبقة", open = true),
        "delivery" to Rule("التوصيل", open = true),
        "coils" to Rule("الكويلات", open = true),
        "liquids" to Rule("السوائل", open = true),
        "workorders" to Rule("أوامر الشغل", open = true),
        "contracts" to Rule("عقود الصيانة", open = true),
        "quotes" to Rule("عروض الأسعار", open = true),
        "dayschedule" to Rule("جدول اليوم", open = true),
        "hall" to Rule("الصالة", open = true),
        "exchange" to Rule("الاستبدال", open = true),
        "shifts" to Rule("الورديات", perm = "reports"),
        "van" to Rule("العربية", perm = "stock"),
        "stock" to Rule("المخزون", perm = "stock"),
        "recipes" to Rule("الوصفات", perm = "stock"),
        "ritem" to Rule("نموذج الصنف", perm = "stock"),
        "servicepct" to Rule("نسبة الخدمة", perm = "settings"),
        "suppliers" to Rule("الموردين", perm = "suppliers"),
        "orders" to Rule("طلبات التوريد", perm = "suppliers"),
        "purchases" to Rule("المشتريات", perm = "suppliers"),
        "customers" to Rule("العملاء", perm = "customers"),
        "cheques" to Rule("الشيكات", perm = "cheque"),
        "stocktake" to Rule("الجرد", perm = "stocktake"),
        "deadstock" to Rule("أصناف راكدة", perm = "stock"),
        "expenses" to Rule("المصروفات", perm = "expense"),
        "staff" to Rule("ترتيب الموظفين", perm = "staff"),
        "attendance" to Rule("الحضور", mgrOnly = true),
        "offers" to Rule("العروض", perm = "offers"),
        "raise" to Rule("رفع الأسعار", perm = "prices"),
        "settings" to Rule("الإعدادات", perm = "settings"),
        "perms" to Rule("الصلاحيات", perm = "settings"),
        "rsummary" to Rule("ملخص المطعم", perm = "reports"),
        "summary" to Rule("الملخص", perm = "reports"),
        "reports" to Rule("التقارير", perm = "reports"),
        "cafeacct" to Rule("حساب الكافيه", perm = "reports"),
        "sizes" to Rule("المقاسات والألوان", perm = "reports"),
        "exceptions" to Rule("الاستثناءات", perm = "reports"),
        "day" to Rule("آخر اليوم", perm = "reports"),
        "invoices" to Rule("الفواتير", perm = "invoices")
    )

    fun label(tab: String): String = rules[tab]?.label ?: tab

    /** هل المستخدم يقدر يفتح التاب؟ نفس الدالة بيستخدمها الرسم والقايمة والاختبار. */
    fun allows(user: User, tab: String, isManager: Boolean = user.role == "manager"): Boolean {
        val r = rules[tab] ?: return false
        if (r.open) return true
        // استلام الموردين مش للمدير — المدير بيستلم من المشتريات، فالشاشة دي مش بتتفتح له
        if (tab == "receive") return user.canReceive || user.canSupReturn
        if (isManager) return true
        return when (tab) {
            // استلام الموردين: مش للمدير — المدير بيستلم من شاشة المشتريات
            "receive" -> user.canReceive || user.canSupReturn
            "customers" -> user.allows("customers") || user.allows("collect")
            "cheques" -> user.allows("cheque") || user.allows("collect")
            "stocktake" -> user.canStocktake
            "expenses" -> user.canExpense
            "deadstock" -> user.allows("stock") || user.allows("reports")
            else -> r.perm?.let { user.allows(it) } ?: false
        }
    }

    /** رسالة واحدة لكل الحالات: اسم الشاشة + إن مفيش صلاحية + مين يقدر يفتحها لو معروف. */
    fun deniedMessage(user: User, tab: String): String {
        val r = rules[tab]
        val name = r?.label ?: tab
        val who = when {
            r == null -> "كلّم المدير لو محتاجها."
            r.mgrOnly -> "الشاشة دي للمدير بس."
            r.perm == null -> "الشاشة دي للمدير أو لموظف مسموحله بالاستلام."
            else -> "الشاشة دي للمدير أو لموظف عنده صلاحية «" + permAr(r.perm) + "»."
        }
        return "شاشة «" + name + "» مش عندك صلاحية عليها. " + who
    }

    private fun permAr(p: String): String = when (p) {
        "reports" -> "التقارير"
        "stock" -> "المخزون"
        "suppliers" -> "الموردين"
        "customers" -> "العملاء"
        "collect" -> "التحصيل"
        "cheque" -> "الشيكات"
        "stocktake" -> "الجرد"
        "expense" -> "المصروفات"
        "staff" -> "الموظفين"
        "offers" -> "العروض"
        "prices" -> "رفع الأسعار"
        "settings" -> "الإعدادات"
        "invoices" -> "الفواتير"
        else -> p
    }
}
