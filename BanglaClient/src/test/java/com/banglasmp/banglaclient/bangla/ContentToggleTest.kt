package com.banglasmp.banglaclient.bangla

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ContentToggleTest {
    @get:Rule val temp = TemporaryFolder()
    private fun item(file: File) = Installed(ContentType.Mod, file, "Example", "", "", !file.name.endsWith(".disabled"))

    @Test fun disablingAlreadyDisabledModIsIdempotent() {
        val root = temp.newFolder()
        val file = File(root, "example.jar.disabled").apply { writeText("original bytes") }
        assertTrue(Content.setEnabled(root, item(file), false))
        assertEquals("original bytes", file.readText())
        assertFalse(File(root, "example.jar.disabled.disabled").exists())
    }
    @Test fun enableDisableRoundTripPreservesBytes() {
        val root = temp.newFolder()
        val file = File(root, "example.jar").apply { writeText("original bytes") }
        assertTrue(Content.setEnabled(root, item(file), false))
        val disabled = File(root, "example.jar.disabled")
        assertFalse(file.exists())
        assertTrue(Content.setEnabled(root, item(disabled), true))
        assertEquals("original bytes", file.readText())
        assertFalse(disabled.exists())
    }
    @Test fun nameCollisionDoesNotOverwriteEitherFile() {
        val root = temp.newFolder()
        val file = File(root, "example.jar").apply { writeText("first") }
        val disabled = File(root, "example.jar.disabled").apply { writeText("second") }
        assertFalse(Content.setEnabled(root, item(file), false))
        assertEquals("first", file.readText())
        assertEquals("second", disabled.readText())
    }
}
