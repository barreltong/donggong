package io.github.barreltong.iris

import android.text.Selection
import android.view.View
import android.view.inputmethod.BaseInputConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.barreltong.iris.ui.components.TagDeleteInputConnection
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SoftBackspaceTest {
    @Test fun softKeyboardDeletionEditsAChipForBothImeProtocols() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val delegate = BaseInputConnection(View(context), true)
        var calls = 0
        val connection = TagDeleteInputConnection(delegate) { calls++; true }
        assertTrue(connection.deleteSurroundingText(1, 0))
        assertTrue(connection.deleteSurroundingTextInCodePoints(1, 0))
        assertEquals(2, calls)
        connection.deleteSurroundingText(0, 1)
        assertEquals(2, calls)
    }

    @Test fun ordinaryTextDeletionStillGoesToTheEditor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val delegate = BaseInputConnection(View(context), true)
        val editable = requireNotNull(delegate.editable)
        editable.append("abc")
        Selection.setSelection(editable, 3)
        val connection = TagDeleteInputConnection(delegate) { false }
        connection.deleteSurroundingText(1, 0)
        assertEquals("ab", editable.toString())
    }
}
