plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version comes from version.json at the repo root
val webRoot: File = rootProject.projectDir.parentFile
val webVersion: String = Regex("\"version\"\\s*:\\s*\"([^\"]+)\"")
    .find(File(webRoot, "version.json").readText())?.groupValues?.get(1) ?: "1.0.0"
val webCode: Int = webVersion.split(".").map { it.toIntOrNull() ?: 0 }
    .let { (it.getOrElse(0) { 0 } * 10000) + (it.getOrElse(1) { 0 } * 100) + it.getOrElse(2) { 0 } }

android {
    namespace = "io.github.meiiie.hoctiengnhat"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "io.github.meiiie.hoctiengnhat"
        minSdk = 29
        targetSdk = 36
        versionCode = webCode
        versionName = webVersion
    }

    // Release key comes from env (CI secrets); falls back to the debug key
    val keystore = System.getenv("KEYSTORE_FILE")?.let { File(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = keystore
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }

    // Word audio is read with openFd, so it must stay uncompressed
    androidResources { noCompress += "mp3" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.11.1")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")
}
