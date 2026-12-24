plugins {
    alias(libs.plugins.blakeview.android.feature)
}

android {
    namespace = "dev.blakeview.feature.timeline"
}

dependencies {
    testImplementation(project(":core:database"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
