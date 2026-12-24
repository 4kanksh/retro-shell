plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.minimal"
    compileSdk = 35

    defaultConfig {
        // Can't change after release: a phone would see another ID as another app.
        applicationId = "app.retroshell"
        minSdk = 29
        targetSdk = 35
        versionCode = 8
        versionName = "1.6.1"
        buildConfigField("boolean", "HAS_CONTROLS", "false")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        // Retro Shell. Signed with this computer's own key, so that it can be installed from a file.
        getByName("release") {
            signingConfig = signingConfigs.getByName("debug")
        }
        // Retro Shell Plus, with the features that need the accessibility permission: blocking, double-tap to lock and session
        // lengths. The others leave them out, because banking apps object to that permission. src/plus adds the service.
        create("plus") {
            initWith(getByName("release"))
            versionNameSuffix = "-plus"
            buildConfigField("boolean", "HAS_CONTROLS", "true")
        }
        // For sending to other people as a file. Play Protect blocks files that declare an accessibility service, so this
        // build has none: no blocking, double-tap lock or session lengths. src/share/AndroidManifest.xml removes it.
        create("share") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            versionNameSuffix = "-share"
            buildConfigField("boolean", "HAS_CONTROLS", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

androidComponents {
    // Test builds are an app of their own, next to a released one.
    onVariants { variant ->
        if (variant.buildType != "release" && variant.buildType != "plus") variant.applicationId.set("app.minimal.dev")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
