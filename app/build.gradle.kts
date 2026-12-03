import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Número de versión: en GitHub Actions usa el número de ejecución, así cada APK nueva se instala encima de la anterior.
val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// Client ID de Microsoft Entra ID: variable de entorno (GitHub) o gradle.properties.
val msalClientId: String = (System.getenv("FOTOPN_MSAL_CLIENT_ID")?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("fotopn.msalClientId").orNull
    ?: "PENDIENTE").trim()

// Hash de la llave de firma (signing/fotopn-release.jks). Debe coincidir con el registrado en Entra ID.
val signatureHash = "yzTlyJ2H9CMO4bDzHdGvEnDsBs8="

// La llave está cifrada con su contraseña; la contraseña llega por secreto de GitHub o por signing/keystore.properties (local).
val keystoreFile = rootProject.file("signing/fotopn-release.jks")
val keystorePassword: String? = System.getenv("FOTOPN_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("signing/keystore.properties").takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }.getProperty("password")
    }
val canSign = keystorePassword != null && keystoreFile.exists()

android {
    namespace = "com.fotopn.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fotopn.app"
        minSdk = 26
        targetSdk = 35
        versionCode = runNumber
        versionName = "1.0.$runNumber"
        buildConfigField("String", "MSAL_CLIENT_ID", "\"$msalClientId\"")
        buildConfigField("String", "SIGNATURE_HASH", "\"$signatureHash\"")
        manifestPlaceholders["msalHash"] = signatureHash
    }

    signingConfigs {
        create("fotopn") {
            if (canSign) {
                storeFile = keystoreFile
                storePassword = keystorePassword
                keyAlias = "fotopn"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (canSign) signingConfig = signingConfigs.getByName("fotopn")
        }
        debug {
            // Misma llave también en debug: el login de Microsoft valida la firma de la app.
            if (canSign) signingConfig = signingConfigs.getByName("fotopn")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        // La revisión de lint no debe frenar la compilación en GitHub Actions.
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/*.md",
                "/META-INF/{AL2.0,LGPL2.1}",
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    val camerax = "1.4.2"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.microsoft.identity.client:msal:8.7.1")
}
