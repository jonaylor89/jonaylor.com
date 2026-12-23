plugins {
    alias(libs.plugins.globe.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.collections.immutable)
    testImplementation(libs.junit)
}
