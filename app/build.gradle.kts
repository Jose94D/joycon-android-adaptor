plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "cl.jose94d.joyconlateral"
    compileSdk = 37

    defaultConfig {
        applicationId = "cl.jose94d.joyconlateral"
        minSdk = 30 // Android 11: primera versión con depuración inalámbrica
        targetSdk = 36 // Con 37 haría falta pedir además el permiso de red local
        versionCode = 3
        versionName = "0.3.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") } // x86_64: emulador
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // shortcut: firma con la clave de depuración de este PC, crear una clave propia antes de publicar en una tienda.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging { resources.excludes += "org/bouncycastle/pqc/**" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.libadb)
    implementation(libs.sun.security)
    implementation(libs.conscrypt)

    testImplementation(libs.junit)
}
