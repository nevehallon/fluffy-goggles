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
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.DialogInterface
import android.text.TextUtils
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.preference.Preference
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDeviceProfile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.common.base.Preconditions

/** Preference class representing a single bluetooth device.  */
internal class BluetoothDevicePreference @RequiresPermission(permission.BLUETOOTH_CONNECT) constructor(
    context: Context,
    device: BluetoothDevice?,
    hidDeviceProfile: HidDeviceProfile?
) : Preference(context) {
    private val device: BluetoothDevice
    private val hidDeviceProfile: HidDeviceProfile
    private val hidDataSender: HidDataSender

    private var connectionState = 0

    init {
        this.device = Preconditions.checkNotNull<BluetoothDevice>(device)
        this.hidDeviceProfile = Preconditions.checkNotNull<HidDeviceProfile>(hidDeviceProfile)
        this.hidDataSender = HidDataSender.Companion.getInstance()

        setKey(this.device.getAddress())
        setIcon(R.drawable.ic_bt_bluetooth)
        setIconSpaceReserved(false)

        updateName()
        updateBondState()
        updateClass()
    }

    /** Present when the device is available  */
    @RequiresPermission(allOf = [permission.BLUETOOTH_CONNECT, permission.BLUETOOTH_SCAN])
    override fun onClick() {
        if (device.getBondState() == BluetoothDevice.BOND_BONDED) {
            // No need to try to connect to devices when we don't support any profiles
            // on the target device.
            if (hidDeviceProfile.isProfileSupported(device)) {
                showActionDialog()
            }
        } else {
            // Discovery may be in progress so cancel discovery before attempting to bond.
            stopDiscovery()
            device.createBond()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun showActionDialog() {
        connectionState = hidDeviceProfile.getConnectionState(device)

        val builder = MaterialAlertDialogBuilder(getContext())
            .setTitle(getTitle())
            .setMessage(getSummary())

        if (connectionState == BluetoothProfile.STATE_CONNECTED
            || connectionState == BluetoothProfile.STATE_CONNECTING
        ) {
            builder.setPositiveButton(
                R.string.pref_bluetooth_disconnect,
                DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int ->
                    hidDataSender.requestConnect(null)
                })
        } else {
            builder.setPositiveButton(
                R.string.pref_bluetooth_connect,
                DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int ->
                    hidDataSender.requestConnect(device)
                })
        }

        if (connectionState == BluetoothProfile.STATE_CONNECTED) {
            builder.setNeutralButton(
                R.string.pref_bluetooth_select,
                DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int ->
                    hidDataSender.requestConnect(device)
                })
        } else if (device.getBluetoothClass() != null
            && device.getBluetoothClass().getMajorDeviceClass() != BluetoothClass.Device.Major.PHONE
        ) {
            builder.setNeutralButton(
                R.string.pref_bluetooth_forget,
                DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int -> requestUnpair() })
        }

        builder.setNegativeButton(
            android.R.string.cancel,
            DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int -> dialog!!.dismiss() })
        builder.show()
    }

    /** Request to unpair and remove the bond  */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun requestUnpair() {
        val state = device.getBondState()

        if (state == BluetoothDevice.BOND_BONDING) {
            BluetoothUtils.cancelBondProcess(device)
        } else if (state != BluetoothDevice.BOND_NONE) {
            MaterialAlertDialogBuilder(getContext())
                .setTitle(R.string.pref_bluetooth_unpair)
                .setMessage(device.getName())
                .setPositiveButton(
                    android.R.string.ok,
                    DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int ->
                        if (!BluetoothUtils.removeBond(device)) {
                            Log.w(TAG, "Unpair request rejected straight away.")
                        }
                    })
                .setNegativeButton(
                    android.R.string.cancel,
                    DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int -> dialog!!.dismiss() })
                .show()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_SCAN)
    private fun stopDiscovery() {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter != null) {
            if (adapter.isDiscovering()) {
                adapter.cancelDiscovery()
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun updateName() {
        var name = device.getName()
        if (TextUtils.isEmpty(name)) {
            name = getContext().getString(R.string.pref_bluetooth_unknown_device)
        }

        setTitle(name)
        notifyChanged()
    }

    /** Re-examine the device and update the bond state.  */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun updateBondState() {
        when (device.getBondState()) {
            BluetoothDevice.BOND_BONDED -> setStatusSummary(R.string.pref_bluetooth_paired)
            BluetoothDevice.BOND_BONDING -> setStatusSummary(R.string.pref_bluetooth_pairing)
            BluetoothDevice.BOND_NONE -> setStatusSummary(R.string.pref_bluetooth_available)
            else -> {}
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun updateClass() {
        if (device.getBluetoothClass() == null) {
            return
        }

        when (device.getBluetoothClass().getDeviceClass()) {
            BluetoothClass.Device.PHONE_CELLULAR, BluetoothClass.Device.PHONE_SMART, BluetoothClass.Device.PHONE_UNCATEGORIZED -> setIcon(
                R.drawable.ic_bt_phone
            )

            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER -> setIcon(
                R.drawable.ic_bt_headset
            )

            BluetoothClass.Device.WEARABLE_WRIST_WATCH -> setIcon(R.drawable.ic_bt_watch)
            else -> {}
        }
        notifyChanged()
    }

    /**
     * Update the preference summary with the profile connection state
     *
     *
     *
     * However, if no profiles are supported from the target device we indicate that
     * this target
     * device is unavailable.
     */
    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun updateProfileConnectionState() {
        connectionState = hidDeviceProfile.getConnectionState(device)
        if (!hidDeviceProfile.isProfileSupported(device)) {
            setEnabled(false)
            setStatusSummary(R.string.pref_bluetooth_unavailable)
        } else {
            when (connectionState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    setEnabled(true)
                    setStatusSummary(R.string.pref_bluetooth_connected)
                }

                BluetoothProfile.STATE_CONNECTING -> {
                    setEnabled(false)
                    setStatusSummary(R.string.pref_bluetooth_connecting)
                }

                BluetoothProfile.STATE_DISCONNECTING -> {
                    setEnabled(false)
                    setStatusSummary(R.string.pref_bluetooth_disconnecting)
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    setEnabled(true)
                    setStatusSummary(R.string.pref_bluetooth_disconnected)
                }

                else -> {}
            }
        }
    }

    private fun setStatusSummary(statusResId: Int) {
        setStatusSummary(getContext().getText(statusResId))
    }

    private fun setStatusSummary(statusText: CharSequence?) {
        val summaryText: CharSequence?
        val address = device.getAddress()
        if (TextUtils.isEmpty(address)) {
            summaryText = statusText
        } else if (TextUtils.isEmpty(statusText)) {
            summaryText = getContext().getString(R.string.pref_bluetooth_device_address, address)
        } else {
            summaryText = getContext()
                .getString(
                    R.string.pref_bluetooth_status_with_address,
                    statusText,
                    address
                )
        }
        setSummary(summaryText)
        notifyChanged()
    }

    companion object {
        private const val TAG = "BluetoothDevicePref"
    }
}
