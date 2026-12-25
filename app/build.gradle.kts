plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "de.privat.kartenfach"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.privat.kartenfach"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "0.13.0"
    }

    // Fester Signaturschlüssel – damit sich jede neue Version über die alte installieren lässt
    // (auch die Versionen, die GitHub automatisch baut).
    // Der Schlüssel liegt NICHT im Repo: GitHub bekommt ihn aus den Secrets BB_KEYSTORE_BASE64 und
    // BB_STORE_PASSWORD, lokal legt man ihn nach signing/bonusbuddy.jks und das Passwort in
    // ~/.gradle/gradle.properties (bbStorePassword=…). Fehlt er, wird wie früher mit dem Debug-Schlüssel signiert.
    val keystore = rootProject.file("signing/bonusbuddy.jks")
    val storePw = System.getenv("BB_STORE_PASSWORD") ?: (project.findProperty("bbStorePassword") as String?)
    val hasKey = keystore.exists() && !storePw.isNullOrBlank()
    signingConfigs {
        if (hasKey) {
            create("bonusbuddy") {
                storeFile = keystore
                storePassword = storePw
                keyAlias = "bonusbuddy"
                keyPassword = storePw
            }
        }
    }

    // Zwei Ausgaben, die sich NICHT überschneiden und nebeneinander installiert werden können:
    //  • normal → „BonusBuddy“       (Paket de.privat.kartenfach)
    //  • probe  → „BonusBuddy Test“  (Paket de.privat.kartenfach.test, oranges Symbol, eigene Daten)
    // In Android Studio unter „Build Variants“ wählen: normalDebug / probeDebug (bzw. …Release).
    flavorDimensions += "kanal"
    productFlavors {
        create("normal") {
            dimension = "kanal"
        }
        create("probe") {
            dimension = "kanal"
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            // GitHub zählt die Testversion bei jedem Build hoch (BB_TEST_CODE), damit sie sich selbst aktualisiert
            System.getenv("BB_TEST_CODE")?.toIntOrNull()?.let { versionCode = it }
            System.getenv("BB_TEST_NAME")?.let { versionNameSuffix = "-test.$it" }
        }
    }

    buildTypes {
        debug {
            if (hasKey) signingConfig = signingConfigs.getByName("bonusbuddy")
        }
        release {
            isMinifyEnabled = false
            // Nur Handy-Prozessoren – spart rund ein Drittel (x86 braucht nur der Emulator, dort läuft die Debug-Version)
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            signingConfig = if (hasKey) signingConfigs.getByName("bonusbuddy") else signingConfigs.getByName("debug")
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
        buildConfig = true
    }
}

dependencies {
    // Compose
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // AndroidX
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Lokale Datenbank
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Kamera
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")

    // Barcode-Erkennung (Modell ist in der App enthalten, funktioniert offline)
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Genaue Ortung (Google Play-Dienste; ohne sie nutzt die App die Android-eigene Ortung)
    implementation("com.google.android.gms:play-services-location:21.3.0")

    testImplementation("junit:junit:4.13.2")

    // Farben aus Logos auslesen
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Barcode-Erzeugung
    implementation("com.google.zxing:core:3.5.3")
}
