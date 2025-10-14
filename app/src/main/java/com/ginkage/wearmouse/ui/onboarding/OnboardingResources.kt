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
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey
import com.google.common.collect.ImmutableMap

/**
 * Simple wrapper around resources required to fill and show
 * [OnboardingActivity].
 */
internal class OnboardingResources private constructor(
    @field:DrawableRes @param:DrawableRes val iconResId: Int,
    @field:StringRes @param:StringRes val titleResId: Int,
    @field:StringRes @param:StringRes val messageResId: Int
) {
    /**
     * Generate an Intent to start a specified tutorial with a
     * `startActivityForResult()`
     * call.
     *
     * @param context A Context of the application package for
     * [OnboardingActivity].
     * @return An Intent to pass into `startActivityForResult()`.
     */
    fun toIntent(context: Context): Intent {
        return Intent(context, OnboardingActivity::class.java)
            .putExtra(EXTRA_ICON, iconResId)
            .putExtra(EXTRA_TITLE, titleResId)
            .putExtra(EXTRA_MESSAGE, messageResId)
    }

    companion object {
        private const val EXTRA_ICON = "ICON_RES_ID"
        private const val EXTRA_TITLE = "TITLE_RES_ID"
        private const val EXTRA_MESSAGE = "MESSAGE_RES_ID"

        private val RESOURCES_FOR_SCREEN = ImmutableMap.Builder<String, OnboardingResources>()
            .put(
                ScreenKey.Companion.WELCOME,
                OnboardingResources(
                    R.drawable.ic_launcher,
                    R.string.app_name,
                    R.string.onboarding_message_welcome
                )
            )
            .put(
                ScreenKey.Companion.MOUSE,
                OnboardingResources(
                    R.drawable.ic_ob_wrist_gesture,
                    R.string.pref_inputMouse,
                    R.string.onboarding_message_mouse
                )
            )
            .put(
                ScreenKey.Companion.KEYPAD,
                OnboardingResources(
                    R.drawable.ic_ob_keypad,
                    R.string.pref_inputCursor,
                    R.string.onboarding_message_keypad
                )
            )
            .put(
                ScreenKey.Companion.CALIBRATION,
                OnboardingResources(
                    R.drawable.ic_ob_calibration,
                    R.string.pref_settingCalibration,
                    R.string.onboarding_message_calibration
                )
            )
            .build()

        /**
         * Extract the resource IDs from an Intent that started
         * [OnboardingActivity].
         *
         * @param intent An Intent that launched this tutorial.
         * @return The resource IDs to display in the [OnboardingActivity].
         */
        fun fromIntent(intent: Intent?): OnboardingResources? {
            if (intent != null) {
                val icon = intent.getIntExtra(EXTRA_ICON, 0)
                val title = intent.getIntExtra(EXTRA_TITLE, 0)
                val message = intent.getIntExtra(EXTRA_MESSAGE, 0)

                if (icon != 0 && title != 0 && message != 0) {
                    return OnboardingResources(icon, title, message)
                }
            }

            return null
        }

        /**
         * Generate an instance that contains the necessary resources for the specified
         * tutorial.
         *
         * @param key Key of the corresponding tutorial screen.
         * @return The resource IDs to display in the [OnboardingActivity].
         */
        fun forScreen(@ScreenKey key: String?): OnboardingResources? {
            return RESOURCES_FOR_SCREEN.get(key)
        }
    }
}
