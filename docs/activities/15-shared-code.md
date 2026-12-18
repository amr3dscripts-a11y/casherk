# ١٥ — الكود المشترك بين الأنشطة: الملفات اللي لازم تتحذّر، وتستات الحراسة

> المسار في الريبو: `docs/activities/15-shared-code.md`
> الحالة: مرجع تنفيذ — ١٨ ديسمبر ٢٠٢٦
> السبب: تاب «المقاسات والألوان» بتاع الملابس ظهر لموظف في سوبر ماركت (`7f303c3`). العيب عدّى لأن القايمة كانت مكتوبة جوه الشاشة، ومفيش تست بيقراها.

---

## القاعدة

البرنامج مش نسخة لكل نشاط: **الكود مشترك**، واللي بيفصل هو شروط نوع النشاط في مكان واحد (`biz-schema.json` + `BusinessTypes` + `BizSchema`) والتستات.

١. أي تعديل في نشاط (ملابس، موبايلات، بلايستيشن، كافيه، بقالة…) لازم يعدّي **تستات السوبر ماركت كاملة** قبل ما يتقال خلص.
٢. أي تاب أو زرار أو صلاحية جديدة في أي نشاط لازم معاها تست بيخص السوبر ماركت يتأكد إنه **مش** بيوصله.
٣. أي لقطة شاشة للسوبر ماركت تتصوّر من نفس رقم النسخة اللي في إيد العميل.

---

## ١. الملفات المشتركة اللي لو اتلمست بتأثر على أكتر من نشاط

| الملف | السطور | بيأثر إزاي |
| --- | --- | --- |
| `data/BusinessTypes.kt` | ~١١٢ | كل نشاط وأقسامه، و`BizTabs.common` و`all`. أي سطر هنا بيغيّر قايمة كل الأنشطة |
| `data/BizSchema.kt` | ~١٤٧ | مخطط كل نشاط (الحقول ومفتاح `stock`). `stockOn` بيخفي تابات المخزون لكل نوع |
| `ui/App.kt` | ~١١٧١ | القايمة والتنقل بيتولدوا هنا للكل: `menuGroups`، `moneyTabs`، `sizesTabOn`، تاب حساب التصنيع |
| `data/TabAccess.kt` | ~١٢٢ | قاعدة وصول واحدة لكل تاب، لكل الأنشطة |
| `data/Store.kt` | ~٧٢٢٥ | المنطق المشترك: الصلاحيات، الورديات، المخزون، البيع، حساب التصنيع |
| `ui/SaleScreen.kt` | ~٣٠٣٤ | شاشة بيع واحدة للكل، فيها تفريعات الوزن/اللتر/السيريال/المقاسات/المطعم/البلايستيشن |
| `ui/StockScreen.kt` | ~١٧٤٨ | ٢٢ مرجع لنوع النشاط |
| `ui/SettingsScreen.kt` | ~١١٩١ | ١٢ مرجع؛ مفاتيح (الوزن، المخزون، الصلاحية، الشيك) بتغيّر سلوك كل نشاط |
| `data/Model.kt` | ~١٨٤٩ | `Perm.all` / `User.allows` / `Perm.applies` — أي صلاحية جديدة موجودة لكل الأنشطة |
| `ui/PermissionsScreen.kt` | ~٨٥ | صفوف الصلاحيات بتيجي من `permsForActivity` |
| `ui/BusinessTypeUi.kt` | ~٨٠ | أسماء ووصف الأنشطة |
| `data/ExcelImport.kt` + `data/ExcelExport.kt` | ~٩٠١ + ~٤٦٤ | الاستيراد والتصدير بختم النشاط |
| `ui/FirstRunSetup.kt` | ~١٩٤ | اختيار النشاط أول مرة |
| شاشات فيها شرط نشاط واحد | — | `ReceiveGoods`، `InvoicesScreen`، `ExpensesScreen`، `CustomersScreen`، `ReportsScreen`، `CafeAccountScreen`، `RestaurantUi`، `print/PrintOpts`، `data/DemoSeed`، `data/CsvItems` |

