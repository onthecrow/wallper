plugins {
    id("wallper.android.library")
    id("wallper.android.compose")
}

android {
    namespace = "com.onthecrow.wallper.core.designsystem"
}

dependencies {
    // The crop editor works on the crop the wallpapers keep.
    api(projects.core.model)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.window)
    // The suggests close on the system's back.
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.kotlinx.coroutines.test)
}
