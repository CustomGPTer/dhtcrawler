// SPDX-License-Identifier: GPL-3.0-only
// DHT Crawler – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
import java.util.Properties
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "uk.jj.dhtcrawler"
    compileSdk = 35
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "uk.jj.dhtcrawler"; minSdk = 29; targetSdk = 35; versionCode = 11; versionName = "1.0.10" }
    signingConfigs { create("release") { val ks = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }; if (ks.getProperty("storeFile") != null) { storeFile = rootProject.file(ks.getProperty("storeFile")); storePassword = ks.getProperty("storePassword"); keyAlias = ks.getProperty("keyAlias"); keyPassword = ks.getProperty("keyPassword") } } }
    buildTypes { release { signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }; isMinifyEnabled = false } }
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
