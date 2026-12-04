import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// 릴리스 서명 정보는 Git에 넣지 않는 local.properties에서 읽음 (없으면 서명 없이 빌드)
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val hasReleaseKey = localProps.getProperty("KEYSTORE_FILE") != null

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

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(localProps.getProperty("KEYSTORE_FILE"))
                storePassword = localProps.getProperty("KEYSTORE_PASSWORD")
                keyAlias = localProps.getProperty("KEY_ALIAS")
                keyPassword = localProps.getProperty("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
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
