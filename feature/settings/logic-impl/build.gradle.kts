// The app's settings in device-protected SharedPreferences, read by the wallpaper too (as the engine's
// VideoWallpaperSettingsSource), the report whose end the feedback form attaches, and the form's request.
// UI-free on purpose (checked by build-logic): the wallpaper reads the settings in direct boot.
plugins {
    id("wallper.android.library")
    id("wallper.hilt")
}

android {
    namespace = "com.onthecrow.wallper.settings.logic"
}

dependencies {
    api(projects.feature.settings.logicApi)
    implementation(projects.core.engine.api)
    implementation(projects.core.coroutines)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.timber)
    testImplementation(libs.kotlinx.coroutines.test)
}
