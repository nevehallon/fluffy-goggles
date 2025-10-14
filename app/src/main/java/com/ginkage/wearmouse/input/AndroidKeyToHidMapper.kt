package com.ginkage.wearmouse.input

import android.view.KeyEvent
import com.ginkage.wearmouse.input.KeyboardHelper.Modifier

/** Maps Android [KeyEvent] data to HID usage identifiers. */
object AndroidKeyToHidMapper {
    data class HidKey(val usage: Int, @Modifier val additionalModifier: Int = Modifier.NONE)

    private val modifierKeys: Map<Int, Int> = mapOf(
        KeyEvent.KEYCODE_SHIFT_LEFT to Modifier.LEFT_SHIFT,
        KeyEvent.KEYCODE_SHIFT_RIGHT to Modifier.RIGHT_SHIFT,
        KeyEvent.KEYCODE_CTRL_LEFT to Modifier.LEFT_CTRL,
        KeyEvent.KEYCODE_CTRL_RIGHT to Modifier.RIGHT_CTRL,
        KeyEvent.KEYCODE_ALT_LEFT to Modifier.LEFT_ALT,
        KeyEvent.KEYCODE_ALT_RIGHT to Modifier.RIGHT_ALT,
        KeyEvent.KEYCODE_META_LEFT to Modifier.LEFT_GUI,
        KeyEvent.KEYCODE_META_RIGHT to Modifier.RIGHT_GUI
    )

    private val fixedKeys: Map<Int, HidKey> = mapOf(
        KeyEvent.KEYCODE_ENTER to HidKey(KeyboardHelper.Key.ENTER),
        KeyEvent.KEYCODE_DPAD_CENTER to HidKey(KeyboardHelper.Key.ENTER),
        KeyEvent.KEYCODE_ESCAPE to HidKey(KeyboardHelper.Key.ESCAPE),
        KeyEvent.KEYCODE_TAB to HidKey(KeyboardHelper.Key.TAB),
        KeyEvent.KEYCODE_SPACE to HidKey(KeyboardHelper.Key.SPACE),
        KeyEvent.KEYCODE_DEL to HidKey(KeyboardHelper.Key.BACKSPACE),
        KeyEvent.KEYCODE_FORWARD_DEL to HidKey(KeyboardHelper.Key.DELETE),
        KeyEvent.KEYCODE_MOVE_HOME to HidKey(KeyboardHelper.Key.HOME),
        KeyEvent.KEYCODE_MOVE_END to HidKey(KeyboardHelper.Key.END),
        KeyEvent.KEYCODE_PAGE_UP to HidKey(KeyboardHelper.Key.PAGE_UP),
        KeyEvent.KEYCODE_PAGE_DOWN to HidKey(KeyboardHelper.Key.PAGE_DOWN),
        KeyEvent.KEYCODE_INSERT to HidKey(KeyboardHelper.Key.INSERT),
        KeyEvent.KEYCODE_DPAD_UP to HidKey(KeyboardHelper.Key.UP),
        KeyEvent.KEYCODE_DPAD_DOWN to HidKey(KeyboardHelper.Key.DOWN),
        KeyEvent.KEYCODE_DPAD_LEFT to HidKey(KeyboardHelper.Key.LEFT),
        KeyEvent.KEYCODE_DPAD_RIGHT to HidKey(KeyboardHelper.Key.RIGHT),
        KeyEvent.KEYCODE_CAPS_LOCK to HidKey(KeyboardHelper.Key.CAPS_LOCK),
        KeyEvent.KEYCODE_SCROLL_LOCK to HidKey(KeyboardHelper.Key.SCROLL_LOCK),
        KeyEvent.KEYCODE_BREAK to HidKey(KeyboardHelper.Key.PAUSE),
        KeyEvent.KEYCODE_SYSRQ to HidKey(KeyboardHelper.Key.PRINT_SCREEN),
        KeyEvent.KEYCODE_NUM_LOCK to HidKey(KeyboardHelper.Key.NUM_LOCK),
        KeyEvent.KEYCODE_F1 to HidKey(KeyboardHelper.Key.F1),
        KeyEvent.KEYCODE_F2 to HidKey(KeyboardHelper.Key.F2),
        KeyEvent.KEYCODE_F3 to HidKey(KeyboardHelper.Key.F3),
        KeyEvent.KEYCODE_F4 to HidKey(KeyboardHelper.Key.F4),
        KeyEvent.KEYCODE_F5 to HidKey(KeyboardHelper.Key.F5),
        KeyEvent.KEYCODE_F6 to HidKey(KeyboardHelper.Key.F6),
        KeyEvent.KEYCODE_F7 to HidKey(KeyboardHelper.Key.F7),
        KeyEvent.KEYCODE_F8 to HidKey(KeyboardHelper.Key.F8),
        KeyEvent.KEYCODE_F9 to HidKey(KeyboardHelper.Key.F9),
        KeyEvent.KEYCODE_F10 to HidKey(KeyboardHelper.Key.F10),
        KeyEvent.KEYCODE_F11 to HidKey(KeyboardHelper.Key.F11),
        KeyEvent.KEYCODE_F12 to HidKey(KeyboardHelper.Key.F12)
    )

