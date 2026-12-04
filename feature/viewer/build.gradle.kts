plugins {
    alias(libs.plugins.blakeview.android.feature)
}

android {
    namespace = "dev.blakeview.feature.viewer"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.exifinterface)
    implementation(libs.telephoto.zoomable.image.coil3)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.nextlib.media3ext)
}
