// The editor's screen: the list of the wallpapers it has open, each on the page of its feature
// (`EditorPageProvider`), and what concerns them all: leaving and saving.
plugins {
    id("wallper.android.library")
    id("wallper.android.compose")
    id("wallper.hilt")
}

android {
    namespace = "com.onthecrow.wallper.editor.ui"
}

dependencies {
    implementation(projects.feature.editor.uiApi)
    implementation(projects.core.mvi)
    implementation(projects.core.navigation.api)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.coil)
    implementation(libs.nimbus)
    testImplementation(libs.kotlinx.coroutines.test)
}
