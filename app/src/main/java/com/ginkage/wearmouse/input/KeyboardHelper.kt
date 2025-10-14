/*
 * Copyright 2018 Google LLC All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.ginkage.wearmouse.input

import androidx.annotation.IntDef
import com.ginkage.wearmouse.bluetooth.KeyboardReport.KeyboardDataSender
import com.google.common.base.Preconditions
import com.google.common.collect.ImmutableMap

/**
 * Helper class that allows sending less key press states, keeps some handy
 * constants and translates
 * characters to scan codes.
 */
class KeyboardHelper(dataSender: KeyboardDataSender?) {
    @Retention(AnnotationRetention.SOURCE)
    @IntDef(
        value = [Modifier.Companion.NONE, Modifier.Companion.LEFT_CTRL, Modifier.Companion.LEFT_SHIFT, Modifier.Companion.LEFT_ALT, Modifier.Companion.LEFT_GUI, Modifier.Companion.RIGHT_CTRL, Modifier.Companion.RIGHT_SHIFT, Modifier.Companion.RIGHT_ALT, Modifier.Companion.RIGHT_GUI
        ]
    )
    annotation class Modifier {
        companion object {
            const val NONE: Int = 0
            const val LEFT_CTRL: Int = (1 shl 0)
            const val LEFT_SHIFT: Int = (1 shl 1)
            const val LEFT_ALT: Int = (1 shl 2)
            const val LEFT_GUI: Int = (1 shl 3)
            const val RIGHT_CTRL: Int = (1 shl 4)
            const val RIGHT_SHIFT: Int = (1 shl 5)
            const val RIGHT_ALT: Int = (1 shl 6)
            const val RIGHT_GUI: Int = (1 shl 7)
        }
    }

    @Retention(AnnotationRetention.SOURCE)
    @IntDef(
        value = [
            Key.Companion.ENTER,
            Key.Companion.ESCAPE,
            Key.Companion.BACKSPACE,
            Key.Companion.TAB,
            Key.Companion.SPACE,
            Key.Companion.CAPS_LOCK,
            Key.Companion.PRINT_SCREEN,
            Key.Companion.SCROLL_LOCK,
            Key.Companion.PAUSE,
            Key.Companion.INSERT,
            Key.Companion.HOME,
            Key.Companion.PAGE_UP,
            Key.Companion.DELETE,
            Key.Companion.END,
            Key.Companion.PAGE_DOWN,
            Key.Companion.RIGHT,
            Key.Companion.LEFT,
            Key.Companion.DOWN,
            Key.Companion.UP,
            Key.Companion.NUM_LOCK,
            Key.Companion.F1,
            Key.Companion.F2,
            Key.Companion.F3,
            Key.Companion.F4,
            Key.Companion.F5,
            Key.Companion.F6,
            Key.Companion.F7,
            Key.Companion.F8,
            Key.Companion.F9,
            Key.Companion.F10,
            Key.Companion.F11,
            Key.Companion.F12
        ]
    )
    annotation class Key {
        companion object {
            const val ENTER: Int = 40
            const val ESCAPE: Int = 41
            const val BACKSPACE: Int = 42
            const val TAB: Int = 43
            const val SPACE: Int = 44
            const val CAPS_LOCK: Int = 57
            const val F1: Int = 58
            const val F2: Int = 59
            const val F3: Int = 60
            const val F4: Int = 61
            const val F5: Int = 62
            const val F6: Int = 63
            const val F7: Int = 64
            const val F8: Int = 65
            const val F9: Int = 66
            const val F10: Int = 67
            const val F11: Int = 68
            const val F12: Int = 69
            const val PRINT_SCREEN: Int = 70
            const val SCROLL_LOCK: Int = 71
            const val PAUSE: Int = 72
            const val INSERT: Int = 73
            const val HOME: Int = 74
            const val PAGE_UP: Int = 75
            const val DELETE: Int = 76
            const val END: Int = 77
            const val PAGE_DOWN: Int = 78
            const val RIGHT: Int = 79
            const val LEFT: Int = 80
            const val DOWN: Int = 81
            const val UP: Int = 82
            const val NUM_LOCK: Int = 83
        }
    }

