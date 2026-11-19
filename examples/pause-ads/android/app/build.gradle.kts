import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Optional defaults, from the git-ignored local.properties: streamUrl, delay, ap.<name>
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun javaString(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
val adParameters = localProperties.stringPropertyNames()
    .filter { it.startsWith("ap.") && it.length > 3 }
    .associate { it.removePrefix("ap.") to localProperties.getProperty(it) }

android {
    namespace = "io.broadpeak.examples.pauseads"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.broadpeak.examples.pauseads"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionName = "1.0"
        versionCode = 1
        buildConfigField("String", "STREAM_URL", javaString(localProperties.getProperty("streamUrl", "")))
        buildConfigField("String", "PAUSE_AD_DELAY", javaString(localProperties.getProperty("delay", "")))
        buildConfigField("String", "AD_PARAMETERS", javaString(groovy.json.JsonOutput.toJson(adParameters)))
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)

    // androidx media3
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)

    // SmartLib
    implementation(libs.smartlib.media3)

    // SIMID Controller
    implementation(project(":controller"))
}
