plugins {
    alias(libs.plugins.blakeview.android.library)
    alias(libs.plugins.blakeview.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "dev.blakeview.core.database"
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.turbine)
}
