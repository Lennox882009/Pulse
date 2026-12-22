plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

ksp {
    // Room scrive lo schema del database qui: un test lo confronta con le migrazioni scritte a mano.
    // Nelle build release l'esportazione resta spenta: leggere lo schema già scritto dalla build debug
    // faceva fallire KSP (AbstractMethodError di kotlinx.serialization) e nessuna release usciva più.
    val releaseBuild = gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }
    if (!releaseBuild) arg("room.schemaLocation", "$projectDir/schemas")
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
