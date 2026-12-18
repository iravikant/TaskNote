plugins {
    alias(libs.plugins.android); alias(libs.plugins.kotlin)
    alias(libs.plugins.compose); alias(libs.plugins.ksp)
}
android {
    namespace = "com.tasknote"
    compileSdk = 36
    defaultConfig { applicationId = "com.tasknote"; minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "1.2" }
    signingConfigs {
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
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform(libs.bom)); implementation(libs.material3)
    implementation(libs.activity); implementation(libs.room); ksp(libs.roomc)
    implementation(libs.work)
    implementation(libs.splash); implementation(libs.navigation); implementation(libs.lifecycleVm); implementation(libs.lifecycleRt)
    testImplementation(libs.junit)
}
