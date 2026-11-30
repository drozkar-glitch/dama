import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.credentials:credentials:1.3.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
        }
    }
}

val keystoreProperties = Properties()
val keystorePropsFile = listOf(
    rootProject.file("keystore.properties"),
    project.file("keystore.properties")
).firstOrNull { it.exists() }
if (keystorePropsFile != null) {
    keystorePropsFile.inputStream().use { keystoreProperties.load(it) }
}

val ksPath = keystoreProperties.getProperty("storeFile")
    ?: System.getenv("KEYSTORE_PATH")
    ?: System.getenv("CM_KEYSTORE_PATH")
val ksStorePass = keystoreProperties.getProperty("storePassword")
    ?: keystoreProperties.getProperty("KEYSTORE_PASSWORD")
    ?: System.getenv("KEYSTORE_PASSWORD")
    ?: System.getenv("CM_KEYSTORE_PASSWORD")
val ksKeyAlias = keystoreProperties.getProperty("keyAlias")
    ?: keystoreProperties.getProperty("KEY_ALIAS")
    ?: System.getenv("KEY_ALIAS")
    ?: System.getenv("CM_KEY_ALIAS")
val ksKeyPass = keystoreProperties.getProperty("keyPassword")
    ?: keystoreProperties.getProperty("KEY_PASSWORD")
    ?: System.getenv("KEY_PASSWORD")
    ?: System.getenv("CM_KEY_PASSWORD")
    ?: ksStorePass

val resolvedKeystoreFile = ksPath?.takeIf { it.isNotBlank() }?.let { p ->
    listOf(File(p), rootProject.file(p), project.file(p)).firstOrNull { it.exists() }
} ?: listOf(
    rootProject.file("keystore.jks"),
    rootProject.file("release.keystore"),
    project.file("keystore.jks"),
    project.file("release.keystore")
).firstOrNull { it.exists() }

val hasReleaseKeystore = resolvedKeystoreFile != null &&
    !ksStorePass.isNullOrBlank() &&
    !ksKeyAlias.isNullOrBlank() &&
    !ksKeyPass.isNullOrBlank()

android {
    namespace = "cz.mares.dama"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.mares.dama"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = resolvedKeystoreFile
                storePassword = ksStorePass
                keyAlias = ksKeyAlias
                keyPassword = ksKeyPass
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
