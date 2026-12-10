plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.transmitther"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.transmitther"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    bundle { language { enableSplit = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.android.material:material:1.12.0")
}
