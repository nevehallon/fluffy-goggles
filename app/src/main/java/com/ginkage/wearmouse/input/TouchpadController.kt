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
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.input.MouseSensorListener.ButtonEvent
import com.ginkage.wearmouse.input.MouseSensorListener.MouseButton
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.google.common.base.Preconditions
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class TouchpadController(ui: Ui?) {
    /** Callback for the UI. */
    fun interface Ui {
        /** Called when the connection with the current device has been lost. */
        fun onDeviceDisconnected()
    }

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
    private val hidDataSender: HidDataSender = HidDataSender.getInstance()
    private val pendingEvents: MutableList<ButtonEvent> = ArrayList()

    private var dX = 0f
    private var dY = 0f
    private var dWheel = 0f
    private var dHWheel = 0f  // Horizontal wheel
    private var dPinchZoom = 0f  // Separate accumulator for pinch zoom
    private var leftButton = false
    private var rightButton = false
    private var lastLeftButtonSent = false
    private var lastRightButtonSent = false

    private var scheduledFuture: ScheduledFuture<*>? = null
    private var executor: ScheduledThreadPoolExecutor? = null
    private var settings: SettingsUtil? = null

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onCreate(context: Context): TouchpadGestureDetector.GestureListener {
        hidDataSender.register(context, profileListener)
        settings = SettingsUtil(context)

        if (scheduledFuture == null) {
            val reducedRate = settings!!.getBoolean(SettingKey.REDUCED_RATE)
            val samplingPeriodUs =
                (if (reducedRate) DATA_RATE_LOW_US else DATA_RATE_HIGH_US).toLong()
            executor = ScheduledThreadPoolExecutor(1)
            scheduledFuture = executor!!.scheduleWithFixedDelay(
                { this.sendData() }, 0, samplingPeriodUs, TimeUnit.MICROSECONDS
            )
        }

        return TouchpadGestureListener()
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onDestroy(context: Context) {
        if (scheduledFuture != null) {
            executor!!.shutdownNow()
            scheduledFuture!!.cancel(true)
            scheduledFuture = null
        }
        hidDataSender.unregister(context, profileListener)
    }

    fun onRotaryInput(delta: Float) {
        val multiplier = if (settings != null) settings!!.scrollSensitivity else 1.0f
        synchronized(pendingEvents) {
            dWheel += delta * multiplier
        }
    }

    private inner class TouchpadGestureListener : TouchpadGestureDetector.GestureListener {
        override fun onLeftDown() {
            sendButtonEvent(MouseButton.LEFT, true)
        }

        override fun onRightDown() {
            sendButtonEvent(MouseButton.RIGHT, true)
        }

        override fun onLeftUp() {
            sendButtonEvent(MouseButton.LEFT, false)
        }

        override fun onRightUp() {
            sendButtonEvent(MouseButton.RIGHT, false)
        }

        override fun onMove(dX: Float, dY: Float) {
            val sens = if (settings != null) settings!!.sensitivity else 1.0f
            synchronized(pendingEvents) {
                this@TouchpadController.dX += dX * sens
                this@TouchpadController.dY += dY * sens
            }
        }

        override fun onScroll(dWheel: Float) {
            val scrollSens = if (settings != null) settings!!.scrollSensitivity else 1.0f
            synchronized(pendingEvents) {
                this@TouchpadController.dWheel += dWheel * scrollSens
            }
        }

        override fun onHorizontalScroll(dHWheel: Float) {
            val scrollSens = if (settings != null) settings!!.scrollSensitivity else 1.0f
            synchronized(pendingEvents) {
                this@TouchpadController.dHWheel += dHWheel * scrollSens
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        override fun onThreeFingerSwipe(
            direction: TouchpadGestureDetector.SwipeDirection,
            distance: Float
        ) {
            Log.d(TAG, "Three-finger swipe detected: $direction, distance: $distance")

            // Example implementation: Map to browser navigation
            // You can customize these mappings based on your needs
            when (direction) {
                TouchpadGestureDetector.SwipeDirection.LEFT -> {
                    // Browser back: Alt + Left Arrow
                    sendKeyboardShortcut(0x04, 0x50) // Alt + Left
                }
                TouchpadGestureDetector.SwipeDirection.RIGHT -> {
                    // Browser forward: Alt + Right Arrow
                    sendKeyboardShortcut(0x04, 0x4F) // Alt + Right
                }
                TouchpadGestureDetector.SwipeDirection.UP -> {
                    // Could map to Mission Control / Task View
                    Log.d(TAG, "Three-finger swipe up - implement desired action")
                }
                TouchpadGestureDetector.SwipeDirection.DOWN -> {
                    // Could map to Show Desktop
                    Log.d(TAG, "Three-finger swipe down - implement desired action")
                }
            }
        }

        override fun onPinchZoom(scaleFactor: Float) {
            // Accumulate pinch zoom amount
            // scaleFactor > 1.0 = zoom in (scroll up with Ctrl)
            // scaleFactor < 1.0 = zoom out (scroll down with Ctrl)
            val zoomAmount = (scaleFactor - 1.0f) * 15.0f // Increased sensitivity

            synchronized(pendingEvents) {
                dPinchZoom += zoomAmount
            }

            Log.d(TAG, "Pinch zoom: scale=$scaleFactor, amount=$zoomAmount, accumulated=$dPinchZoom")
        }

        override fun onTwoFingerDoubleTap() {
            Log.d(TAG, "Two-finger double-tap detected (no action)")
        }

        override fun onFourFingerTap() {
            Log.d(TAG, "Four-finger tap detected")
            // Example: Send Windows key or similar
        }

        private fun sendButtonEvent(@MouseButton button: Int, state: Boolean) {
            synchronized(pendingEvents) {
                val event = ButtonEvent(button, state)
                pendingEvents.add(event)
                pendingEvents.add(event)
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        private fun sendKeyboardShortcut(modifier: Int, key: Int) {
            // Send key press
            hidDataSender.sendKeyboard(modifier, key, 0, 0, 0, 0, 0)
            // Send key release (small delay happens naturally in next cycle)
            Thread {
                Thread.sleep(50) // 50ms delay
                hidDataSender.sendKeyboard(0, 0, 0, 0, 0, 0, 0)
            }.start()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun sendData() {
        val x: Int
        val y: Int
        val wheel: Int
        val hWheel: Int
        val pinchZoom: Int

        synchronized(pendingEvents) {
            x = dX.toInt()
            y = dY.toInt()
            wheel = dWheel.toInt()
            hWheel = dHWheel.toInt()
            pinchZoom = dPinchZoom.toInt()

            dX -= x.toFloat()
            dY -= y.toFloat()
            dWheel -= wheel.toFloat()
            dHWheel -= hWheel.toFloat()
            dPinchZoom -= pinchZoom.toFloat()

            if (!pendingEvents.isEmpty()) {
                val event = pendingEvents.removeAt(0)
                if (event.button == MouseButton.LEFT) {
                    leftButton = event.state
                } else {
                    rightButton = event.state
                }
            }
        }

        if (pinchZoom != 0) {
            val previousLeft = lastLeftButtonSent
            val previousRight = lastRightButtonSent

            hidDataSender.sendKeyboard(0x01, 0, 0, 0, 0, 0, 0) // Press Left Ctrl
            hidDataSender.sendMouse(previousLeft, previousRight, false, 0, 0, pinchZoom, 0)
            hidDataSender.sendKeyboard(0, 0, 0, 0, 0, 0, 0) // Release modifiers

            Log.d(TAG, "Sent Ctrl+Wheel for pinch zoom: $pinchZoom")
        }

        hidDataSender.sendMouse(leftButton, rightButton, false, x, y, wheel, hWheel)
        lastLeftButtonSent = leftButton
        lastRightButtonSent = rightButton
    }

    companion object {
        private const val TAG = "TouchpadController"
        private const val DATA_RATE_LOW_US = 20000
        private const val DATA_RATE_HIGH_US = 11250
    }
}
