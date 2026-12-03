buildscript {
    dependencies {
        // Selects the Kotlin version of AGP's built-in Kotlin support for every module. The one AGP
        // depends on by default is older than the Kotlin metadata of some dependencies.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
