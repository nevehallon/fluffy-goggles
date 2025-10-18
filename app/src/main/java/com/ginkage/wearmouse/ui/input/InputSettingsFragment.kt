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

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.StrictMode
import androidx.preference.Preference
import androidx.preference.Preference.SummaryProvider
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.ginkage.wearmouse.ui.onboarding.OnboardingController
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest
import java.util.Locale
import kotlin.math.roundToInt

/** The main Settings fragment.  */
class InputSettingsFragment : PreferenceFragmentCompat() {
    private var settings: SettingsUtil? = null
    private var calibrationPref: SwitchPreferenceCompat? = null
    private var onboardingRequest: OnboardingRequest? = null

    private var sensitivityPref: SeekBarPreference? = null
    private var scrollSensitivityPref: SeekBarPreference? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        settings = SettingsUtil(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onboardingRequest = OnboardingRequest(requireActivity(), ScreenKey.CALIBRATION)
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val oldPolicy = StrictMode.allowThreadDiskReads()
        try {
            setPreferencesFromResource(R.xml.prefs_input_settings, rootKey)
        } finally {
            StrictMode.setThreadPolicy(oldPolicy)
        }

        calibrationPref =
            findPreference<Preference?>(SettingKey.Companion.CALIBRATION) as SwitchPreferenceCompat?

        initBooleanPref(SettingKey.Companion.STABILIZE)
        initBooleanPref(SettingKey.Companion.CURSOR_8_WAY)
        initBooleanPref(SettingKey.Companion.REDUCED_RATE)
        initBooleanPref(SettingKey.Companion.STAY_CONNECTED)
    initBooleanPref(SettingKey.Companion.MAC_TRACKPAD_MODE)

        initSensitivityPref()
        initScrollSensitivityPref()

        updateCalibrationPref()
        if (calibrationPref != null) {
            calibrationPref!!.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { p: Preference?, newVal: Any? ->
                    settings!!.setBoolean(SettingKey.Companion.CALIBRATION, false)
                    onboardingRequest!!.start(this)
                    true
                }
        }

        val onboardingController = OnboardingController(requireActivity())
        val onboardingPref = findPreference<Preference?>(ONBOARDING_PREF)
        if (onboardingPref != null) {
            onboardingPref.isEnabled = onboardingController.isAnyComplete
            onboardingPref.onPreferenceClickListener =
                Preference.OnPreferenceClickListener { preference: Preference? ->
                    if (preference!!.isEnabled) {
                        onboardingController.resetAll()
                        preference.isEnabled = false
                    }
                    true
                }
        }
    }

    private fun initSensitivityPref() {
        sensitivityPref =
            findPreference<Preference?>(SettingKey.Companion.SENSITIVITY) as SeekBarPreference?
        if (sensitivityPref != null) {
            // UI uses integer value = multiplier * 100 (so 100 -> 1.00x)
            val uiValue = (settings!!.sensitivity * 100f).roundToInt()
            sensitivityPref!!.value = uiValue

            // show formatted summary like "1.00x"
            sensitivityPref!!.setSummaryProvider(SummaryProvider { pref: Preference? ->
                val v = (pref as SeekBarPreference).value
                String.format(Locale.getDefault(), "%.2fx", v / 100f)
            })

            sensitivityPref!!.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { preference: Preference?, newValue: Any? ->
                    if (newValue is Int) {
                        val intVal = newValue
                        settings!!.sensitivity = intVal / 100f
                    }
                    true
                }
        }
    }

    private fun initScrollSensitivityPref() {
        scrollSensitivityPref =
            findPreference<Preference?>(SettingKey.Companion.SCROLL_SENSITIVITY) as SeekBarPreference?
        if (scrollSensitivityPref != null) {
            val uiValue = (settings!!.scrollSensitivity * 100f).roundToInt()
            scrollSensitivityPref!!.value = uiValue

            scrollSensitivityPref!!.setSummaryProvider(SummaryProvider { pref: Preference? ->
                val v = (pref as SeekBarPreference).value
                String.format(Locale.getDefault(), "%.2fx", v / 100f)
            })

            scrollSensitivityPref!!.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { preference: Preference?, newValue: Any? ->
                    if (newValue is Int) {
                        val intVal = newValue
                        settings!!.scrollSensitivity = intVal / 100f
                    }
                    true
                }
        }
    }

    override fun onResume() {
        super.onResume()
        if (view != null) {
            requireView().requestFocus()
        }
    }

    private fun initBooleanPref(@SettingKey key: String) {
        val pref = findPreference<Preference?>(key) as SwitchPreferenceCompat?
        if (pref != null) {
            pref.setChecked(settings!!.getBoolean(key))
            pref.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { p: Preference?, newVal: Any? ->
                    settings!!.setBoolean(p!!.key, ((newVal as Boolean?)!!))
                    true
                }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (onboardingRequest!!.isMyResult(requestCode, data) && resultCode == Activity.RESULT_OK) {
            startActivityForResult(
                Intent(requireContext(), CalibrationActivity::class.java),
                CALIBRATION_REQUEST_CODE
            )
        } else if (requestCode == CALIBRATION_REQUEST_CODE) {
            settings!!.setBoolean(
                SettingKey.Companion.CALIBRATION,
                resultCode == Activity.RESULT_OK
            )
        }
        updateCalibrationPref()
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun updateCalibrationPref() {
        val calibrated = settings!!.getBoolean(SettingKey.Companion.CALIBRATION)
        if (calibrationPref != null) {
            calibrationPref!!.setChecked(calibrated)
            calibrationPref!!.setTitle(
                if (calibrated) R.string.setting_recalibrate else R.string.pref_settingCalibration
            )
        }
    }

    companion object {
        private const val ONBOARDING_PREF = "pref_settingReplayTutorials"
        private const val CALIBRATION_REQUEST_CODE = 1
    }
}
