plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.fkstubs.statusbarbattery"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.fkstubs.statusbarbattery"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
}
