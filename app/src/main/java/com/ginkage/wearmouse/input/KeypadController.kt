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

import android.Manifest.permission
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.google.common.base.Preconditions

/**
 * Controls the 4-way or 8-way cursor Keypad input behaviour for the
 * corresponding UI.
 */
class KeypadController(context: Context, ui: Ui?, keyNameProvider: KeyNameProvider?) {
    /** Callback for the UI.  */
    interface Ui {
        /** Display the hint on how to use the Keypad mode.  */
        fun showUsageHint()

        /** Show the big red "press to exit" button.  */
        fun showDismissOverlay()

        /** Set the "joystick" pointer position to the specified coordinates.  */
        fun setPointerPosition(x: Float, y: Float)

        /** Reset the "joystick" pointer position to center.  */
        fun resetPointerPosition()

        /**
         * Update the UI, adding the text label in the keypad center, and switching
         * between 4-way
         * and 8-way styles.
         *
         * @param text   Text label to display in the center of the keypad.
         * @param is8Way `true` if the UI should show 8-way keypad, `false`
         * if 4-way.
         */
        fun setCenterText(text: String?, is8Way: Boolean)

        /** Called when the connection with the current device has been lost.  */
        fun onDeviceDisconnected()
    }

    /** Interface for providing the localized key names.  */
    interface KeyNameProvider {
        /**
         * Get the localized name for the specified key.
         *
         * @param scanCode The key we need a name for.
         * @return The localized key name.
         */
        fun getKeyName(scanCode: Int): String?
    }

    private val keyState = intArrayOf(NONE, NONE)

