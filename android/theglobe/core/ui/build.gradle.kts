plugins {
    alias(libs.plugins.globe.android.library)
    alias(libs.plugins.globe.android.compose)
}

android {
    namespace = "com.theglobe.core.ui"
}

dependencies {
    api(projects.core.model)
    api(projects.core.designsystem)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.material3.windowsize)
    implementation(libs.coil.compose)
}
