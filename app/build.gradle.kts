plugins { id("com.android.application") }   // AGP 9 compiles Kotlin itself (built-in Kotlin)

android {
    namespace = "com.biomebot.posecam"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.biomebot.posecam"
        minSdk = 28
        targetSdk = 36
        // CI passes the tag (v1.2.3) in; versionCode = 1_002_003 so every release is higher than the last
        versionName = (findProperty("versionName") as String?) ?: "0.1.0"
        versionCode = versionName!!.split(".").map { it.toInt() }.let { it[0] * 1_000_000 + it[1] * 1_000 + it[2] }
        ndk { abiFilters += "arm64-v8a" }   // shortcut: 64-bit ARM phones only (keeps the APK small); add "armeabi-v7a" for very old phones
        buildConfigField("String", "UPDATE_REPO", "\"${findProperty("updateRepo") ?: "blwushx/posecam-android"}\"")
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        // filled from env vars in CI (see README); local release builds stay unsigned
        create("release") {
            System.getenv("KEYSTORE_FILE")?.let {
                storeFile = file(it)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    androidResources { noCompress += "task" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("com.google.mediapipe:tasks-vision:1.5.0")
    testImplementation("junit:junit:4.13.2")
}
