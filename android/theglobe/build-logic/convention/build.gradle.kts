import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.theglobe.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.compiler.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("globeAndroidApplication") {
            id = "globe.android.application"
            implementationClass = "com.theglobe.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("globeAndroidLibrary") {
            id = "globe.android.library"
            implementationClass = "com.theglobe.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("globeAndroidCompose") {
            id = "globe.android.compose"
            implementationClass = "com.theglobe.buildlogic.AndroidComposeConventionPlugin"
        }
        register("globeAndroidFeature") {
            id = "globe.android.feature"
            implementationClass = "com.theglobe.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("globeJvmLibrary") {
            id = "globe.jvm.library"
            implementationClass = "com.theglobe.buildlogic.JvmLibraryConventionPlugin"
        }
    }
}
