package com.ginkage.wearmouse.ui.input

import android.Manifest.permission
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.addCallback
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.input.KeyboardHelper
import com.ginkage.wearmouse.input.HidKeyboardDispatcher
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar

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

    private lateinit var hidDataSender: HidDataSender
    private lateinit var keyboardHelper: KeyboardHelper
    private lateinit var dispatcher: HidKeyboardDispatcher
    private lateinit var captureView: KeyboardCaptureView
    private lateinit var refocusButton: MaterialButton
    private lateinit var closeButton: MaterialButton
    private var hidListenerRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_keyboard_input)

        captureView = findViewById(R.id.keyboard_capture)
        refocusButton = findViewById(R.id.refocus_button)
        closeButton = findViewById(R.id.submit_button)

        hidDataSender = HidDataSender.getInstance()
        keyboardHelper = KeyboardHelper(hidDataSender)
        dispatcher = HidKeyboardDispatcher(keyboardHelper)
        captureView.attachDispatcher(dispatcher)
        captureView.setOnClickListener { requestFocusForInput() }
        hidDataSender.register(this, profileListener)
        hidListenerRegistered = true

        requestFocusForInput()

        refocusButton.setOnClickListener { requestFocusForInput() }

        closeButton.setOnClickListener {
            setResult(RESULT_OK)
            finish()
        }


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
        if (!hidDataSender.isHIDConnected) {
            showNotConnectedMessage()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        dispatcher.clearState()
        if (hidListenerRegistered) {
            hidDataSender.unregister(this, profileListener)
            hidListenerRegistered = false
        }
        super.onDestroy()
    }

    private fun handleDisconnected() {
        if (isFinishing || isDestroyed) {
            return
        }
        dispatcher.clearState()
        Toast.makeText(this, R.string.keyboard_live_update_disconnected, Toast.LENGTH_SHORT)
            .show()
        finish()
    }

    private fun requestFocusForInput() {
        captureView.requestFocus()
        // Post the keyboard show request to the view's message queue
        captureView.post {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(captureView, InputMethodManager.SHOW_IMPLICIT)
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
}
