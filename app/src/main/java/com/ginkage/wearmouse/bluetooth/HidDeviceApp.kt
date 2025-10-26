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
package com.ginkage.wearmouse.bluetooth

import android.Manifest.permission
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothProfile
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.BinderThread
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import androidx.annotation.WorkerThread
import com.ginkage.wearmouse.bluetooth.BatteryReport.BatteryDataSender
import com.ginkage.wearmouse.bluetooth.KeyboardReport.KeyboardDataSender
import com.ginkage.wearmouse.bluetooth.MouseReport.MouseDataSender
import com.google.common.base.Preconditions

/**
 * Helper class that holds all data about the HID Device's SDP record and wraps
 * data sending.
 */
class HidDeviceApp

    : MouseDataSender, KeyboardDataSender, BatteryDataSender {
    /** Used to call back when a device connection state has changed.  */
    interface DeviceStateListener {
        /**
         * Callback that receives the new device connection state.
         *
         * @param device Device that was connected or disconnected.
         * @param state  New connection state, see [BluetoothProfile.EXTRA_STATE].
         */
        @MainThread
        fun onConnectionStateChanged(device: BluetoothDevice?, state: Int)

        /** Callback that receives the app unregister event.  */
        @MainThread
        fun onAppStatusChanged(registered: Boolean)
    }

    private val mouseReport = MouseReport()
    private val keyboardReport = KeyboardReport()
    private val batteryReport = BatteryReport()
    private val touchpadReport = TouchpadReport()
    private val mainThreadHandler = Handler(Looper.getMainLooper())

    private var device: BluetoothDevice? = null
    private var deviceStateListener: DeviceStateListener? = null
    private var lastReportZero = false
    private var descriptorVariant: HidDescriptorVariant = HidDescriptorVariant.STANDARD

    /** Callback to receive the HID Device's SDP record state.  */
    private val callback: BluetoothHidDevice.Callback = object : BluetoothHidDevice.Callback() {
        @BinderThread
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            super.onAppStatusChanged(pluggedDevice, registered)
            this@HidDeviceApp.registered = registered
            this@HidDeviceApp.onAppStatusChanged(registered)
        }

        @BinderThread
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            super.onConnectionStateChanged(device, state)
            this@HidDeviceApp.onConnectionStateChanged(device, state)
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @BinderThread
        override fun onGetReport(
            device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int
        ) {
            super.onGetReport(device, type, id, bufferSize)
            if (inputHost != null) {
                val supportedType =
                    type == BluetoothHidDevice.REPORT_TYPE_INPUT || type == BluetoothHidDevice.REPORT_TYPE_FEATURE
                if (!supportedType) {
                    inputHost!!.reportError(
                        device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ
                    )
                } else if (!replyReport(device, type, id)) {
                    inputHost!!.reportError(
                        device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID
                    )
                }
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @BinderThread
        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            super.onSetReport(device, type, id, data)
            if (descriptorVariant == HidDescriptorVariant.MAC_DIGITIZER &&
                type == BluetoothHidDevice.REPORT_TYPE_FEATURE &&
                id == Constants.ID_TOUCHPAD
            ) {
                data?.let { touchpadReport.applyFeatureReport(it) }
            }
            if (inputHost != null) {
                inputHost!!.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            }
        }
    }

    private var inputHost: BluetoothHidDevice? = null
    private var registered = false

    /**
     * Register the HID Device's SDP record.
     *
     * @param inputHost Interface for managing the paired HID Host devices and
     * sending the data.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun registerApp(
        inputHost: BluetoothProfile?,
    descriptorVariant: HidDescriptorVariant
    ) {
        this.inputHost =
            Preconditions.checkNotNull((inputHost as BluetoothHidDevice?)!!)
        this.descriptorVariant = descriptorVariant
        touchpadReport.reset()
        this.inputHost!!.registerApp(
            Constants.sdpRecord(descriptorVariant),
            null,
            Constants.QOS_OUT,
            { obj: Runnable? -> obj!!.run() },
            callback
        )
    }

    /** Unregister the HID Device's SDP record.  */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun unregisterApp() {
        if (inputHost != null && registered) {
            inputHost!!.unregisterApp()
        }
        inputHost = null
    }

    /**
     * Start listening for device connection state changes.
     *
     * @param listener Callback that will receive the new device connection state.
     */
    @MainThread
    fun registerDeviceListener(listener: DeviceStateListener?) {
        deviceStateListener = Preconditions.checkNotNull(listener!!)
    }

    /** Stop listening for device connection state changes.  */
    @MainThread
    fun unregisterDeviceListener() {
        deviceStateListener = null
    }

    /**
     * Notify that we have a new HID Host to send the data to.
     *
     * @param device New device or `null` if we should stop sending any data.
     */
    @MainThread
    fun setDevice(device: BluetoothDevice?) {
        this.device = device
    }

		@RequiresPermission(permission.BLUETOOTH_CONNECT)
		@WorkerThread
		override fun sendMouse(
				left: Boolean,
				right: Boolean,
				middle: Boolean,
				dX: Int,
				dY: Int,
				dWheel: Int,
				dHWheel: Int
		) {
				// Store the current values in case the host will try to read them with a
				// GET_REPORT call.
				val report = mouseReport.setValue(left, right, middle, dX, dY, dWheel, dHWheel)
				if (inputHost != null && device != null) {
						// Check if there is any data to send at all. Save power by skipping zero
						// reports.
						var isZeroReport = true
						for (b in report) {
								if (b.toInt() != 0) {
										isZeroReport = false
										break
								}
						}

						// Allow sending one zero report to release the buttons, but no more than that.
						if (!isZeroReport || !lastReportZero) {
								inputHost!!.sendReport(device, Constants.ID_MOUSE.toInt(), report)
						}
						lastReportZero = isZeroReport
				}
		}

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @WorkerThread
    override fun sendKeyboard(
        modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int
    ) {
        // Store the current values in case the host will try to read them with a
        // GET_REPORT call.
        val report = keyboardReport.setValue(modifier, key1, key2, key3, key4, key5, key6)
        if (inputHost != null && device != null) {
            inputHost!!.sendReport(device, Constants.ID_KEYBOARD.toInt(), report)
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    override fun sendBatteryLevel(level: Float) {
        // Store the current values in case the host will try to read them with a
        // GET_REPORT call.
        val report = batteryReport.setValue(level)
        if (inputHost != null && device != null) {
            inputHost!!.sendReport(device, Constants.ID_BATTERY.toInt(), report)
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @WorkerThread
    fun sendTouchpad(
        scanTime: Int,
        primaryButton: Boolean,
        secondaryButton: Boolean,
        contacts: List<ContactData>
    ) {
        android.util.Log.d("HidDeviceApp", "sendTouchpad called: variant=$descriptorVariant, inputHost=$inputHost, device=$device, contacts=${contacts.size}")

        if (descriptorVariant != HidDescriptorVariant.MAC_DIGITIZER) {
            android.util.Log.w("HidDeviceApp", "Not in MAC_DIGITIZER mode, skipping")
            return
        }

        touchpadReport.setScanTime(scanTime)
        touchpadReport.setButtons(primaryButton, secondaryButton)

        // Update all 5 contact slots
        for (i in 0 until 5) {
            val contact = contacts.getOrNull(i)
            if (contact != null) {
                touchpadReport.updateContact(
                    contactIndex = i,
                    tipSwitch = contact.tipSwitch,
                    confidence = contact.confidence,
                    x = contact.x,
                    y = contact.y
                )
            } else {
                touchpadReport.clearContact(i)
            }
        }

        // No contact count in input report - only in feature report

        if (inputHost != null && device != null) {
            val reportHex = touchpadReport.inputReport.joinToString(" ") { "%02X".format(it) }
            android.util.Log.d("HidDeviceApp", "Sending touchpad report: ${touchpadReport.inputReport.size} bytes - $reportHex")
            inputHost!!.sendReport(device, Constants.ID_TOUCHPAD.toInt(), touchpadReport.inputReport)
        } else {
            android.util.Log.e("HidDeviceApp", "Cannot send report: inputHost or device is null")
        }
    }

    data class ContactData(
        val tipSwitch: Boolean,
        val confidence: Boolean,
        val x: Int,  // 0-1105
        val y: Int   // 0-607
    )

    @BinderThread
    private fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
        mainThreadHandler.post {
            if (deviceStateListener != null) {
                deviceStateListener!!.onConnectionStateChanged(device, state)
            }
        }
    }

    @BinderThread
    private fun onAppStatusChanged(registered: Boolean) {
        mainThreadHandler.post {
            if (deviceStateListener != null) {
                deviceStateListener!!.onAppStatusChanged(registered)
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @BinderThread
    private fun replyReport(device: BluetoothDevice?, type: Byte, id: Byte): Boolean {
        val report = getReport(type, id)
        if (report == null) {
            return false
        }

        if (inputHost != null) {
            inputHost!!.replyReport(device, type, id, report)
        }
        return true
    }

    @BinderThread
    private fun getReport(type: Byte, id: Byte): ByteArray? {
        when (id) {
            Constants.ID_KEYBOARD -> return keyboardReport.report

            Constants.ID_MOUSE -> return mouseReport.report

            Constants.ID_BATTERY -> return batteryReport.report

            Constants.ID_TOUCHPAD -> {
                if (descriptorVariant != HidDescriptorVariant.MAC_DIGITIZER) {
                    return null
                }
                return when (type) {
                    BluetoothHidDevice.REPORT_TYPE_INPUT -> touchpadReport.inputReport
                    BluetoothHidDevice.REPORT_TYPE_FEATURE -> touchpadReport.featureReport
                    else -> null
                }
            }

            else -> {}
        }

        Log.e(TAG, "Invalid report ID requested: $id")
        return null
    }

    companion object {
        private const val TAG = "HidDeviceApp"
    }
}
