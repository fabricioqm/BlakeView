package dev.blakeview

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.blakeview.core.data.access.AccessLevel
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import dev.blakeview.core.model.ThemeMode
import dev.blakeview.core.ui.access.rememberAccessLevel
import dev.blakeview.core.ui.actions.MediaRequestEffect
import dev.blakeview.feature.onboarding.OnboardingScreen

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.settings.value == null }
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            val dark = when (current.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status / navigation bar icons follow the app theme, not only the system one.
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }

            BlakeViewTheme(darkTheme = dark, dynamicColor = current.dynamicColor, pureBlack = current.pureBlack) {
                MediaRequestEffect(viewModel.requests)
                val access = rememberAccessLevel()
                var onboardingFinished by rememberSaveable { mutableStateOf(false) }
                val needsOnboarding = !current.onboardingCompleted && !onboardingFinished

                LaunchedEffect(access) { viewModel.onAccessChanged() }

                if (needsOnboarding || access == AccessLevel.NONE) {
                    OnboardingScreen(
                        permissionsOnly = !needsOnboarding,
                        onFinished = { onboardingFinished = true },
                    )
                } else {
                    LaunchedEffect(Unit) { viewModel.runTrashMaintenance() }
                    BlakeViewApp()
                }
            }
        }
    }
}
