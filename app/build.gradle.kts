import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningFile = rootProject.file("signing/release.properties")
val releaseSigning = Properties().apply {
    if (releaseSigningFile.isFile) releaseSigningFile.inputStream().use { load(it) }
}
fun signingValue(name: String): String = releaseSigning.getProperty(name)?.takeIf { it.isNotBlank() }
    ?: throw GradleException("Missing $name in signing/release.properties")

android {
    namespace = "cz.ecmpilot"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "cz.ecmpilot"
        minSdk = 28
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (releaseSigningFile.isFile) create("upload") {
            storeFile = rootProject.file(signingValue("storeFile"))
            storePassword = signingValue("storePassword")
            keyAlias = signingValue("keyAlias")
            keyPassword = signingValue("keyPassword")
        }
    }
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "eCMPilot Dev")
        }
        getByName("release") {
            isDebuggable = false
            if (releaseSigningFile.isFile) signingConfig = signingConfigs.getByName("upload")
        }
    }
    buildTypes.create("carTest") {
        initWith(buildTypes.getByName("release"))
        isDebuggable = false
        versionNameSuffix = "-aa-test"
        matchingFallbacks += "release"
    }
    sourceSets.getByName("carTest") {
        kotlin.directories += "src/debug/java"
        res.srcDir("src/debug/res")
    }
    buildFeatures { compose = true; buildConfig = true; resValues = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
// Keep the existing Play package/signing lineage. This private AA test upload
// follows earlier AA builds (through version code 11), without retagging them.
androidComponents.onVariants(androidComponents.selector().withBuildType("carTest")) { variant ->
    variant.outputs.forEach { it.versionCode.set(12) }
}
tasks.matching { it.name in setOf("packageRelease", "packageReleaseBundle", "signReleaseBundle", "bundleRelease", "assembleRelease",
    "packageCarTest", "packageCarTestBundle", "signCarTestBundle", "bundleCarTest", "assembleCarTest") }.configureEach {
    doFirst {
        check(releaseSigningFile.isFile) {
            "Signed build configuration is missing. See docs/releasing.md; debug builds do not require a release key."
        }
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.code.gson:gson:2.11.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.car.app:app:1.7.0")
    debugImplementation("androidx.car.app:app-projected:1.7.0")
    add("carTestImplementation", "androidx.car.app:app:1.7.0")
    add("carTestImplementation", "androidx.car.app:app-projected:1.7.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
