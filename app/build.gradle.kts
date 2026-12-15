import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val isPlayStoreBuild = (project.findProperty("playStoreBuild") as? String)?.toBoolean() ?: false
val forceProdCloud = (project.findProperty("useProdCloud") as? String)?.toBoolean() ?: false

android {
    namespace = "com.devwithzachary.mineserve"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.devwithzachary.mineserve"
        minSdk = 23
        targetSdk = 36
        versionCode = 21
        versionName = "2.0.1"
        buildConfigField("boolean", "IS_PLAY_STORE", isPlayStoreBuild.toString())
        buildConfigField("boolean", "FORCE_PROD_CLOUD", forceProdCloud.toString())

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        create("release") {
            val keyPropertiesFile = rootProject.file("key.properties")
            if (keyPropertiesFile.exists()) {
                val properties = Properties()
                properties.load(keyPropertiesFile.inputStream())
                val storePath = properties.getProperty("storeFile", "release.keystore")
                val keystoreFile = file(storePath)
                if (keystoreFile.exists()) {
                    storeFile = keystoreFile
                    storePassword = properties.getProperty("storePassword")
                    keyAlias = properties.getProperty("keyAlias")
                    keyPassword = properties.getProperty("keyPassword")
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("release")?.let { releaseConfig ->
                if (releaseConfig.storeFile != null && releaseConfig.storeFile!!.exists()) {
                    signingConfig = releaseConfig
                }
            }
            val proguardRuleFiles = mutableListOf<Any>(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (isPlayStoreBuild) {
                proguardRuleFiles.add("proguard-playstore.pro")
            }
            proguardFiles(*proguardRuleFiles.toTypedArray())
        }
    }

    sourceSets {
        getByName("main") {
            val variantSrcDir = if (isPlayStoreBuild) "src/playstore/java" else "src/foss/java"
            java.directories.add(variantSrcDir)
            kotlin.directories.add(variantSrcDir)
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
      jniLibs {
        useLegacyPackaging = true
      }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
  implementation(project(":core"))
  implementation(project(":designsystem"))
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.documentfile)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)

  // Serialization & Networking
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)
  if (isPlayStoreBuild) {
    // Kept inline so F-Droid prebuild strips proprietary billing coordinates from this file.
    implementation("com.android.billingclient:billing-ktx:9.2.1")
  }

  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Local tests
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
