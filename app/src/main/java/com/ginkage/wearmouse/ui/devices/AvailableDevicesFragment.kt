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
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.PowerManager
import android.os.PowerManager.WakeLock
import android.os.StrictMode
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.bluetooth.HidDeviceProfile
import com.google.common.base.Preconditions

/**
 * Bluetooth device discovery scan for available devices.
 *
 *
 *
 * When this fragment is created a scan will automatically be initiated. There
 * is also a
 * preference to initiate a BT re-scan from this fragment once the initial scan
 * has terminated due
 * to limited discovery time.
 *
 *
 *
 * Once a scan has initiated, each BT device discovered is bound to a preference
 * indexed by the
 * BT mac address. These preferences are then shown in an available preference
 * category presented to
 * the user.
 *
 *
 *
 * Users click on a preference in a the available preference category to
 * initiate a bonding
 * sequence with the device. Should the bond be successful, the device will
 * disappear from the
 * available preference category and appear in the previous fragment bonded
 * preference list. If the
 * bond fails the device will remain in the available preference category.
 */
class AvailableDevicesFragment : PreferenceFragmentCompat() {
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var hidDeviceProfile: HidDeviceProfile? = null
    private var hidDataSender: HidDataSender? = null

    private var stateReceiver: BluetoothStateReceiver? = null
    private var scanReceiver: BluetoothScanReceiver? = null

    private var discoverableIntentLaunched = false

    private var initiateScanDevices: Preference? = null
    private var availableDevices: PreferenceCategory? = null

    private var wakeLock: WakeLock? = null

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val oldPolicy = StrictMode.allowThreadDiskReads()
        try {
            setPreferencesFromResource(R.xml.prefs_available_devices, rootKey)
        } finally {
            StrictMode.setThreadPolicy(oldPolicy)
        }

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        hidDataSender = HidDataSender.Companion.getInstance()
        hidDeviceProfile = hidDataSender!!.register(requireContext(), profileListener)

        initiateScanDevices = requirePreference<Preference>(KEY_PREF_BLUETOOTH_SCAN)
        availableDevices = requirePreference<PreferenceCategory>(KEY_PREF_BLUETOOTH_AVAILABLE)
        availableDevices!!.setLayoutResource(R.layout.preference_group_no_title)

        initScanDevices(initiateScanDevices!!)
        initAvailableDevices()

        registerStateReceiver()

        if (requireContext()
                .checkSelfPermission(permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf<String>(permission.ACCESS_FINE_LOCATION), PERMISSION_REQUEST
            )
        }

