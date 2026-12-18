package pos.data

/** العرض والتصدير مربوطين بدور الحساب المفتوح، مش بتِكّ التقارير أو موافقة مؤقتة. */
val User?.maySeeManagerFigures: Boolean get() = this?.role == "manager"
