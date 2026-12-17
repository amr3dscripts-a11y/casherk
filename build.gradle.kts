import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
}

// رقم الإصدار مصدره gradle.properties (appVersion). الـCI بيقراه ومش بيكتب رقم من عنده
val appVersion: String = (findProperty("appVersion") as String?) ?: "0.0.0-dev"

group = "pos"
version = appVersion

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
}

// نسخة الاختبار: gradle -PtestBuild=true. فيها مفتاح تغيير نوع النشاط بكود المالك.
// نسخة العميل (بدون الخاصية) مابتوبنهاش الملفات دي خالص، فمفيش كود ولا كود مالك جوه الملف النهائي.
val testBuild: Boolean = (findProperty("testBuild") as String?) == "true"
// نسخة المعاينة: gradle -PpreviewBuild=true. عنوان النافذة وشريط فوق بيقولوا إنها معاينة مش للاستخدام في المحل.
val previewBuild: Boolean = (findProperty("previewBuild") as String?) == "true"

kotlin {
    jvmToolchain(17)
    sourceSets["main"].kotlin.srcDir(layout.buildDirectory.dir("gen"))
    if (testBuild || previewBuild) sourceSets["main"].kotlin.srcDir("src/testbuild/kotlin")
}

// رقم الإصدار بيتكتب في ملف كود عشان يظهر في البرنامج
val genVersion = tasks.register("genVersion") {
    val out = layout.buildDirectory.file("gen/pos/BuildVer.kt")
    val outFlags = layout.buildDirectory.file("gen/pos/BuildFlags.kt")
    val v = appVersion
    val tb = testBuild
    val pb = previewBuild
    inputs.property("v", v)
    inputs.property("tb", tb)
    inputs.property("pb", pb)
    outputs.files(out, outFlags)
    doLast {
        val f = out.get().asFile
        f.parentFile.mkdirs()
        f.writeText("package pos\n\nobject BuildVer { const val V = \"$v\" }\n")
        outFlags.get().asFile.writeText("package pos\n\n/** نسخة اختبار (بتتبني بـ -PtestBuild=true) ولا نسخة عميل */\nobject BuildFlags { const val TEST = $tb\n    const val PREVIEW = $pb }\n")
    }
}
tasks.matching { it.name.startsWith("compileKotlin") }.configureEach { dependsOn(genVersion) }
// رقم الإصدار مصدر واحد: الـ CI هو اللي بيديه. أي بناء للتوزيع من غيره بيفشل بدل ما يطلع برقم غلط
val requireVersion = { if (findProperty("appVersion") == null) throw GradleException("appVersion مش موجود في gradle.properties — الرقم مصدره الوحيد الملف ده") }
tasks.matching { it.name.startsWith("package") || it.name.startsWith("createRelease") }.configureEach { doFirst { requireVersion() } }
// في نسخة الاختبار بنشيل نسخة العميل الفاضية، وفي نسخة العميل بنشيل نسخة الاختبار
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (testBuild) exclude("**/OwnerSwitchRelease.kt") else exclude("**/OwnerSwitchTest.kt")
    // نافذة المالك/بيانات التجربة: نسخة حقيقية في مجلد نسخة الاختبار، وفاضية في البناء العادي
    if (testBuild) exclude("**/TrialSeam.kt") else exclude("**/TrialTest.kt")
    // بيانات المعاينة/التجربة: نسخة حقيقية في مجلد نسخة الاختبار، ونسخة فاضية في البناء العادي
    if (testBuild || previewBuild) exclude("**/PreviewStub.kt") else exclude("**/PreviewReal.kt")
}

tasks.test { useJUnitPlatform() }

compose.desktop {
    application {
        mainClass = "pos.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Odycash"
            packageVersion = appVersion
            description = "Odycash - mobile shop cashier"
            modules("java.net.http", "jdk.httpserver", "java.sql", "java.naming", "jdk.unsupported", "java.logging", "java.xml", "jdk.localedata", "java.desktop")
            windows {
                menuGroup = "Odycash"
                shortcut = true
                iconFile.set(project.file("src/main/resources/brand/ody.ico"))
                perUserInstall = true
                upgradeUuid = "b7d41c2e-58a3-4f16-9c2d-7e1a6b0f3d84"
            }
        }
    }
}
