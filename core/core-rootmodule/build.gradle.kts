plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":core:core-module-api"))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
