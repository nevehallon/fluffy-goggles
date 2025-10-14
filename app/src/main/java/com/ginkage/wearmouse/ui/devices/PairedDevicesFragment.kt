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

import android.Manifest.permission
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.StrictMode
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.bluetooth.HidDeviceProfile
import com.ginkage.wearmouse.ui.input.ModeSelectFragment

/** Paired Bluetooth devices list.  */
class PairedDevicesFragment : PreferenceFragmentCompat() {
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var hidDeviceProfile: HidDeviceProfile? = null
    private var hidDataSender: HidDataSender? = null

    private val bondedDevices: MutableList<Preference> = ArrayList<Preference>()

    private var scanReceiverRegistered = false
    private var stateReceiverRegistered = false
    private var discoverableIntentLaunched = false
    private var preferenceHost: PreferenceHost? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        hidDataSender = HidDataSender.Companion.getInstance()
        if (context is PreferenceHost) {
            preferenceHost = context as PreferenceHost
        } else {
            throw IllegalStateException("Parent activity must implement PreferenceHost")
        }
    }

    @RequiresPermission(allOf = [permission.BLUETOOTH_CONNECT, permission.BLUETOOTH_SCAN, permission.BLUETOOTH_CONNECT])
    override fun onResume() {
        super.onResume()
        updateBluetoothStateAndDevices()
        val view = getView()
        if (view != null) {
            view.requestFocus()
        }
    }

    override fun onPause() {
        unregisterScanReceiver()
        super.onPause()
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DISCOVERABLE_REQUEST) {
            discoverableIntentLaunched = false
            if (resultCode == Activity.RESULT_CANCELED) {
                return
            }
            if (bluetoothAdapter != null
                && bluetoothAdapter!!.getScanMode() != BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
            ) {
                Log.i(
                    TAG,
                    "Discoverable request approved but adapter not yet discoverable; waiting for system change"
                )
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        val context = getContext()
        if (context != null) {
            if (stateReceiverRegistered) {
                context.unregisterReceiver(bluetoothStateReceiver)
                stateReceiverRegistered = false
            }
            if (hidDataSender != null) {
                hidDataSender!!.unregister(context, profileListener)
            }
            context.stopService(Intent(context, NotificationService::class.java))
        }
        super.onDestroy()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val oldPolicy = StrictMode.allowThreadDiskReads()
        try {
            setPreferencesFromResource(R.xml.prefs_paired_devices, rootKey)
        } finally {
            StrictMode.setThreadPolicy(oldPolicy)
        }

        val context = requireContext()
        hidDeviceProfile = hidDataSender!!.register(context, profileListener)
        context.registerReceiver(
            bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        )
        stateReceiverRegistered = true
    }

    @RequiresPermission(allOf = [permission.BLUETOOTH_CONNECT, permission.BLUETOOTH_SCAN])
    protected fun updateBluetoothStateAndDevices() {
        if (bluetoothAdapter == null) {
            return
        }
        when (bluetoothAdapter!!.getState()) {
            BluetoothAdapter.STATE_OFF -> {
                unregisterScanReceiver()
                clearBondedDevices()
            }

            BluetoothAdapter.STATE_TURNING_ON, BluetoothAdapter.STATE_TURNING_OFF -> {
                clearBondedDevices()
                startActivity(Intent(requireContext(), BluetoothStateActivity::class.java))
            }

            BluetoothAdapter.STATE_ON -> {
                registerScanReceiver()
                updateBondedDevices()
            }

            else -> {}
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    protected fun updateBondedDevices() {
        if (bluetoothAdapter == null) {
            return
        }
        for (device in bluetoothAdapter!!.getBondedDevices()) {
            updatePreferenceBondState(device)
        }
    }

    /** Examine the bond state of the device and update preference if necessary.  */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun updatePreferenceBondState(device: BluetoothDevice) {
        val pref = findOrAllocateDevicePreference(device)
        pref.updateBondState()
        pref.updateProfileConnectionState()
        when (device.getBondState()) {
            BluetoothDevice.BOND_BONDED -> {
                pref.setEnabled(true)
                pref.setOrder(PREFERENCE_ORDER_NORMAL)
                if (!bondedDevices.contains(pref)) {
                    bondedDevices.add(pref)
                }
                if (getPreferenceScreen().findPreference<Preference?>(pref.getKey()) == null) {
                    getPreferenceScreen().addPreference(pref)
                }
            }

            BluetoothDevice.BOND_NONE -> {
                pref.setEnabled(false)
                bondedDevices.remove(pref)
                getPreferenceScreen().removePreference(pref)
            }

            BluetoothDevice.BOND_BONDING -> pref.setEnabled(false)
            else -> {}
        }
    }

    protected fun clearBondedDevices() {
        for (p in bondedDevices) {
            getPreferenceScreen().removePreference(p)
        }
        bondedDevices.clear()
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun registerScanReceiver() {
        val intentFilter = IntentFilter()
        intentFilter.addAction(BluetoothDevice.ACTION_NAME_CHANGED)
        intentFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        requireContext().registerReceiver(bluetoothScanReceiver, intentFilter)
        scanReceiverRegistered = true

        ensureDiscoverable()
    }

    private fun unregisterScanReceiver() {
        if (scanReceiverRegistered) {
            requireContext().unregisterReceiver(bluetoothScanReceiver)
            scanReceiverRegistered = false
            BluetoothUtils.setScanMode(bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE, 0)
        }
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun ensureDiscoverable(): Boolean {
        if (bluetoothAdapter == null) {
            return false
        }

        if (bluetoothAdapter!!.getScanMode() == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
            discoverableIntentLaunched = false
            return true
        }

        if (BluetoothUtils.setScanMode(
                bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE, 0
            )
        ) {
            return true
        }

        if (discoverableIntentLaunched) {
            return false
        }

        val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
        discoverableIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        startActivityForResult(discoverableIntent, DISCOVERABLE_REQUEST)
        discoverableIntentLaunched = true
        return false
    }

    private val profileListener: ProfileListener = object : ProfileListener {
        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @MainThread
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
            if (proxy != null) {
                for (device in bluetoothAdapter!!.getBondedDevices()) {
                    val pref = findDevicePreference(device)
                    if (pref != null) {
                        pref.updateProfileConnectionState()
                    }
                }
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @MainThread
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            device?.let { updatePreferenceBondState(it) }

            val context = getContext()
            if (state != BluetoothProfile.STATE_DISCONNECTED) {
                val intent: Intent =
                    NotificationService.Companion.buildIntent(device?.getName(), state)
                context?.let { ctx ->
									intent.setClass(ctx, NotificationService::class.java)
									ctx.startService(intent)
								}
            }

            if (state == BluetoothProfile.STATE_CONNECTED) {
                preferenceHost!!.navigateTo(ModeSelectFragment(), true)
            }
        }

        @MainThread
        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                requireActivity().finish()
            }
        }
    }

    /** Handles bluetooth scan responses and other indicators.  */
    private val bluetoothScanReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        override fun onReceive(context: Context, intent: Intent) {
            if (getContext() == null) {
                Log.w(TAG, "BluetoothScanReceiver got intent with no context")
                return
            }
            val device = intent.getParcelableExtra<BluetoothDevice?>(BluetoothDevice.EXTRA_DEVICE)

            val action = intent.getAction()
            when (if (action == null) "" else action) {
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> updatePreferenceBondState(
                    device!!
                )

                BluetoothDevice.ACTION_NAME_CHANGED -> {
                    val pref = findDevicePreference(device!!)
                    if (pref != null) {
                        pref.updateName()
                    }
                }

                else -> {}
            }
        }
    }

    /** Receiver to listen for changes in the bluetooth adapter state.  */
    private val bluetoothStateReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        @RequiresPermission(allOf = [permission.BLUETOOTH_CONNECT, permission.BLUETOOTH_SCAN, permission.BLUETOOTH_CONNECT])
        override fun onReceive(context: Context, intent: Intent) {
            if (getContext() == null) {
                Log.w(TAG, "BluetoothStateReceiver got intent with no context")
                return
            }
            if (BluetoothAdapter.ACTION_STATE_CHANGED == intent.getAction()) {
                updateBluetoothStateAndDevices()
            }
        }
    }

    /**
     * Looks for a preference in the preference group.
     *
     *
     *
     * Returns null if no preference found.
     */
    private fun findDevicePreference(device: BluetoothDevice): BluetoothDevicePreference? {
        val preference = findPreference<Preference?>(device.getAddress())
        return if (preference is BluetoothDevicePreference)
            preference
        else
            null
    }

    /**
     * Looks for a preference in the preference group.
     *
     *
     *
     * Allocates a new preference if none found.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun findOrAllocateDevicePreference(device: BluetoothDevice): BluetoothDevicePreference {
        var pref = findDevicePreference(device)
        if (pref == null) {
            pref = BluetoothDevicePreference(requireContext(), device, hidDeviceProfile)
        }
        return pref
    }

    companion object {
        private const val TAG = "BluetoothSettings"

        private const val PREFERENCE_ORDER_NORMAL = 100
        private const val DISCOVERABLE_REQUEST = 3
    }
}
