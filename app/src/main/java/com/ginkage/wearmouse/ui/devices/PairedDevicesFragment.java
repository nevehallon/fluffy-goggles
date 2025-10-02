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

package com.ginkage.wearmouse.ui.devices;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.StrictMode;
import android.util.Log;
import android.view.View;
import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresPermission;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.bluetooth.HidDataSender;
import com.ginkage.wearmouse.bluetooth.HidDeviceProfile;
import com.ginkage.wearmouse.ui.input.ModeSelectFragment;
import java.util.ArrayList;
import java.util.List;

/** Paired Bluetooth devices list. */
public class PairedDevicesFragment extends PreferenceFragmentCompat {
	private static final String TAG = "BluetoothSettings";

	private static final int PREFERENCE_ORDER_NORMAL = 100;
	private static final int DISCOVERABLE_REQUEST = 3;

	private BluetoothAdapter bluetoothAdapter;
	private HidDeviceProfile hidDeviceProfile;
	private HidDataSender hidDataSender;

	private final List<Preference> bondedDevices = new ArrayList<>();

	private boolean scanReceiverRegistered;
	private boolean stateReceiverRegistered;
	private boolean discoverableIntentLaunched;
	private PreferenceHost preferenceHost;

	@Override
	public void onAttach(@NonNull Context context) {
		super.onAttach(context);
		bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
		hidDataSender = HidDataSender.getInstance();
		if (context instanceof PreferenceHost) {
			preferenceHost = (PreferenceHost) context;
		} else {
			throw new IllegalStateException("Parent activity must implement PreferenceHost");
		}
	}

	@RequiresPermission(allOf = {Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT})
    @Override
	public void onResume() {
		super.onResume();
		updateBluetoothStateAndDevices();
		View view = getView();
		if (view != null) {
			view.requestFocus();
		}
	}

	@Override
	public void onPause() {
		unregisterScanReceiver();
		super.onPause();
	}

