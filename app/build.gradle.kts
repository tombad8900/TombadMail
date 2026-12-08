import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.tombad.tempmail"
    compileSdk = 35

    // Pinned signing key (2026-12-08): the auto-generated debug keystore was
    // lost on VM replacement, which changed the APK signature and forced an
    // uninstall. On the author's machine the key lives OUTSIDE the repo
    // (~/gradle-home) and signs BOTH debug and release, so the signature
    // never changes silently. On any other machine (or CI) the file is
    // absent and the build falls back to the default debug keystore.
    val signingPropsFile = file("/home/hatch/gradle-home/tempmail-signing.properties")
    val hasPinnedSigning = signingPropsFile.exists()
    signingConfigs {
        if (hasPinnedSigning) {
            create("tempmail") {
                val props = Properties()
                signingPropsFile.inputStream().use { props.load(it) }
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.tombad.tempmail"
        minSdk = 24
        targetSdk = 35
        versionCode = 5
        versionName = "1.4"
    }

    buildTypes {
        debug {
            if (hasPinnedSigning) signingConfig = signingConfigs.getByName("tempmail")
        }
        release {
            isMinifyEnabled = false
            if (hasPinnedSigning) signingConfig = signingConfigs.getByName("tempmail")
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
    val composeBom = platform("androidx.compose:compose-bom:2024.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-sse:4.12.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha07")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
