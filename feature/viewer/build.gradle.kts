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
    // On-device video editing (trim, crop, rotate, audio export). Runs offline, like the player.
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.nextlib.media3ext)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
