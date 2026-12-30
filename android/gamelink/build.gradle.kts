// com.avodroid.gamelink: the phone side of Game Link, controls over a
// computer's screen that press its keys, move its mouse or play its
// controller. It knows no host: input leaves through GameLinkSink, looks come
// in as GameLinkLook, layouts are kept by the host (README.md › Game Link).
//
// The host includes it with a projectDir pointing here and brings the plugins
// and a `libs` catalog with the aliases used below.

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jlleitschuh.gradle.ktlint")
}

android {
    namespace = "com.avodroid.gamelink"
    resourcePrefix = "gamelink_"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig.minSdk = libs.versions.minSdk.get().toInt()
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
    lint {
        checkOnly += setOf("NewApi", "InlinedApi", "MissingPermission", "MissingTranslation", "ExtraTranslation")
        error += setOf("NewApi", "InlinedApi", "MissingPermission", "MissingTranslation", "ExtraTranslation")
        abortOnError = true
        checkReleaseBuilds = false
    }
}

kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)

ktlint {
    version.set(libs.versions.ktlint.get())
    android.set(true)
}

dependencies {
    implementation(platform(libs.compose.bom))
    api(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.androidx.activity)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
}
