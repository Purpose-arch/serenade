plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.purpose.serenade"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.purpose.serenade"
        minSdk = 24
        targetSdk = 36
        versionCode = 81
        versionName = "0.2.0-beta.9"

        ndk {
            abiFilters += "arm64-v8a"
        }

        buildConfigField(
            "String",
            "GITHUB_REPO_SLUG",
            "\"${System.getenv("SERENADE_REPO_SLUG")?.ifBlank { null } ?: "Purpose-arch/serenade"}\"",
        )
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (!System.getenv("KEYSTORE_PATH").isNullOrBlank()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core-design"))
    implementation(project(":core-data"))
    implementation(project(":core-adblock"))
    implementation(project(":core-engine"))
    implementation(project(":feature-media"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.biometric.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.animation)
}

val skipAdblockVerify = providers.gradleProperty("skipAdblockVerify")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)

val verifyBundledAdblock = tasks.register("verifyBundledAdblock") {
    val engineFile = rootProject.file("core-adblock/src/main/assets/adblock/engine.dat")
    val soFile = rootProject.file("core-adblock/src/main/jniLibs/arm64-v8a/libadblock_jni.so")
    inputs.file(engineFile).optional()
    inputs.file(soFile).optional()
    doLast {
        if (!soFile.isFile || soFile.length() == 0L) {
            throw GradleException(
                "Missing native adblock library: ${soFile.path}. Build it with cargo ndk --lib first.",
            )
        }
        if (!engineFile.isFile || engineFile.length() < 512L * 1024L) {
            throw GradleException(
                "Missing or undersized bundled adblock snapshot: ${engineFile.path} " +
                    "(${if (engineFile.isFile) engineFile.length() else 0} bytes). " +
                    "Run `python3 scripts/bundle_adblock_filters.py` first.",
            )
        }
    }
}

tasks.configureEach {
    if (name == "packageRelease" || name == "assembleRelease") {
        dependsOn(verifyBundledAdblock)
    } else if ((name == "packageDebug" || name == "assembleDebug") && !skipAdblockVerify) {
        dependsOn(verifyBundledAdblock)
    }
}