    private val dataSender: KeyboardDataSender

    /** @param dataSender Interface to send the Keyboard data with.
     */
    init {
        this.dataSender = Preconditions.checkNotNull<KeyboardDataSender>(dataSender)
    }

    /**
     * Send Keyboard data to the connected HID Host device.
     *
     * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
     * @param key1     Scan code of the 1st button that is currently pressed (or 0
     * if none).
     * @param key2     Scan code of the 2nd button that is currently pressed (or 0
     * if none).
     * @param key3     Scan code of the 3rd button that is currently pressed (or 0
     * if none).
     * @param key4     Scan code of the 4th button that is currently pressed (or 0
     * if none).
     * @param key5     Scan code of the 5th button that is currently pressed (or 0
     * if none).
     */
    fun sendKeysDown(
        @Modifier modifier: Int,
        key1: Int,
        key2: Int,
        key3: Int,
        key4: Int,
        key5: Int
    ) {
        sendKeysDown(modifier, key1, key2, key3, key4, key5, 0)
    }

    /**
     * Send Keyboard data to the connected HID Host device.
     *
     * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
     * @param key1     Scan code of the 1st button that is currently pressed (or 0
     * if none).
     * @param key2     Scan code of the 2nd button that is currently pressed (or 0
     * if none).
     * @param key3     Scan code of the 3rd button that is currently pressed (or 0
     * if none).
     * @param key4     Scan code of the 4th button that is currently pressed (or 0
     * if none).
     */
    fun sendKeysDown(@Modifier modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int) {
        sendKeysDown(modifier, key1, key2, key3, key4, 0, 0)
    }

    /**
     * Send Keyboard data to the connected HID Host device.
     *
     * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
     * @param key1     Scan code of the 1st button that is currently pressed (or 0
     * if none).
     * @param key2     Scan code of the 2nd button that is currently pressed (or 0
     * if none).
     * @param key3     Scan code of the 3rd button that is currently pressed (or 0
     * if none).
     */
    fun sendKeysDown(@Modifier modifier: Int, key1: Int, key2: Int, key3: Int) {
        sendKeysDown(modifier, key1, key2, key3, 0, 0, 0)
    }

    /**
     * Send Keyboard data to the connected HID Host device.
     *
     * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
     * @param key1     Scan code of the 1st button that is currently pressed (or 0
     * if none).
     * @param key2     Scan code of the 2nd button that is currently pressed (or 0
     * if none).
     */
    fun sendKeysDown(@Modifier modifier: Int, key1: Int, key2: Int) {
        sendKeysDown(modifier, key1, key2, 0, 0, 0, 0)
    }

    /**
     * Send Keyboard data to the connected HID Host device.
     *
     * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
     * @param key      Scan code of the button that is currently pressed (or 0 if
     * none).
     */
    fun sendKeyDown(@Modifier modifier: Int, key: Int) {
        sendKeysDown(modifier, key, 0, 0, 0, 0, 0)
    }

    /**
     * Send "all keys are not pressed" event to the connected HID Host device.
     *
     * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
     */
    fun sendKeysUp(@Modifier modifier: Int) {
        sendKeysState(modifier, emptyList())
    }

    /**
     * Send a key press event, followed by an immediate release event, for the
     * specified character.
     *
     * @param key Character to send.
     */
    fun sendChar(key: Char) {
        var shift = false
        var code: Int? = keyMap.get(key)
        if (code == null) {
            shift = true
            code = shiftKeyMap.get(key)
            if (code == null) {
                return
            }
        }

        sendKeyDown(if (shift) Modifier.Companion.LEFT_SHIFT else Modifier.Companion.NONE, code)
        sendKeysUp(Modifier.Companion.NONE)
    }

    fun sendKeyPress(@Modifier modifier: Int, @Key key: Int) {
        sendKeyDown(modifier, key)
        sendKeysUp(Modifier.Companion.NONE)
    }

