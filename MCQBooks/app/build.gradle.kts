import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.chaquopy)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

// A fixed debug key (stored as text) so that each new APK installs over the old one
// and your stars are kept. It is only meant for this personal, sideloaded app.
val debugKeystore = rootProject.file(".gradle/mcq-debug.keystore").apply {
    parentFile.mkdirs()
    writeBytes(Base64.getMimeDecoder().decode(rootProject.file("debug.keystore.base64").readText()))
}

android {
    namespace = "com.mcqbooks.study"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.mcqbooks.study"
        minSdk = 26
        targetSdk = 37
        versionCode = 20
        versionName = "1.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Phones only: keeps the Python runtime, numpy and OpenCV to one CPU type.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = debugKeystore
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

// Python inside the app (Chaquopy). Python 3.10 is the version for which Chaquopy's
// repository has an OpenCV wheel (opencv-python-headless 4.5.1.48) for Android arm64.
// The python on the build machine must be 3.10 too; the GitHub workflow sets
// MCQ_BUILD_PYTHON to it. Without the variable Chaquopy looks for python3.10 itself.
chaquopy {
    defaultConfig {
        version = "3.10"
        System.getenv("MCQ_BUILD_PYTHON")?.takeIf { it.isNotBlank() }?.let { buildPython(it) }
        pip {
            install("numpy==1.26.2")
            install("opencv-python-headless==4.5.1.48")
        }
    }
}

dependencies {
    implementation(project(":facts-regex-shared"))
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coil.compose)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)

    testImplementation(libs.junit)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
