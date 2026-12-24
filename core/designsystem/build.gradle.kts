plugins {
    alias(libs.plugins.blakeview.android.library)
    alias(libs.plugins.blakeview.android.compose)
}

android {
    namespace = "dev.blakeview.core.designsystem"
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
