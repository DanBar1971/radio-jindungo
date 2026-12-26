plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "pt.jindungo.radio"
    compileSdk = 35
    defaultConfig {
        applicationId = "pt.jindungo.radio"
        minSdk = 23
        targetSdk = 35
        versionCode = 17
        versionName = "0.3.13"
    }
    val signingPath = System.getenv("RJ_KEYSTORE_PATH")
    val signingPassword = System.getenv("RJ_KEYSTORE_PASSWORD")
    signingConfigs {
        if (!signingPath.isNullOrBlank() && !signingPassword.isNullOrBlank()) {
            create("production") {
                storeFile = file(signingPath)
                storeType = "PKCS12"
                storePassword = signingPassword
                keyAlias = "radio-jindungo"
                keyPassword = signingPassword
            }
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-dev" }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("production")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
}
