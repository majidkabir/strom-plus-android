// The app's logic in plain Kotlin: prices, usage analysis, battery and solar models. No Android, so it is
// quick to test and could be shared.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation(libs.junit)
}
