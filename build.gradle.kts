// Top-level build file. Plugins are declared here with `apply false` so every
// module shares one version; each module then applies the ones it needs.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
