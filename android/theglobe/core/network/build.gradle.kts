plugins {
    alias(libs.plugins.globe.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.theglobe.core.network"
}

dependencies {
    api(projects.core.model)
    api(libs.okhttp)
    api(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
