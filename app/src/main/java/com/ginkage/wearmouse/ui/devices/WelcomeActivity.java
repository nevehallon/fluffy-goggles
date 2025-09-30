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

import static android.Manifest.permission.BLUETOOTH;
import static android.Manifest.permission.BLUETOOTH_ADVERTISE;
import static android.Manifest.permission.BLUETOOTH_CONNECT;
import static android.Manifest.permission.BLUETOOTH_SCAN;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.splashscreen.SplashScreen;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import com.ginkage.wearmouse.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey;
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

/** Main activity that is started from launcher. */
public class WelcomeActivity extends AppCompatActivity
		implements PreferenceHost, PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {
    private static final int PERMISSION_REQUEST_CODE = 1;
    private static final List<String> REQUIRED_PERMISSIONS =
            ImmutableList.of(BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, BLUETOOTH_SCAN, BLUETOOTH);
		private static final String TAG = "WelcomeActivity";
		private static final int VARIANT_PIN = BluetoothDevice.PAIRING_VARIANT_PIN;
		private static final int VARIANT_PASSKEY_CONFIRMATION = BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION;
		private static final int VARIANT_PASSKEY = lookupPairingVariant("PAIRING_VARIANT_PASSKEY", 1);
		private static final int VARIANT_CONSENT = lookupPairingVariant("PAIRING_VARIANT_CONSENT", 3);
		private static final int VARIANT_DISPLAY_PASSKEY = lookupPairingVariant("PAIRING_VARIANT_DISPLAY_PASSKEY", 4);
		private static final int VARIANT_DISPLAY_PIN = lookupPairingVariant("PAIRING_VARIANT_DISPLAY_PIN", 5);
		private static final int VARIANT_PIN_16_DIGITS = lookupPairingVariant("PAIRING_VARIANT_PIN_16_DIGITS", 7);

		private static int lookupPairingVariant(String fieldName, int fallback) {
			try {
				Field field = BluetoothDevice.class.getField(fieldName);
				return field.getInt(null);
			} catch (NoSuchFieldException | IllegalAccessException ignored) {
				return fallback;
			}
		}

    private OnboardingRequest onboardingRequest;
		@Nullable
		private AlertDialog pairingDialog;
		@Nullable
		private BluetoothDevice pendingPairingDevice;
		private boolean pairingReceiverRegistered;

		private final BroadcastReceiver bluetoothEventReceiver = new BroadcastReceiver() {
			@Override
			public void onReceive(Context context, Intent intent) {
				String action = intent.getAction();
				if (BluetoothDevice.ACTION_PAIRING_REQUEST.equals(action)) {
					BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
					int variant = intent.getIntExtra(
							BluetoothDevice.EXTRA_PAIRING_VARIANT,
							BluetoothDevice.ERROR);
					int passkey = intent.getIntExtra(
							BluetoothDevice.EXTRA_PAIRING_KEY,
							BluetoothDevice.ERROR);
					abortBroadcast();
					runOnUiThread(() -> showPairingRequestDialog(device, variant, passkey));
				} else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
					BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
					int state = intent.getIntExtra(
							BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
					if (pendingPairingDevice != null
							&& device != null
							&& pendingPairingDevice.equals(device)
							&& (state == BluetoothDevice.BOND_BONDED
									|| state == BluetoothDevice.BOND_NONE)) {
						runOnUiThread(() -> dismissPairingDialog());
					}
				}
			}
		};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        Toolbar toolbar = findViewById(R.id.welcome_toolbar);
        setSupportActionBar(toolbar);
    toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(false);
        }

        getSupportFragmentManager()
                .addOnBackStackChangedListener(
                        () -> {
                            if (getSupportActionBar() != null) {
                                boolean hasBackStack =
                                        getSupportFragmentManager().getBackStackEntryCount() > 0;
                                getSupportActionBar().setDisplayHomeAsUpEnabled(hasBackStack);
                            }
                        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            List<String> missingPermissions = new ArrayList<>();
            for (String permission : REQUIRED_PERMISSIONS) {
                if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                    missingPermissions.add(permission);
                }
            }
            if (!missingPermissions.isEmpty()) {
                requestPermissions(
                        missingPermissions.toArray(new String[0]), PERMISSION_REQUEST_CODE);
                return;
            }
        }

        maybeStartOnboarding();
    }

		@Override
		protected void onStart() {
			super.onStart();
			registerPairingReceiver();
		}

		@Override
		protected void onStop() {
			super.onStop();
			unregisterPairingReceiver();
		}

    @Override
    public void onRequestPermissionsResult(
            int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                maybeStartOnboarding();
            } else {
                Snackbar.make(
                                findViewById(R.id.welcome_container),
                                R.string.pref_bluetooth_unavailable,
                                Snackbar.LENGTH_LONG)
                        .show();
                finish();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (onboardingRequest != null && onboardingRequest.isMyResult(requestCode, data)) {
            if (resultCode == RESULT_OK) {
                onboardingRequest.setComplete();
                navigateTo(new PairedDevicesFragment(), true);
            } else {
                finish();
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void maybeStartOnboarding() {
        onboardingRequest = new OnboardingRequest(this, ScreenKey.WELCOME);
        if (onboardingRequest.isComplete()) {
            navigateTo(new PairedDevicesFragment(), false);
        } else {
            onboardingRequest.start();
        }
    }

		private void registerPairingReceiver() {
			if (pairingReceiverRegistered) {
				return;
			}
			IntentFilter filter = new IntentFilter();
			filter.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
			filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
			filter.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY);
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
				registerReceiver(bluetoothEventReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
			} else {
				registerReceiver(bluetoothEventReceiver, filter);
			}
			pairingReceiverRegistered = true;
		}

		private void unregisterPairingReceiver() {
			if (!pairingReceiverRegistered) {
				return;
			}
			try {
				unregisterReceiver(bluetoothEventReceiver);
			} catch (IllegalArgumentException ignored) {
				// Receiver already unregistered.
			}
			pairingReceiverRegistered = false;
			dismissPairingDialog();
		}

    @Override
    public void navigateTo(Fragment fragment, boolean addToBackStack) {
        FragmentTransaction transaction =
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.welcome_container, fragment);
        if (addToBackStack) {
            transaction.addToBackStack(null);
        }
        transaction.commit();
    }

		@Override
		public boolean onPreferenceStartFragment(
				PreferenceFragmentCompat caller, Preference pref) {
			String fragmentClass = pref.getFragment();
			if (fragmentClass == null) {
				return false;
			}
			Fragment fragment = getSupportFragmentManager()
					.getFragmentFactory()
					.instantiate(getClassLoader(), fragmentClass);
			Bundle args = pref.getExtras();
			fragment.setArguments(args == null ? null : new Bundle(args));
			fragment.setTargetFragment(caller, 0);
			navigateTo(fragment, true);
			return true;
		}

		private void showPairingRequestDialog(
				@Nullable BluetoothDevice device, int pairingVariant, int passkey) {
			dismissPairingDialog();
			pendingPairingDevice = device;

			final String deviceLabel = formatDeviceLabel(device);
			MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
					.setIcon(R.drawable.ic_bt_bluetooth)
					.setTitle(getString(R.string.bluetooth_pairing_title, deviceLabel))
					.setCancelable(false);

			if (pairingVariant == VARIANT_PASSKEY_CONFIRMATION) {
				final String code = formatPasskey(passkey);
				builder.setMessage(
						getString(
								R.string.bluetooth_pairing_confirm,
								code,
								deviceLabel))
						.setPositiveButton(
								R.string.bluetooth_pairing_accept,
								(dialog, which) -> {
									if (device != null) {
										device.setPairingConfirmation(true);
									}
								})
						.setNegativeButton(
								R.string.bluetooth_pairing_reject,
								(dialog, which) -> {
									if (device != null) {
										device.setPairingConfirmation(false);
										BluetoothUtils.cancelBondProcess(device);
									}
								});
			} else if (pairingVariant == VARIANT_CONSENT) {
				builder.setMessage(
						getString(
								R.string.bluetooth_pairing_consent, deviceLabel))
						.setPositiveButton(
								R.string.bluetooth_pairing_accept,
								(dialog, which) -> {
									if (device != null) {
										device.setPairingConfirmation(true);
									}
								})
						.setNegativeButton(
								R.string.bluetooth_pairing_reject,
								(dialog, which) -> {
									if (device != null) {
										device.setPairingConfirmation(false);
										BluetoothUtils.cancelBondProcess(device);
									}
								});
			} else if (pairingVariant == VARIANT_DISPLAY_PASSKEY
					|| pairingVariant == VARIANT_DISPLAY_PIN) {
				final String code = formatPasskey(passkey);
				builder.setMessage(
						getString(
								R.string.bluetooth_pairing_display,
								deviceLabel,
								code))
						.setPositiveButton(
								R.string.bluetooth_pairing_ok,
								(dialog, which) -> {
									// Nothing additional to do; dialog dismisses automatically.
								});
			} else if (pairingVariant == VARIANT_PASSKEY
					|| pairingVariant == VARIANT_PIN
					|| pairingVariant == VARIANT_PIN_16_DIGITS) {
				TextInputLayout inputLayout = new TextInputLayout(this);
				inputLayout.setHint(
						getString(R.string.bluetooth_pairing_enter_pin, deviceLabel));

				TextInputEditText inputField = new TextInputEditText(inputLayout.getContext());
				inputField.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
				inputField.setLayoutParams(
						new ViewGroup.LayoutParams(
								ViewGroup.LayoutParams.MATCH_PARENT,
								ViewGroup.LayoutParams.WRAP_CONTENT));
				inputLayout.addView(inputField);

				int padding = Math.round(getResources().getDisplayMetrics().density * 16);
				inputLayout.setPadding(padding, padding, padding, 0);

				builder.setView(inputLayout)
						.setPositiveButton(
								R.string.bluetooth_pairing_submit,
								(dialog, which) -> {
									if (device == null) {
										return;
									}
									CharSequence pin = inputField.getText();
									if (!TextUtils.isEmpty(pin)) {
										try {
											device.setPin(
													pin.toString()
															.getBytes(StandardCharsets.UTF_8));
											device.setPairingConfirmation(true);
										} catch (SecurityException e) {
											Log.w(TAG, "Unable to submit pairing PIN", e);
										}
									}
								})
						.setNegativeButton(
								R.string.bluetooth_pairing_reject,
								(dialog, which) -> {
									if (device != null) {
										BluetoothUtils.cancelBondProcess(device);
									}
								});
			} else {
				builder.setMessage(
						getString(
								R.string.bluetooth_pairing_consent, deviceLabel))
						.setPositiveButton(
								R.string.bluetooth_pairing_accept,
								(dialog, which) -> {
									if (device != null) {
										device.setPairingConfirmation(true);
									}
								})
						.setNegativeButton(
								R.string.bluetooth_pairing_reject,
								(dialog, which) -> {
									if (device != null) {
										device.setPairingConfirmation(false);
										BluetoothUtils.cancelBondProcess(device);
									}
								});
			}

			AlertDialog dialog = builder.create();
			dialog.setOnDismissListener(
					d -> {
						pairingDialog = null;
						pendingPairingDevice = null;
					});
			pairingDialog = dialog;
			pairingDialog.show();
		}

		private void dismissPairingDialog() {
			if (pairingDialog != null) {
				pairingDialog.dismiss();
				pairingDialog = null;
			}
			pendingPairingDevice = null;
		}

		private String formatDeviceLabel(@Nullable BluetoothDevice device) {
			if (device == null) {
				return getString(R.string.pref_bluetooth_unknown_device);
			}
			String name = device.getName();
			if (TextUtils.isEmpty(name)) {
				name = getString(R.string.pref_bluetooth_unknown_device);
			}
			String address = device.getAddress();
			if (TextUtils.isEmpty(address)) {
				return name;
			}
			return getString(R.string.pref_bluetooth_device_name_with_id, name, address);
		}

		private String formatPasskey(int passkey) {
			if (passkey == BluetoothDevice.ERROR || passkey < 0) {
				return "------";
			}
			return String.format(Locale.getDefault(), "%06d", passkey);
		}
}
