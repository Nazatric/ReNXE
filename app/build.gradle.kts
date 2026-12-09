plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.kalasyan.recompa"
    compileSdk = 35

    defaultConfig {
        // Unique id so ReNXE installs cleanly beside the official Recompa app.
        applicationId = "io.github.recompa.nxe"
        minSdk = 26
        targetSdk = 35
        // CI numbers each build so every push is an installable update over the last one.
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = buildNumber ?: 1
        versionName = if (buildNumber != null) "0.1.0-nxe.$buildNumber" else "0.1.0"
    }

    signingConfigs {
        // The private release key only exists in CI: the workflow decodes the
        // ANDROID_KEYSTORE_BASE64 secret into ANDROID_KEYSTORE_PATH (runner temp) and passes
        // the password/alias secrets as environment variables. No secret value is ever logged.
        // Local builds without these variables produce an unsigned release APK.
        val releaseStore = run {
            val fromPath = System.getenv("ANDROID_KEYSTORE_PATH")
                ?.takeIf { it.isNotBlank() }
                ?.let { java.io.File(it) }
                ?.takeIf { it.exists() }
            fromPath ?: System.getenv("ANDROID_KEYSTORE_BASE64")
                ?.takeIf { it.isNotBlank() }
                ?.let { encoded ->
                    // The MIME decoder ignores the line breaks base64 secrets often carry.
                    val decoded = java.util.Base64.getMimeDecoder().decode(encoded)
                    java.io.File(layout.buildDirectory.get().asFile, "release/release.jks").apply {
                        parentFile.mkdirs()
                        writeBytes(decoded)
                    }
                }
        }
        releaseStore?.let { store ->
            create("release") {
                storeFile = store
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // A preview build that installs beside the real app instead of over it.
            providers.gradleProperty("recompa.preview").orNull?.let {
                applicationIdSuffix = ".$it"
                versionNameSuffix = "-$it"
            }
        }
        release {
            isMinifyEnabled = false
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.work.runtime)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
}
