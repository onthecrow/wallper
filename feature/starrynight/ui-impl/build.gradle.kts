// The settings of the built-in «The Starry Night»: how it moves and which part of it the screen shows, chosen in a
// phone's frame on a live preview by the wallpaper's own renderer. A screen of its own and a page of the editor.
plugins {
    id("wallper.android.library")
    id("wallper.android.compose")
    id("wallper.hilt")
}

android {
    namespace = "com.onthecrow.wallper.starrynight.ui"
}

dependencies {
    implementation(projects.feature.starrynight.uiApi)
    implementation(projects.feature.starrynight.logicApi)
    implementation(projects.feature.editor.uiApi)
    implementation(projects.feature.settings.logicApi)
    implementation(projects.core.engine.api)
    implementation(projects.core.haptics)
    implementation(projects.core.model)
    implementation(projects.core.mvi)
    implementation(projects.core.navigation.api)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.timber)
    testImplementation(libs.kotlinx.coroutines.test)
}