    private val shiftedKeys: Map<Int, HidKey> = mapOf(
        KeyEvent.KEYCODE_PLUS to HidKey(0x2E, Modifier.LEFT_SHIFT),
        KeyEvent.KEYCODE_STAR to HidKey(0x25, Modifier.LEFT_SHIFT),
        KeyEvent.KEYCODE_POUND to HidKey(0x20, Modifier.LEFT_SHIFT),
        KeyEvent.KEYCODE_AT to HidKey(0x1F, Modifier.LEFT_SHIFT)
    )

    private val punctuationKeys: Map<Int, HidKey> = mapOf(
        KeyEvent.KEYCODE_MINUS to HidKey(0x2D),
        KeyEvent.KEYCODE_EQUALS to HidKey(0x2E),
        KeyEvent.KEYCODE_LEFT_BRACKET to HidKey(0x2F),
        KeyEvent.KEYCODE_RIGHT_BRACKET to HidKey(0x30),
        KeyEvent.KEYCODE_BACKSLASH to HidKey(0x31),
        KeyEvent.KEYCODE_SEMICOLON to HidKey(0x33),
        KeyEvent.KEYCODE_APOSTROPHE to HidKey(0x34),
        KeyEvent.KEYCODE_GRAVE to HidKey(0x35),
        KeyEvent.KEYCODE_COMMA to HidKey(0x36),
        KeyEvent.KEYCODE_PERIOD to HidKey(0x37),
        KeyEvent.KEYCODE_SLASH to HidKey(0x38)
    )

    private val numpadKeys: Map<Int, HidKey> = mapOf(
        KeyEvent.KEYCODE_NUMPAD_DIVIDE to HidKey(0x54),
        KeyEvent.KEYCODE_NUMPAD_MULTIPLY to HidKey(0x55),
        KeyEvent.KEYCODE_NUMPAD_SUBTRACT to HidKey(0x56),
        KeyEvent.KEYCODE_NUMPAD_ADD to HidKey(0x57),
        KeyEvent.KEYCODE_NUMPAD_ENTER to HidKey(0x58),
        KeyEvent.KEYCODE_NUMPAD_DOT to HidKey(0x63),
        KeyEvent.KEYCODE_NUMPAD_COMMA to HidKey(0x85),
        KeyEvent.KEYCODE_NUMPAD_EQUALS to HidKey(0x67),
        KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN to HidKey(0xB6),
        KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN to HidKey(0xB7)
    )

    fun isModifierKey(keyCode: Int): Boolean = modifierKeys.containsKey(keyCode)

    fun modifierForKeyCode(keyCode: Int): Int? = modifierKeys[keyCode]

    fun metaStateToModifiers(metaState: Int): Int {
        var modifiers = Modifier.NONE
        if (metaState and KeyEvent.META_SHIFT_ON != 0) {
            modifiers = modifiers or Modifier.LEFT_SHIFT
        }
        if (metaState and KeyEvent.META_CTRL_ON != 0) {
            modifiers = modifiers or Modifier.LEFT_CTRL
        }
        if (metaState and KeyEvent.META_ALT_ON != 0) {
            modifiers = modifiers or Modifier.LEFT_ALT
        }
        if (metaState and KeyEvent.META_META_ON != 0) {
            modifiers = modifiers or Modifier.LEFT_GUI
        }
        return modifiers
    }

