import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        optIn.add("kotlin.RequiresOptIn")
    }
}

// Versionsnummer: CI setzt RS_VERSION aus der Datei VERSION (3.0, 3.1 …); lokal 0.0.1
val rsVersion: String = System.getenv("RS_VERSION") ?: "0.0.1"
val rsCode: Int = rsVersion.split('.').map { it.toIntOrNull() ?: 0 }.let { v -> v.getOrElse(0) { 0 } * 1_000_000 + v.getOrElse(1) { 0 } * 1_000 + v.getOrElse(2) { 0 } }

android {
    namespace = "at.romeserver.nativ"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // App-ID der bisherigen Romeserver-App: die neue kommt dort als Update an (gleicher Schlüssel, höhere Versionsnummer).
        // Der Code-Namensraum bleibt „nativ“ – Android sieht nur die App-ID.
        applicationId = "at.romeserver.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionName = rsVersion
        versionCode = rsCode
        // nur Handys mit ARM (praktisch alle); x86 gibt es nur im Emulator – spart die doppelten FFmpeg-Bibliotheken
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // Signatur nur aus der Umgebung (GitHub Secrets) – der Schlüssel liegt nie im Repository
    signingConfigs {
        val ks = System.getenv("KEYSTORE_FILE")
        if (ks != null && file(ks).exists()) {
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            // R8 verkleinert die App (ungenutzte Symbole, SDK-Teile, Ressourcen) von ~60 auf wenige MB. Dieselben
            // Bibliotheken (Jellyfin-SDK, Media3, FFmpeg, slf4j-timber) laufen in der bisherigen App seit Langem mit R8.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        getByName("debug") {
            applicationIdSuffix = ".debug"
            // Testversion auch für den Emulator am PC
            ndk { abiFilters += "x86_64" }
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("rs.shots", rootProject.layout.buildDirectory.dir("shots").get().asFile.absolutePath)
                it.maxHeapSize = "3g"
            }
        }
    }

    lint {
        abortOnError = false
    }

    // gemeinsamer Kern mit der Linux-App (Daten, Logik, Bildschirme)
    sourceSets {
        getByName("main") { kotlin.directories.add("../shared/src") }
        // erfundene Daten für die Bildschirmfotos (auch von der Linux-App benutzt)
        getByName("test") { kotlin.directories.add("../shared/test") }
    }
}

dependencies {
    implementation(libs.coroutines.android)
    implementation(libs.kotlin.serialization.json)

    implementation(libs.androidx.core)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    coreLibraryDesugaring(libs.androiddesugarlibs)

    implementation(libs.bundles.compose)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.jellyfin.sdk)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.timber)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ffmpeg.decoder)
    implementation(libs.slf4j.timber)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coil.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
