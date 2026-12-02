plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "hr.divanguz.burin"
    compileSdk = 36

    defaultConfig {
        applicationId = "hr.divanguz.burin"
        minSdk = 31
        targetSdk = 36
        // Every commit is a new version, so the in-app updater can tell a newer GitHub release apart.
        val commits = providers.exec { commandLine("git", "rev-list", "--count", "HEAD"); isIgnoreExitValue = true }
            .standardOutput.asText.map { it.trim().toIntOrNull() ?: 1 }.getOrElse(1)
        versionCode = 100 + commits
        versionName = "1.$commits"

        // MapLibre ships native code; arm64 only keeps the APK small.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // The signing key lives outside the project: BURIN_KEYSTORE (or HomePanel's key) and its passwords in
    // ~/.gradle/gradle.properties. Without them the default debug key is used.
    fun prop(name: String) = providers.gradleProperty("BURIN_$name").orElse(providers.gradleProperty("HOMEPANEL_$name"))
    val keystore = prop("KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) {
            create("burin") {
                storeFile = file(keystore)
                storePassword = prop("KEYSTORE_PASSWORD").get()
                keyAlias = prop("KEY_ALIAS").get()
                keyPassword = prop("KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        debug {
            if (keystore != null) signingConfig = signingConfigs.getByName("burin")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            if (keystore != null) signingConfig = signingConfigs.getByName("burin")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("org.maplibre.gl:android-sdk:13.7.1")

    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
}
