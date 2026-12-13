plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.retrocutout"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.retrocutout"
        minSdk = 28
        targetSdk = 34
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

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // 本地 stub，只参与编译，不会打进 APK；运行时由 LSPosed 提供真正的实现。
    // 这样构建完全不依赖 api.xposed.info 这个经常抽风的仓库。
    compileOnly(project(":xposed-stub"))
}
