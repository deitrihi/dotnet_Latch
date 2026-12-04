plugins {
    alias(libs.plugins.android.application)
}

base {
    archivesName.set("latch-agent")
}

android {
    namespace = "dev.deitrihi.latch"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.deitrihi.latch"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.signalr)
    implementation(libs.gson)
    testImplementation(libs.junit)
}
