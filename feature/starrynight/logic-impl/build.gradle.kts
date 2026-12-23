// Van Gogh's «The Starry Night» with its strokes moving, on OpenGL ES 3.0: the renderer, its wallpaper engine,
// its picture for the list and the settings store. Bound into the service as a BuiltInWallpaperProvider; the
// screens see only logic-api. The painting's data (assets/starry-night) is made by prototypes/starry-night.
// UI-free on purpose (checked by build-logic): the wallpaper runs in direct boot.
plugins {
    id("wallper.android.library")
    id("wallper.hilt")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.wallper.starrynight.logic"
}

dependencies {
    api(projects.feature.starrynight.logicApi)
    implementation(projects.core.engine.api)
    implementation(projects.core.gl)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)
}

// BundledPreviewTest sums the sources and the assets of the painting's look: a change to them that leaves the classes
// as they were (a comment, a shader) has to run it again, not take its last result.
tasks.withType<Test>().configureEach {
    inputs.files(fileTree("src/main"), fileTree("../logic-api/src/main"))
        .withPropertyName("lookSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// Compiles the shaders without a device (scripts/validate_shaders.py).
val validateShaders = tasks.register<Exec>("validateStarryNightShaders") {
    group = "verification"
    description = "Compiles the Starry Night's shaders as GLSL ES 3.00."
    workingDir = rootDir
    commandLine("python3", "scripts/validate_shaders.py", "starrynight")
}
tasks.named("check") { dependsOn(validateShaders) }
