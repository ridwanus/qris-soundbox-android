plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "com.qrissoundbox.app"
 compileSdk = 35
 defaultConfig { applicationId = "com.qrissoundbox.app"; minSdk = 24; targetSdk = 34; versionCode = 10; versionName = "0.6.0-beta" }
 val dibayarKeystorePath = System.getenv("DIBAYAR_KEYSTORE_FILE")
 if (!dibayarKeystorePath.isNullOrBlank()) {
  signingConfigs.create("dibayarBeta") {
   storeFile = file(dibayarKeystorePath)
   storePassword = System.getenv("DIBAYAR_KEYSTORE_PASSWORD")
   keyAlias = System.getenv("DIBAYAR_KEY_ALIAS")
   keyPassword = System.getenv("DIBAYAR_KEY_PASSWORD")
  }
 }
 buildTypes {
  debug {
   applicationIdSuffix = ".debug"
   if (!dibayarKeystorePath.isNullOrBlank()) signingConfig = signingConfigs.getByName("dibayarBeta")
  }
  release { isMinifyEnabled = false }
 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies {
 implementation("androidx.core:core-ktx:1.15.0")
 implementation("androidx.appcompat:appcompat:1.7.0")
 implementation("com.google.android.material:material:1.12.0")
 implementation("com.google.zxing:core:3.5.3")
 implementation("com.journeyapps:zxing-android-embedded:4.3.0")
}