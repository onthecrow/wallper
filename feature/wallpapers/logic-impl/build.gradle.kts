plugins {
    id("wallper.android.library")
    id("wallper.hilt")
    id("wallper.android.room")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.wallper.wallpapers.logic"
}

dependencies {
    api(projects.feature.wallpapers.logicApi)
    implementation(projects.core.engine.api)
    implementation(projects.feature.settings.logicApi)
    implementation(projects.core.storage)
    implementation(projects.core.coroutines)
    // The catalog: whether this device plays a video, as the player decides it.
    implementation(projects.core.player)
    implementation(libs.timber)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.kotlinx.coroutines.test)
    // Migration tests: Room on a real SQLite, with the exported schemas read as JSON.
    testImplementation(libs.sqlite.bundled.jvm)
}
