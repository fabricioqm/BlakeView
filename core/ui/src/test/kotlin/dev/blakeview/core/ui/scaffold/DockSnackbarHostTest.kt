package dev.blakeview.core.ui.scaffold

import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-w412dp-h915dp-xxhdpi")
class DockSnackbarHostTest {

    @get:Rule
    val rule = createComposeRule()

    /** Messages such as "24 elementos eliminados" used to be hidden behind the dock. */
    @Test
    fun messagesAreShownAboveTheDock() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val state = remember { SnackbarHostState() }
            LaunchedEffect(Unit) { state.showSnackbar("Aviso") }
            BlakeViewTheme {
                CompositionLocalProvider(LocalDockClearance provides 96.dp) {
                    Scaffold(snackbarHost = { DockSnackbarHost(state) }) {}
                }
            }
        }
        rule.mainClock.advanceTimeBy(1_000)
        val bottom = rule.onNodeWithText("Aviso").getUnclippedBoundsInRoot().bottom
        val screen = rule.onRoot().getUnclippedBoundsInRoot().bottom
        assertTrue(screen - bottom >= 96.dp, "bottom at $bottom of $screen")
    }
}
