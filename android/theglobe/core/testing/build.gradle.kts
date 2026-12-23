plugins {
    alias(libs.plugins.globe.android.library)
}

android {
    namespace = "com.theglobe.core.testing"
}

dependencies {
    api(projects.core.model)
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}
