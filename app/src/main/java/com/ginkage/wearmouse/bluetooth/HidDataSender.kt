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
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.ArraySet
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import androidx.annotation.WorkerThread
import com.ginkage.wearmouse.bluetooth.HidDeviceApp.DeviceStateListener
import com.ginkage.wearmouse.bluetooth.KeyboardReport.KeyboardDataSender
import com.ginkage.wearmouse.bluetooth.MouseReport.MouseDataSender
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.google.common.base.Preconditions
import javax.annotation.concurrent.GuardedBy


/** Central point for enabling the HID SDP record and sending all data.  */
class HidDataSender
private constructor(hidDeviceApp: HidDeviceApp, hidDeviceProfile: HidDeviceProfile) :
    MouseDataSender, KeyboardDataSender {
    /** Compound interface that listens to both device and service state changes.  */
    interface ProfileListener

        : DeviceStateListener, HidDeviceProfile.ServiceStateListener

    internal object InstanceHolder {
        /**
         * Retrieve the singleton instance of the class.
         *
         * @return Singleton instance.
         */
        val instance: HidDataSender by lazy {
            // Clear and type-safe initialization of the singleton
            HidDataSender(HidDeviceApp(), HidDeviceProfile())
        }

        // Helper kept for readability if you prefer a named factory:
        @Suppress("unused")
        private fun createInstance(): HidDataSender =
            HidDataSender(HidDeviceApp(), HidDeviceProfile())
    }

    private val batteryReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        override fun onReceive(context: Context, intent: Intent) {
            onBatteryChanged(intent)
        }
    }

    private val hidDeviceApp: HidDeviceApp = Preconditions.checkNotNull(hidDeviceApp)
    private val hidDeviceProfile: HidDeviceProfile =
        Preconditions.checkNotNull(hidDeviceProfile)

    private val lock = Any()

    @GuardedBy("lock")
    private val listeners: MutableSet<ProfileListener> = ArraySet<ProfileListener>()

    @GuardedBy("lock")
    private var connectedDevice: BluetoothDevice? = null

    @GuardedBy("lock")
    private var waitingForDevice: BluetoothDevice? = null

    @GuardedBy("lock")
    private var isAppRegistered = false

    @Volatile
    private var descriptorVariant: HidDescriptorVariant = HidDescriptorVariant.STANDARD

    /**
     * Ensure that the HID Device SDP record is registered and start listening for
     * the profile proxy
     * and HID Host connection state changes.
     *
     * @param context  Context that is required to listen for battery charge.
     * @param listener Callback that will receive the profile events.
     * @return Interface for managing the paired HID Host devices.
     */
    @MainThread
    fun register(ctx: Context, listener: ProfileListener?): HidDeviceProfile {
        var context = ctx
        synchronized(lock) {
            if (!listeners.add(listener!!)) {
                // This user is already registered
                return hidDeviceProfile
            }
            if (listeners.size > 1) {
                // There are already some users
                return hidDeviceProfile
            }

            context = Preconditions.checkNotNull(context).applicationContext
            descriptorVariant = if (SettingsUtil(context).getBoolean(SettingKey.MAC_TRACKPAD_MODE)) {
                HidDescriptorVariant.MAC_DIGITIZER
            } else {
                HidDescriptorVariant.STANDARD
            }
            hidDeviceProfile.registerServiceListener(context, profileListener)
            hidDeviceApp.registerDeviceListener(profileListener)
            context.registerReceiver(
                batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
        }
        return hidDeviceProfile
    }

    /**
     * Stop listening for the profile events. When the last listener is
     * unregistered, the SD record
     * for HID Device will also be unregistered.
     *
     * @param context  Context that is required to listen for battery charge.
     * @param listener Callback to unregisterDeviceListener.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun unregister(ctx: Context, listener: ProfileListener?) {
        var context = ctx
        synchronized(lock) {
            if (!listeners.remove(listener)) {
                // This user was removed before
                return
            }
            if (!listeners.isEmpty()) {
                // Some users are still left
                return
            }

            context = Preconditions.checkNotNull(context).applicationContext
            context.unregisterReceiver(batteryReceiver)
            hidDeviceApp.unregisterDeviceListener()

            for (device in hidDeviceProfile.getConnectedDevices()) {
                hidDeviceProfile.disconnect(device)
            }

            hidDeviceApp.setDevice(null)
            hidDeviceApp.unregisterApp()

            hidDeviceProfile.unregisterServiceListener()

            connectedDevice = null
            waitingForDevice = null
        }
    }

    val isHIDConnected: Boolean
        /**
         * Check if there is any active connection present.
         *
         * @return `true` if HID Host is connected, `false` otherwise.
         */
        get() = (connectedDevice != null)

    /**
     * Initiate connection sequence for the specified HID Host. If another device is
     * already
     * connected, it will be disconnected first. If the parameter is `null`,
     * then the service
     * will only disconnect from the current device.
     *
     * @param device New HID Host to connect to or `null` to disconnect.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    fun requestConnect(device: BluetoothDevice?) {
        synchronized(lock) {
            waitingForDevice = device
            if (!isAppRegistered) {
                // Request will be fulfilled as the as app becomes registered.
                return
            }

            connectedDevice = null
            updateDeviceList()
            if (device != null && device == connectedDevice) {
                for (listener in listeners) {
                    listener.onConnectionStateChanged(device, BluetoothProfile.STATE_CONNECTED)
                }
            }
        }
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
				synchronized(lock) {
						if (isHIDConnected) {
								hidDeviceApp.sendMouse(left, right, middle, dX, dY, dWheel, dHWheel)
						}
				}
		}

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @WorkerThread
    override fun sendKeyboard(
        modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int
    ) {
        synchronized(lock) {
            if (isHIDConnected) {
                hidDeviceApp.sendKeyboard(modifier, key1, key2, key3, key4, key5, key6)
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @WorkerThread
    fun sendTouchpad(
        scanTime: Int,
        primaryButton: Boolean,
        secondaryButton: Boolean,
        contacts: List<HidDeviceApp.ContactData>
    ) {
        synchronized(lock) {
            if (isHIDConnected && descriptorVariant == HidDescriptorVariant.MAC_DIGITIZER) {
                hidDeviceApp.sendTouchpad(scanTime, primaryButton, secondaryButton, contacts)
            }
        }
    }

    fun getDescriptorVariant(): HidDescriptorVariant = descriptorVariant

    private val profileListener: ProfileListener = object : ProfileListener {
        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @MainThread
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
            synchronized(lock) {
                if (proxy == null) {
                    if (isAppRegistered) {
                        // Service has disconnected before we could unregister the app.
                        // Notify listeners, update the UI and internal state.
                        onAppStatusChanged(false)
                    }
                } else {
                    hidDeviceApp.registerApp(proxy, descriptorVariant)
                }
                updateDeviceList()
                for (listener in listeners) {
                    listener.onServiceStateChanged(proxy)
                }
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @MainThread
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            synchronized(lock) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    // A new connection was established. If we weren't expecting that, it
                    // must be an incoming one. In that case, we shouldn't try to disconnect
                    // from it.
                    waitingForDevice = device
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    // If we are disconnected from a device we are waiting to connect to, we
                    // ran into a timeout and should no longer try to connect.
                    if (device === waitingForDevice) {
                        waitingForDevice = null
                    }
                }
                updateDeviceList()
                for (listener in listeners) {
                    listener.onConnectionStateChanged(device, state)
                }
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @MainThread
        override fun onAppStatusChanged(registered: Boolean) {
            synchronized(lock) {
                if (isAppRegistered == registered) {
                    // We are already in the correct state.
                    return
                }
                isAppRegistered = registered

                for (listener in listeners) {
                    listener.onAppStatusChanged(registered)
                }
                if (registered && waitingForDevice != null) {
                    // Fulfill the postponed request to connect.
                    requestConnect(waitingForDevice)
                }
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    private fun updateDeviceList() {
        synchronized(lock) {
            var connected: BluetoothDevice? = null
            // If we are connected to some device, but want to connect to another (or
            // disconnect
            // completely), then we should disconnect all other devices first.
            for (device in hidDeviceProfile.getConnectedDevices()) {
                if (device == waitingForDevice || device == connectedDevice) {
                    connected = device
                } else {
                    hidDeviceProfile.disconnect(device)
                }
            }

            // If there is nothing going on, and we want to connect, then do it.
            if (hidDeviceProfile
                    .getDevicesMatchingConnectionStates(
                        intArrayOf(
                            BluetoothProfile.STATE_CONNECTED,
                            BluetoothProfile.STATE_CONNECTING,
                            BluetoothProfile.STATE_DISCONNECTING
                        )
                    )
                    ?.isEmpty() == true
                && waitingForDevice != null
            ) {
                hidDeviceProfile.connect(waitingForDevice!!)
            }

            if (!isHIDConnected && connected != null) {
                connectedDevice = connected
                waitingForDevice = null
            } else if (connectedDevice != null && connected == null) {
                connectedDevice = null
            }
            hidDeviceApp.setDevice(connectedDevice)
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    @MainThread
    private fun onBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            val batteryLevel = level.toFloat() / scale.toFloat()
            hidDeviceApp.sendBatteryLevel(batteryLevel)
        } else {
            Log.e(TAG, "Bad battery level data received: level=$level, scale=$scale")
        }
    }

    companion object {
        private const val TAG = "HidDataSender"

        /**
         * Java/Kotlin static-style accessor for the singleton instance.
         * @return thread-safe lazily initialized HidDataSender
         */
        @JvmStatic
        fun getInstance(): HidDataSender = InstanceHolder.instance
    }
}
