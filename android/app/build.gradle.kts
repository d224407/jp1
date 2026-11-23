plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The web app lives one level up (repo root); version comes from version.json
val webRoot: File = rootProject.projectDir.parentFile
val webVersion: String = Regex("\"version\"\\s*:\\s*\"([^\"]+)\"")
    .find(File(webRoot, "version.json").readText())?.groupValues?.get(1) ?: "1.0.0"
val webCode: Int = webVersion.split(".").map { it.toIntOrNull() ?: 0 }
    .let { (it.getOrElse(0) { 0 } * 10000) + (it.getOrElse(1) { 0 } * 100) + it.getOrElse(2) { 0 } }

android {
    namespace = "io.github.meiiie.hoctiengnhat"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.meiiie.hoctiengnhat"
        minSdk = 29
        targetSdk = 35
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
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/web"))
}

// Copy only what the app needs into assets/www
val syncWeb by tasks.registering(Sync::class) {
    from(webRoot) {
        include(
            "index.html", "*.js", "*.css", "manifest.webmanifest", "version.json",
            "core/**", "icons/**", "vendor/**", "audio/**", "data/**"
        )
        exclude("sw.js", "data/sources/**")
    }
    into(layout.buildDirectory.dir("generated/web/www"))
    includeEmptyDirs = false
}
tasks.named("preBuild") { dependsOn(syncWeb) }

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.webkit:webkit:1.12.1")
}
