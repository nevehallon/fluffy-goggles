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
package com.ginkage.wearmouse.ui.input

import android.Manifest.permission
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.annotation.RequiresPermission
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.KeyboardInputController

/**
 * Main menu for choosing the input mode. Also handles the Keyboard Input mode.
 */
class ModeSelectFragment : PreferenceFragmentCompat() {
    private var keyboardController: KeyboardInputController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keyboardController =
            KeyboardInputController(KeyboardInputController.Ui { requireActivity().finish() })
        keyboardController!!.onCreate(requireContext())
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.prefs_mode_select, rootKey)

        assignIntent(KEY_PREF_INPUT_MOUSE, InputActivity.InputMode.Companion.MOUSE)
        assignIntent(KEY_PREF_INPUT_TOUCHPAD, InputActivity.InputMode.Companion.TOUCHPAD)
        assignIntent(KEY_PREF_INPUT_CURSOR, InputActivity.InputMode.Companion.KEYPAD)

        val keyboardPref = findPreference<Preference?>(KEY_PREF_INPUT_KEYBOARD)
        if (keyboardPref != null) {
            keyboardPref.setOnPreferenceClickListener(
                Preference.OnPreferenceClickListener { p: Preference? ->
                    val intent = keyboardController!!.getInputIntent(requireContext())
                    startActivityForResult(intent, INPUT_REQUEST_CODE)
                    true
                })
        }
    }

    override fun onResume() {
        super.onResume()
        keyboardController!!.onResume()
        if (getView() != null) {
            requireView().requestFocus()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        keyboardController!!.onDestroy(requireContext())
        super.onDestroy()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == INPUT_REQUEST_CODE && resultCode == Activity.RESULT_OK) {
            keyboardController!!.onActivityResult(data)
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun assignIntent(prefKey: String, inputMode: Int) {
        val preference = findPreference<Preference?>(prefKey)
        if (preference != null) {
            preference.setOnPreferenceClickListener(
                Preference.OnPreferenceClickListener { pref: Preference? ->
                    startActivity(
                        Intent(requireContext(), InputActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            .putExtra(InputActivity.Companion.EXTRA_INPUT_MODE, inputMode)
                    )
                    true
                })
        }
    }

    companion object {
        private const val KEY_PREF_INPUT_MOUSE = "pref_inputMouse"
        private const val KEY_PREF_INPUT_TOUCHPAD = "pref_inputTouchpad"
        private const val KEY_PREF_INPUT_CURSOR = "pref_inputCursor"
        private const val KEY_PREF_INPUT_KEYBOARD = "pref_inputKeyboard"
        private const val INPUT_REQUEST_CODE = 1
    }
}