---

## ٢. تستات الحراسة اللي بتحمي السوبر ماركت

| التست | بيثبت إيه |
| --- | --- |
| `SupermarketMenuTest` | قايمة تابات السوبر ماركت (المدير والموظف) وكتالوج صلاحياته مقفولين بالاسم، قبل فلتر النشاط وبعده |
| `SizesTabTest` | تاب المقاسات مايظهرش لموظف سوبر ماركت حتى لو معاه تقارير |
| `StockKeyTest.supermarketKeepsStock` | `stockOn` صح، وتابات المخزون/الجرد/الراكد موجودة |
| `IsolationTest.supermarketShowsEveryStockTab` + `screensDontLeakBetweenActivities` | كل تابات المخزون ظاهرة، ومفيش شاشة حصرية بتتسرّب |
| `ColumnsByDesignTest.anEmptySupermarketStillShowsTheWarehouseColumn` | عمود المخزن بيظهر حتى والمحل فاضي |
| `ShiftRequiredSaleTest.supermarketSaleNeedsAnOpenShift` + `settingTurnsItOffForSupermarket` | البيعة محتاجة وردية، والبيعة بتفشل فعليًا من غيرها |
| `FullDayScenarioTest.aFullSupermarketDay` | يوم كامل: وردية، كاش، آجل، تحصيل، مخزون |
| `CafeAccountTest.transferToManufacturingIsSupermarketOnly` + `theAccountOnlyShowsInActivitiesWithManufacturing` + `pullingStockNeedsThePermission` | السحب للتصنيع للسوبر ماركت بس، ومحتاج `manu.pull` |
| `CafeTabInMenuTest` | تاب حساب التصنيع بيظهر لمين بيملكه، ومابياكلش تابات الفلوس التانية |
| `MenuSectionsTest.noTypeInheritsAnotherTypesSection` + `everyMenuKeyIsAKnownSection` | مفيش نوع بيورّث قسم مش بتاعه |
| `TabAccessTest.everyMenuTabHasAccessRule` + `managerOpensEverythingExceptSupplierReceive` | كل تاب له قاعدة وصول |
| `BizFieldsTest.everyActivityShowsOnlyItsOwnFields` | حقول كل نشاط بالظبط |
| `TypeFilterTest.eachActivitySeesItsOwnItemsOnly` + `theCountsFollowTheActivity` | الأصناف بتتفلتر بالنشاط |
| `PermsCatalogTest.catalogFollowsTheActivity` | كتالوج الصلاحيات بيتغيّر بالنشاط |
| `PayBizTest.openingChequeForOneActivityLeavesTheOthersClosed` | فتح الشيك في نشاط مايفتحهوش في السوبر ماركت |

---

## ٣. ليه `SupermarketMenuTest` بيقرا القايمة الخام كمان

فلتر أقسام النشاط (`ownedSections` في `App.kt`) بيشيل أي تاب مش من أقسام النوع. يعني تاب المقاسات لما كان بيتولد غلط لموظف السوبر ماركت كان الفلتر بيشيله في بعض الحالات، فقايمة «اللي المستخدم بيشوفه» لوحدها مش كفاية تمسك العيب.

عشان كده التست بيقفل حاجتين:

- **القايمة الخام** (`menuGroups` قبل الفلتر) — دي اللي بتمسك التاب اللي بيتولد أصلاً في النشاط الغلط. اتأكدنا إنها بتفشل فعلًا: لما رجّعنا شرط `sizesTabOn` القديم (`user.allows("reports")` بس)، التست وقع على ٣ حالات.
- **القايمة بعد الفلتر** — دي اللي المستخدم بيشوفها فعلًا.

`menuGroups` كانت مكتوبة جوه الـcomposable، فاتنقلت لدالة برة عشان التست يقدر يقراها — نفس اللي اتعمل في `moneyTabs`.
