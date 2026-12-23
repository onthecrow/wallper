// The Starry Night without Android: which part of the painting the screen shows, the user settings, and what the
// settings screen asks of logic-impl (the settings, a renderer for the live preview). Tested on the JVM.
plugins {
    id("wallper.jvm.library")
    alias(libs.plugins.serialization)
}

dependencies {
    api(projects.core.model)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
}
