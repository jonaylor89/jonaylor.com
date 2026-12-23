plugins {
    alias(libs.plugins.globe.android.library)
}

android {
    namespace = "com.theglobe.core.domain"
}

dependencies {
    api(projects.core.model)
    api(projects.core.network)
    api(projects.core.database)
    api(projects.core.datastore)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
