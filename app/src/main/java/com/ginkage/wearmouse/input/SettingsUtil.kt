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
package com.ginkage.wearmouse.input

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringDef
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode
import com.google.common.base.Preconditions
import com.google.common.collect.ImmutableMap
import androidx.core.content.edit

/** Helper class to wrap various Settings.  */
class SettingsUtil(ctx: Context) {
    /**
     * These constants correspond to the various preferences in the Settings menu.
     */
    @Retention(AnnotationRetention.SOURCE)
    @StringDef(
        value = [SettingKey.Companion.CALIBRATION, SettingKey.Companion.MOUSE_HAND, SettingKey.Companion.CURSOR_8_WAY, SettingKey.Companion.REDUCED_RATE, SettingKey.Companion.STABILIZE, SettingKey.Companion.STAY_CONNECTED, SettingKey.Companion.SENSITIVITY, SettingKey.Companion.SCROLL_SENSITIVITY, SettingKey.Companion.MAC_TRACKPAD_MODE
        ]
    )
    annotation class SettingKey {
        companion object {
            const val CALIBRATION: String = "pref_settingCalibration"
            const val MOUSE_HAND: String = "pref_settingMouseHand"
            const val CURSOR_8_WAY: String = "pref_settingCursor8Way"
            const val REDUCED_RATE: String = "pref_settingReducedRate"
            const val STABILIZE: String = "pref_settingStabilize"
            const val STAY_CONNECTED: String = "pref_settingStayConnected"
            const val SENSITIVITY: String = "pref_settingSensitivity"
            const val SCROLL_SENSITIVITY: String = "pref_settingScrollSensitivity"
            const val MAC_TRACKPAD_MODE: String = "pref_settingMacTrackpad"
        }
    }

    private val sharedPref: SharedPreferences

    /** @param context The context to retrieve shared preferences with.
     */
    init {
        var context = ctx
        context = Preconditions.checkNotNull(context).applicationContext
        sharedPref = context.getSharedPreferences(SETTINGS_PREF, Context.MODE_PRIVATE)
    }

    @get:HandMode
    val mouseHand: Int
        /**
         * Get the last used watch location.
         *
         * @return Watch location (left/right wrist, or held in hand).
         * @see MouseSensorListener
         */
        get() = sharedPref.getInt(SettingKey.Companion.MOUSE_HAND, 0)

    /**
     * Save the current watch location.
     *
     * @param hand Watch location (left/right wrist, or held in hand).
     * @see MouseSensorListener
     */
    fun putMouseHand(@HandMode hand: Int) {
        sharedPref.edit { putInt(SettingKey.Companion.MOUSE_HAND, hand)}
    }

    /**
     * Gets the boolean value that corresponds to the specified key.
     *
     * @param key Key in the values map.
     * @return Value that corresponds to the key.
     */
    fun getBoolean(@SettingKey key: String?): Boolean {
        // fall back to false if key not present in defaults
        val def: Boolean =
            (if (defaults.containsKey(key)) defaults[key] else false)!!
        return sharedPref.getBoolean(key, def)
    }

    /**
     * Saves the boolean value that corresponds to the specified key.
     *
     * @param key     Key in the values map.
     * @param enabled Value that corresponds to the key.
     */
    fun setBoolean(@SettingKey key: String?, enabled: Boolean) {
        sharedPref.edit {putBoolean(key, enabled)}
    }

    var sensitivity: Float
        /**
         * Get the pointer movement sensitivity multiplier.
         * Default is 1.0f (no scaling).
         */
        get() = sharedPref.getFloat(SettingKey.Companion.SENSITIVITY, 1.0f)
        /**
         * Save the pointer movement sensitivity multiplier.
         * Expected range: (0.0 .. 5.0) or whatever your UI slider enforces.
         */
        set(sensitivity) {
            sharedPref.edit { putFloat(SettingKey.Companion.SENSITIVITY, sensitivity)}
        }

    var scrollSensitivity: Float
        /**
         * Get the scroll sensitivity multiplier.
         * Default is 1.0f (no scaling).
         */
        get() = sharedPref.getFloat(SettingKey.Companion.SCROLL_SENSITIVITY, 1.0f)
        /**
         * Save the scroll sensitivity multiplier.
         */
        set(scrollSensitivity) {
            sharedPref.edit {
                putFloat(SettingKey.Companion.SCROLL_SENSITIVITY, scrollSensitivity)
            }
        }

    companion object {
        private const val SETTINGS_PREF = "com.ginkage.wearmouse.SETTINGS"

        private val defaults: MutableMap<String, Boolean> =
            ImmutableMap.Builder<String, Boolean>()
                .put(SettingKey.Companion.CALIBRATION, false)
                .put(SettingKey.Companion.CURSOR_8_WAY, false)
                .put(SettingKey.Companion.REDUCED_RATE, false)
                .put(SettingKey.Companion.STABILIZE, false)
                .put(SettingKey.Companion.STAY_CONNECTED, false)
                .put(SettingKey.Companion.MAC_TRACKPAD_MODE, false)
                .build()
    }
}
