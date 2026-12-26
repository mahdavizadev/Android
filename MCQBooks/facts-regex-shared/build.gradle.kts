plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.mcqbooks.factsregexshared"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }
}
