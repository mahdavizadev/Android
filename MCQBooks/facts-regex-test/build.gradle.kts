plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.mcqbooks.factsregextest"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Compile the exact regex implementation used by the app, not a copied test pattern.
    sourceSets["main"].java.srcDir("../facts-regex-shared/src/main/java")
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
