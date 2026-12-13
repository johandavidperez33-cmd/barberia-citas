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

    // Firma fija: cada versión nueva se instala encima de la anterior
    val archivoFirma = System.getenv("FIRMA_ARCHIVO")
    signingConfigs {
        if (archivoFirma != null) {
            create("fija") {
                storeFile = file(archivoFirma)
                storePassword = System.getenv("FIRMA_CLAVE")
                keyAlias = "barberia"
                keyPassword = System.getenv("FIRMA_CLAVE")
                storeType = "jks"
            }
        }
    }

    buildFeatures { buildConfig = true }

    buildTypes {
        debug { if (archivoFirma != null) signingConfig = signingConfigs.getByName("fija") }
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
