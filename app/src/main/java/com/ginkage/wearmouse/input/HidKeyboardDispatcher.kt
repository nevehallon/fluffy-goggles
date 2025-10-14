package com.ginkage.wearmouse.input

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import com.ginkage.wearmouse.input.AndroidKeyToHidMapper.HidKey
import com.ginkage.wearmouse.input.KeyboardHelper.Modifier

/** Bridges IME interactions to HID keyboard reports. */
class HidKeyboardDispatcher(private val keyboardHelper: KeyboardHelper) {

    private val pressedUsages = LinkedHashSet<Int>()
    @Modifier
    private var activeModifiers: Int = Modifier.NONE

    fun clearState() {
        pressedUsages.clear()
        activeModifiers = Modifier.NONE
        keyboardHelper.sendKeysState(activeModifiers, pressedUsages)
    }

    fun commitText(text: CharSequence): Boolean {
        if (text.isEmpty()) {
            return true
        }
        for (ch in text) {
            val mapped = AndroidKeyToHidMapper.hidKeyForChar(ch)
            if (mapped != null) {
                tapUsage(mapped)
            } else {
                keyboardHelper.sendChar(ch)
            }
        }
        return true
    }

    fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        repeat(beforeLength.coerceAtLeast(0)) {
            tapUsage(HidKey(KeyboardHelper.Key.BACKSPACE))
        }
        repeat(afterLength.coerceAtLeast(0)) {
            tapUsage(HidKey(KeyboardHelper.Key.DELETE))
        }
        return true
    }

    @Suppress("DEPRECATION")
    fun sendKeyEvent(event: KeyEvent): Boolean {
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> handleKeyDown(event)
            KeyEvent.ACTION_UP -> handleKeyUp(event)
            KeyEvent.ACTION_MULTIPLE -> handleMultiple(event)
            else -> false
        }
    }

    fun performEditorAction(actionId: Int): Boolean {
        return when (actionId) {
            EditorInfo.IME_ACTION_DONE,
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_NULL -> {
                tapUsage(HidKey(KeyboardHelper.Key.ENTER))
                true
            }

            EditorInfo.IME_ACTION_NEXT -> {
                tapUsage(HidKey(KeyboardHelper.Key.TAB))
                true
            }

            EditorInfo.IME_ACTION_PREVIOUS -> {
                tapUsage(HidKey(KeyboardHelper.Key.TAB, Modifier.LEFT_SHIFT))
                true
            }

            else -> false
        }
    }

    fun finishComposingText(): Boolean {
        return true
    }

    private fun handleKeyDown(event: KeyEvent): Boolean {
        if (event.isCanceled) {
            return false
        }
        val keyCode = event.keyCode
        if (AndroidKeyToHidMapper.isModifierKey(keyCode)) {
            val bit = AndroidKeyToHidMapper.modifierForKeyCode(keyCode) ?: return false
            if (activeModifiers and bit == 0) {
                (activeModifiers or bit).also { activeModifiers = it }
                emitState()
            }
            return true
        }

        val hidKey = AndroidKeyToHidMapper.hidKeyFor(keyCode) ?: return false
        pressedUsages.add(hidKey.usage)
        (AndroidKeyToHidMapper.metaStateToModifiers(event.metaState) or hidKey.additionalModifier).also { transientModifiers ->
            emitState(transientModifiers)
        }
        return true
    }

    private fun handleKeyUp(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (AndroidKeyToHidMapper.isModifierKey(keyCode)) {
            val bit = AndroidKeyToHidMapper.modifierForKeyCode(keyCode) ?: return false
            if (activeModifiers and bit != 0) {
                (activeModifiers and bit.inv()).let { activeModifiers = it }
                emitState()
            }
            return true
        }

        val hidKey = AndroidKeyToHidMapper.hidKeyFor(keyCode) ?: return false
        pressedUsages.remove(hidKey.usage)
        emitState()
        return true
    }

    @Suppress("DEPRECATION")
    private fun handleMultiple(event: KeyEvent): Boolean {
        val chars = event.characters
        if (!chars.isNullOrEmpty()) {
            return commitText(chars)
        }
        return false
    }

    private fun tapUsage(hidKey: HidKey) {
        val snapshot = ArrayList(pressedUsages)
        snapshot.add(hidKey.usage)
        (activeModifiers or hidKey.additionalModifier).let { mod ->
            keyboardHelper.sendKeysState(mod, snapshot)
        }
        keyboardHelper.sendKeysState(activeModifiers, pressedUsages)
    }

    private fun emitState(@Modifier transientModifier: Int = Modifier.NONE) {
        (activeModifiers or transientModifier).let { mod ->
            keyboardHelper.sendKeysState(mod, pressedUsages)
        }
    }

    companion object {
        internal const val HID_DELETE_FORWARD: Int = KeyboardHelper.Key.DELETE
    }
}
