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

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.util.Arrays
import java.util.Collections
import kotlin.math.sqrt
import androidx.core.content.edit

/**
 * Helper class to gather some stats and store the calibration data. Right now
 * it calculates a lot
 * more stats than actually needed. Some of them are used for logging the
 * sensors quality (and
 * filing bugs), other may be required in the future, e.g. for bias.
 */
internal class CalibrationData(context: Context) {
    private val sharedPref: SharedPreferences

    private var count = 0

    /**
     * Check if the sensors were calibrated before.
     *
     * @return `true` if calibration data is available, or `false`
     * otherwise.
     */
    var isComplete: Boolean = false
        private set
    private val sum = Vector()
    private val sumSq = Vector()

    /**
     * Retrieve the mean gyroscope readings.
     *
     * @return Three-axis mean vector.
     */
    val mean: Vector = Vector()
    private val m2 = Vector()
    private val d = Vector()
    private val s2 = Vector()

    /**
     * Retrieve the standard deviation of gyroscope readings.
     *
     * @return Three-axis standard deviation vector.
     */
    val sigma: Vector = Vector()
    private val s = Vector()

    /**
     * Retrieve the confidence interval size of gyroscope readings.
     *
     * @return Three-axis confidence interval size vector.
     */
    val delta: Vector = Vector()
    private val low = Vector()
    private val high = Vector()
    private val temp = Vector()

    /**
     * Retrieve the median gyroscope readings.
     *
     * @return Three-axis median vector.
     */
    val median: Vector = Vector()
    private var xData = ArrayList<Float>()
    private var yData = ArrayList<Float>()
    private var zData = ArrayList<Float>()

    /** @param context The Context to access shared preferences with.
     */
    init {
        this.sharedPref = context.getSharedPreferences(DATA_PREF, Context.MODE_PRIVATE)
        readData()
    }

    /** Prepare to collect new calibration data.  */
    fun reset() {
        this.isComplete = false
        count = 0
        sum.reset()
        sumSq.reset()
        mean.reset()
        median.reset()
        sigma.reset()
        delta.reset()
        xData = ArrayList<Float>()
        yData = ArrayList<Float>()
        zData = ArrayList<Float>()
        storeData()
    }

    /**
     * Add a new gyroscope reading to the stats.
     *
     * @param data gyroscope values vector.
     * @return `true` if we now have enough data for calibration, or
     * `false` otherwise.
     */
    fun add(data: FloatArray): Boolean {
        if (this.isComplete) {
            return true
        }

        xData.add(data[0])
        yData.add(data[1])
        zData.add(data[2])

        sum.add(temp.set(data[0].toDouble(), data[1].toDouble(), data[2].toDouble()))
        sumSq.add(temp.square())
        count++

        if (count >= Nn[Nn.size - 1]) {
            calcDelta()
        }

        return this.isComplete
    }

    // Calculates the confidence interval (mean +- delta) and some other related
    // values, like
    // standard deviation, etc. See
    // https://en.wikipedia.org/wiki/Student%27s_t-distribution
    fun calcDelta() {
        val idx: Int = Arrays.binarySearch(Nn, count)
        median.set(median(xData).toDouble(), median(yData).toDouble(), median(zData).toDouble())

        mean.set(sum).divide(count.toDouble())
        m2.set(mean).square()
        d.set(sumSq).divide(count.toDouble()).subtract(m2)
        s2.set(d).multiply(count.toDouble()).divide((count - 1).toDouble())
        sigma.set(d).sqrt()
        s.set(s2).sqrt()
        delta.set(s).multiply(Tn[idx]).divide(sqrt(count.toDouble()))
        low.set(mean).subtract(delta)
        high.set(mean).add(delta)

        Log.d(
            TAG,
            String.format(
                ("M[x] = { %f ... %f }  //  median = %f"
                        + "  //  avg = %f  //  delta = %f  //  sigma = %f\n"
                        + "M[y] = { %f ... %f }  //  median = %f"
                        + "  //  avg = %f  //  delta = %f  //  sigma = %f\n"
                        + "M[z] = { %f ... %f }  //  median = %f"
                        + "  //  avg = %f  //  delta = %f  //  sigma = %f"),
                low.x, high.x, median.x, mean.x, delta.x, sigma.x, low.y, high.y, median.y,
                mean.y, delta.y, sigma.y, low.z, high.z, median.z, mean.z, delta.z,
                sigma.z
            )
        )

        if (idx == Nn.size - 1) {
            this.isComplete = true
            storeData()
        }
    }

    fun readData() {
        sharedPref.getString(KEY_MEAN, "0,0,0")?.let { mean.set(it) }
        sharedPref.getString(KEY_MEDIAN, "0,0,0")?.let { median.set(it) }
        sharedPref.getString(KEY_SIGMA, "0,0,0")?.let { sigma.set(it) }
        sharedPref.getString(KEY_DELTA, "0,0,0")?.let { delta.set(it) }
        this.isComplete = sharedPref.getBoolean(KEY_COMPLETE, false)
    }

    private fun storeData() {
        sharedPref
            .edit {
                putString(KEY_MEAN, mean.toString())
                    .putString(KEY_MEDIAN, median.toString())
                    .putString(KEY_SIGMA, sigma.toString())
                    .putString(KEY_DELTA, delta.toString())
                    .putBoolean(KEY_COMPLETE, isComplete)
            }
    }

    companion object {
        private const val TAG = "CalibrationData"

        private const val DATA_PREF = "com.ginkage.wearmouse.CALIBRATION"
        const val KEY_MEDIAN: String = "median"
        const val KEY_MEAN: String = "mean"
        const val KEY_SIGMA: String = "sigma"
        const val KEY_DELTA: String = "delta"
        const val KEY_COMPLETE: String = "complete"

        // Student's distribution T values for 95% (two-sided) confidence interval.
        private val Tn = doubleArrayOf(
            12.71, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228,
            2.201, 2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086,
            2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042,
            2.021, 2.009, 2.000, 1.990, 1.984, 1.980, 1.960
        )

        // Number of samples (degrees of freedom) for the corresponding T values.
        private val Nn = intArrayOf(
            1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
            11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
            21, 22, 23, 24, 25, 26, 27, 28, 29, 30,
            40, 50, 60, 80, 100, 120, 200
        )

        private fun median(list: ArrayList<Float>): Float {
            Collections.sort(list)
            val count = list.size
            val middle = count / 2
            return (if (count % 2 == 1)
                list.get(middle)
            else
                (list.get(middle - 1) + list.get(middle)) / 2.0f)
        }
    }
}
