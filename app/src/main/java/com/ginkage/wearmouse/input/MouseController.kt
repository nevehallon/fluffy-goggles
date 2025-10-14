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
import android.provider.Settings
import android.view.MotionEvent
import android.view.Surface
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode
import com.ginkage.wearmouse.input.MouseSensorListener.MouseButton
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.ginkage.wearmouse.sensors.SensorService
import com.ginkage.wearmouse.sensors.SensorServiceConnection
import com.ginkage.wearmouse.sensors.SensorServiceConnection.ConnectionListener
import com.google.common.base.Preconditions

/** Controls the sensor-based Mouse input behaviour for the corresponding UI.  */
class MouseController(context: Context, ui: Ui?) {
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
    private val settings: SettingsUtil
    private val hidDataSender: HidDataSender
    private val sensorListener: MouseSensorListener
    private val connection: SensorServiceConnection

    /**
     * @param context Activity this controller is bound to.
     * @param ui      Callback for receiving the UI updates.
     */
    init {
        this.ui = Preconditions.checkNotNull<Ui>(ui)
        this.settings = SettingsUtil(context)
        this.hidDataSender = HidDataSender.Companion.getInstance()
        this.sensorListener = MouseSensorListener(hidDataSender)
        this.connection =
            SensorServiceConnection(context, ConnectionListener { service: SensorService? ->
                this.onServiceConnected(
                    service!!
                )
            })
    }

    /**
     * Should be called in the Activity's (or Fragment's) onCreate() method.
     *
     * @param context The context to register listener with.
     */
    fun onCreate(context: Context) {
        sensorListener.onCreate()
        hidDataSender.register(context, profileListener)
    }

    /** Should be called in the Activity's (or Fragment's) onStart() method.  */
    fun onStart() {
        connection.bind()
    }

    /** Should be called in the Activity's (or Fragment's) onStop() method.  */
    fun onStop() {
        connection.unbind()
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
     * Should be called from a Mouse Button View's OnTouchListener callback.
     *
     * @param leftButton `true` if the event came from the Left mouse button,
     * `false` if
     * it was from the right one.
     * @param event      Touch event to react to.
     */
    fun onTouch(event: MotionEvent, leftButton: Boolean) {
        val action = event.getActionMasked()
        @MouseButton val button: Int =
            if (leftButton) MouseButton.Companion.LEFT else MouseButton.Companion.RIGHT
        if (action == MotionEvent.ACTION_DOWN) {
            sendButtonEvent(button, true)
        } else if (action == MotionEvent.ACTION_UP) {
            sendButtonEvent(button, false)
        }
    }

    /**
     * Should be called when an RSB event is detected.
     *
     * @param delta Movement of the Mouse Wheel.
     */
    fun onRotaryInput(delta: Float) {
        sensorListener.sendMouseMove(0.0, 0.0, delta.toDouble())
    }

    /** Sends a Left Mouse Button "down" event.  */
    fun leftClickAndHold() {
        sendButtonEvent(MouseButton.Companion.LEFT, true)
    }

    /** Sends a Right Mouse Button "down" event.  */
    fun rightClickAndHold() {
        sendButtonEvent(MouseButton.Companion.RIGHT, true)
    }

    /**
     * Sends a Middle Mouse Button "down" event immediately followed by an "up"
     * event.
     */
    fun middleClick() {
        sendButtonEvent(MouseButton.Companion.MIDDLE, true)
        sendButtonEvent(MouseButton.Companion.MIDDLE, false)
    }

    @get:HandMode
    var mouseHand: Int
        /**
         * Get the last used watch location from the last time.
         *
         * @return Hand index.
         * @see MouseSensorListener
         */
        get() = settings.mouseHand
        /**
         * Sets the current watch location.
         *
         * @param hand Hand index: left wrist, center (in the hand) or right wrist.
         * @see MouseSensorListener
         */
        set(hand) {
            settings.putMouseHand(hand)
            sensorListener.setHand(hand)
        }

    private fun onServiceConnected(service: SensorService) {
        sensorListener.setLefty(isLefty(service.applicationContext))
        sensorListener.setHand(settings.mouseHand)
        sensorListener.setStabilize(settings.getBoolean(SettingKey.Companion.STABILIZE))
        service.startInput(sensorListener, settings.getBoolean(SettingKey.Companion.REDUCED_RATE))
    }

    private fun isLefty(context: Context): Boolean {
        return Settings.System.getInt(
            context.getContentResolver(),
            Settings.System.USER_ROTATION,
            Surface.ROTATION_0
        ) == Surface.ROTATION_180
    }

    private fun sendButtonEvent(button: Int, state: Boolean) {
        sensorListener.sendButtonEvent(button, state)
    }
}
