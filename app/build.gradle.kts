plugins {
    id("com.android.application")
}

// Pass with -PdiscordAppId=<id> or put discordAppId=<id> in ~/.gradle/gradle.properties.
val discordAppId = (findProperty("discordAppId") as String?) ?: "0"

android {
    namespace = "dev.musicoletpresence"
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }
    buildToolsVersion = "37.0.0"
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "dev.musicoletpresence"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("long", "DISCORD_APP_ID", "${discordAppId}L")
        buildConfigField("String", "PLAYER_PACKAGE", "\"in.krosbits.musicolet\"")
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildFeatures {
        buildConfig = true
        prefab = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.4.5"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    // From the Discord Social SDK download (developer portal).
    implementation(files("libs/discord_partner_sdk.aar"))
}
