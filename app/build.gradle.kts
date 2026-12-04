import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.blakeview.android.application)
    alias(libs.plugins.blakeview.android.compose)
    alias(libs.plugins.blakeview.hilt)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Privacy guarantee enforced at build time: the build FAILS if the final merged manifest
 * requests any network / advertising permission, or if a networking, analytics, crash
 * reporting or advertising library ends up on the runtime classpath.
 */
abstract class VerifyOfflineTask : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val dependencies: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val forbiddenPermissions = listOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.GET_ACCOUNTS",
            "com.google.android.gms.permission.AD_ID",
            "android.permission.ACCESS_ADSERVICES_AD_ID",
            "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
            "android.permission.ACCESS_ADSERVICES_TOPICS",
        )
        val forbiddenLibraries = listOf(
            "okhttp", "retrofit", "ktor", "volley", "cronet", "coil-network",
            "firebase", "play-services", "com.google.android.gms", "crashlytics", "analytics",
            "sentry", "bugsnag", "appcenter", "mixpanel", "amplitude", "segment",
            "facebook", "appsflyer", "adjust", "onesignal", "admob", "com.google.ads",
        )
        // Components that would talk to another app on the user's behalf (Google Play Services fonts).
        val forbiddenComponents = listOf(
            "androidx.emoji2.text.EmojiCompatInitializer",
        )
        val manifestText = manifest.get().asFile.readText()
        val badPermissions = forbiddenPermissions.filter { "android:name=\"$it\"" in manifestText }
        val badComponents = forbiddenComponents.filter { "android:name=\"$it\"" in manifestText }
        val badLibraries = dependencies.get().filter { dep ->
            forbiddenLibraries.any { dep.lowercase().contains(it) }
        }
        val problems = badPermissions.map { "Permiso prohibido: $it" } +
            badComponents.map { "Componente prohibido: $it" } +
            badLibraries.map { "Librería prohibida: $it" }
        if (problems.isNotEmpty()) {
            throw GradleException("La app debe ser 100 % local.\n" + problems.joinToString("\n"))
        }
        report.get().asFile.writeText(
            "OK: sin permisos de red y ${dependencies.get().size} dependencias revisadas.\n" +
                dependencies.get().sorted().joinToString("\n"),
        )
    }
}

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val verify = tasks.register<VerifyOfflineTask>("verify${cap}Offline") {
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            dependencies.set(provider {
                configurations.getByName("${variant.name}RuntimeClasspath")
                    .incoming.resolutionResult.allComponents
                    .map { it.id.displayName }
            })
            report.set(layout.buildDirectory.file("offline-check/${variant.name}.txt"))
        }
        tasks.matching { it.name == "assemble$cap" || it.name == "bundle$cap" }
            .configureEach { dependsOn(verify) }
    }
}

android {
    namespace = "dev.blakeview"

    defaultConfig {
        applicationId = "dev.blakeview"
        versionCode = 3
        versionName = "0.3.0"
        // The bundled FFmpeg decoders are native code: keep only real phone CPUs (64 and 32-bit ARM).
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the local debug key so the APK can be installed directly (sideload).
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    androidResources {
        // The UI is written in Spanish: drop the ~80 translations bundled by libraries.
        localeFilters += listOf("es")
    }

    lint {
        checkDependencies = true
        disable += "Typos"
        abortOnError = false
        htmlReport = true
        xmlReport = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin")
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:timeline"))
    implementation(project(":feature:albums"))
    implementation(project(":feature:viewer"))
    implementation(project(":feature:search"))
    implementation(project(":feature:trash"))
    implementation(project(":feature:tools"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
}
