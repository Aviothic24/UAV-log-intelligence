plugins {
  id("com.android.application"); id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose"); id("com.chaquo.python")
}
android {
  namespace="com.yottec.uavlog"; compileSdk=35
  defaultConfig { applicationId="com.yottec.uavlog"; minSdk=24; targetSdk=35; versionCode=5; versionName="0.7.1"
    ndk { abiFilters += listOf("arm64-v8a","x86_64") } }
  buildFeatures { compose=true }
  compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget="17" }
}
chaquopy {
  defaultConfig { version="3.10" }
  sourceSets { getByName("main") { srcDir("../../engine") } }
}
dependencies {
  implementation(platform("androidx.compose:compose-bom:2025.01.00"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.activity:activity-compose:1.9.3")
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
  implementation("androidx.core:core-splashscreen:1.0.1")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
