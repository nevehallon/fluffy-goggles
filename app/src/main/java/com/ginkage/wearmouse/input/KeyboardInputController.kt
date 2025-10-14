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
import android.content.Intent
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.ui.input.KeyboardInputActivity
import com.google.common.base.Preconditions

/** Controls the Keyboard input behaviour for the corresponding UI.  */
class KeyboardInputController(ui: Ui?) {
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
    private val keyboardHelper: KeyboardHelper

    /** @param ui Callback for receiving the UI updates.
     */
    init {
        this.ui = Preconditions.checkNotNull<Ui>(ui)
        this.hidDataSender = HidDataSender.Companion.getInstance()
        this.keyboardHelper = KeyboardHelper(hidDataSender)
    }

    /**
     * Creates an Intent that should be called with `startActivityForResult`
     * to request the
     * Remote Input data.
     *
     * @param context The context to register listener with.
     * @return Intent for Remote Input or `null` if Remote Input is not
     * supported.
     */
    fun getInputIntent(context: Context): Intent {
        return Intent(context, KeyboardInputActivity::class.java)
    }

    /**
     * Should be called in the Activity's (or Fragment's) onCreate() method.
     *
     * @param context The context to register listener with.
     */
    fun onCreate(context: Context) {
        hidDataSender.register(context, profileListener)
    }

    /** Should be called in the Activity's (or Fragment's) onResume() method.  */
    fun onResume() {
        if (!hidDataSender.isHIDConnected) {
            ui.onDeviceDisconnected()
        }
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
     * Should be called in the Activity's (or Fragment's) onActivityResult() method
     * that was invoked
     * in response to the Intent returned by `getInputIntent`.
     */
    fun onActivityResult(data: Intent?) {
        if (data == null) {
            return
        }
        val text = data.getCharSequenceExtra(KeyboardInputActivity.Companion.EXTRA_RESULT_TEXT)
        if (text != null) {
            var i = 0
            val n = text.length
            while (i < n) {
                keyboardHelper.sendChar(text.get(i))
                ++i
            }
        }
    }
}
