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
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.ginkage.wearmouse.R

/**
 * Simple tutorial activity that shows an icon, some hints and a big round
 * button.
 */
class OnboardingActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)
        setResult(RESULT_CANCELED, intent)

        // Prefer a trusted screen key supplied by callers; map that to internal resources.
        // This prevents external apps from injecting arbitrary resource IDs.
        val key = intent.getStringExtra(OnboardingController.Companion.EXTRA_KEY)
        val resources: OnboardingResources? = OnboardingResources.Companion.forScreen(key)
        if (resources == null) {
            Log.e(TAG, "OnboardingActivity started without a valid screen key: $key")
            finish()
            return
        }

        val headerIcon = findViewById<ImageView>(R.id.header)
        val title = findViewById<TextView>(R.id.title)
        val message = findViewById<TextView>(R.id.message)

        headerIcon.setBackgroundResource(resources.iconResId)
        title.setText(resources.titleResId)
        message.setText(resources.messageResId)

        findViewById<View?>(R.id.roundbutton_image).setOnClickListener(View.OnClickListener { _: View? ->
            this.onClick()
        })
    }

    override fun onResume() {
        super.onResume()
        findViewById<View?>(R.id.root_view).requestFocus()
    }

    private fun onClick() {
        setResult(RESULT_OK, intent)
        finish()
    }

    companion object {
        private const val TAG = "OnboardingActivity"
    }
}
