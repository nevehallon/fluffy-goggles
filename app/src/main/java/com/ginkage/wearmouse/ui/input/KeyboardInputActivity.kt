package com.ginkage.wearmouse.ui.input

import android.Manifest.permission
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.CompoundButton
import android.widget.Toast
import androidx.activity.addCallback
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.input.KeyboardHelper
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/** Simple UI for capturing keyboard text input on phones.  */
class KeyboardInputActivity : AppCompatActivity() {
    private val profileListener: ProfileListener = object : ProfileListener {
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) {
                runOnUiThread(Runnable { this@KeyboardInputActivity.handleDisconnected() })
            }
        }

        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                runOnUiThread(Runnable { this@KeyboardInputActivity.handleDisconnected() })
            }
        }

        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
        }
    }

    private var hidDataSender: HidDataSender? = null
    private var keyboardHelper: KeyboardHelper? = null
    private var inputLayout: TextInputLayout? = null
    private var inputEditText: TextInputEditText? = null
    private var submitButton: MaterialButton? = null
    private var liveUpdateSwitch: MaterialSwitch? = null
    private var hidePreviewSwitch: MaterialSwitch? = null
    private var refocusButton: MaterialButton? = null
    private var liveUpdatesEnabled = false
    private var hidePreviewEnabled = false
    private var suppressLiveUpdates = false
    private var suppressLiveToggleCallback = false
    private var hidListenerRegistered = false

    private val liveTypingWatcher: TextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
        }

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            if (!liveUpdatesEnabled || suppressLiveUpdates) {
                return
            }
            if (hidDataSender?.isHIDConnected != true) {
                updateLiveUpdateMode(false, false)
                showNotConnectedMessage()
                return
            }

            if (before > 0) {
                sendBackspaces(before)
            }
            if (count > 0) {
                val inserted = s.subSequence(start, start + count)
                sendCharacters(inserted)
            }
        }

        override fun afterTextChanged(s: Editable?) {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_keyboard_input)

        inputLayout = findViewById<TextInputLayout>(R.id.input_layout)
        inputEditText = findViewById<TextInputEditText>(R.id.input_text)
        submitButton = findViewById<MaterialButton>(R.id.submit_button)
        liveUpdateSwitch = findViewById<MaterialSwitch>(R.id.live_update_switch)
        hidePreviewSwitch = findViewById<MaterialSwitch>(R.id.hide_preview_switch)
        refocusButton = findViewById<MaterialButton>(R.id.refocus_button)

        hidDataSender = HidDataSender.Companion.getInstance()
        keyboardHelper = KeyboardHelper(hidDataSender)
        hidDataSender!!.register(this, profileListener)
        hidListenerRegistered = true

        suppressLiveUpdates = true
        inputEditText!!.addTextChangedListener(liveTypingWatcher)
        inputEditText!!.post(Runnable { suppressLiveUpdates = false })
        requestFocusForInput()

        val liveListener =
            CompoundButton.OnCheckedChangeListener { _: CompoundButton?, isChecked: Boolean ->
                if (suppressLiveToggleCallback) {
                    return@OnCheckedChangeListener
                }
                updateLiveUpdateMode(isChecked, true)
            }

        val hideListener =
            CompoundButton.OnCheckedChangeListener { _: CompoundButton?, isChecked: Boolean ->
                updatePreviewVisibility(
                    isChecked,
                    true
                )
            }

        val savedLive = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_LIVE_UPDATES, false)
        liveUpdateSwitch!!.setChecked(savedLive)
        updateLiveUpdateMode(savedLive, false)
        liveUpdateSwitch!!.setOnCheckedChangeListener(liveListener)

        val savedHide = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_HIDE_PREVIEW, false)
        hidePreviewSwitch!!.setChecked(savedHide)
        updatePreviewVisibility(savedHide, false)
        hidePreviewSwitch!!.setOnCheckedChangeListener(hideListener)

        refocusButton!!.setOnClickListener(View.OnClickListener { _: View? -> requestFocusForInput() })

        submitButton!!.setOnClickListener(
            View.OnClickListener { _: View? ->
                val text: CharSequence? = inputEditText!!.getText()
                val result = Intent()
                if (text != null) {
                    result.putExtra(EXTRA_RESULT_TEXT, text)
                }
                setResult(RESULT_OK, result)
                finish()
            })


        // Register back callback using a lambda
        onBackPressedDispatcher.addCallback(this /* lifecycleOwner */) {
            // `this` is an OnBackPressedCallback instance.
            // Mirror previous behavior: return canceled result and finish activity.
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        if (hidDataSender?.isHIDConnected != true) {
            updateLiveUpdateMode(false, false)
            showNotConnectedMessage()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        if (hidListenerRegistered) {
            hidDataSender!!.unregister(this, profileListener)
            hidListenerRegistered = false
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LIVE_UPDATES, liveUpdatesEnabled)
        outState.putBoolean(STATE_HIDE_PREVIEW, hidePreviewEnabled)
    }

    private fun updateLiveUpdateMode(enabled: Boolean, userInitiated: Boolean) {
        if (enabled && hidDataSender?.isHIDConnected != true) {
            suppressLiveToggleCallback = true
            liveUpdateSwitch!!.setChecked(false)
            suppressLiveToggleCallback = false
            liveUpdatesEnabled = false
            showNotConnectedMessage()
            return
        }
        liveUpdatesEnabled = enabled
        if (liveUpdatesEnabled && userInitiated) {
            val root = findViewById<View?>(R.id.keyboard_root)
            if (root != null) {
                Snackbar.make(root, R.string.keyboard_live_update_enabled, Snackbar.LENGTH_SHORT)
                    .show()
            }
        }
    }

    private fun updatePreviewVisibility(hide: Boolean, userInitiated: Boolean) {
        hidePreviewEnabled = hide
        refocusButton!!.visibility = if (hide) View.VISIBLE else View.GONE
        inputLayout!!.alpha = if (hide) 0f else 1f
        inputLayout!!.setImportantForAccessibility(
            if (hide)
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            else
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        )
        inputEditText!!.isCursorVisible = !hide
        if (hide && userInitiated) {
            requestFocusForInput()
            val root = findViewById<View?>(R.id.keyboard_root)
            if (root != null) {
                Snackbar.make(root, R.string.keyboard_hide_preview_hint, Snackbar.LENGTH_SHORT)
                    .show()
            }
        }
    }

    private fun sendBackspaces(count: Int) {
        for (i in 0 until count) {
            keyboardHelper!!.sendKeyPress(
                KeyboardHelper.Modifier.Companion.NONE,
                KeyboardHelper.Key.Companion.BACKSPACE
            )
        }
    }

    private fun sendCharacters(text: CharSequence) {
        for (i in 0 until text.length) {
            val ch = text.get(i)
            when (ch) {
                '\n', '\r' -> keyboardHelper!!.sendKeyPress(
                    KeyboardHelper.Modifier.Companion.NONE, KeyboardHelper.Key.Companion.ENTER
                )

                '\t' -> keyboardHelper!!.sendKeyPress(
                    KeyboardHelper.Modifier.Companion.NONE, KeyboardHelper.Key.Companion.TAB
                )

                else -> keyboardHelper!!.sendChar(ch)
            }
        }
    }

    private fun handleDisconnected() {
        if (isFinishing || isDestroyed) {
            return
        }
        Toast.makeText(this, R.string.keyboard_live_update_disconnected, Toast.LENGTH_SHORT)
            .show()
        finish()
    }

    private fun requestFocusForInput() {
        inputEditText!!.requestFocus()
        inputEditText!!.setSelection(inputEditText!!.length())
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager?
        if (imm != null) {
            imm.showSoftInput(inputEditText, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun showNotConnectedMessage() {
        val root = findViewById<View?>(R.id.keyboard_root)
        if (root != null) {
            Snackbar.make(root, R.string.keyboard_live_update_not_connected, Snackbar.LENGTH_LONG)
                .show()
        } else {
            Toast.makeText(this, R.string.keyboard_live_update_not_connected, Toast.LENGTH_SHORT)
                .show()
        }
    }

    companion object {
        const val EXTRA_RESULT_TEXT: String = "com.ginkage.wearmouse.RESULT_TEXT"

        private const val STATE_LIVE_UPDATES = "state_live_updates"
        private const val STATE_HIDE_PREVIEW = "state_hide_preview"
    }
}
