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
package com.ginkage.wearmouse.sensors

import android.app.Service
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Binder
import android.os.IBinder
import android.util.Log

/** Service that listens to the sensors events and handles the data.  */
class SensorService : Service() {
    /** Interface for binding the service to an activity.  */
    internal inner class LocalBinder : Binder() {
        val service: SensorService
            /**
             * Get the service instance from the Binder proxy.
             *
             * @return Service instance.
             */
            get() = this@SensorService
    }

    /** Interface for subscribing to the orientation changes.  */
    interface OrientationListener {
        /**
         * Returns the current device orientation, in the same way as Game Rotation
         * Vector does.
         *
         * @param quaternion Device orientation.
         */
        fun onOrientation(quaternion: DoubleArray?)
    }

    /** Callback to be notified of the calibration completion.  */
    interface CalibrationListener {
        /**
         * Called when we have collected enough sensor data for gyroscope calibration.
         *
         * @param success `true` if calibration completed successfully,
         * `false`
         * otherwise.
         */
        fun onCalibrationComplete(success: Boolean)
    }

    private val binder: IBinder = LocalBinder()

    private val sensorEventListener: SensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!registered) {
                return
            }

            when (event.sensor.getType()) {
                Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> if (calibrating && calibrationData!!.add(
                        event.values
                    )
                ) {
                    if (calibrationListener != null) {
                        calibrationListener!!.onCalibrationComplete(true)
                    }
                    stopInput()
                }

                else -> {}
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        }
    }

    private var sensorManager: SensorManager? = null
    private var orientation: OrientationFusion? = null

    private var calibrating = false
    private var registered = false
    private var calibrationData: CalibrationData? = null
    private var calibrationListener: CalibrationListener? = null

    override fun onBind(intent: Intent?): IBinder {
        return binder
    }

    override fun onCreate() {
        super.onCreate()

        registered = false
        calibrating = false
        calibrationData = CalibrationData(this)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        orientation = OrientationFusion()
    }

    override fun onDestroy() {
        stopInput()
        super.onDestroy()
    }

    /**
     * Starts collecting the gyroscope data for calibration.
     *
     * @param listener Callback to be notified when the calibration is complete.
     */
    fun startCalibration(listener: CalibrationListener?) {
        stopInput()

        calibrationListener = listener

        var sensorGyroscope = sensorManager!!.getDefaultSensor(Sensor.TYPE_GYROSCOPE_UNCALIBRATED)
        if (sensorGyroscope == null) {
            sensorGyroscope = sensorManager!!.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        }
        if (sensorGyroscope == null
            || !sensorManager!!.registerListener(sensorEventListener, sensorGyroscope, 10000)
        ) {
            Log.e(TAG, "Failed to register listener for Gyroscope: " + sensorGyroscope)
            if (listener != null) {
                listener.onCalibrationComplete(false)
            }
            return
        }

        calibrationData!!.reset()
        calibrating = true
        registered = true
    }

    /**
     * Starts listening for the sensors data and providing the device orientation.
     *
     * @param listener    Callback to receive the device orientation.
     * @param reducedRate `true` if orientation events should be provided at
     * 50 Hz, `false`      for 88.89 Hz.
     */
    fun startInput(listener: OrientationListener?, reducedRate: Boolean) {
        stopInput()
        val samplingPeriodUs: Int = if (reducedRate) DATA_RATE_LOW_US else DATA_RATE_HIGH_US
        orientation!!.start(listener, samplingPeriodUs, calibrationData!!.median)
    }

    /** Stops all sensors interactions.  */
    fun stopInput() {
        if (registered) {
            registered = false
            calibrating = false
            sensorManager!!.unregisterListener(sensorEventListener)
        }

        orientation!!.stop()

        calibrationListener = null
    }

    companion object {
        private const val TAG = "SensorService"

        private const val DATA_RATE_LOW_US = 20000
        private const val DATA_RATE_HIGH_US = 11250
    }
}
