package dev.blakeview.feature.viewer.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The size tool as it is used: a percentage, or the pixels of one side. */
@RunWith(RobolectricTestRunner::class)
class SizePanelTest {
    @get:Rule val rule = createComposeRule()

    private var full by mutableStateOf(PixelSize(1920, 1080))
    private var scale by mutableDoubleStateOf(1.0)

    @Before
    fun show() = rule.setContent {
        SizePanel(full = full, scale = scale, originalBytes = 85_000_000, estimatedBytes = 24_000_000, onScale = { scale = it })
    }

    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))

    @Test
    fun aPercentageReducesBothSides() {
        rule.onNodeWithText("50 %").performClick()
        assertEquals(0.5, scale, 0.0)
        rule.onNodeWithText("960").assertIsDisplayed()
        rule.onNodeWithText("540").assertIsDisplayed()
        rule.onNodeWithText("Original").performClick()
        assertEquals(1.0, scale, 0.0)
        rule.onNodeWithText("Elige cuánto reducirlo").assertIsDisplayed()
    }

    @Test
    fun typingTheWidthWorksOutTheHeight() {
        rule.onNodeWithText("1920").performClick()
        field("Ancho").performTextReplacement("1280")
        field("Alto").assertTextContains("720")
        field("%").assertTextContains("67")
        rule.onNodeWithText("Quedará en 1280 × 720 píxeles.").assertIsDisplayed()
        rule.onNodeWithText("Aplicar").performClick()
        assertEquals(PixelSize(1280, 720), Downscale.size(full, scale))
    }

    @Test
    fun theOtherSidesCanBeTypedInTheSameDialog() {
        rule.onNodeWithText("1920").performClick()
        field("Alto").performTextReplacement("540")
        field("Ancho").assertTextContains("960")
        field("%").performTextReplacement("25")
        field("Ancho").assertTextContains("480")
        field("Alto").assertTextContains("270")
        rule.onNodeWithText("Aplicar").performClick()
        assertEquals(0.25, scale, 0.0)
    }

    @Test
    fun aLargerSizeIsRefusedAndExplained() {
        rule.onNodeWithText("1080").performClick()
        field("Alto").performTextReplacement("2160")
        rule.onNodeWithText("Alto permitido, en píxeles: de 16 a 1080.").assertIsDisplayed()
        rule.onNodeWithText("Aplicar").assertIsNotEnabled()
        field("Alto").performTextReplacement("1080")
        rule.onNodeWithText("Aplicar").assertIsEnabled()
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals(1.0, scale, 0.0)
    }

    @Test
    fun aTinyPictureExplainsThatItCannotBeReduced() {
        full = PixelSize(20, 16)
        rule.onNodeWithText("La imagen mide 20 × 16 píxeles y ya no se puede hacer más pequeña.").assertIsDisplayed()
    }

    @Test
    fun verySmallSizesAreAllowedWithAWarning() {
        rule.onNodeWithText("25 %").performClick()
        rule.onNodeWithText(WARNING).assertDoesNotExist()
        rule.onNodeWithText("270").performClick()
        field("Alto").performTextReplacement("90")
        rule.onNodeWithText("Quedará en 160 × 90 píxeles.").assertIsDisplayed()
        rule.onNodeWithText(WARNING).assertIsDisplayed()
        rule.onNodeWithText("Aplicar").assertIsEnabled().performClick()
        assertEquals(PixelSize(160, 90), Downscale.size(full, scale))
        rule.onNodeWithText(WARNING).assertIsDisplayed()
        rule.onNodeWithText("50 %").performClick()
        rule.onNodeWithText(WARNING).assertDoesNotExist()
    }

    private companion object {
        const val WARNING = "Con menos de 144 píxeles se verá muy borroso, y según el teléfono puede dar error al guardar o salir más grande."
    }
}
