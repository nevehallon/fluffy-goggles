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
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedDispatcher
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.common.collect.ImmutableList
import java.nio.charset.StandardCharsets
import java.util.Locale

/** Main activity that is started from launcher.  */
class WelcomeActivity : AppCompatActivity(), PreferenceHost,
    PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {
    private var onboardingRequest: OnboardingRequest? = null
    private var pairingDialog: AlertDialog? = null
    private var pendingPairingDevice: BluetoothDevice? = null
    private var pairingReceiverRegistered = false

    private val bluetoothEventReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        @RequiresPermission(allOf = [permission.BLUETOOTH_PRIVILEGED, permission.BLUETOOTH_CONNECT])
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.getAction()
            if (BluetoothDevice.ACTION_PAIRING_REQUEST == action) {
                val device =
                    intent.getParcelableExtra<BluetoothDevice?>(BluetoothDevice.EXTRA_DEVICE)
                val variant = intent.getIntExtra(
                    BluetoothDevice.EXTRA_PAIRING_VARIANT,
                    BluetoothDevice.ERROR
                )
                val passkey = intent.getIntExtra(
                    BluetoothDevice.EXTRA_PAIRING_KEY,
                    BluetoothDevice.ERROR
                )
                abortBroadcast()
                runOnUiThread(Runnable { showPairingRequestDialog(device, variant, passkey) })
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED == action) {
                val device =
                    intent.getParcelableExtra<BluetoothDevice?>(BluetoothDevice.EXTRA_DEVICE)
                val state = intent.getIntExtra(
                    BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR
                )
                if (pendingPairingDevice != null && device != null && pendingPairingDevice == device
                    && (state == BluetoothDevice.BOND_BONDED
                            || state == BluetoothDevice.BOND_NONE)
                ) {
                    runOnUiThread(Runnable { dismissPairingDialog() })
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_welcome)

        val toolbar = findViewById<Toolbar>(R.id.welcome_toolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener(View.OnClickListener { _: View? ->
            onBackPressedDispatcher.onBackPressed()
        })
        if (getSupportActionBar() != null) {
            getSupportActionBar()!!.setDisplayHomeAsUpEnabled(false)
        }

        getSupportFragmentManager()
            .addOnBackStackChangedListener(
                FragmentManager.OnBackStackChangedListener {
                    if (getSupportActionBar() != null) {
                        val hasBackStack = getSupportFragmentManager().getBackStackEntryCount() > 0
                        getSupportActionBar()!!.setDisplayHomeAsUpEnabled(hasBackStack)
                    }
                })

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val missingPermissions: MutableList<String?> = ArrayList<String?>()
            for (permission in REQUIRED_PERMISSIONS) {
                if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                    missingPermissions.add(permission)
                }
            }
            if (!missingPermissions.isEmpty()) {
                requestPermissions(
                    missingPermissions.toTypedArray<String?>(), PERMISSION_REQUEST_CODE
                )
                return
            }
        }

        maybeStartOnboarding()
    }

    override fun onStart() {
        super.onStart()
        registerPairingReceiver()
    }

    override fun onStop() {
        super.onStop()
        unregisterPairingReceiver()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String?>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.size > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                maybeStartOnboarding()
            } else {
                Snackbar.make(
                    findViewById<View?>(R.id.welcome_container),
                    R.string.pref_bluetooth_unavailable,
                    Snackbar.LENGTH_LONG
                )
                    .show()
                finish()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (onboardingRequest != null && onboardingRequest!!.isMyResult(requestCode, data)) {
            if (resultCode == RESULT_OK) {
                onboardingRequest!!.setComplete()
                navigateTo(PairedDevicesFragment(), true)
            } else {
                finish()
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.getItemId() == android.R.id.home) {
             onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun maybeStartOnboarding() {
        onboardingRequest = OnboardingRequest(this, ScreenKey.WELCOME)
        if (onboardingRequest!!.isComplete) {
            navigateTo(PairedDevicesFragment(), false)
        } else {
            onboardingRequest!!.start()
        }
    }

    private fun registerPairingReceiver() {
        if (pairingReceiverRegistered) {
            return
        }
        val filter = IntentFilter()
        filter.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        filter.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(bluetoothEventReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(bluetoothEventReceiver, filter)
        }
        pairingReceiverRegistered = true
    }

    private fun unregisterPairingReceiver() {
        if (!pairingReceiverRegistered) {
            return
        }
        try {
            unregisterReceiver(bluetoothEventReceiver)
        } catch (ignored: IllegalArgumentException) {
            // Receiver already unregistered.
        }
        pairingReceiverRegistered = false
        dismissPairingDialog()
    }

    override fun navigateTo(fragment: Fragment?, addToBackStack: Boolean) {
        val transaction = fragment?.let { frag ->
            getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.welcome_container, frag)
        }
        if (addToBackStack) {
            transaction?.addToBackStack(null)
        }
        transaction?.commit()
    }

    override fun onPreferenceStartFragment(
        caller: PreferenceFragmentCompat, pref: Preference
    ): Boolean {
        val fragmentClass = pref.getFragment()
        if (fragmentClass == null) {
            return false
        }
        val fragment = getSupportFragmentManager()
            .getFragmentFactory()
            .instantiate(getClassLoader(), fragmentClass)
        val args = pref.getExtras()
        fragment.setArguments(if (args == null) null else Bundle(args))
        fragment.setTargetFragment(caller, 0)
        navigateTo(fragment, true)
        return true
    }

    @RequiresPermission(allOf = [permission.BLUETOOTH_PRIVILEGED, permission.BLUETOOTH_CONNECT])
    private fun showPairingRequestDialog(
        device: BluetoothDevice?, pairingVariant: Int, passkey: Int
    ) {
        dismissPairingDialog()
        pendingPairingDevice = device

        val deviceLabel = formatDeviceLabel(device)
        val builder = MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_bt_bluetooth)
            .setTitle(getString(R.string.bluetooth_pairing_title, deviceLabel))
            .setCancelable(false)

        if (pairingVariant == VARIANT_PASSKEY_CONFIRMATION) {
            val code = formatPasskey(passkey)
            builder.setMessage(
                getString(
                    R.string.bluetooth_pairing_confirm,
                    code,
                    deviceLabel
                )
            )
                .setPositiveButton(
                    R.string.bluetooth_pairing_accept,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            device.setPairingConfirmation(true)
                        }
                    })
                .setNegativeButton(
                    R.string.bluetooth_pairing_reject,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            device.setPairingConfirmation(false)
                            BluetoothUtils.cancelBondProcess(device)
                        }
                    })
        } else if (pairingVariant == VARIANT_CONSENT) {
            builder.setMessage(
                getString(
                    R.string.bluetooth_pairing_consent, deviceLabel
                )
            )
                .setPositiveButton(
                    R.string.bluetooth_pairing_accept,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            device.setPairingConfirmation(true)
                        }
                    })
                .setNegativeButton(
                    R.string.bluetooth_pairing_reject,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            device.setPairingConfirmation(false)
                            BluetoothUtils.cancelBondProcess(device)
                        }
                    })
        } else if (pairingVariant == VARIANT_DISPLAY_PASSKEY
            || pairingVariant == VARIANT_DISPLAY_PIN
        ) {
            val code = formatPasskey(passkey)
            builder.setMessage(
                getString(
                    R.string.bluetooth_pairing_display,
                    deviceLabel,
                    code
                )
            )
                .setPositiveButton(
                    R.string.bluetooth_pairing_ok,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int -> })
        } else if (pairingVariant == VARIANT_PASSKEY || pairingVariant == VARIANT_PIN || pairingVariant == VARIANT_PIN_16_DIGITS) {
            val inputLayout = TextInputLayout(this)
            inputLayout.setHint(
                getString(R.string.bluetooth_pairing_enter_pin, deviceLabel)
            )

            val inputField = TextInputEditText(inputLayout.getContext())
            inputField.setInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            inputField.setLayoutParams(
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            inputLayout.addView(inputField)

            val padding = Math.round(getResources().getDisplayMetrics().density * 16)
            inputLayout.setPadding(padding, padding, padding, 0)

            builder.setView(inputLayout)
                .setPositiveButton(
                    R.string.bluetooth_pairing_submit,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device == null) {
                            return@OnClickListener
                        }
                        val pin: CharSequence? = inputField.getText()
                        if (!TextUtils.isEmpty(pin)) {
                            try {
                                device.setPin(
                                    pin.toString()
                                        .toByteArray(StandardCharsets.UTF_8)
                                )
                                device.setPairingConfirmation(true)
                            } catch (e: SecurityException) {
                                Log.w(TAG, "Unable to submit pairing PIN", e)
                            }
                        }
                    })
                .setNegativeButton(
                    R.string.bluetooth_pairing_reject,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            BluetoothUtils.cancelBondProcess(device)
                        }
                    })
        } else {
            builder.setMessage(
                getString(
                    R.string.bluetooth_pairing_consent, deviceLabel
                )
            )
                .setPositiveButton(
                    R.string.bluetooth_pairing_accept,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            device.setPairingConfirmation(true)
                        }
                    })
                .setNegativeButton(
                    R.string.bluetooth_pairing_reject,
                    DialogInterface.OnClickListener { _: DialogInterface?, _: Int ->
                        if (device != null) {
                            device.setPairingConfirmation(false)
                            BluetoothUtils.cancelBondProcess(device)
                        }
                    })
        }

        val dialog = builder.create()
        dialog.setOnDismissListener(
            DialogInterface.OnDismissListener { _: DialogInterface? ->
                pairingDialog = null
                pendingPairingDevice = null
            })
        pairingDialog = dialog
        pairingDialog!!.show()
    }

    private fun dismissPairingDialog() {
        if (pairingDialog != null) {
            pairingDialog!!.dismiss()
            pairingDialog = null
        }
        pendingPairingDevice = null
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun formatDeviceLabel(device: BluetoothDevice?): String {
        if (device == null) {
            return getString(R.string.pref_bluetooth_unknown_device)
        }
        var name = device.getName()
        if (TextUtils.isEmpty(name)) {
            name = getString(R.string.pref_bluetooth_unknown_device)
        }
        val address = device.getAddress()
        if (TextUtils.isEmpty(address)) {
            return name
        }
        return getString(R.string.pref_bluetooth_device_name_with_id, name, address)
    }

    private fun formatPasskey(passkey: Int): String {
        if (passkey == BluetoothDevice.ERROR || passkey < 0) {
            return "------"
        }
        return String.format(Locale.getDefault(), "%06d", passkey)
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 1
        private val REQUIRED_PERMISSIONS: MutableList<String> = ImmutableList.of<String>(
            permission.BLUETOOTH_ADVERTISE, permission.BLUETOOTH_CONNECT,
            permission.BLUETOOTH_SCAN, permission.BLUETOOTH
        )
        private const val TAG = "WelcomeActivity"
        private val VARIANT_PIN = BluetoothDevice.PAIRING_VARIANT_PIN
        private val VARIANT_PASSKEY_CONFIRMATION =
            BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION
        private val VARIANT_PASSKEY: Int = lookupPairingVariant("PAIRING_VARIANT_PASSKEY", 1)
        private val VARIANT_CONSENT: Int = lookupPairingVariant("PAIRING_VARIANT_CONSENT", 3)
        private val VARIANT_DISPLAY_PASSKEY: Int =
            lookupPairingVariant("PAIRING_VARIANT_DISPLAY_PASSKEY", 4)
        private val VARIANT_DISPLAY_PIN: Int =
            lookupPairingVariant("PAIRING_VARIANT_DISPLAY_PIN", 5)
        private val VARIANT_PIN_16_DIGITS: Int =
            lookupPairingVariant("PAIRING_VARIANT_PIN_16_DIGITS", 7)

        private fun lookupPairingVariant(fieldName: String, fallback: Int): Int {
            try {
                val field = BluetoothDevice::class.java.getField(fieldName)
                return field.getInt(null)
            } catch (ignored: NoSuchFieldException) {
                return fallback
            } catch (ignored: IllegalAccessException) {
                return fallback
            }
        }
    }
}
