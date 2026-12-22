plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.kizakiworks.dejima.hook"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":core:core-prefs"))
    compileOnly(libs.libxposed.api)
    testImplementation(libs.junit4)
    testImplementation(libs.libxposed.api)
    androidTestImplementation(libs.libxposed.api)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
