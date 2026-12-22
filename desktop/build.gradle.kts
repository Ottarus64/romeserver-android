import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

// Versionsnummer wie bei Android: CI setzt RS_VERSION, lokal 0.0.1
val rsVersion: String = System.getenv("RS_VERSION") ?: "0.0.1"

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        optIn.add("kotlin.RequiresOptIn")
    }
    // gemeinsamer Kern: dieselben Quellen wie die Android-App (Daten, Logik, Bildschirme)
    sourceSets["main"].kotlin.srcDirs("src/main/kotlin", "../shared/src")
    // Bildschirmfotos mit denselben erfundenen Daten wie am Handy
    sourceSets["test"].kotlin.srcDirs("src/test/kotlin", "../shared/test")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material)
    implementation(compose.animation)
    implementation(libs.jb.material.icons)
    implementation(libs.jb.lifecycle.viewmodel.compose)
    implementation(libs.jb.lifecycle.runtime.compose)
    implementation(libs.coroutines.swing)
    implementation(libs.kotlin.serialization.json)
    implementation(libs.jellyfin.sdk)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    // org.json ist auf Android eingebaut, am Desktop kommt es als Bibliothek dazu
    implementation("org.json:json:20250517")
    // das Jellyfin-SDK protokolliert über slf4j, bringt es aber nicht mit – ohne das scheitert schon die Anmeldung
    runtimeOnly("org.slf4j:slf4j-nop:2.0.17")
    implementation(libs.jna)
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.egl)
    implementation(libs.lwjgl.opengl)
    testImplementation(libs.junit4)
    testImplementation(libs.coil.test)
    runtimeOnly("org.lwjgl:lwjgl::natives-linux")
    runtimeOnly("org.lwjgl:lwjgl-opengl::natives-linux")
}

// Fotos landen in build/shots/linux (CI legt sie in den Branch „shots“)
tasks.test {
    systemProperty("rs.shots", rootProject.layout.buildDirectory.dir("shots/linux").get().asFile.absolutePath)
    maxHeapSize = "1g"
}

compose.desktop {
    application {
        mainClass = "at.romeserver.desktop.MainKt"
        jvmArgs += listOf(
            "-Dsun.java2d.uiScale.enabled=true", "-Dskiko.renderApi=OPENGL", "-Dromeserver.version=$rsVersion",
            // Fensterklasse setzen (Symbol im Dock), sonst hieße das Fenster nach der Hauptklasse
            "--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED",
        )
        nativeDistributions {
            targetFormats(TargetFormat.AppImage)
            packageName = "romeserver"
            packageVersion = rsVersion.replace(Regex("[^0-9.]"), "").ifEmpty { "1.0.0" }
            description = "Romeserver"
            vendor = "Romeserver"
            modules("java.net.http", "jdk.unsupported", "java.sql", "jdk.crypto.ec", "java.instrument")
        }
    }
}
