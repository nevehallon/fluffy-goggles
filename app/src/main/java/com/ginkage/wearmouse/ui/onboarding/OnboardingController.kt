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
package com.ginkage.wearmouse.ui.onboarding

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringDef
import com.google.common.base.Preconditions
import androidx.core.content.edit

/** Stores the "completed" state of various tutorials.  */
class OnboardingController(ctx: Context) {
    @Retention(AnnotationRetention.SOURCE)
    @StringDef(value = [ScreenKey.Companion.WELCOME, ScreenKey.Companion.MOUSE, ScreenKey.Companion.KEYPAD, ScreenKey.Companion.CALIBRATION])
    annotation class ScreenKey {
        companion object {
            const val WELCOME: String = "welcome"
            const val MOUSE: String = "mouse"
            const val KEYPAD: String = "keypad"
            const val CALIBRATION: String = "calibration"
        }
    }

    private val sharedPref: SharedPreferences

    /** @param context The context to retrieve shared preferences with.
     */
    init {
        var context = ctx
        context = Preconditions.checkNotNull(context).applicationContext
        sharedPref = context.getSharedPreferences(ONBOARDING_PREF, Context.MODE_PRIVATE)
    }

    val isAnyComplete: Boolean
        /**
         * Checks if any of the tutorials has been completed.
         *
         * @return `true` if at least one tutorial was completed, `false`
         * otherwise.
         */
        get() = isComplete(ScreenKey.Companion.WELCOME)
                || isComplete(ScreenKey.Companion.MOUSE)
                || isComplete(ScreenKey.Companion.KEYPAD)

    /** Forces all tutorials to the default state.  */
    fun resetAll() {
        reset(ScreenKey.Companion.WELCOME)
        reset(ScreenKey.Companion.MOUSE)
        reset(ScreenKey.Companion.KEYPAD)
    }

    fun isComplete(@ScreenKey key: String?): Boolean {
        return sharedPref.getBoolean(key, false)
    }

    fun setComplete(@ScreenKey key: String?) {
        sharedPref.edit {putBoolean(key, true)}
    }

    private fun reset(@ScreenKey key: String?) {
        sharedPref.edit { remove(key) }
    }

    companion object {
        private const val ONBOARDING_PREF = "com.ginkage.wearmouse.ONBOARDING"
        const val ONBOARDING_REQUEST_CODE: Int = 16
        const val EXTRA_KEY: String = "extra_onboarding_key"
    }
}
