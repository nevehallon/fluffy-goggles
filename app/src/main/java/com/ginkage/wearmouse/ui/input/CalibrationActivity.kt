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

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.CalibrationController

/** Show a spinner animation while the gyroscope is being calibrated.  */
class CalibrationActivity : AppCompatActivity() {
    private var calibrationController: CalibrationController? = null

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calibration)

        calibrationController = CalibrationController(
            this,
            CalibrationController.Ui { success: Boolean -> this.onCalibrationComplete(success) })
        calibrationController!!.onCreate()
    }

    public override fun onResume() {
        super.onResume()
        calibrationController!!.startCalibration()
    }

    public override fun onPause() {
        calibrationController!!.stopCalibration()
        super.onPause()
    }

    override fun onDestroy() {
        calibrationController!!.onDestroy()
        super.onDestroy()
    }

    private fun onCalibrationComplete(success: Boolean) {
        setResult(if (success) RESULT_OK else RESULT_CANCELED)
        finish()
    }
}
