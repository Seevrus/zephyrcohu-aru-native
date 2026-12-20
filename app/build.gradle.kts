import groovy.json.JsonSlurper
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.ktlint)
  alias(libs.plugins.detekt)
  alias(libs.plugins.hilt)
}

android {
  namespace = "com.zephyr.boreal"
  compileSdk = 36

  val localProperties = Properties()
  val localPropertiesFile = rootProject.file("local.properties")
  if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
  }

  defaultConfig {
    applicationId = "com.zephyr.boreal"
    minSdk = 29
    targetSdk = 36
    versionCode = 65
    versionName = "0.51.0"

    testInstrumentationRunner = "com.zephyr.boreal.HiltTestRunner"

    val baseUrlDev =
      localProperties.getProperty("BASE_URL_DEV")
        ?: project.findProperty("BASE_URL_DEV") as? String
        ?: "MISSING_BASE_URL_DEV"
    val baseUrlProd =
      localProperties.getProperty("BASE_URL_PROD")
        ?: project.findProperty("BASE_URL_PROD") as? String
        ?: "MISSING_BASE_URL_PROD"

    buildConfigField("String", "BASE_URL", baseUrlDev)
  }

  // Release signing details live in the git-ignored credentials.json at the project root.
  // Without that file the release build is left unsigned, so other machines and CI still build.
  val keystoreCredentials =
    rootProject
      .file("credentials.json")
      .takeIf { it.exists() }
      ?.let { file ->
        @Suppress("UNCHECKED_CAST")
        val json = JsonSlurper().parse(file) as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        (json["android"] as Map<String, Any?>)["keystore"] as Map<String, String>
      }

  signingConfigs {
    if (keystoreCredentials != null) {
      create("release") {
        storeFile = rootProject.file(keystoreCredentials.getValue("keystorePath"))
        storePassword = keystoreCredentials.getValue("keystorePassword")
        keyAlias = keystoreCredentials.getValue("keyAlias")
        keyPassword = keystoreCredentials.getValue("keyPassword")
      }
    }
  }

  buildTypes {
    debug {
      manifestPlaceholders["cleartextTraffic"] = "true"
    }
    release {
      signingConfig = signingConfigs.findByName("release")
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      manifestPlaceholders["cleartextTraffic"] = "false"

      val baseUrlProd =
        localProperties.getProperty("BASE_URL_PROD")
          ?: project.findProperty("BASE_URL_PROD") as? String
          ?: "MISSING_BASE_URL_PROD"
      buildConfigField("String", "BASE_URL", baseUrlProd)
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  testOptions {
    unitTests.isReturnDefaultValues = true
    unitTests.all {
      it.useJUnitPlatform()
    }
  }

  // Exposes the room.schemaLocation output to MigrationTestHelper in androidTest.
  sourceSets {
    getByName("androidTest") {
      assets.srcDirs("$projectDir/schemas")
      // The receipt ordering list shared with the backend.
      resources.srcDirs("$projectDir/src/test/resources")
    }
  }
}

ksp {
  arg("room.generateKotlin", "true")
  // Only ReceiptDatabase has exportSchema = true; BorealDatabase stays silent as before.
  arg("room.schemaLocation", "$projectDir/schemas")
}

ktlint {
  android = true
  ignoreFailures = false
  reporters {
    reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.PLAIN)
    reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.CHECKSTYLE)
  }
}

detekt {
  buildUponDefaultConfig = true
  allRules = false
  config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.appcompat)
  implementation(libs.material)

  // Compose
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui.text.google.fonts)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.hilt.navigation.compose)

  // CameraX & ML Kit
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.camera.mlkit.vision)
  implementation(libs.mlkit.barcode.scanning)

  // Play Core
  implementation(libs.play.app.update.ktx)

  // DataStore
  implementation(libs.androidx.datastore.preferences)

  // Room
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // Hilt
  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)
  androidTestImplementation(libs.hilt.android.testing)
  kspAndroidTest(libs.hilt.compiler)

  // Retrofit & Networking
  implementation(libs.retrofit)
  implementation(libs.retrofit.converter.kotlinx)
  implementation(libs.okhttp)
  implementation(libs.okhttp.logging)
  implementation(libs.kotlinx.serialization)

  testImplementation(libs.junit)
  testImplementation(libs.mockwebserver)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.mockito.kotlin)
  testRuntimeOnly(libs.junit.launcher)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.room.testing)
  androidTestImplementation(libs.mockito.kotlin)
  androidTestImplementation(libs.mockito.android)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Print SDK
  implementation(files("libs/datecs/datecs-sdk-lite-4.3.35.jar"))

  detektPlugins(libs.detekt.compose)
}
