import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// The badge's authentication constants come from a local, ignored file (see interop.properties.example).
val interop = Properties().apply {
    val file = rootProject.file("interop.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// The release key stays on the developer's machine, also in an ignored file (see docs/release.md).
// Without it, assembleRelease builds an unsigned APK.
val signing = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "dev.n88badge.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.n88badge.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 2
        versionName = "1.0.0"
        buildConfigField("String", "RCSP_KEY", "\"${interop.getProperty("rcsp.key", "")}\"")
        buildConfigField("String", "RCSP_ADDRESS", "\"${interop.getProperty("rcsp.address", "")}\"")
    }

    signingConfigs {
        if (signing.isNotEmpty()) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            // not shrunk: the APK stays easy to compare with the source
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    // Android would add a list of all libraries, encrypted for Google Play; the versions are public in libs.versions.toml.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // the screens are drawn only on request, as pictures in app/build/screens:
                // ./gradlew :app:testDebugUnitTest -Pscreens --tests "*ScreensTest*"
                if (project.hasProperty("screens")) {
                    // one process per class: each starts as a fresh install, and they run side by side
                    test.setForkEvery(1)
                    test.maxParallelForks = 4
                } else {
                    test.exclude("**/*ScreensTest*")
                }
                test.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

kotlin {
    jvmToolchain(17)
}

ksp {
    // Database schemas are kept in Git so that later versions can migrate the user's playlists.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core:protocol"))
    implementation(project(":core:media"))
    implementation(project(":core:badge"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
