package dev.blakeview.core.ui.actions

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.blakeview.core.data.operations.DeleteSummary
import dev.blakeview.core.data.operations.OperationProgress
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** While deleting, and if it stops halfway, the user must know how many files are gone. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-w412dp-h915dp-xxhdpi")
class DeleteProgressTest {

    @get:Rule
    val rule = createComposeRule()

    private fun deleting(done: Int, total: Int, leftMs: Long? = null, question: OperationProgress.Question? = null) =
        OperationProgress(OperationProgress.Kind.DELETE, done, total, leftMs, question)

    private fun photos(count: Int) = List(count) {
        MediaItem(
            id = it.toLong(), uri = "content://media/$it", displayName = "IMG_$it.jpg", relativePath = "DCIM/Camera/",
            volumeName = "external_primary", bucketId = 1, bucketName = "Camera", mimeType = "image/jpeg",
            type = MediaType.IMAGE, category = MediaCategory.CAMERA, size = 1, width = 1, height = 1, orientation = 0,
            durationMs = 0, dateTakenMs = 1, dateAddedMs = 1, dateModifiedMs = 1, isFavorite = false,
        )
    }

    @Test
    fun showsTheCounterAndTheTimeLeft() {
        rule.setContent { BlakeViewTheme { DeleteProgressDialog(deleting(350, 1_200, leftMs = 42_000)) } }
        rule.onNodeWithText("Eliminando…").assertExists()
        rule.onNodeWithText("350 de 1200 · 29 %").assertExists()
        rule.onNodeWithText("Quedan unos 45 segundos").assertExists()
    }

    @Test
    fun saysWhichPartAndroidIsAskingAbout() {
        rule.setContent {
            BlakeViewTheme { DeleteProgressDialog(deleting(400, 1_200, question = OperationProgress.Question(2, 3))) }
        }
        rule.onNodeWithText("Android te pide permiso (parte 2 de 3): acéptalo para seguir").assertExists()
    }

    @Test
    fun aQuickDeletionShowsNothing() {
        rule.mainClock.autoAdvance = false
        rule.setContent { BlakeViewTheme { DeleteProgressLayer(deleting(0, 20)) } }
        rule.mainClock.advanceTimeBy(200)
        rule.onNodeWithText("Eliminando…").assertDoesNotExist()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Eliminando…").assertExists()
    }

    @Test
    fun theTimeIsRoundedUp() {
        lateinit var said: List<String>
        rule.setContent {
            val res = LocalResources.current
            said = listOf(900L, 5_001L, 56_000L, 61_000L, 121_000L).map { timeLeft(res, it) }
        }
        rule.waitForIdle()
        assertEquals(
            listOf(
                "Quedan unos segundos", "Quedan unos 10 segundos", "Queda alrededor de 1 minuto",
                "Quedan unos 2 minutos", "Quedan unos 3 minutos",
            ),
            said,
        )
    }

    @Test
    fun aStoppedDeletionGivesTheExactNumbers() {
        var retried = 0
        var closed = 0
        rule.setContent {
            BlakeViewTheme { DeleteSummaryDialog(DeleteSummary(400, photos(800), cancelled = true), { retried++ }, { closed++ }) }
        }
        rule.onNodeWithText("Se han borrado 400 de 1200").assertExists()
        rule.onNodeWithText("El borrado se canceló antes de terminar. Quedan 800 elementos en tu teléfono, sin cambios.").assertExists()
        rule.onNodeWithText("Borrar los que faltan").performClick()
        rule.onNodeWithText("Cerrar").performClick()
        assertEquals(1 to 1, retried to closed)
    }

    @Test
    fun sayingThatNothingWasDeleted() {
        rule.setContent { BlakeViewTheme { DeleteSummaryDialog(DeleteSummary(0, photos(1), cancelled = false), {}, {}) } }
        rule.onNodeWithText("No se ha borrado nada").assertExists()
        rule.onNodeWithText("Android no ha podido borrar algunos archivos. Queda 1 elemento en tu teléfono, sin cambios.").assertExists()
        rule.onNodeWithText("Volver a intentarlo").assertExists()
    }
}
