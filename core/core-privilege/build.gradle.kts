plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.kizakiworks.dejima.privilege"
    buildFeatures { aidl = true }
    defaultConfig { consumerProguardFiles("consumer-rules.pro") }
}

dependencies {
    api(project(":core:core-module-api"))
    api(project(":core:core-rom"))
    api(project(":core:core-safety"))
    api(project(":core:core-prefs"))
    api(project(":core:core-rootmodule"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.libsu.core)
    implementation(libs.libsu.service)
    implementation(libs.libxposed.service)
    implementation(libs.androidx.credentials)
    implementation(libs.hiddenapibypass)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit4)
}