    fun hidKeyFor(keyCode: Int): HidKey? {
        fixedKeys[keyCode]?.let { return it }
        shiftedKeys[keyCode]?.let { return it }
        punctuationKeys[keyCode]?.let { return it }
        numpadKeys[keyCode]?.let { return it }

        if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            val usage = 0x04 + (keyCode - KeyEvent.KEYCODE_A)
            return HidKey(usage)
        }
        if (keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            val usage = 0x1E + (keyCode - KeyEvent.KEYCODE_1)
            return HidKey(usage)
        }
        if (keyCode == KeyEvent.KEYCODE_0) {
            return HidKey(0x27)
        }
        when (keyCode) {
            KeyEvent.KEYCODE_NUMPAD_0 -> return HidKey(0x62)
            KeyEvent.KEYCODE_NUMPAD_1 -> return HidKey(0x59)
            KeyEvent.KEYCODE_NUMPAD_2 -> return HidKey(0x5A)
            KeyEvent.KEYCODE_NUMPAD_3 -> return HidKey(0x5B)
            KeyEvent.KEYCODE_NUMPAD_4 -> return HidKey(0x5C)
            KeyEvent.KEYCODE_NUMPAD_5 -> return HidKey(0x5D)
            KeyEvent.KEYCODE_NUMPAD_6 -> return HidKey(0x5E)
            KeyEvent.KEYCODE_NUMPAD_7 -> return HidKey(0x5F)
            KeyEvent.KEYCODE_NUMPAD_8 -> return HidKey(0x60)
            KeyEvent.KEYCODE_NUMPAD_9 -> return HidKey(0x61)
        }
        return null
    }

    fun hidKeyForChar(ch: Char): HidKey? {
        if (ch in 'a'..'z') {
            val usage = 0x04 + (ch.code - 'a'.code)
            return HidKey(usage)
        }
        if (ch in 'A'..'Z') {
            val usage = 0x04 + (ch.code - 'A'.code)
            return HidKey(usage, Modifier.LEFT_SHIFT)
        }
        if (ch in '1'..'9') {
            val usage = 0x1E + (ch.code - '1'.code)
            return HidKey(usage)
        }
        if (ch == '0') {
            return HidKey(0x27)
        }
        return when (ch) {
            '\n', '\r' -> HidKey(KeyboardHelper.Key.ENTER)
            '\t' -> HidKey(KeyboardHelper.Key.TAB)
            ' ' -> HidKey(KeyboardHelper.Key.SPACE)
            '-' -> HidKey(0x2D)
            '_' -> HidKey(0x2D, Modifier.LEFT_SHIFT)
            '=' -> HidKey(0x2E)
            '+' -> HidKey(0x2E, Modifier.LEFT_SHIFT)
            '[' -> HidKey(0x2F)
            '{' -> HidKey(0x2F, Modifier.LEFT_SHIFT)
            ']' -> HidKey(0x30)
            '}' -> HidKey(0x30, Modifier.LEFT_SHIFT)
            '\\' -> HidKey(0x31)
            '|' -> HidKey(0x31, Modifier.LEFT_SHIFT)
            ';' -> HidKey(0x33)
            ':' -> HidKey(0x33, Modifier.LEFT_SHIFT)
            '\'' -> HidKey(0x34)
            '"' -> HidKey(0x34, Modifier.LEFT_SHIFT)
            '`' -> HidKey(0x35)
            '~' -> HidKey(0x35, Modifier.LEFT_SHIFT)
            ',' -> HidKey(0x36)
            '<' -> HidKey(0x36, Modifier.LEFT_SHIFT)
            '.' -> HidKey(0x37)
            '>' -> HidKey(0x37, Modifier.LEFT_SHIFT)
            '/' -> HidKey(0x38)
            '?' -> HidKey(0x38, Modifier.LEFT_SHIFT)
            '!' -> HidKey(0x1E, Modifier.LEFT_SHIFT)
            '@' -> HidKey(0x1F, Modifier.LEFT_SHIFT)
            '#' -> HidKey(0x20, Modifier.LEFT_SHIFT)
            '$' -> HidKey(0x21, Modifier.LEFT_SHIFT)
            '%' -> HidKey(0x22, Modifier.LEFT_SHIFT)
            '^' -> HidKey(0x23, Modifier.LEFT_SHIFT)
            '&' -> HidKey(0x24, Modifier.LEFT_SHIFT)
            '*' -> HidKey(0x25, Modifier.LEFT_SHIFT)
            '(' -> HidKey(0x26, Modifier.LEFT_SHIFT)
            ')' -> HidKey(0x27, Modifier.LEFT_SHIFT)
            else -> null
        }
    }
}
