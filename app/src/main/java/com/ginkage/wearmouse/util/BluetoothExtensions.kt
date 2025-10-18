package com.ginkage.wearmouse.util

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context

/**
 * Returns the BluetoothAdapter from BluetoothManager (recommended vs. the deprecated
 * BluetoothAdapter.getDefaultAdapter()).
 *
 * BluetoothManager was added in API 18. This avoids the static deprecated call and
 * supports Context.createAttributionContext compatibility.
 */
fun Context.getBluetoothAdapter(): BluetoothAdapter? {
    val manager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    return manager?.adapter
}