	@RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
	@Override
	public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		if (requestCode == DISCOVERABLE_REQUEST) {
			discoverableIntentLaunched = false;
			if (resultCode == Activity.RESULT_CANCELED) {
				return;
			}
			if (bluetoothAdapter != null
					&& bluetoothAdapter.getScanMode() != BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
				Log.i(TAG, "Discoverable request approved but adapter not yet discoverable; waiting for system change");
			}
		}
	}

	@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
	@Override
	public void onDestroy() {
		Context context = getContext();
		if (context != null) {
			if (stateReceiverRegistered) {
				context.unregisterReceiver(bluetoothStateReceiver);
				stateReceiverRegistered = false;
			}
			if (hidDataSender != null) {
				hidDataSender.unregister(context, profileListener);
			}
			context.stopService(new Intent(context, NotificationService.class));
		}
		super.onDestroy();
	}

	@Override
	public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
		final StrictMode.ThreadPolicy oldPolicy = StrictMode.allowThreadDiskReads();
		try {
			setPreferencesFromResource(R.xml.prefs_paired_devices, rootKey);
		} finally {
			StrictMode.setThreadPolicy(oldPolicy);
		}

		Context context = requireContext();
		hidDeviceProfile = hidDataSender.register(context, profileListener);
		context.registerReceiver(
				bluetoothStateReceiver, new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
		stateReceiverRegistered = true;
	}

	@RequiresPermission(allOf = {Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN})
    protected void updateBluetoothStateAndDevices() {
		if (bluetoothAdapter == null) {
			return;
		}
		switch (bluetoothAdapter.getState()) {
			case BluetoothAdapter.STATE_OFF:
				unregisterScanReceiver();
				clearBondedDevices();
				break;
			case BluetoothAdapter.STATE_TURNING_ON:
			case BluetoothAdapter.STATE_TURNING_OFF:
				clearBondedDevices();
				startActivity(new Intent(requireContext(), BluetoothStateActivity.class));
				break;
			case BluetoothAdapter.STATE_ON:
				registerScanReceiver();
				updateBondedDevices();
				break;
			default: // fall out
		}
	}

	@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
	protected void updateBondedDevices() {
		if (bluetoothAdapter == null) {
			return;
		}
		for (BluetoothDevice device : bluetoothAdapter.getBondedDevices()) {
			updatePreferenceBondState(device);
		}
	}

	/** Examine the bond state of the device and update preference if necessary. */
	@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
	private void updatePreferenceBondState(final BluetoothDevice device) {
		final BluetoothDevicePreference pref = findOrAllocateDevicePreference(device);
		pref.updateBondState();
		pref.updateProfileConnectionState();
		switch (device.getBondState()) {
			case BluetoothDevice.BOND_BONDED:
				pref.setEnabled(true);
				pref.setOrder(PREFERENCE_ORDER_NORMAL);
				if (!bondedDevices.contains(pref)) {
					bondedDevices.add(pref);
				}
				if (getPreferenceScreen().findPreference(pref.getKey()) == null) {
					getPreferenceScreen().addPreference(pref);
				}
				break;
			case BluetoothDevice.BOND_NONE:
				pref.setEnabled(false);
				bondedDevices.remove(pref);
				getPreferenceScreen().removePreference(pref);
				break;
			case BluetoothDevice.BOND_BONDING:
				pref.setEnabled(false);
				break;
			default: // fall out
		}
	}

	protected void clearBondedDevices() {
		for (Preference p : bondedDevices) {
			getPreferenceScreen().removePreference(p);
		}
		bondedDevices.clear();
	}

	@RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private void registerScanReceiver() {
		final IntentFilter intentFilter = new IntentFilter();
		intentFilter.addAction(BluetoothDevice.ACTION_NAME_CHANGED);
		intentFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
		requireContext().registerReceiver(bluetoothScanReceiver, intentFilter);
		scanReceiverRegistered = true;

		ensureDiscoverable();
	}

	private void unregisterScanReceiver() {
		if (scanReceiverRegistered) {
			requireContext().unregisterReceiver(bluetoothScanReceiver);
			scanReceiverRegistered = false;
			BluetoothUtils.setScanMode(bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE, 0);
		}
	}

	@RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
	private boolean ensureDiscoverable() {
		if (bluetoothAdapter == null) {
			return false;
		}

		if (bluetoothAdapter.getScanMode() == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
			discoverableIntentLaunched = false;
			return true;
		}

		if (BluetoothUtils.setScanMode(
				bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE, 0)) {
			return true;
		}

		if (discoverableIntentLaunched) {
			return false;
		}

		Intent discoverableIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
		discoverableIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
		startActivityForResult(discoverableIntent, DISCOVERABLE_REQUEST);
		discoverableIntentLaunched = true;
		return false;
	}

	private final HidDataSender.ProfileListener profileListener = new HidDataSender.ProfileListener() {
		@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
		@Override
		@MainThread
		public void onServiceStateChanged(BluetoothProfile proxy) {
			if (proxy != null) {
				for (final BluetoothDevice device : bluetoothAdapter.getBondedDevices()) {
					final BluetoothDevicePreference pref = findDevicePreference(device);
					if (pref != null) {
						pref.updateProfileConnectionState();
					}
				}
			}
		}

		@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
		@Override
		@MainThread
		public void onConnectionStateChanged(BluetoothDevice device, int state) {
			updatePreferenceBondState(device);

			Context context = getContext();
			if (state != BluetoothProfile.STATE_DISCONNECTED) {
				Intent intent = NotificationService.buildIntent(device.getName(), state);
				intent.setClass(context, NotificationService.class);
				context.startService(intent);
			}

			if (state == BluetoothProfile.STATE_CONNECTED) {
				preferenceHost.navigateTo(new ModeSelectFragment(), true);
			}
		}

		@Override
		@MainThread
		public void onAppStatusChanged(boolean registered) {
			if (!registered) {
				getActivity().finish();
			}
		}
	};

	/** Handles bluetooth scan responses and other indicators. */
	private final BroadcastReceiver bluetoothScanReceiver = new BroadcastReceiver() {
		@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
		@Override
		public void onReceive(Context context, Intent intent) {
			if (getContext() == null) {
				Log.w(TAG, "BluetoothScanReceiver got intent with no context");
				return;
			}
			final BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);

			final String action = intent.getAction();
			switch (action == null ? "" : action) {
				case BluetoothDevice.ACTION_BOND_STATE_CHANGED:
					updatePreferenceBondState(device);
					break;
				case BluetoothDevice.ACTION_NAME_CHANGED:
					BluetoothDevicePreference pref = findDevicePreference(device);
					if (pref != null) {
						pref.updateName();
					}
					break;
				default: // fall out
			}
		}
	};

	/** Receiver to listen for changes in the bluetooth adapter state. */
	private final BroadcastReceiver bluetoothStateReceiver = new BroadcastReceiver() {
		@RequiresPermission(allOf = {Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT})
        @Override
		public void onReceive(Context context, Intent intent) {
			if (getContext() == null) {
				Log.w(TAG, "BluetoothStateReceiver got intent with no context");
				return;
			}
			if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
				updateBluetoothStateAndDevices();
			}
		}
	};

	/**
	 * Looks for a preference in the preference group.
	 *
	 * <p>
	 * Returns null if no preference found.
	 */
	private BluetoothDevicePreference findDevicePreference(final BluetoothDevice device) {
		Preference preference = findPreference(device.getAddress());
		return preference instanceof BluetoothDevicePreference
				? (BluetoothDevicePreference) preference
				: null;
	}

	/**
	 * Looks for a preference in the preference group.
	 *
	 * <p>
	 * Allocates a new preference if none found.
	 */
	@RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
	private BluetoothDevicePreference findOrAllocateDevicePreference(final BluetoothDevice device) {
		BluetoothDevicePreference pref = findDevicePreference(device);
		if (pref == null) {
			pref = new BluetoothDevicePreference(requireContext(), device, hidDeviceProfile);
		}
		return pref;
	}
}
