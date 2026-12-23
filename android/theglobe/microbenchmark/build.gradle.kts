plugins {
    alias(libs.plugins.globe.android.library)
    alias(libs.plugins.benchmark)
}

android {
    namespace = "com.theglobe.microbenchmark"
    defaultConfig {
        testInstrumentationRunner = "androidx.benchmark.junit4.AndroidBenchmarkRunner"
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR,DEBUGGABLE"
    }
    buildTypes {
        release {
            isDefault = true
            isMinifyEnabled = false
        }
    }
}

dependencies {
    androidTestImplementation(projects.core.model)
    androidTestImplementation(projects.core.domain)
    androidTestImplementation(projects.core.network)
    androidTestImplementation(projects.core.database)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.benchmark.junit4)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
