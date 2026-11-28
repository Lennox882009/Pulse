plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val releaseSigningValues = mapOf(
    "PULSE_KEYSTORE_PATH" to providers.environmentVariable("PULSE_KEYSTORE_PATH").orNull,
    "PULSE_KEYSTORE_PASSWORD" to providers.environmentVariable("PULSE_KEYSTORE_PASSWORD").orNull,
    "PULSE_KEY_ALIAS" to providers.environmentVariable("PULSE_KEY_ALIAS").orNull,
    "PULSE_KEY_PASSWORD" to providers.environmentVariable("PULSE_KEY_PASSWORD").orNull,
)

android {
    namespace = "app.pulse"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.pulse"
        minSdk = 34
        targetSdk = 35
        versionCode = providers.environmentVariable("PULSE_VERSION_CODE").orNull?.toIntOrNull() ?: 1
        versionName = providers.environmentVariable("PULSE_VERSION_NAME").orNull ?: "1.0"
    }

    signingConfigs {
        create("release") {
            releaseSigningValues["PULSE_KEYSTORE_PATH"]?.let { storeFile = file(it) }
            storePassword = releaseSigningValues["PULSE_KEYSTORE_PASSWORD"].orEmpty()
            keyAlias = releaseSigningValues["PULSE_KEY_ALIAS"].orEmpty()
            keyPassword = releaseSigningValues["PULSE_KEY_PASSWORD"].orEmpty()
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.health.connect:connect-client:1.1.0-rc01")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    testImplementation("junit:junit:4.13.2")
}

val validateReleaseSigning = tasks.register("validateReleaseSigning") {
    doLast {
        val missing = releaseSigningValues.filterValues { it.isNullOrBlank() }.keys
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Release signing is not configured. Missing environment variables: ${missing.joinToString()}",
            )
        }
        val keystorePath = releaseSigningValues.getValue("PULSE_KEYSTORE_PATH")!!
        if (!file(keystorePath).isFile) {
            throw GradleException("Release keystore does not exist at PULSE_KEYSTORE_PATH.")
        }
    }
}

tasks.configureEach {
    if (name.startsWith("assembleRelease") || name.startsWith("bundleRelease")) {
        dependsOn(validateReleaseSigning)
    }
}
