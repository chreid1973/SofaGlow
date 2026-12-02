plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "ca.threeholepunchmedia.sofaglow"
    compileSdk = 35
    defaultConfig {
        applicationId = "ca.threeholepunchmedia.sofaglow"
        minSdk = 23
        targetSdk = 34
        versionCode = 12
        versionName = "0.7.1"
    }
    val signingPath = System.getenv("SOFAGLOW_KEYSTORE")
    if (!signingPath.isNullOrBlank()) {
        signingConfigs.create("persistent") {
            storeFile = file(signingPath)
            storePassword = System.getenv("SOFAGLOW_STORE_PASSWORD")
            keyAlias = System.getenv("SOFAGLOW_KEY_ALIAS")
            keyPassword = System.getenv("SOFAGLOW_KEY_PASSWORD")
        }
        buildTypes.getByName("debug").signingConfig = signingConfigs.getByName("persistent")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies { implementation("com.google.zxing:core:3.5.3") }
