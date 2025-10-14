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
import com.ginkage.wearmouse.input.MouseSensorListener.ButtonEvent
import com.ginkage.wearmouse.input.MouseSensorListener.MouseButton
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.google.common.base.Preconditions
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class TouchpadController(ui: Ui?) {
    /** Callback for the UI.  */
    fun interface Ui {
        /** Called when the connection with the current device has been lost.  */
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

    private val ui: Ui
    private val hidDataSender: HidDataSender
    private val pendingEvents: MutableList<ButtonEvent> = ArrayList<ButtonEvent>()

    private var dX = 0f
    private var dY = 0f
    private var dWheel = 0f
    private var leftButton = false
    private var rightButton = false

    private var scheduledFuture: ScheduledFuture<*>? = null
    private var executor: ScheduledThreadPoolExecutor? = null
    private var settings: SettingsUtil? = null

    /** @param ui Callback for receiving the UI updates.
     */
    init {
        this.ui = Preconditions.checkNotNull<Ui>(ui)
        this.hidDataSender = HidDataSender.Companion.getInstance()
    }

    /**
     * Should be called in the Activity's (or Fragment's) onCreate() method.
     *
     * @param context The context to register listener with.
     * @return A gesture listener that should be passed to the
     * [TouchpadGestureDetector]
     * constructor.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onCreate(context: Context): TouchpadGestureDetector.GestureListener {
        hidDataSender.register(context, profileListener)

        settings = SettingsUtil(context)

        if (scheduledFuture == null) {
            val reducedRate = settings!!.getBoolean(SettingKey.Companion.REDUCED_RATE)
            val samplingPeriodUs =
                (if (reducedRate) DATA_RATE_LOW_US else DATA_RATE_HIGH_US).toLong()
            executor = ScheduledThreadPoolExecutor(1)
            scheduledFuture = executor!!.scheduleWithFixedDelay(
                Runnable { this.sendData() }, 0, samplingPeriodUs, TimeUnit.MICROSECONDS
            )
        }

        return TouchpadGestureListener()
    }

    /**
     * Should be called in the Activity's (or Fragment's) onDestroy() method.
     *
     * @param context The context to unregister listener with.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onDestroy(context: Context) {
        if (scheduledFuture != null) {
            executor!!.shutdownNow()
            scheduledFuture!!.cancel(true)
            scheduledFuture = null
        }

        hidDataSender.unregister(context, profileListener)
    }

    /**
     * Should be called when an RSB event is detected.
     *
     * @param delta Movement of the Mouse Wheel.
     */
    fun onRotaryInput(delta: Float) {
        // apply scroll sensitivity if settings available
        val multiplier = if (settings != null) settings!!.scrollSensitivity else 1.0f
        synchronized(pendingEvents) {
            dWheel += delta * multiplier
        }
    }

    private inner class TouchpadGestureListener : TouchpadGestureDetector.GestureListener {
        override fun onLeftDown() {
            sendButtonEvent(MouseButton.Companion.LEFT, true)
        }

        override fun onRightDown() {
            sendButtonEvent(MouseButton.Companion.RIGHT, true)
        }

        override fun onLeftUp() {
            sendButtonEvent(MouseButton.Companion.LEFT, false)
        }

        override fun onRightUp() {
            sendButtonEvent(MouseButton.Companion.RIGHT, false)
        }

        override fun onMove(x: Float, y: Float) {
            // Multiply motion by user-configurable sensitivity before accumulation.
            val sens = if (settings != null) settings!!.sensitivity else 1.0f
            synchronized(pendingEvents) {
                dX += x * sens
                dY += y * sens
            }
        }

        override fun onScroll(wheel: Float) {
            // Multiply scroll by scroll-sensitivity before accumulation.
            val scrollSens = if (settings != null) settings!!.scrollSensitivity else 1.0f
            synchronized(pendingEvents) {
                dWheel += wheel * scrollSens
            }
        }

        fun sendButtonEvent(@MouseButton button: Int, state: Boolean) {
            synchronized(pendingEvents) {
                // Looks like one event is not enough
                val event = ButtonEvent(button, state)
                pendingEvents.add(event)
                pendingEvents.add(event)
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun sendData() {
        val x: Int
        val y: Int
        val wheel: Int
        synchronized(pendingEvents) {
            x = dX.toInt()
            y = dY.toInt()
            wheel = dWheel.toInt()
            dX -= x.toFloat()
            dY -= y.toFloat()
            dWheel -= wheel.toFloat()
            if (!pendingEvents.isEmpty()) {
                val event = pendingEvents.removeAt(0)
                if (event.button == MouseButton.Companion.LEFT) {
                    leftButton = event.state
                } else {
                    rightButton = event.state
                }
            }
        }

        hidDataSender.sendMouse(leftButton, rightButton, false, x, y, wheel)
    }

    companion object {
        private const val TAG = "TouchpadController"

        private const val DATA_RATE_LOW_US = 20000
        private const val DATA_RATE_HIGH_US = 11250
    }
}
