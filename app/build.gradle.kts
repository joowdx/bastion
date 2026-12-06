plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Samsung Knox SDK is a licensed download (research R9). When app/libs/knoxsdk.jar is present,
// the Knox implementation in src/knox is compiled in; otherwise NoKnoxPolicy is used.
val knoxJar = file("libs/knoxsdk.jar")
val hasKnoxSdk = knoxJar.exists()

android {
    namespace = "com.bastion.kiosk"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.bastion.kiosk"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("boolean", "KNOX_SDK", hasKnoxSdk.toString())
    }

    buildTypes {
        release {
            // 003 research R2/R3: R8 strips the unused parts of BouncyCastle (pulled in by
            // libadb for pairing) so the install grows by less than 6 MB (SC-006).
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            val knoxDir = if (hasKnoxSdk) "src/knox/java" else "src/noknox/java"
            java.directories.add(knoxDir)
            kotlin.directories.add(knoxDir)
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    // 003 self-provisioning: adb client (pulls BouncyCastle + SPAKE2) and the TLS provider for pairing.
    implementation(libs.libadb.android)
    implementation(libs.conscrypt.android)
    implementation(libs.bcprov)

    if (hasKnoxSdk) compileOnly(files(knoxJar))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
