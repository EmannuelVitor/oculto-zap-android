import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val oz = Properties().apply {
    val f = rootProject.file("oz.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "app.ocultozap"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.ocultozap"
        minSdk = 26
        targetSdk = 35
        // O número do build do GitHub vira o versionCode: cada APK novo é maior que o anterior (usado pelo canal de atualização)
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.17"
        buildConfigField("String", "SUPABASE_URL", "\"${oz.getProperty("SUPABASE_URL", "").trim()}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${oz.getProperty("SUPABASE_ANON_KEY", "").trim()}\"")
    }

    signingConfigs {
        create("oz") {
            val ks = System.getenv("OZ_KEYSTORE_FILE")
            if (ks != null) {
                storeFile = file(ks)
                storeType = "pkcs12"
                storePassword = System.getenv("OZ_KEYSTORE_PASS")
                keyAlias = "oz"
                keyPassword = System.getenv("OZ_KEYSTORE_PASS")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (System.getenv("OZ_KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("oz")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation(platform("io.github.jan-tennert.supabase:bom:3.0.3"))
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:realtime-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.ktor:ktor-client-okhttp:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("io.coil-kt:coil-compose:2.7.0")

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}

// Notificações: só ativa o plugin do Firebase se o google-services.json existir
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
