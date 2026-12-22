import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val versionMajor = 0
val versionMinor = 1
val versionPatch = 0

android {
    namespace = "com.kizakiworks.dejima"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.kizakiworks.dejima"
        minSdk = 29
        targetSdk = 37
        versionCode = versionMajor * 10000 + versionMinor * 100 + versionPatch
        versionName = "$versionMajor.$versionMinor.$versionPatch"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("en", "zh-rTW", "zh-rCN")
    }

    // Release builds are signed on the maintainer's machine only. Without these variables they stay unsigned.
    val keystore = providers.environmentVariable("DEJIMA_KEYSTORE_PATH").orNull
    if (!keystore.isNullOrBlank()) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = providers.environmentVariable("DEJIMA_KEYSTORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("DEJIMA_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("DEJIMA_KEY_PASSWORD").get()
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets.named("main") { assets.directories.add("$rootDir/rom-rules") }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
        // The point of the app; it is not distributed through the Play Store.
        disable += listOf("QueryAllPackagesPermission", "ProtectedPermissions")
    }
}

dependencies {
    implementation(project(":core:core-ui"))
    implementation(project(":core:core-privilege"))
    implementation(project(":features"))
    implementation(project(":xposed"))
    compileOnly(libs.libxposed.api)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.libsu.core)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

/** A module whose metadata or entry class got lost installs fine and then silently does nothing. */
fun registerApkCheck(variant: String) = tasks.register("verifyXposedApk${variant.replaceFirstChar(Char::uppercase)}") {
    dependsOn("assemble${variant.replaceFirstChar(Char::uppercase)}")
    val dir = layout.buildDirectory.dir("outputs/apk/$variant")
    doLast {
        val apk = dir.get().asFile.walkTopDown().first { it.extension == "apk" }
        ZipFile(apk).use { zip ->
            fun text(path: String) = zip.getInputStream(checkNotNull(zip.getEntry(path)) { "missing $path" }).bufferedReader().readText()
            val props = Properties().apply { load(text("META-INF/xposed/module.prop").reader()) }
            check(props.getProperty("minApiVersion").toInt() >= 101 && props.getProperty("targetApiVersion").toInt() == 102)
            check("system" in text("META-INF/xposed/scope.list").lines())
            listOf("post-fs-data.sh", "service.sh", "uninstall.sh", "module.prop", "skip_mount").forEach { name ->
                checkNotNull(zip.getEntry("dejima-module/$name")) { "missing module file $name" }
            }
            listOf("assets/rom_profiles.json", "assets/preinstalled_apps.json").forEach { checkNotNull(zip.getEntry(it)) { "missing $it" } }
            val entry = text("META-INF/xposed/java_init.list").trim()
            val needle = "L${entry.replace('.', '/')};"
            val found = zip.entries().asSequence().filter { it.name.endsWith(".dex") }.any { dex ->
                zip.getInputStream(dex).readBytes().toString(Charsets.ISO_8859_1).contains(needle)
            }
            check(found) { "entry class $entry is not in the APK" }
            println("verified ${apk.name}: entry $entry")
        }
    }
}
registerApkCheck("debug")
registerApkCheck("release")
