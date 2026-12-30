plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.animeshdali.appbudget"
    compileSdk = 35

    defaultConfig {
        // The name the app had at first. Phones know it by this, so changing it would make a
        // second app beside the first instead of an update to it.
        applicationId = "com.animeshdali.appbudget"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "0.9.0"
    }

    // The key that makes one version install over the last. It is never in this repository:
    // CI writes it out from an encrypted secret and says where in SIGNING_KEYSTORE. Without
    // it, assembleRelease still works and makes an unsigned APK.
    val keystore = System.getenv("SIGNING_KEYSTORE")
    signingConfigs {
        if (!keystore.isNullOrBlank()) {
            create("published") {
                storeFile = file(keystore)
                storeType = "PKCS12"
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = "appbudget"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Left unminified, so that a crash report still names the real code.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("published")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            // The screenshot tests draw real resources, so the test JVM needs them.
            isIncludeAndroidResources = true
            all {
                // Roborazzi reads these as system properties. Its Gradle plugin would set
                // them, but that plugin tracks the newest AGP and this project is pinned, so
                // the three lines are here instead and -P reaches the tests as it documents.
                for (name in listOf(
                    "roborazzi.test.record",
                    "roborazzi.test.compare",
                    "roborazzi.test.verify",
                )) {
                    it.systemProperty(name, project.findProperty(name)?.toString() ?: "false")
                }
                it.systemProperty("robolectric.logging", "stdout")
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)

    // Screenshot tests. Robolectric renders Compose on the JVM, so these run in the same
    // task as the other unit tests and need no emulator and no device.
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.ui.test.junit4)
}
