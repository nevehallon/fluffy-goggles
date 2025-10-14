package com.ginkage.wearmouse.ui.input

import android.content.Context
import android.text.InputType
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService
import androidx.core.view.ViewCompat
import com.ginkage.wearmouse.input.HidKeyboardDispatcher

/**
 * Simple focusable surface that exposes an [InputConnection] without holding local text state.
 */
class KeyboardCaptureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var dispatcher: HidKeyboardDispatcher? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        ViewCompat.setAccessibilityDelegate(this, null)
        setOnClickListener {
            requestFocus()
            showKeyboard()
        }
    }

    fun attachDispatcher(dispatcher: HidKeyboardDispatcher) {
        this.dispatcher = dispatcher
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.imeOptions = outAttrs.imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI
    outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        return CaptureInputConnection()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val handled = dispatcher?.sendKeyEvent(event) ?: false
        return handled || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val handled = dispatcher?.sendKeyEvent(event) ?: false
        return handled || super.onKeyUp(keyCode, event)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        dispatcher?.clearState()
    }

    private fun showKeyboard() {
        context.getSystemService<InputMethodManager>()?.showSoftInput(
            this,
            InputMethodManager.SHOW_IMPLICIT
        )
    }

    private inner class CaptureInputConnection : android.view.inputmethod.BaseInputConnection(
        this@KeyboardCaptureView,
        true
    ) {
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            if (text.isNullOrEmpty()) {
                return true
            }
            return dispatcher?.commitText(text) ?: true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            return dispatcher?.deleteSurroundingText(beforeLength, afterLength) ?: true
        }

        override fun sendKeyEvent(event: KeyEvent): Boolean {
            val handled = dispatcher?.sendKeyEvent(event) ?: false
            return handled || super.sendKeyEvent(event)
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            return dispatcher?.performEditorAction(actionCode) ?: true
        }

        override fun finishComposingText(): Boolean {
            dispatcher?.finishComposingText()
            return super.finishComposingText()
        }

        override fun closeConnection() {
            dispatcher?.clearState()
            super.closeConnection()
        }
    }
}
