import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.blakeview.android.application)
    alias(libs.plugins.blakeview.android.compose)
    alias(libs.plugins.blakeview.hilt)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Privacy and security guarantee enforced at build time, on the final merged manifest (what is
 * really installed, including whatever libraries add). The build FAILS if:
 * - it requests any permission that is not in the list below (so also a future or unknown one);
 * - it exposes to other apps any component that is not in the list below;
 * - a networking, analytics, crash reporting or advertising library is on the runtime classpath.
 */
abstract class VerifyOfflineTask : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val dependencies: ListProperty<String>

    @get:Input
    abstract val applicationId: Property<String>

    @get:Input
    abstract val debugBuild: Property<Boolean>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val allowedPermissions = setOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.ACCESS_MEDIA_LOCATION",
            "android.permission.MANAGE_MEDIA",
            // Added by androidx.core: private to the app, it protects its own receivers.
            "${applicationId.get()}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        // Component to the permission another app needs to reach it (null: any app can).
        val allowedExported = mutableMapOf<String, String?>(
            "dev.blakeview.MainActivity" to null,
            "dev.blakeview.ExternalViewerActivity" to null,
            // Only the system and adb hold DUMP.
            "androidx.profileinstaller.ProfileInstallReceiver" to "android.permission.DUMP",
        )
        if (debugBuild.get()) {
            // Compose's preview and test tools, never in the released app.
            allowedExported["androidx.compose.ui.tooling.PreviewActivity"] = null
            allowedExported["androidx.activity.ComponentActivity"] = null
        }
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

        val android = "http://schemas.android.com/apk/res/android"
        val document = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(manifest.get().asFile)
        fun elements(tag: String): List<Element> =
            document.getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
        fun Element.attribute(name: String): String? = getAttributeNS(android, name).ifEmpty { null }

        val permissions = listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")
            .flatMap(::elements).mapNotNull { it.attribute("name") }.toSortedSet()
        val components = listOf("activity", "activity-alias", "service", "receiver", "provider").flatMap(::elements)
        // Since Android 12 a component with an intent filter must say it; if it does not, distrust it.
        val exported = components.filter {
            it.attribute("exported")?.toBoolean() ?: (it.getElementsByTagName("intent-filter").length > 0)
        }
        val application = elements("application").single()

        val problems = buildList {
            (permissions - allowedPermissions).forEach { add("Permiso no autorizado: $it") }
            exported.forEach {
                val name = it.attribute("name").orEmpty()
                if (name !in allowedExported) {
                    add("Componente abierto a otras apps sin autorizar: $name")
                } else if (it.attribute("permission") != allowedExported[name]) {
                    add("Componente con otra protección (${it.attribute("permission")}): $name")
                }
            }
            val manifestText = manifest.get().asFile.readText()
            forbiddenComponents.filter { "android:name=\"$it\"" in manifestText }.forEach { add("Componente prohibido: $it") }
            dependencies.get().filter { dep -> forbiddenLibraries.any { dep.lowercase().contains(it) } }
                .forEach { add("Librería prohibida: $it") }
            if (application.attribute("allowBackup") != "false") add("Las copias de seguridad en la nube deben estar desactivadas")
            if (!debugBuild.get() && application.attribute("debuggable") == "true") add("La app publicada no puede ser depurable")
        }
        if (problems.isNotEmpty()) {
            throw GradleException("La app debe ser 100 % local y no abrir nada más a otras apps.\n" + problems.joinToString("\n"))
        }
        report.get().asFile.writeText(
            "OK: sin permisos de red y ${dependencies.get().size} dependencias revisadas.\n" +
                "Permisos:\n" + permissions.joinToString("\n") { "  $it" } +
                "\nAbierto a otras apps:\n" + exported.joinToString("\n") { "  ${it.attribute("name")}" } +
                "\nDependencias:\n" + dependencies.get().sorted().joinToString("\n") { "  $it" },
        )
    }
}

/**
 * Leaves the APK ready to install in dist/BlakeView-<version>.apk. Building the same version again
 * replaces it, so that file is always the latest build; the ones of other versions are kept.
 */
abstract class DistApkTask : DefaultTask() {
    @get:InputFiles
    abstract val apkFolder: DirectoryProperty

    @get:Internal
    abstract val loader: Property<BuiltArtifactsLoader>

    @get:Input
    abstract val version: Property<String>

    @get:Internal
    abstract val distDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val apk = loader.get().load(apkFolder.get())?.elements?.singleOrNull()?.outputFile
            ?: throw GradleException("No se encuentra la APK en ${apkFolder.get().asFile}")
        val target = distDir.get().asFile.resolve("BlakeView-${version.get()}.apk")
        File(apk).copyTo(target, overwrite = true)
        logger.lifecycle("APK lista para instalar: $target")
    }
}

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val verify = tasks.register<VerifyOfflineTask>("verify${cap}Offline") {
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            applicationId.set(variant.applicationId)
            debugBuild.set(variant.buildType == "debug")
            dependencies.set(provider {
                configurations.getByName("${variant.name}RuntimeClasspath")
                    .incoming.resolutionResult.allComponents
                    .map { it.id.displayName }
            })
            report.set(layout.buildDirectory.file("offline-check/${variant.name}.txt"))
        }
        tasks.matching { it.name == "assemble$cap" || it.name == "bundle$cap" }
            .configureEach { dependsOn(verify) }

        if (variant.buildType == "release") {
            val dist = tasks.register<DistApkTask>("dist$cap") {
                // Only an APK that passed the offline check gets there.
                dependsOn(verify)
                apkFolder.set(variant.artifacts.get(SingleArtifact.APK))
                loader.set(variant.artifacts.getBuiltArtifactsLoader())
                version.set(variant.outputs.single().versionName)
                distDir.set(rootProject.layout.projectDirectory.dir("dist"))
            }
            tasks.matching { it.name == "assemble$cap" }.configureEach { dependsOn(dist) }
        }
    }
}

android {
    namespace = "dev.blakeview"

    defaultConfig {
        applicationId = "dev.blakeview"
        versionCode = 15
        versionName = "1.1.0"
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
