package com.ginkage.wearmouse.ui.input;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.bluetooth.HidDataSender;
import com.ginkage.wearmouse.input.KeyboardHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** Simple UI for capturing keyboard text input on phones. */
public class KeyboardInputActivity extends AppCompatActivity {

    public static final String EXTRA_RESULT_TEXT = "com.ginkage.wearmouse.RESULT_TEXT";

		private static final String STATE_LIVE_UPDATES = "state_live_updates";
		private static final String STATE_HIDE_PREVIEW = "state_hide_preview";

		private final HidDataSender.ProfileListener profileListener = new HidDataSender.ProfileListener() {
			@Override
			public void onConnectionStateChanged(BluetoothDevice device, int state) {
				if (state == BluetoothProfile.STATE_DISCONNECTED) {
					runOnUiThread(KeyboardInputActivity.this::handleDisconnected);
				}
			}

			@Override
			public void onAppStatusChanged(boolean registered) {
				if (!registered) {
					runOnUiThread(KeyboardInputActivity.this::handleDisconnected);
				}
			}

			@Override
			public void onServiceStateChanged(BluetoothProfile proxy) {
			}
		};

		private HidDataSender hidDataSender;
		private KeyboardHelper keyboardHelper;
		private TextInputLayout inputLayout;
		private TextInputEditText inputEditText;
		private MaterialButton submitButton;
		private MaterialSwitch liveUpdateSwitch;
		private MaterialSwitch hidePreviewSwitch;
		private MaterialButton refocusButton;
		private boolean liveUpdatesEnabled;
		private boolean hidePreviewEnabled;
		private boolean suppressLiveUpdates;
		private boolean suppressLiveToggleCallback;
		private boolean hidListenerRegistered;

