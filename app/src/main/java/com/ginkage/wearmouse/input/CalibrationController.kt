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
import com.ginkage.wearmouse.sensors.SensorService
import com.ginkage.wearmouse.sensors.SensorService.CalibrationListener
import com.ginkage.wearmouse.sensors.SensorServiceConnection
import com.ginkage.wearmouse.sensors.SensorServiceConnection.ConnectionListener
import com.google.common.base.Preconditions

/** Controls the calibration sequence handling for the corresponding UI.  */
class CalibrationController(context: Context, ui: Ui?) {
    /** Callback for the UI.  */
    fun interface Ui : CalibrationListener

    private val ui: Ui = Preconditions.checkNotNull<Ui>(ui)
    private val connection: SensorServiceConnection
    private var scheduledCalibration = false

    /**
     * @param context Activity the this controller is bound to.
     * @param ui      Callback for receiving the UI updates.
     */
    init {
        this.connection = SensorServiceConnection(
            Preconditions.checkNotNull(context),
            ConnectionListener { service: SensorService? ->
                if (scheduledCalibration) {
                    service!!.startCalibration(this.ui)
                }
            })
    }

    /** Should be called in the Activity's (or Fragment's) onCreate() method.  */
    fun onCreate() {
        connection.bind()
    }

    /** Should be called in the Activity's (or Fragment's) onDestroy() method.  */
    fun onDestroy() {
        connection.unbind()
    }

    /**
     * Start the calibration sequence if the sensor service is bound, or schedule it
     * to start when
     * it is available.
     */
    fun startCalibration() {
        val service = connection.service
        if (service != null) {
            service.startCalibration(ui)
        } else {
            scheduledCalibration = true
        }
    }

    fun stopCalibration() {
        val service = connection.service
        if (service != null) {
            service.stopInput()
        }
        scheduledCalibration = false
    }
}
