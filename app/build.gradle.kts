plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Samsung Knox SDK is a licensed download (research R9). When app/libs/knoxsdk.jar is present,
// the Knox implementation in src/knox is compiled in; otherwise NoKnoxPolicy is used.
val knoxJar = file("libs/knoxsdk.jar")
val hasKnoxSdk = knoxJar.exists()

// 004 research R1: the release tag is the only version source. CI passes -PbastionVersion=X.Y.Z;
// every other build is a development build.
val versionRule = Regex("""^(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$""")
val bastionVersion: String? = providers.gradleProperty("bastionVersion").orNull?.removePrefix("v")
val officialVersion = bastionVersion?.let { v ->
    val m = versionRule.matchEntire(v)
        ?: throw GradleException("bastionVersion '$v' is not MAJOR.MINOR.PATCH (MAJOR 0-999, MINOR and PATCH 0-99)")
    val (major, minor, patch) = m.destructured
    v to major.toInt() * 10000 + minor.toInt() * 100 + patch.toInt()
}
val updateRepo = providers.gradleProperty("bastionUpdateRepo").orNull ?: "joowdx/bastion"

// 004 research R3: release signing comes from the environment (CI secrets); never from the repo.
val signingEnv = listOf("BASTION_KEYSTORE_FILE", "BASTION_KEYSTORE_PASSWORD", "BASTION_KEY_ALIAS", "BASTION_KEY_PASSWORD")
    .associateWith { providers.environmentVariable(it).orNull?.takeIf(String::isNotBlank) }
val canSignRelease = signingEnv.values.all { it != null }

android {
    namespace = "com.bastion.kiosk"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.bastion.kiosk"
        minSdk = 28
        targetSdk = 36
        versionCode = officialVersion?.second ?: 1
        versionName = officialVersion?.first ?: "dev"
        buildConfigField("boolean", "KNOX_SDK", hasKnoxSdk.toString())
        buildConfigField("boolean", "OFFICIAL_RELEASE", (officialVersion != null).toString())
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    signingConfigs {
        if (canSignRelease) {
            create("release") {
                storeFile = file(signingEnv.getValue("BASTION_KEYSTORE_FILE")!!)
                storePassword = signingEnv.getValue("BASTION_KEYSTORE_PASSWORD")
                keyAlias = signingEnv.getValue("BASTION_KEY_ALIAS")
                keyPassword = signingEnv.getValue("BASTION_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (canSignRelease) signingConfig = signingConfigs.getByName("release")
            // 003 research R2/R3: R8 strips the unused parts of BouncyCastle (pulled in by
            // libadb for pairing) so the install grows by less than 6 MB (SC-006).
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // One APK goes to every device, so each ABI adds to every download (003 research R2).
            // 32-bit x86 is left out; debug builds keep all ABIs for emulators.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
    }

    packaging {
        // Tables for BouncyCastle's Picnic signatures. R8 removes the only code that reads them.
        resources { excludes += "org/bouncycastle/pqc/**" }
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
    // android.jar's org.json is a stub in JVM unit tests; this is the real one (004 ReleaseFeedTest).
    testImplementation(libs.json)
}
