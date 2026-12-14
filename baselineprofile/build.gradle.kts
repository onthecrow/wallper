// The app's Baseline Profile, made on a device or an emulator (API 28+, no root from API 33):
//   ./gradlew :app:generateBaselineProfile
// writes app/src/main/generated/baselineProfiles/*.txt, which go into git. The release build compiles the code
// they name ahead of time on install, so that a fresh install starts and scrolls without waiting for the JIT.
// The same module measures the main list's scrolling with and without it (ScrollBenchmark):
//   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.onthecrow.wallper.baselineprofile"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.android.compileSdkMinor.get().toInt()

    defaultConfig {
        // Baseline Profiles need Android 9.
        minSdk = 28
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
}

baselineProfile {
    // Whatever device or emulator is connected: no Gradle-managed device to download.
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.benchmark.macro.junit4)
}
