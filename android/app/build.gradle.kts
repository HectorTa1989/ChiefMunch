import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing config is read from android/keystore.properties (gitignored).
// When the file is absent (fresh checkout, CI without secrets), assembleRelease
// still works but emits an unsigned APK. Generate one with:
//   keytool -genkey -v -keystore chiefmunch-release.jks -keyalg RSA -keysize 2048 \
//           -validity 10000 -alias chiefmunch
// then create keystore.properties with storeFile / storePassword / keyAlias / keyPassword.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) load(keystorePropsFile.inputStream())
}

// RevenueCat key from local.properties (gitignored)
val localPropsFile = rootProject.file("local.properties")
val localProps = Properties().apply {
    if (localPropsFile.exists()) load(localPropsFile.inputStream())
}

android {
    namespace = "com.hectorta.chiefmunch"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hectorta.chiefmunch"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Inject RevenueCat key so it isn't hard-coded in source
        val rcKey = localProps.getProperty("revenueCatGoogleKey") ?: ""
        buildConfigField("String", "REVENUECAT_GOOGLE_KEY", "\"$rcKey\"")
        resValue("string", "revenuecat_google_key", rcKey)

        // Public support address shown under About → Send feedback. Optional:
        // the row is hidden when blank, so nothing placeholder-looking ships.
        val supportEmail = localProps.getProperty("supportEmail") ?: ""
        buildConfigField("String", "SUPPORT_EMAIL", "\"$supportEmail\"")
    }

    signingConfigs {
        val storeFilePath = keystoreProps.getProperty("storeFile")
        if (keystoreProps.isNotEmpty() && storeFilePath != null && file(storeFilePath).exists()) {
            create("release") {
                storeFile = file(storeFilePath)
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // A RevenueCat Test Store key (test_...) makes the SDK crash on purpose
            // in a release build, Play internal testing included. Never ship one,
            // whatever local.properties holds. Mirrors iOS RevenueCatConfig.apiKey.
            val releaseKey = localProps.getProperty("revenueCatGoogleKey")
                ?.takeUnless { it.startsWith("test_") } ?: ""
            buildConfigField("String", "REVENUECAT_GOOGLE_KEY", "\"$releaseKey\"")
            resValue("string", "revenuecat_google_key", releaseKey)

            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Compose BOM
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)

    // Health Connect
    implementation(libs.androidx.health.connect)

    // Glance widgets
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Camera + ML Kit
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.mlkit.obj.detection)
    implementation("com.google.android.gms:play-services-location:21.2.0")

    // Networking + serialization
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Charts
    implementation(libs.vico.compose.m3)

    // In-app update
    implementation(libs.play.app.update)

    // RevenueCat
    // 10.x ships Play Billing Library 8. Google rejects new apps and updates built
    // against Billing Library 7 (which RevenueCat 8.x used) after Aug 31, 2026.
    implementation("com.revenuecat.purchases:purchases:10.21.1")
    implementation("com.revenuecat.purchases:purchases-ui:10.21.1")

    // Tests
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
