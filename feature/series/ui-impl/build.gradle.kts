// The series' screen: its members, the time each shows, its shuffle, tint and transition. The series itself
// (the group's row, its members, saving it) is the wallpapers' domain.
plugins {
    id("wallper.android.library")
    id("wallper.android.compose")
    id("wallper.hilt")
}

android {
    namespace = "com.onthecrow.wallper.series.ui"
}

dependencies {
    implementation(projects.feature.series.uiApi)
    implementation(projects.feature.wallpapers.logicApi)
    implementation(projects.feature.wallpapers.uiKit)
    implementation(projects.feature.editor.uiApi)
    implementation(projects.feature.editor.logicApi)
    implementation(projects.feature.blackhole.uiApi)
    implementation(projects.feature.settings.logicApi)
    implementation(projects.core.engine.api)
    implementation(projects.core.coroutines)
    implementation(projects.core.mvi)
    implementation(projects.core.navigation.api)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.coil)
    implementation(libs.timber)
    testImplementation(libs.kotlinx.coroutines.test)
}
