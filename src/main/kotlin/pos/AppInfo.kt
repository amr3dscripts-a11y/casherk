package pos

/**
 * اسم البرنامج في مكان واحد.
 * لو الاسم اتغير، غيّر NAME و SUB هنا، وكمان packageName و menuGroup في build.gradle.kts.
 */
object AppInfo {
    const val NAME = "كاشيرك"
    const val SUB = "كاشير المحلات"
    const val VERSION = BuildVer.V
}
