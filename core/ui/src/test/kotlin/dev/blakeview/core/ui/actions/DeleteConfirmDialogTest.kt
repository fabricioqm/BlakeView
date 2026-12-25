package dev.blakeview.core.ui.actions

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Deleting cannot be undone, so nothing is deleted without an explicit answer. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-w412dp-h915dp-xxhdpi")
class DeleteConfirmDialogTest {

    @get:Rule
    val rule = createComposeRule()

    private var deleted = 0
    private var dismissed = 0

    private fun show(count: Int, questions: Int = 1) = rule.setContent {
        BlakeViewTheme { DeleteConfirmDialog(count, onConfirm = { deleted++ }, onDismiss = { dismissed++ }, questions = questions) }
    }

    @Test
    fun warnsWhenAndroidWillAskSeveralTimes() {
        show(1_200, questions = 3)
        rule.onNodeWithText("Android te pedirá permiso 3 veces, una por cada parte: acéptalas todas para que se borre todo.").assertExists()
        rule.onNodeWithText("Para que no pregunte, activa «Gestión de multimedia» en Herramientas › Ajustes.").assertExists()
    }

    @Test
    fun oneFileNeedsOneConfirmation() {
        show(1)
        assertEquals(0, deleted)
        rule.onNodeWithText("Eliminar definitivamente").assertIsEnabled().performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun severalFilesAlsoNeedTheBoxTicked() {
        show(24)
        rule.onNodeWithText("¿Eliminar 24 elementos definitivamente?").assertExists()
        rule.onNodeWithText("Eliminar definitivamente").assertIsNotEnabled().performClick()
        assertEquals(0, deleted)
        rule.onNodeWithText("Entiendo que no se podrán recuperar").performClick()
        rule.onNodeWithText("Eliminar definitivamente").assertIsEnabled().performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun cancelDeletesNothing() {
        show(1)
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals(0 to 1, deleted to dismissed)
    }
}
