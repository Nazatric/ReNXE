plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    namespace = "io.github.recompa.nxe"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.recompa.nxe"
        minSdk = 26
        targetSdk = 35
        // CI numbers each build so Android sees every build as an update.
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = buildNumber ?: 1
        versionName = if (buildNumber != null) "0.1.0.$buildNumber" else "0.1.0"

        buildConfigField(
            "String",
            "CATALOG_URL",
            "\"${providers.gradleProperty("renxe.catalogUrl").getOrElse("https://recompa.app/index.json")}\"",
        )
    }

    signingConfigs {
        getByName("debug") {
            // A fixed, public debug key: every CI build installs over the previous one.
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The private release key only exists in CI: the workflow decodes
        // ANDROID_KEYSTORE_BASE64 into a temp file and passes its path via
        // RELEASE_KEYSTORE; passwords/alias arrive as their own env entries.
        System.getenv("RELEASE_KEYSTORE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "release"
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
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
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
}
