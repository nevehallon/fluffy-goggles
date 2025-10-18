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
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.ParcelUuid
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import com.google.common.base.Preconditions
import com.ginkage.wearmouse.util.getBluetoothAdapter

/**
 * Wrapper for BluetoothHidDevice profile that manages paired HID Host devices.
 */
class HidDeviceProfile internal constructor() {
    /** Used to call back when a profile proxy connection state has changed.  */
    interface ServiceStateListener {
        /**
         * Callback to receive the new profile proxy object.
         *
         * @param proxy Profile proxy object or `null` if the service was
         * disconnected.
         */
        @MainThread
        fun onServiceStateChanged(proxy: BluetoothProfile?)
    }

    // Lazily resolved adapter. We can't access a Context at construction time here,
    // so obtain the adapter when registerServiceListener(...) is called.
    private var bluetoothAdapter: BluetoothAdapter? = null

    private var serviceStateListener: ServiceStateListener? = null
    private var service: BluetoothHidDevice? = null

    /**
     * Java-friendly accessor returning the currently connected HID host devices.
     * Returns an immutable, non-null list (empty if the service is not available).
     */
    @MainThread
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun getConnectedDevices(): List<BluetoothDevice> {
        // service may be null; return a defensive empty list in that case.
        return service?.connectedDevices?.filterNotNull()?.toList() ?: emptyList()
    }

    /**
     * Check if a device supports HID Host profile.
     *
     * @param device Device to check.
     * @return `true` if the HID Host profile is supported, `false`
     * otherwise.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun isProfileSupported(device: BluetoothDevice): Boolean {
        // If a device reports itself as a HID Device, then it isn't a HID Host.
        val uuidArray = device.uuids
        if (uuidArray != null) {
            for (uuid in uuidArray) {
                if (HID_UUID == uuid || HOGP_UUID == uuid) {
                    return false
                }
            }
        }
        return true
    }

    /**
     * Initiate the connection to the profile proxy service.
     *
     * @param context  Context that is required to establish the service connection.
     * @param listener Callback that will receive the profile proxy object.
     */
    @MainThread
    fun registerServiceListener(ctx: Context, listener: ServiceStateListener?) {
        var context = Preconditions.checkNotNull(ctx).applicationContext
        serviceStateListener = Preconditions.checkNotNull(listener!!)

        // Resolve and cache the adapter from the provided Context.
        bluetoothAdapter = Preconditions.checkNotNull(
            context.getBluetoothAdapter(),
            "BluetoothAdapter unavailable"
        )
        bluetoothAdapter!!.getProfileProxy(
            context, ServiceListener(), BluetoothProfile.HID_DEVICE
        )
    }

    /** Close the profile service connection.  */
    @MainThread
    fun unregisterServiceListener() {
        if (service != null) {
            try {
                bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, service)
            } catch (t: Throwable) {
                Log.w(TAG, "Error cleaning up proxy", t)
            }
            service = null
        }
        serviceStateListener = null
    }

    /**
     * Examine the device for current connection status.
     *
     * @param device Remote Bluetooth device to examine.
     * @return A Bluetooth profile connection state.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun getConnectionState(device: BluetoothDevice?): Int {
        if (service == null) {
            return BluetoothProfile.STATE_DISCONNECTED
        }
        return service!!.getConnectionState(Preconditions.checkNotNull(device))
    }

    /**
     * Initiate the connection to the remote HID Host device.
     *
     * @param device Device to connect to.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun connect(device: BluetoothDevice) {
        if (service != null && isProfileSupported(device)) {
            service!!.connect(device)
        }
    }

    /**
     * Close the connection with the remote HID Host device.
     *
     * @param device Device to disconnect from.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun disconnect(device: BluetoothDevice) {
        if (service != null && isProfileSupported(device)) {
            service!!.disconnect(device)
        }
    }

    @get:MainThread
    @get:RequiresPermission(permission.BLUETOOTH_CONNECT)
    val connectedDevicesList: List<BluetoothDevice>
        /**
         * Get all devices that are in the "Connected" state.
         *
         * @return Connected devices list.
         */
        get() {
            if (service == null) {
                return ArrayList()
            }
            return service!!.connectedDevices
        }

    /**
     * Get all devices that match one of the specified connection states.
     *
     * @param states List of states we are interested in.
     * @return List of devices that match one of the states.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun getDevicesMatchingConnectionStates(states: IntArray?): MutableList<BluetoothDevice?>? {
        if (service == null) {
            return ArrayList()
        }
        return service!!.getDevicesMatchingConnectionStates(states)
    }

    private inner class ServiceListener : BluetoothProfile.ServiceListener {
        @MainThread
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            service = proxy as BluetoothHidDevice?
            if (serviceStateListener != null) {
                serviceStateListener!!.onServiceStateChanged(service)
            } else {
                bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
            }
        }

        @MainThread
        override fun onServiceDisconnected(profile: Int) {
            service = null
            if (serviceStateListener != null) {
                serviceStateListener!!.onServiceStateChanged(null)
            }
        }
    }

    companion object {
        private const val TAG = "HidDeviceProfile"
        private val HOGP_UUID: ParcelUuid =
            ParcelUuid.fromString("00001812-0000-1000-8000-00805f9b34fb")
        private val HID_UUID: ParcelUuid =
            ParcelUuid.fromString("00001124-0000-1000-8000-00805f9b34fb")
    }
}
