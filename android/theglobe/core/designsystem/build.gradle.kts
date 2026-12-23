plugins {
    alias(libs.plugins.globe.android.library)
    alias(libs.plugins.globe.android.compose)
}

android {
    namespace = "com.theglobe.core.designsystem"
}

dependencies {
    api(projects.core.model)
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
}
