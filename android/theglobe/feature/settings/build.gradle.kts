plugins {
    alias(libs.plugins.globe.android.feature)
}
android { namespace = "com.theglobe.feature.settings" }

dependencies {
    implementation(libs.androidx.biometric)
}
