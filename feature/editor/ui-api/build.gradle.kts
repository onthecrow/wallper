// The editor's address and what a feature gives it to edit its wallpapers in: a page (`EditorPage`), a
// Compose contract.
plugins {
    id("wallper.android.library")
    id("wallper.android.compose")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.wallper.editor.ui.api"
}

dependencies {
    api(projects.core.navigation.api)
}
