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
    sourceSets["main"].java.srcFile("../app/src/main/java/com/mcqbooks/study/ui/facts/FactsReaderRegex.kt")
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
