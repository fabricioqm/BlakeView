package dev.blakeview.feature.viewer.editor

import kotlin.test.Test
import kotlin.test.assertEquals

class EditedNamesTest {

    private val base = "VID_20241005_123456"

    @Test
    fun `saved files are named after the original and numbered from the second one`() {
        assertEquals("${base}_editado.mp4", EditedNames.unique(base, EditedNames.VIDEO, emptySet()))
        assertEquals(
            "${base}_editado_2.mp4",
            EditedNames.unique(base, EditedNames.VIDEO, setOf("${base}_editado.mp4")),
        )
        assertEquals(
            "${base}_editado_3.mp4",
            EditedNames.unique(base, EditedNames.VIDEO, setOf("${base}_editado.mp4", "${base}_editado_2.mp4", "${base}_audio.m4a")),
        )
        assertEquals("${base}_audio.m4a", EditedNames.unique(base, EditedNames.AUDIO, setOf("${base}_editado.mp4")))
        assertEquals("${base}_audio_2.m4a", EditedNames.unique(base, EditedNames.AUDIO, setOf("${base}_AUDIO.M4A")))
        assertEquals("${base}_editado.jpg", EditedNames.unique(base, EditedNames.PHOTO_JPEG, setOf("${base}_editado.png")))
        // A gap left by a deleted copy is reused.
        assertEquals("${base}_editado_2.mp4", EditedNames.unique(base, EditedNames.VIDEO, setOf("${base}_editado.mp4", "${base}_editado_3.mp4")))
    }

    @Test
    fun `editing an edited copy does not pile up suffixes`() {
        assertEquals(base, EditedNames.base("${base}_editado"))
        assertEquals(base, EditedNames.base("${base}_editado_4"))
        assertEquals(base, EditedNames.base("${base}_audio_2"))
        assertEquals("Vacaciones 2024", EditedNames.base(" Vacaciones 2024 "))
        assertEquals("video", EditedNames.base(""))
        assertEquals("foto", EditedNames.base("_editado", fallback = "foto"))
        assertEquals(120, EditedNames.base("x".repeat(400)).length)
    }
}
