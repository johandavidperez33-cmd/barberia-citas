plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Número de versión: lo pone GitHub en cada fabricación
val numeroVersion = (System.getenv("NUMERO_VERSION") ?: "1").toInt()

android {
    namespace = "com.barberia.citas"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.barberia.citas"
        minSdk = 26
        targetSdk = 34
        versionCode = numeroVersion
        versionName = "1.$numeroVersion"
    }

    // Firma fija (guardada en firma/barberia.jks): cada versión nueva se instala encima de la anterior
    signingConfigs {
        create("fija") {
            storeFile = rootProject.file("firma/barberia.jks")
            storePassword = "barberia123"
            keyAlias = "barberia"
            keyPassword = "barberia123"
            storeType = "jks"
        }
    }

    buildFeatures { buildConfig = true }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("fija") }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
}