    private val profileListener: ProfileListener = object : ProfileListener {
        @MainThread
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) {
                ui!!.onDeviceDisconnected()
            }
        }

        @MainThread
        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                ui!!.onDeviceDisconnected()
            }
        }

        @MainThread
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
        }
    }

    private val ui: Ui = Preconditions.checkNotNull<Ui>(ui)
    private val keyNameProvider: KeyNameProvider
    private val settings: SettingsUtil
    private val hidDataSender: HidDataSender
    private val keyboardHelper: KeyboardHelper

    private var touchArea = 0
    private var swipeArea = 0
    private var m8Way = false

    /**
     * @param context         The context to retrieve shared preferences with.
     * @param ui              Callback for receiving the UI updates.
     * @param keyNameProvider Provider of the localized key names.
     */
    init {
        this.keyNameProvider = Preconditions.checkNotNull<KeyNameProvider>(keyNameProvider)
        this.settings = SettingsUtil(context)
        this.hidDataSender = HidDataSender.Companion.getInstance()
        this.keyboardHelper = KeyboardHelper(hidDataSender)
    }

    /**
     * Should be called in the Activity's (or Fragment's) onCreate() method.
     *
     * @param context The context to register listener with.
     * @return A gesture listener that should be passed to the
     * [KeypadGestureDetector]
     * constructor.
     */
    fun onCreate(context: Context): KeypadGestureDetector.GestureListener {
        hidDataSender.register(context, profileListener)
        return KeypadGestureListener()
    }

    /** Should be called in the Activity's (or Fragment's) onResume() method.  */
    fun onResume() {
        m8Way = settings.getBoolean(SettingKey.Companion.CURSOR_8_WAY)
        ui.setCenterText("", m8Way)
        touchArea = CENTER_AREA
        swipeArea = CENTER_AREA
        sendKeyState()
    }

    /**
     * Should be called in the Activity's (or Fragment's) onDestroy() method.
     *
     * @param context The context to unregister listener with.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onDestroy(context: Context) {
        hidDataSender.unregister(context, profileListener)
    }

    /**
     * Should be called when an RSB event is detected.
     *
     * @param delta Movement of the Mouse Wheel.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onRotaryInput(delta: Float) {
        hidDataSender.sendMouse(
            left = false, right = false,
            middle = false,
            dX = 0,
            dY = 0,
            dWheel = delta.toInt()
        )
    }

    private val swipeKey: Int
        get() = Companion.swipeKey[fourWay[swipeArea]]

    private fun sendKeyPress(key: Int) {
        keyboardHelper.sendKeyDown(KeyboardHelper.Modifier.Companion.NONE, key)
        keyboardHelper.sendKeysUp(KeyboardHelper.Modifier.Companion.NONE)
    }

    private fun sendKeyState() {
        var index = 0

        if (touchArea >= 0) {
            keyState[index++] = pressKey[fourWay[touchArea]]
            if (m8Way && eightWay[touchArea] >= 0) {
                keyState[index++] = pressKey[eightWay[touchArea]]
            }
        }

        while (index < keyState.size) {
            keyState[index++] = NONE
        }

        keyboardHelper.sendKeysDown(
            KeyboardHelper.Modifier.Companion.NONE,
            keyState[0],
            keyState[1]
        )
    }

    private inner class KeypadGestureListener : KeypadGestureDetector.GestureListener {
        override fun onCenterLongPress() {
            ui.showDismissOverlay()
        }

        override fun onCenterSingleTap() {
            ui.showUsageHint()
        }

        override fun onCenterDoubleTap() {
            sendKeyPress(KeyboardHelper.Key.Companion.ENTER)
        }

        override fun onAreaTouchDown(x: Float, y: Float, area: Int) {
            if (area != touchArea && swipeArea == CENTER_AREA) {
                touchArea = area
                sendKeyState()
            }
            ui.setPointerPosition(x, y)
        }

        override fun onAreaSwipe(area: Int) {
            if (area != swipeArea) {
                swipeArea = area
                // When a swipe in the center area is detected, keypad forcefully switches to
                // the
                // 4-way cursor.
                ui.setCenterText(
                    if (area == CENTER_AREA) "" else keyNameProvider.getKeyName(
                        this@KeypadController.swipeKey
                    ),
                    m8Way && area == CENTER_AREA
                )
            }
        }

        override fun onTouchUp() {
            if (swipeArea != CENTER_AREA) {
                sendKeyPress(this@KeypadController.swipeKey)
            } else {
                touchArea = CENTER_AREA
                sendKeyState()
            }
            ui.setCenterText("", m8Way)
            ui.resetPointerPosition()
        }
    }

    companion object {
        private const val CENTER_AREA = -1
        private const val NONE = 0

        // The keypad's outer circle can be imagined as divided into 16 equal sectors
        // (each one having a
        // size of pi/8), numbered counter-clockwise from 0 to 15, each one
        // corresponding to either a
        // sector of the 4-way cursor, or 8-way, or both. Arrays sFourWay and sEightWay
        // are indexed with
        // the sector number and contain indices in sPressKey and sSwipeKey arrays that
        // contain the key
        // (or keys) that will be sent when that area is pressed (or swiped into).
        // In both 4-way and 8-way modes, this key will be pressed.
        private val fourWay = intArrayOf(3, 3, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3)

        // In the 8-way mode, this key will be pressed as well.
        private val eightWay = intArrayOf(-1, 0, 3, -1, -1, 1, 0, -1, -1, 2, 1, -1, -1, 3, 2, -1)

        // Zones are mapped in the order "top", "left", "bottom", "right".
        private val pressKey = intArrayOf(
            KeyboardHelper.Key.Companion.UP,
            KeyboardHelper.Key.Companion.LEFT,
            KeyboardHelper.Key.Companion.DOWN,
            KeyboardHelper.Key.Companion.RIGHT
        )

        // Key to press on a swipe from center.
        private val swipeKey = intArrayOf(
            KeyboardHelper.Key.Companion.ESCAPE,
            KeyboardHelper.Key.Companion.BACKSPACE,
            KeyboardHelper.Key.Companion.TAB,
            KeyboardHelper.Key.Companion.SPACE
        )
    }
}
