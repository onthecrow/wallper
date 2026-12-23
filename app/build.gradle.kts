// The app shell: Application, MainActivity and the Hilt graph root. Feature and core code lives in its own modules.
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.StringReader
import java.util.Properties

plugins {
    id("wallper.android.application")
    id("wallper.android.compose")
    id("wallper.hilt")
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.androidx.baselineprofile)
}

/** The upload key's values beside the key in singning/, which git ignores. */
val localSigning = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("singning/signing.properties"))
        .asText.orNull?.let { load(StringReader(it)) }
}

/** A signing value from ~/.gradle/gradle.properties, the environment or singning/; never from the repository. */
fun signingValue(name: String): String? =
    providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orNull
        ?: localSigning.getProperty(name)

/** google-services.json isn't in git: CI builds without it, so with no Firebase app and no mapping to upload. */
val hasGoogleServices = providers.fileContents(layout.projectDirectory.file("google-services.json")).asBytes.isPresent

android {
    namespace = "com.onthecrow.wallper"

    // The Play upload key. Without these properties the release build stays unsigned, never debug-signed.
    signingConfigs {
        val storeFile = signingValue("WALLPER_UPLOAD_STORE_FILE")
        if (storeFile != null) {
            create("release") {
                this.storeFile = rootProject.file(storeFile)
                storePassword = signingValue("WALLPER_UPLOAD_STORE_PASSWORD")
                keyAlias = signingValue("WALLPER_UPLOAD_KEY_ALIAS")
                keyPassword = signingValue("WALLPER_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    defaultConfig {
        applicationId = "com.onthecrow.wallper"
        versionCode = 12
        versionName = "4.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        // An app of its own beside the release one: «Wallper Dev», with a red ribbon on its icon (src/debug).
        debug {
            applicationIdSuffix = ".dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
            // The upload needs the app id from google-services.json.
            configure<CrashlyticsExtension> { mappingFileUploadEnabled = hasGoogleServices }
        }
    }
    buildFeatures {
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// The Baseline Profile is made by hand on a device (./gradlew :app:generateBaselineProfile, see :baselineprofile)
// and kept in git: a release build has no device to make it on. One profile for the app, in src/main.
baselineProfile {
    automaticGenerationDuringBuild = false
    mergeIntoMain = true
    // The startup profile also lays the code the app starts with out first in its dex files.
    dexLayoutOptimization = true
}

// The plugin's builds are the release build, Firebase and all: nonMinifiedRelease makes the profile,
// benchmarkRelease measures with it. They run on the developer's own phones and emulators, which Analytics
// mustn't count (it is off in them for good) and whose mappings Crashlytics doesn't need.
val profileBuildTypes = setOf("nonMinifiedRelease", "benchmarkRelease")
androidComponents {
    onVariants { variant ->
        variant.manifestPlaceholders.put("analyticsDeactivated", (variant.buildType in profileBuildTypes).toString())
    }
}
tasks.configureEach {
    if (profileBuildTypes.any { name == "uploadCrashlyticsMappingFile" + it.replaceFirstChar(Char::uppercaseChar) }) {
        enabled = false
    }
}

// Without google-services.json the plugin only warns.
googleServices {
    missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN
}
// A debug build has no Firebase, and the file knows nothing of its application id: the plugin would fail over it.
tasks.configureEach {
    if (name == "processDebugGoogleServices") enabled = false
}

dependencies {
    implementation(projects.core.coroutines)
    implementation(projects.core.diagnostics)
    implementation(projects.core.designsystem)
    implementation(projects.core.engine.impl)
    implementation(projects.core.haptics)
    implementation(projects.core.navigation.impl)
    implementation(projects.core.resources)
    implementation(projects.core.storage)
    implementation(projects.feature.wallpapers.logicImpl)
    implementation(projects.feature.wallpapers.uiApi)
    implementation(projects.feature.wallpapers.uiImpl)
    implementation(projects.feature.series.uiImpl)
    implementation(projects.feature.editor.logicImpl)
    implementation(projects.feature.editor.uiImpl)
    implementation(projects.feature.media.uiImpl)
    implementation(projects.feature.blackhole.logicImpl)
    implementation(projects.feature.blackhole.uiImpl)
    implementation(projects.feature.starrynight.logicImpl)
    implementation(projects.feature.starrynight.uiImpl)
    implementation(projects.feature.settings.logicImpl)
    implementation(projects.feature.settings.uiImpl)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    // Installs the Baseline Profile where the Play Store doesn't: a sideloaded build compiles it once idle.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(projects.baselineprofile)
    implementation(libs.timber)
    // The catalog's downloads are WorkManager's work, made by Hilt.
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    // Firebase is in release builds only: a debug build neither starts it nor carries it.
    releaseImplementation(platform(libs.firebase.bom))
    releaseImplementation(libs.firebase.analytics)
    releaseImplementation(libs.firebase.crashlytics)
    // The catalog of downloadable wallpapers.
    releaseImplementation(libs.firebase.config)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
    testImplementation(libs.junit)
}