		private final TextWatcher liveTypingWatcher = new TextWatcher() {
			@Override
			public void beforeTextChanged(CharSequence s, int start, int count, int after) {
			}

			@Override
			public void onTextChanged(CharSequence s, int start, int before, int count) {
				if (!liveUpdatesEnabled || suppressLiveUpdates) {
					return;
				}
				if (!hidDataSender.isConnected()) {
					updateLiveUpdateMode(false, false);
					showNotConnectedMessage();
					return;
				}

				if (before > 0) {
					sendBackspaces(before);
				}
				if (count > 0) {
					CharSequence inserted = s.subSequence(start, start + count);
					sendCharacters(inserted);
				}
			}

			@Override
			public void afterTextChanged(Editable s) {
			}
		};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_keyboard_input);

				inputLayout = findViewById(R.id.input_layout);
				inputEditText = findViewById(R.id.input_text);
				submitButton = findViewById(R.id.submit_button);
				liveUpdateSwitch = findViewById(R.id.live_update_switch);
				hidePreviewSwitch = findViewById(R.id.hide_preview_switch);
				refocusButton = findViewById(R.id.refocus_button);

				hidDataSender = HidDataSender.getInstance();
				keyboardHelper = new KeyboardHelper(hidDataSender);
				hidDataSender.register(this, profileListener);
				hidListenerRegistered = true;

				suppressLiveUpdates = true;
				inputEditText.addTextChangedListener(liveTypingWatcher);
				inputEditText.post(() -> suppressLiveUpdates = false);
				requestFocusForInput();

				CompoundButton.OnCheckedChangeListener liveListener = (buttonView, isChecked) -> {
					if (suppressLiveToggleCallback) {
						return;
					}
					updateLiveUpdateMode(isChecked, true);
				};

				CompoundButton.OnCheckedChangeListener hideListener = (buttonView,
						isChecked) -> updatePreviewVisibility(isChecked, true);

				boolean savedLive = savedInstanceState != null
						&& savedInstanceState.getBoolean(STATE_LIVE_UPDATES, false);
				liveUpdateSwitch.setChecked(savedLive);
				updateLiveUpdateMode(savedLive, false);
				liveUpdateSwitch.setOnCheckedChangeListener(liveListener);

				boolean savedHide = savedInstanceState != null
						&& savedInstanceState.getBoolean(STATE_HIDE_PREVIEW, false);
				hidePreviewSwitch.setChecked(savedHide);
				updatePreviewVisibility(savedHide, false);
				hidePreviewSwitch.setOnCheckedChangeListener(hideListener);

				refocusButton.setOnClickListener(v -> requestFocusForInput());

        submitButton.setOnClickListener(
                v -> {
                    CharSequence text = inputEditText.getText();
                    Intent result = new Intent();
                    if (text != null) {
                        result.putExtra(EXTRA_RESULT_TEXT, text);
                    }
                    setResult(RESULT_OK, result);
                    finish();
                });
    }

		@Override
		protected void onResume() {
			super.onResume();
			if (!hidDataSender.isConnected()) {
				updateLiveUpdateMode(false, false);
				showNotConnectedMessage();
			}
		}

		@Override
		protected void onDestroy() {
			if (hidListenerRegistered) {
				hidDataSender.unregister(this, profileListener);
				hidListenerRegistered = false;
			}
			super.onDestroy();
		}

		@Override
		protected void onSaveInstanceState(Bundle outState) {
			super.onSaveInstanceState(outState);
			outState.putBoolean(STATE_LIVE_UPDATES, liveUpdatesEnabled);
			outState.putBoolean(STATE_HIDE_PREVIEW, hidePreviewEnabled);
		}

    @Override
    public void onBackPressed() {
        setResult(RESULT_CANCELED);
        super.onBackPressed();
    }

		private void updateLiveUpdateMode(boolean enabled, boolean userInitiated) {
			if (enabled && !hidDataSender.isConnected()) {
				suppressLiveToggleCallback = true;
				liveUpdateSwitch.setChecked(false);
				suppressLiveToggleCallback = false;
				liveUpdatesEnabled = false;
				showNotConnectedMessage();
				return;
			}
			liveUpdatesEnabled = enabled;
			if (liveUpdatesEnabled && userInitiated) {
				View root = findViewById(R.id.keyboard_root);
				if (root != null) {
					Snackbar.make(root, R.string.keyboard_live_update_enabled, Snackbar.LENGTH_SHORT)
							.show();
				}
			}
		}

		private void updatePreviewVisibility(boolean hide, boolean userInitiated) {
			hidePreviewEnabled = hide;
			refocusButton.setVisibility(hide ? View.VISIBLE : View.GONE);
			inputLayout.setAlpha(hide ? 0f : 1f);
			inputLayout.setImportantForAccessibility(
					hide
							? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
							: View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
			inputEditText.setCursorVisible(!hide);
			if (hide && userInitiated) {
				requestFocusForInput();
				View root = findViewById(R.id.keyboard_root);
				if (root != null) {
					Snackbar.make(root, R.string.keyboard_hide_preview_hint, Snackbar.LENGTH_SHORT)
							.show();
				}
			}
		}

		private void sendBackspaces(int count) {
			for (int i = 0; i < count; i++) {
				keyboardHelper.sendKeyPress(KeyboardHelper.Modifier.NONE, KeyboardHelper.Key.BACKSPACE);
			}
		}

		private void sendCharacters(CharSequence text) {
			for (int i = 0; i < text.length(); i++) {
				char ch = text.charAt(i);
				switch (ch) {
					case '\n':
					case '\r':
						keyboardHelper.sendKeyPress(
								KeyboardHelper.Modifier.NONE, KeyboardHelper.Key.ENTER);
						break;
					case '\t':
						keyboardHelper.sendKeyPress(
								KeyboardHelper.Modifier.NONE, KeyboardHelper.Key.TAB);
						break;
					default:
						keyboardHelper.sendChar(ch);
						break;
				}
			}
		}

		private void handleDisconnected() {
			if (isFinishing() || isDestroyed()) {
				return;
			}
			Toast.makeText(this, R.string.keyboard_live_update_disconnected, Toast.LENGTH_SHORT)
					.show();
			finish();
		}

		private void requestFocusForInput() {
			inputEditText.requestFocus();
			inputEditText.setSelection(inputEditText.length());
			InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null) {
				imm.showSoftInput(inputEditText, InputMethodManager.SHOW_IMPLICIT);
			}
		}

		private void showNotConnectedMessage() {
			View root = findViewById(R.id.keyboard_root);
			if (root != null) {
				Snackbar.make(root, R.string.keyboard_live_update_not_connected, Snackbar.LENGTH_LONG)
						.show();
			} else {
				Toast.makeText(this, R.string.keyboard_live_update_not_connected, Toast.LENGTH_SHORT)
						.show();
			}
		}
}
