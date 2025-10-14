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

import android.app.Activity
import android.content.Intent
import android.text.TextUtils
import androidx.fragment.app.Fragment
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey
import com.google.common.base.Preconditions

/**
 * Wrapper class that allows to launch a tutorial, check and store its
 * completion state.
 */
class OnboardingRequest(activity: Activity, @ScreenKey key: String?) {
    private val activity: Activity
    private val controller: OnboardingController

    @ScreenKey
    private val key: String

    init {
        this.activity = Preconditions.checkNotNull<Activity>(activity)
        this.controller = OnboardingController(activity)
        this.key = Preconditions.checkNotNull<String>(key)
    }

    val isComplete: Boolean
        /**
         * Gets the onboarding state of a specified tutorial.
         *
         * @return `true` if the specified tutorial was completed, `false`
         * otherwise.
         */
        get() = controller.isComplete(key)

    /** Marks the specified tutorial as completed.  */
    fun setComplete() {
        controller.setComplete(key)
    }

    /** Starts the onboarding activity for the specified tutorial.  */
    fun start() {
        activity.startActivityForResult(
            OnboardingResources.Companion.forScreen(key)
                ?.toIntent(activity)
                ?.putExtra(OnboardingController.Companion.EXTRA_KEY, key),
            OnboardingController.Companion.ONBOARDING_REQUEST_CODE
        )
    }

    /**
     * Starts the onboarding activity for the specified tutorial from within a
     * fragment.
     */
    fun start(fragment: Fragment) {
        fragment.startActivityForResult(
            OnboardingResources.Companion.forScreen(key)
                ?.toIntent(activity)
                ?.putExtra(OnboardingController.Companion.EXTRA_KEY, key),
            OnboardingController.Companion.ONBOARDING_REQUEST_CODE
        )
    }

    /**
     * Checks if an onActivityResult() call corresponds to this onboarding request.
     *
     * @param requestCode Request code parameter from onActivityResult().
     * @param data        Data intent parameter from onActivityResult().
     * @return `true` if this request corresponds to the onActivityResult()
     * response, `false` otherwise.
     */
    fun isMyResult(requestCode: Int, data: Intent?): Boolean {
        if (requestCode == OnboardingController.Companion.ONBOARDING_REQUEST_CODE && data != null) {
            val intentKey = data.getStringExtra(OnboardingController.Companion.EXTRA_KEY)
            return (intentKey != null && TextUtils.equals(intentKey, key))
        }
        return false
    }
}
