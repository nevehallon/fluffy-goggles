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
package com.ginkage.wearmouse

import android.Manifest
import android.app.Application
import androidx.annotation.RequiresPermission
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey

class WearMouseApp : Application() {
    // Use lateinit to avoid unsafe !! and express non-null after onCreate()
    private lateinit var hidDataSender: HidDataSender
    private lateinit var settingsUtil: SettingsUtil

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onStop(owner: LifecycleOwner) {
            // settingsUtil is lateinit and initialized in onCreate().
            if (!settingsUtil.getBoolean(SettingKey.STAY_CONNECTED)) {
                hidDataSender.requestConnect(null)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        hidDataSender = HidDataSender.getInstance()
        settingsUtil = SettingsUtil(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
    }
}
