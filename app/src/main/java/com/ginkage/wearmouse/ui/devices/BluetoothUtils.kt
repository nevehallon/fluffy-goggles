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
package com.ginkage.wearmouse.ui.devices

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.os.Build
import android.util.Log
import java.lang.reflect.Method

/** Helper class that exposes some hidden methods from the Android framework.  */
internal object BluetoothUtils {
    private const val TAG = "BluetoothUtils"
    private val methodCancelBondProcess = lookupCancelBondProcess()
    private val methodRemoveBond = lookupRemoveBond()
    private val methodSetScanMode: Method?

    init {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            methodSetScanMode = lookupSetScanMode()
        } else {
            methodSetScanMode = null
        }
    }

    /** Cancel an in-progress bonding request started with [.createBond].  */
    fun cancelBondProcess(device: BluetoothDevice?): Boolean {
        if (methodCancelBondProcess != null) {
            try {
                return (BluetoothUtils.methodCancelBondProcess?.invoke(device) as kotlin.Boolean?)!!
            } catch (e: Exception) {
                Log.e(TAG, "Error invoking cancelBondProcess", e)
            }
        }
        return false
    }

    /**
     * Remove bond (pairing) with the remote device.
     *
     *
     *
     * Delete the link key associated with the remote device, and immediately
     * terminate
     * connections to that device that require authentication and encryption.
     */
    fun removeBond(device: BluetoothDevice?): Boolean {
        if (methodRemoveBond != null) {
            try {
                return (BluetoothUtils.methodRemoveBond?.invoke(device) as kotlin.Boolean?)!!
            } catch (e: Exception) {
                Log.e(TAG, "Error invoking removeBond", e)
            }
        }
        return false
    }

    /**
     * Set the Bluetooth scan mode of the local Bluetooth adapter.
     *
     *
     *
     * The Bluetooth scan mode determines if the local adapter is connectable and/or
     * discoverable
     * from remote Bluetooth devices.
     *
     *
     *
     * For privacy reasons, discoverable mode is automatically turned off after
     * `duration
    ` *  seconds. For example, 120 seconds should be enough for a remote
     * device to initiate
     * and complete its discovery process.
     */
    fun setScanMode(adapter: BluetoothAdapter?, mode: Int, duration: Int): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Log.i(
                TAG,
                "Programmatic scan mode changes are not supported on API " + Build.VERSION.SDK_INT
            )
            return false
        }
        if (methodSetScanMode != null) {
            try {
                return (BluetoothUtils.methodSetScanMode?.invoke(
                    adapter,
                    mode,
                    duration
                ) as kotlin.Boolean?)!!
            } catch (e: Exception) {
                Log.e(TAG, "Error invoking setScanMode", e)
            }
        }
        return false
    }

    private fun lookupCancelBondProcess(): Method? {
        try {
            return BluetoothDevice::class.java.getMethod("cancelBondProcess")
        } catch (e: Exception) {
            Log.e(TAG, "Error looking up cancelBondProcess", e)
        }
        return null
    }

    private fun lookupRemoveBond(): Method? {
        try {
            return BluetoothDevice::class.java.getMethod("removeBond")
        } catch (e: Exception) {
            Log.e(TAG, "Error looking up removeBond", e)
        }
        return null
    }

    private fun lookupSetScanMode(): Method? {
        try {
            return BluetoothAdapter::class.java.getMethod(
                "setScanMode",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to access setScanMode; falling back to system discoverable dialog")
        }
        return null
    }
}
