package io.github.barreltong.iris.ui.components

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/** Soft keyboards often delete surrounding text without emitting a Backspace key event. */
internal class TagDeleteInputConnection(target: InputConnection, private val deleteEmpty: () -> Boolean) : InputConnectionWrapper(target, false) {
    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
        if (beforeLength > 0 && afterLength == 0 && deleteEmpty()) true
        else super.deleteSurroundingText(beforeLength, afterLength)

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
        if (beforeLength > 0 && afterLength == 0 && deleteEmpty()) true
        else super.deleteSurroundingTextInCodePoints(beforeLength, afterLength)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TagBackspace(deleteEmpty: () -> Boolean, content: @Composable () -> Unit) {
    val latestDelete by rememberUpdatedState(deleteEmpty)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection =
                    TagDeleteInputConnection(request.createInputConnection(outAttributes)) { latestDelete() }
            })
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}
