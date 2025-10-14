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

import com.google.common.base.Preconditions

/** JNI for accessing the native sensor fusion implementation.  */
internal class SensorFusionJni(
    calibration: DoubleArray?,
    samplingPeriodUs: Int,
    listener: SensorService.OrientationListener?
) {
    private val nativeSensorFusionPtr: Long
    private val listener: SensorService.OrientationListener
    private val orientation = DoubleArray(4)

    /**
     * Initializes the native sensor fusion. Must be called before this object can
     * be used.
     */
    init {
        nativeSensorFusionPtr = nativeInit(calibration, samplingPeriodUs)
        this.listener = Preconditions.checkNotNull<SensorService.OrientationListener>(listener)
    }

    /**
     * De-initializes the native sensor fusion. Must be called before releasing this
     * object.
     */
    fun destroy() {
        nativeDestroy(nativeSensorFusionPtr)
    }

    /**
     * Called from the native thread whenever new gyroscope sensor data is
     * available.
     */
    fun onOrientation() {
        listener.onOrientation(orientation)
    }

    private external fun nativeInit(calibration: DoubleArray?, samplingPeriodUs: Int): Long

    private external fun nativeDestroy(nativeSensorFusionPtr: Long)

    companion object {
        init {
            System.loadLibrary("sensor_fusion_jni")
        }
    }
}
