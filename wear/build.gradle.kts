plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

android {
  compileSdk = 35
  namespace = "tech.schiwy.alarm.wear"

  defaultConfig {
    applicationId = "tech.schiwy.alarm"
    minSdk = 25
    targetSdk = 35
    versionCode = 31620
    versionName = "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildTypes {
    getByName("debug") {
      applicationIdSuffix = ".debug"
    }
    getByName("release") {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.txt")
    }
  }

  buildFeatures {
    compose = true
  }

  composeOptions {
    kotlinCompilerExtensionVersion = "1.5.8"
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
  }
}

dependencies {
  val wearComposeVersion = "1.3.0"
  implementation("androidx.wear.compose:compose-material:$wearComposeVersion")
  implementation("androidx.wear.compose:compose-foundation:$wearComposeVersion")
  implementation("androidx.wear.compose:compose-navigation:$wearComposeVersion")
  implementation("androidx.wear:wear:1.3.0")
  implementation("com.google.android.gms:play-services-wearable:18.2.0")

  implementation("androidx.activity:activity-compose:1.8.2")
  implementation("androidx.compose.ui:ui:1.6.2")
  implementation("androidx.compose.ui:ui-tooling-preview:1.6.2")
  implementation("androidx.compose.material:material-icons-core:1.6.2")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")

  debugImplementation("androidx.compose.ui:ui-tooling:1.6.2")
}
