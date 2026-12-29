import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// The app's permanent key. It stays out of git; README.md says where it goes.
val signingFile = rootProject.file("signing/signing.properties")
val hasSigningKey = signingFile.exists()

// The Android versions that the tests run on. Robolectric would download them in the middle of the tests, and
// give up when the server is busy. Gradle tries again, and keeps them.
val androidForTests by tasks.registering(Sync::class) {
    listOf("11-robolectric-6757853-i7", "14-robolectric-10818077-i7").forEach { version ->
        from(configurations.detachedConfiguration(dependencies.create("org.robolectric:android-all-instrumented:$version")).apply { isTransitive = false })
    }
    into(layout.buildDirectory.dir("android-for-tests"))
}

android {
    namespace = "app.videohook"
    compileSdk = 36
    ndkVersion = "27.3.13750724"

    defaultConfig {
        applicationId = "app.videohook"
        minSdk = 24
        targetSdk = 35
        versionCode = 16
        versionName = "2.4.0"
        externalNativeBuild {
            cmake {
                // Phones of the coming years read memory in larger pages, for which libraries have to be laid out.
                arguments += listOf("-DANDROID_STL=c++_shared", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
                targets += "videohook"
            }
        }
    }

    // Writes down speech and cleans sound. README.md tells where its parts come from.
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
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
        // The models run on the processor, not on the graphics chip.
        jniLibs.excludes += "**/libLiteRtClGlAccelerator.so"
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
                // The TV of the tests talks in secret with the app, for which Android's own code looks into Java's.
                it.jvmArgs("--add-opens=java.base/java.net=ALL-UNNAMED")
                it.dependsOn(androidForTests)
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", androidForTests.get().destinationDir.path)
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
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.rtsp)
    implementation(libs.media3.inspector)
    implementation(libs.media3.session)
    implementation(libs.media3.transformer)
    implementation(libs.media3.ui.compose)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.taglib)
    implementation(libs.jcifs)
    implementation(libs.bouncycastle)
    implementation(libs.litert) {
        // The app brings its models itself, so it doesn't need Google Play for them.
        exclude(group = "com.google.android.play")
    }

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
