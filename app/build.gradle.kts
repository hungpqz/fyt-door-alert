plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.fytcan.dooralert"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fytcan.dooralert"
        minSdk = 29          // Android 10 (FYT UIS7862). Kiểm: adb shell getprop ro.build.version.sdk
        targetSdk = 34
        // CI truyền -PciBuild=<số lần chạy> để versionCode luôn tăng (cần cho tự cập nhật).
        val ciBuild = (project.findProperty("ciBuild") as String?)?.toIntOrNull()
        versionCode = if (ciBuild != null) 1000 + ciBuild else 19
        versionName = "0.16.1" + (ciBuild?.let { "-b$it" } ?: "")
        // Nơi app tìm bản mới: thư mục release công khai chứa version.json + DoorAlert-debug.apk.
        val updateBase = (project.findProperty("updateBase") as String?)
            ?: "https://github.com/hungpqz/fyt-door-alert-releases/releases/download/latest/"
        buildConfigField("String", "UPDATE_BASE", "\"$updateBase\"")
    }

    // Hai bản:
    // - normal: app thường (com.fytcan.dooralert), như trước.
    // - sys: app hệ thống (com.fytcan.dooralert.sys), android.uid.system, ký bằng khóa platform thử nghiệm
    //   CÔNG KHAI của AOSP (firmware FYT UIS7862 được build bằng khóa này: bài Chẩn đoán "Khóa ký firmware").
    //   Dùng để quản lý ngăn PiP ghim của FYT (khung YouTube Music / Maps như launcher gốc).
    flavorDimensions += "dist"
    productFlavors {
        create("normal") {
            dimension = "dist"
            buildConfigField("String", "UPDATE_JSON", "\"version.json\"")
        }
        create("sys") {
            dimension = "dist"
            applicationIdSuffix = ".sys"
            buildConfigField("String", "UPDATE_JSON", "\"version-sys.json\"")
        }
    }

    // Khóa debug cố định trong repo: APK build trên máy bạn và trên GitHub Actions cùng chữ ký,
    // nên `adb install -r` cập nhật được mà không phải gỡ app (mất cấu hình).
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Khóa platform thử nghiệm công khai của AOSP (build/target/product/security/platform.*),
        // SHA-256 C8:A2:E9:BC…51:19:2A:B8. Không phải bí mật: ai cũng tải được từ mã nguồn Android.
        create("platform") {
            storeFile = file("platform-aosp-testkey.jks")
            storePassword = "android"
            keyAlias = "platform"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        aidl = true          // tùy chọn: chép AIDL thật từ jadx vào src/main/aidl/com/syu/ipc/
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Bản sys ký bằng khóa platform, bản normal giữ khóa debug cố định trong repo.
androidComponents {
    onVariants(selector().withFlavor("dist" to "sys")) { v ->
        v.signingConfig?.setConfig(android.signingConfigs.getByName("platform"))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)   // WebSocket tới máy chủ Xiaozhi
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
