// Logic thuần Kotlin (không phụ thuộc Android): test được trên máy tính
// bằng ./gradlew :core:test, kể cả khi chưa cài Android SDK.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    // Trợ lý Xiaozhi: JSON (chỉ dùng API JsonElement, không cần plugin) + Opus thuần Java (Concentus, MIT).
    api(libs.kotlinx.serialization.json)
    api(libs.concentus)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
