import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// The app's permanent key. It stays out of git; README.md says where it goes.
val signingFile = rootProject.file("signing/signing.properties")
val hasSigningKey = signingFile.exists()

android {
    namespace = "app.videohook"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.videohook"
        minSdk = 24
        targetSdk = 35
        versionCode = 6
        versionName = "1.3.0"
    }

    signingConfigs {
        if (hasSigningKey) {
            create("release") {
                val key = Properties().apply { signingFile.inputStream().use(::load) }
                storeFile = signingFile.resolveSibling(key.getProperty("storeFile"))
                storePassword = key.getProperty("storePassword")
                keyAlias = key.getProperty("keyAlias")
                keyPassword = key.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            // The downloader library loads classes reflectively, so code shrinking stays off.
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (hasSigningKey) "release" else "debug")
        }
    }

    // One APK per processor type. The bundled Python and FFmpeg are large.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        // yt-dlp's Python, FFmpeg and QuickJS run as programs, so they must be real files on disk.
        jniLibs.useLegacyPackaging = true
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

if (!hasSigningKey) {
    tasks.matching { it.name == "assembleRelease" }.configureEach {
        doLast {
            logger.warn("signing/signing.properties is missing, so these APKs are signed with this machine's debug key. They can't update an app signed with the permanent key.")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.coroutines.android)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.transformer)
    implementation(libs.media3.ui.compose)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
