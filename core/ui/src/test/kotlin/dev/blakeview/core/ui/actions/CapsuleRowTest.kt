package dev.blakeview.core.ui.actions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** With large text the last action (delete a video, "more" in a selection) had no room and vanished. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "es-w412dp-h915dp-xhdpi")
class CapsuleRowTest {

    @get:Rule
    val rule = createComposeRule()

    private val labels = listOf("Compartir", "Editar", "Favorito", "Información", "Eliminar")
    private val pressed = mutableListOf<String>()

    private fun widths(available: Dp, fontScale: Float): List<Dp> {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, fontScale)) {
                BlakeViewTheme {
                    Box(Modifier.width(available)) {
                        CapsuleRow { labels.forEach { CapsuleAction(Icons.Outlined.Info, it) { pressed += it } } }
                    }
                }
            }
        }
        return labels.map { rule.onNodeWithText(it).getUnclippedBoundsInRoot().width }
    }

    @Test
    fun everyActionCanBePressedOnANarrowScreenWithLargeText() {
        val widths = widths(available = 344.dp, fontScale = 1.5f)
        assertTrue(widths.all { it >= 40.dp }, "$widths")
        assertTrue(widths.fold(0.dp) { sum, it -> sum + it } <= 344.dp, "$widths")
        labels.forEach { rule.onNodeWithText(it).performClick() }
        assertEquals(labels, pressed)
    }

    @Test
    fun nothingShrinksWhenThereIsRoom() {
        val widths = widths(available = 412.dp, fontScale = 1f)
        assertTrue(widths[3] > widths[1], "each one keeps its own width: $widths")
    }
}