    fun sendKeysState(@Modifier modifier: Int, keys: Collection<Int>) {
        val keyArray = IntArray(6)
        var index = 0
        for (key in keys) {
            if (key == 0) {
                continue
            }
            if (index >= keyArray.size) {
                break
            }
            keyArray[index] = key
            index += 1
        }
        dataSender.sendKeyboard(
            modifier,
            keyArray[0],
            keyArray[1],
            keyArray[2],
            keyArray[3],
            keyArray[4],
            keyArray[5]
        )
    }

    fun sendKeysDown(
        @Modifier modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int
    ) {
        dataSender.sendKeyboard(modifier, key1, key2, key3, key4, key5, key6)
    }

    companion object {
        private val keyMap: MutableMap<Char, Int> = ImmutableMap.Builder<Char, Int>()
            .put('a', 0x04)
            .put('b', 0x05)
            .put('c', 0x06)
            .put('d', 0x07)
            .put('e', 0x08)
            .put('f', 0x09)
            .put('g', 0x0A)
            .put('h', 0x0B)
            .put('i', 0x0C)
            .put('j', 0x0D)
            .put('k', 0x0E)
            .put('l', 0x0F)
            .put('m', 0x10)
            .put('n', 0x11)
            .put('o', 0x12)
            .put('p', 0x13)
            .put('q', 0x14)
            .put('r', 0x15)
            .put('s', 0x16)
            .put('t', 0x17)
            .put('u', 0x18)
            .put('v', 0x19)
            .put('w', 0x1A)
            .put('x', 0x1B)
            .put('y', 0x1C)
            .put('z', 0x1D)
            .put('1', 0x1E)
            .put('2', 0x1F)
            .put('3', 0x20)
            .put('4', 0x21)
            .put('5', 0x22)
            .put('6', 0x23)
            .put('7', 0x24)
            .put('8', 0x25)
            .put('9', 0x26)
            .put('0', 0x27)
            .put(' ', 0x2C)
            .put('-', 0x2D)
            .put('=', 0x2E)
            .put('[', 0x2F)
            .put(']', 0x30)
            .put('\\', 0x31)
            .put(';', 0x33)
            .put('\'', 0x34)
            .put('`', 0x35)
            .put(',', 0x36)
            .put('.', 0x37)
            .put('/', 0x38)
            .build()

        private val shiftKeyMap: MutableMap<Char, Int> = ImmutableMap.Builder<Char, Int>()
            .put('A', 0x04)
            .put('B', 0x05)
            .put('C', 0x06)
            .put('D', 0x07)
            .put('E', 0x08)
            .put('F', 0x09)
            .put('G', 0x0A)
            .put('H', 0x0B)
            .put('I', 0x0C)
            .put('J', 0x0D)
            .put('K', 0x0E)
            .put('L', 0x0F)
            .put('M', 0x10)
            .put('N', 0x11)
            .put('O', 0x12)
            .put('P', 0x13)
            .put('Q', 0x14)
            .put('R', 0x15)
            .put('S', 0x16)
            .put('T', 0x17)
            .put('U', 0x18)
            .put('V', 0x19)
            .put('W', 0x1A)
            .put('X', 0x1B)
            .put('Y', 0x1C)
            .put('Z', 0x1D)
            .put('!', 0x1E)
            .put('@', 0x1F)
            .put('#', 0x20)
            .put('$', 0x21)
            .put('%', 0x22)
            .put('^', 0x23)
            .put('&', 0x24)
            .put('*', 0x25)
            .put('(', 0x26)
            .put(')', 0x27)
            .put('_', 0x2D)
            .put('+', 0x2E)
            .put('{', 0x2F)
            .put('}', 0x30)
            .put('|', 0x31)
            .put(':', 0x33)
            .put('"', 0x34)
            .put('~', 0x35)
            .put('<', 0x36)
            .put('>', 0x37)
            .put('?', 0x38)
            .build()
    }
}