        val powerManager =
            requireContext().getSystemService<PowerManager?>(PowerManager::class.java)
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "WearMouse:PokeScreen"
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (view != null) {
            requireView().requestFocus()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String?>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST) {
            if (grantResults.size > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                return
            }
            requireActivity().finish()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    override fun onStart() {
        super.onStart()
        checkBluetoothState()
        if (wakeLock != null && !wakeLock!!.isHeld()) {
            wakeLock!!.acquire(3 * 60 * 1000L /* 3 minutes */)
        }
    }

    @RequiresPermission(allOf = [permission.BLUETOOTH_SCAN, permission.BLUETOOTH_CONNECT])
    override fun onDestroy() {
        if (wakeLock != null && wakeLock!!.isHeld()) {
            wakeLock!!.release()
        }
        stopDiscovery()
        unregisterScanReceiver()
        unregisterStateReceiver()
        hidDataSender!!.unregister(requireContext(), profileListener)
        super.onDestroy()
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    protected fun initScanDevices(pref: Preference) {
        if (bluetoothAdapter!!.isDiscovering()) {
            pref.setEnabled(false)
        }

        pref.setOnPreferenceClickListener(
            Preference.OnPreferenceClickListener { p: Preference? ->
                clearAvailableDevices()
                startDiscovery()
                true
            })
    }

    protected fun initAvailableDevices() {
        clearAvailableDevices()
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    protected fun addAvailableDevice(device: BluetoothDevice) {
        val pref = findOrAllocateDevicePreference(device)
        if (device.getBondState() == BluetoothDevice.BOND_NONE) {
            availableDevices!!.addPreference(pref)
            pref.setEnabled(true)
        }
        // return pref;
    }

    /** Re-examine the device and update if necessary.  */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    protected fun updateAvailableDevice(device: BluetoothDevice) {
        val pref = findDevicePreference(device)
        if (pref != null) {
            pref.updateBondState()
            when (device.getBondState()) {
                BluetoothDevice.BOND_BONDED -> {
                    pref.setEnabled(false)
                    availableDevices!!.removePreference(pref)
                }

                BluetoothDevice.BOND_BONDING -> pref.setEnabled(false)
                BluetoothDevice.BOND_NONE -> {
                    pref.setEnabled(true)
                    addAvailableDevice(device)
                }

                else -> {}
            }
        }
    }

    protected fun clearAvailableDevices() {
        availableDevices!!.removeAll()
    }

    /** Handles changes in the bluetooth adapter state.  */
    @RequiresPermission(permission.BLUETOOTH_SCAN)
    protected fun checkBluetoothState() {
        when (bluetoothAdapter!!.getState()) {
            BluetoothAdapter.STATE_OFF -> {
                initiateScanDevices!!.setTitle(R.string.generic_disabled)
                initiateScanDevices!!.setEnabled(false)
                clearAvailableDevices()
            }

            BluetoothAdapter.STATE_TURNING_ON, BluetoothAdapter.STATE_TURNING_OFF -> {
                initiateScanDevices!!.setEnabled(false)
                clearAvailableDevices()
                startActivity(Intent(requireContext(), BluetoothStateActivity::class.java))
            }

            BluetoothAdapter.STATE_ON -> {
                initiateScanDevices!!.setTitle(R.string.pref_bluetoothScan)
                initiateScanDevices!!.setEnabled(true)
                registerScanReceiver()
                startDiscovery()
            }

            else -> {}
        }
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
                Log.i(TAG, "Discoverable dialog approved; awaiting adapter mode change")
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun startDiscovery() {
        if (bluetoothAdapter!!.isDiscovering()) {
            bluetoothAdapter!!.cancelDiscovery()
        }
        bluetoothAdapter!!.startDiscovery()
        initiateScanDevices!!.setEnabled(false)
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun stopDiscovery() {
        if (bluetoothAdapter!!.isDiscovering()) {
            bluetoothAdapter!!.cancelDiscovery()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun registerScanReceiver() {
        if (scanReceiver != null) {
            return
        }

        val intentFilter = IntentFilter()
        intentFilter.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
        intentFilter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        intentFilter.addAction(BluetoothDevice.ACTION_FOUND)
        intentFilter.addAction(BluetoothDevice.ACTION_NAME_CHANGED)
        intentFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        requireContext().registerReceiver(
            BluetoothScanReceiver().also { scanReceiver = it },
            intentFilter
        )
        ensureDiscoverable()
    }

    private fun unregisterScanReceiver() {
        if (scanReceiver != null) {
            requireContext().unregisterReceiver(scanReceiver)
            scanReceiver = null
            BluetoothUtils.setScanMode(bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE, 0)
        }
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun ensureDiscoverable() {
        if (bluetoothAdapter == null) {
            return
        }

        if (bluetoothAdapter!!.getScanMode() == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
            discoverableIntentLaunched = false
            return
        }

        if (BluetoothUtils.setScanMode(
                bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE, 0
            )
        ) {
            return
        }

        if (discoverableIntentLaunched) {
            return
        }

        val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
        discoverableIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        startActivityForResult(discoverableIntent, DISCOVERABLE_REQUEST)
        discoverableIntentLaunched = true
    }

    private fun registerStateReceiver() {
        Preconditions.checkArgument(stateReceiver == null)
        val intentFilter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        requireContext().registerReceiver(
            BluetoothStateReceiver().also { stateReceiver = it },
            intentFilter
        )
    }

    private fun unregisterStateReceiver() {
        if (stateReceiver != null) {
            requireContext().unregisterReceiver(stateReceiver)
            stateReceiver = null
        }
    }

    /** Handles bluetooth scan responses and other indicators.  */
    protected inner class BluetoothScanReceiver : BroadcastReceiver() {
        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        override fun onReceive(context: Context, intent: Intent) {
            if (getContext() == null) {
                Log.w(TAG, "BluetoothScanReceiver context disappeared")
                return
            }

            val action = intent.getAction()
            val device = intent.getParcelableExtra<BluetoothDevice?>(BluetoothDevice.EXTRA_DEVICE)

            when (if (action == null) "" else action) {
                BluetoothDevice.ACTION_FOUND -> if (device != null && hidDeviceProfile!!.isProfileSupported(
                        device
                    )
                ) {
                    addAvailableDevice(device)
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    initiateScanDevices!!.setEnabled(false)
                    initiateScanDevices!!.setTitle(R.string.pref_bluetoothScan_scanning)
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    initiateScanDevices!!.setEnabled(true)
                    initiateScanDevices!!.setTitle(R.string.pref_bluetoothScan)
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (device != null) {
                    updateAvailableDevice(device)
                }

                BluetoothDevice.ACTION_NAME_CHANGED -> if (device != null) {
                    val pref = findDevicePreference(device)
                    if (pref != null) {
                        pref.updateName()
                    }
                }

                else -> {}
            }
        }
    }

    /** Receiver to listen for changes in the bluetooth adapter state.  */
    protected inner class BluetoothStateReceiver : BroadcastReceiver() {
        @RequiresPermission(permission.BLUETOOTH_SCAN)
        override fun onReceive(context: Context, intent: Intent) {
            if (BluetoothAdapter.ACTION_STATE_CHANGED == intent.action) {
                checkBluetoothState()
            }
        }
    }

    private val profileListener: ProfileListener = object : ProfileListener {
        @MainThread
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        @MainThread
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
						if (device == null) {
								return
						}
            val pref = findOrAllocateDevicePreference(device)
            pref.updateProfileConnectionState()
        }

        @MainThread
        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                requireActivity().finish()
            }
        }
    }

    private fun findDevicePreference(device: BluetoothDevice): BluetoothDevicePreference? {
        val pref = findPreference<Preference?>(device.getAddress())
        if (pref is BluetoothDevicePreference) {
            return pref
        }
        return null
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun findOrAllocateDevicePreference(device: BluetoothDevice): BluetoothDevicePreference {
        var pref = findDevicePreference(device)
        if (pref == null) {
            pref = BluetoothDevicePreference(requireContext(), device, hidDeviceProfile)
        }
        return pref
    }

    private fun <T : Preference?> requirePreference(key: String): T? {
        val preference = findPreference<Preference?>(key) as T?
        checkNotNull(preference) { "Missing required preference with key: " + key }
        return preference
    }

    companion object {
        private const val TAG = "BluetoothScan"

        private const val KEY_PREF_BLUETOOTH_SCAN = "pref_bluetoothScan"
        private const val KEY_PREF_BLUETOOTH_AVAILABLE = "pref_bluetoothAvailable"

        private const val PERMISSION_REQUEST = 1
        private const val DISCOVERABLE_REQUEST = 2
    }
}
