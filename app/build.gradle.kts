plugins {
  id("com.android.application")
  jacoco
  kotlin("plugin.serialization")
}

jacoco { toolVersion = "0.8.8" }

// ./gradlew test connectedDevelopDebugAndroidTest jacocoTestReport
// task must be created, examples in Kotlin which call tasks.jacocoTestReport do not work
tasks.register("jacocoTestReport", JacocoReport::class.java) {
  group = "Reporting"
  description = "Generate Jacoco coverage reports."

  reports {
    xml.required.set(true)
    html.required.set(true)
  }

  val fileFilter =
      listOf(
          "**/R.class",
          "**/R$*.class",
          "**/BuildConfig.*",
          "**/Manifest*.*",
          "**/*Test*.*",
          "android/**/*.*",
          "**/*" + '$' + '$' + "serializer.class",
      )

  val developDebug = "developDebug"

  sourceDirectories.setFrom(
      files(
          listOf(
              "$projectDir/src/main/java",
              "$projectDir/src/main/kotlin",
          ),
      ),
  )

  classDirectories.setFrom(
      files(
          listOf(
              fileTree(layout.buildDirectory.dir("intermediates/javac/$developDebug")) {
                exclude(fileFilter)
              },
              fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/$developDebug")) {
                exclude(fileFilter)
              },
          ),
      ),
  )

  // execution data from both unit and instrumentation tests
  executionData.setFrom(
      fileTree(layout.buildDirectory) {
        include(
            // unit tests
            "jacoco/testDevelopDebugUnitTest.exec",
            // instrumentation tests
            "outputs/code_coverage/${developDebug}AndroidTest/connected/**/*.ec",
        )
      },
  )

  // dependsOn("test${"developDebug".capitalize()}UnitTest")
  // dependsOn("connected${"developDebug".capitalize()}AndroidTest")
}

tasks.withType(Test::class.java) {
  (this.extensions.getByName("jacoco") as JacocoTaskExtension).apply {
    isIncludeNoLocationClasses = true
    excludes = listOf("jdk.internal.*")
  }

  systemProperty("org.slf4j.simpleLogger.logFile", "System.out")
  systemProperty("org.slf4j.simpleLogger.defaultLogLevel", "trace")
}

val acraEmail =
    project.rootProject
        .file("local.properties")
        .let { if (it.exists()) it.readLines() else emptyList() }
        .firstOrNull { it.startsWith("acra.email") }
        ?.substringAfter("=")
        ?: System.getenv()["ACRA_EMAIL"] ?: ""

android {
  compileSdk = 37
  defaultConfig {
    versionCode = 31630
    versionName = "4.3.3"
    applicationId = "tech.schiwy.alarm"
    minSdk = 23
    targetSdk = 37
    testApplicationId = "tech.schiwy.alarm.test"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }
  namespace = "tech.schiwy.alarm"
  testNamespace = "tech.schiwy.alarm.debug"

  buildFeatures { buildConfig = true }

  signingConfigs {
    create("release") {
      storeFile = file("upload-keystore.jks")
      storePassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
      keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
      keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
    }
  }
  buildTypes {
    getByName("debug") {
      enableUnitTestCoverage = true
      enableAndroidTestCoverage = true
      applicationIdSuffix = ".debug"
      buildConfigField("String", "ACRA_EMAIL", "\"$acraEmail\"")
    }
    getByName("release") {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.txt")
      buildConfigField("String", "ACRA_EMAIL", "\"$acraEmail\"")
      getByName("release") { signingConfig = signingConfigs.getByName("release") }
    }
  }

  flavorDimensions.add("default")

  productFlavors {
    create("develop") { applicationId = "tech.schiwy.alarm" }
    create("premium") { applicationId = "tech.schiwy.alarm.premium" }
  }

  installation {
    timeOutInMs = 20 * 60 * 1000 // 20 minutes
    installOptions.addAll(listOf("-d", "-t"))
  }

  useLibrary("android.test.runner")
  useLibrary("android.test.base")
  useLibrary("android.test.mock")

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    freeCompilerArgs.addAll("-opt-in=kotlin.RequiresOptIn", "-opt-in=kotlin.Experimental")
  }
}

dependencies {
  val coroutinesVersion = "1.11.0"
  val serializationVersion = "1.9.0"
  implementation("ch.acra:acra-mail:5.13.1")
  implementation("com.melnykov:floatingactionbutton:1.3.0")
  implementation("io.reactivex.rxjava2:rxjava:2.2.21")
  implementation("io.reactivex.rxjava2:rxandroid:2.1.1")
  implementation("io.insert-koin:koin-android:3.5.6")
  implementation("androidx.core:core-ktx:1.20.0")
  implementation("androidx.fragment:fragment-ktx:1.9.2")
  implementation("androidx.activity:activity-ktx:1.13.1")
  implementation("androidx.media:media:1.8.0")
  // TODO remove this when we don't use it anymore
  implementation("androidx.preference:preference:1.2.1")
  implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.1")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")

  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:$coroutinesVersion")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:$coroutinesVersion")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-rx2:$coroutinesVersion")
  implementation("com.google.android.material:material:1.14.0")
  implementation("com.google.android.gms:play-services-wearable:20.0.1")
  implementation("org.slf4j:slf4j-api:2.0.20")
  implementation("com.github.tony19:logback-android:3.0.0")
  implementation("androidx.multidex:multidex:2.0.1")
  implementation("androidx.datastore:datastore:1.0.0")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:$serializationVersion")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$serializationVersion")

  testImplementation("net.wuerl.kotlin:assertj-core-kotlin:0.2.1")
  testImplementation("junit:junit:4.13.2")
  testImplementation("io.mockk:mockk:1.14.13")
  testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion")
  testImplementation("org.slf4j:slf4j-simple:2.0.20")

  val androidxTest = "1.7.0"
  androidTestImplementation("com.squareup.assertj:assertj-android:1.2.0")
  androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
  androidTestImplementation("androidx.test:runner:$androidxTest")
  androidTestImplementation("androidx.test:rules:$androidxTest")
  androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

