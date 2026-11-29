plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "cl.mitag"
    compileSdk = 34

    defaultConfig {
        applicationId = "cl.mitag"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "2.0.0"
    }

    // Clave fija: permite instalar cada versión nueva encima de la anterior sin perder datos.
    signingConfigs {
        create("fija") {
            storeFile = file("tagtracker.keystore")
            storePassword = "tagtracker"
            keyAlias = "tagtracker"
            keyPassword = "tagtracker"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("fija") }
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("fija") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
