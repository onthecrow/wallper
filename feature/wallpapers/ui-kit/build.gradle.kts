// What the screens of other features show of a wallpaper as the main list does: its card, its picture and
// labels, and the item they are made from. Compose components, public: the only UI of a feature that another
// feature's ui-impl may use.
plugins {
    id("wallper.android.library")
    id("wallper.android.compose")
}

android {
    namespace = "com.onthecrow.wallper.wallpapers.kit"
}

dependencies {
    api(projects.feature.wallpapers.logicApi)
    api(projects.core.navigation.api)
    implementation(projects.feature.blackhole.uiApi)
    implementation(projects.feature.starrynight.uiApi)
    implementation(projects.feature.settings.logicApi)
    implementation(projects.core.designsystem)
    implementation(libs.coil)
    implementation(libs.nimbus)
    // The catalog's download icon, an animated vector.
    implementation(libs.androidx.animation.graphics)
}
