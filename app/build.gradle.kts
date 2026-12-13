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

// Versionsnummer: CI setzt RS_VERSION (1.x.y aus der Laufnummer); lokal 0.0.1
val rsVersion: String = System.getenv("RS_VERSION") ?: "0.0.1"
val rsCode: Int = rsVersion.split('.').map { it.toIntOrNull() ?: 0 }.let { (a, b, c) -> a * 1_000_000 + b * 1_000 + c }

android {
    namespace = "at.romeserver.nativ"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // eigene App-ID: läuft während des Umbaus neben der bisherigen Romeserver-App
        applicationId = "at.romeserver.nativ"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionName = rsVersion
        versionCode = rsCode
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
            // (vorerst ohne R8: das Verkleinern kann die Serialisierung des Jellyfin-SDK brechen – kommt zurück, sobald
            // es mit eigenen Regeln und Tests abgesichert ist)
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        getByName("debug") {
            applicationIdSuffix = ".debug"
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
