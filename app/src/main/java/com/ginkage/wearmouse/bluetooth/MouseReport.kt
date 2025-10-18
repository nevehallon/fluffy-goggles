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

package com.ginkage.wearmouse.bluetooth

import java.util.Arrays

/** Helper class to store the mouse state and retrieve the binary report with horizontal scroll support. */
class MouseReport internal constructor() {
    // Changed from 4 bytes to 5 bytes to include horizontal scroll
    val report: ByteArray = ByteArray(5)

    init {
        Arrays.fill(this.report, 0.toByte())
    }

    fun setValue(
        left: Boolean,
        right: Boolean,
        middle: Boolean,
        x: Int,
        y: Int,
        wheel: Int,
        hWheel: Int = 0  // Horizontal wheel (new parameter)
    ): ByteArray {
        val buttons = ((if (left) 1 else 0) or (if (right) 2 else 0) or (if (middle) 4 else 0))
        this.report[0] = buttons.toByte()
        this.report[1] = x.toByte()
        this.report[2] = y.toByte()
        this.report[3] = wheel.toByte()
        this.report[4] = hWheel.toByte()  // Horizontal scroll
        return this.report
    }

    /** Interface to send the Mouse data with. */
    interface MouseDataSender {
        /**
         * Send the Mouse data to the connected HID Host device.
         *
         * @param left    Left mouse button press state.
         * @param right   Right mouse button press state.
         * @param middle  Middle mouse button (a.k.a. wheel) press state.
         * @param dX      Mouse movement along X axis since the last event.
         * @param dY      Mouse movement along Y axis since the last event.
         * @param dWheel  Mouse wheel rotation since the last event (vertical).
         * @param dHWheel Horizontal wheel rotation since the last event.
         */
        fun sendMouse(
            left: Boolean,
            right: Boolean,
            middle: Boolean,
            dX: Int,
            dY: Int,
            dWheel: Int,
            dHWheel: Int = 0
        )
    }
}
