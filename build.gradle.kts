import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
}

// رقم الإصدار يجي من الـ CI: gradle packageExe -PappVersion=1.0.7
val appVersion: String = (findProperty("appVersion") as String?) ?: "1.0.0"

group = "pos"
version = appVersion

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(17)
    sourceSets["main"].kotlin.srcDir(layout.buildDirectory.dir("gen"))
}

// رقم الإصدار بيتكتب في ملف كود عشان يظهر في البرنامج
val genVersion = tasks.register("genVersion") {
    val out = layout.buildDirectory.file("gen/pos/BuildVer.kt")
    val v = appVersion
    inputs.property("v", v)
    outputs.file(out)
    doLast {
        val f = out.get().asFile
        f.parentFile.mkdirs()
        f.writeText("package pos\n\nobject BuildVer { const val V = \"$v\" }\n")
    }
}
tasks.matching { it.name.startsWith("compileKotlin") }.configureEach { dependsOn(genVersion) }

tasks.test { useJUnitPlatform() }

compose.desktop {
    application {
        mainClass = "pos.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Casherk"
            packageVersion = appVersion
            description = "Casherk - mobile shop cashier"
            modules("java.net.http", "jdk.httpserver", "java.sql", "java.naming", "jdk.unsupported", "java.logging", "java.xml", "jdk.localedata", "java.desktop")
            windows {
                menuGroup = "Casherk"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "b7d41c2e-58a3-4f16-9c2d-7e1a6b0f3d84"
            }
        }
    }
}
