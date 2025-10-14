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

import androidx.annotation.IntDef
import com.ginkage.wearmouse.bluetooth.MouseReport.MouseDataSender
import com.ginkage.wearmouse.sensors.SensorService
import com.google.common.base.Preconditions
import kotlin.Double
import kotlin.Boolean
import kotlin.Byte
import kotlin.DoubleArray
import kotlin.Int
import kotlin.arrayOf
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.pow
import kotlin.synchronized

/**
 * Helper class that interprets sensor data and translates it to Mouse data
 * events.
 */
class MouseSensorListener internal constructor(dataSender: MouseDataSender?) :
    SensorService.OrientationListener {
    @Retention(AnnotationRetention.SOURCE)
    @IntDef(value =[HandMode.Companion.LEFT, HandMode.Companion.CENTER, HandMode.Companion.RIGHT])
    annotation class HandMode {
        companion object {
            const val LEFT: Int = 0
            const val CENTER: Int = 1
            const val RIGHT: Int = 2
        }
    }

    @Retention(AnnotationRetention.SOURCE)
    @IntDef(value =[MouseButton.Companion.LEFT, MouseButton.Companion.RIGHT, MouseButton.Companion.MIDDLE])
    annotation class MouseButton {
        companion object {
            const val LEFT: Int = 0
            const val RIGHT: Int = 1
            const val MIDDLE: Int = 2
        }
    }

    internal class ButtonEvent(
        @field:MouseButton @param:MouseButton val button: Int,
        val state: Boolean
    )

    /**
     * A list of button events that are pending and need to be sent. The oldest
     * event is at the
     * front.
     */
    private val pendingEvents: MutableList<ButtonEvent> = ArrayList<ButtonEvent>()

    private val dataSender: MouseDataSender

    private var yaw = 0.0
    private var pitch = 0.0
    private var dYaw = 0.0
    private var dPitch = 0.0
    private var dWheel = 0.0

    /**
     * Whether this is the very first event we received after starting to listen or
     * changing the
     * wrist mode.
     */
    private var firstRead = false

    private var leftButtonPressed = false
    private var rightButtonPressed = false
    private var middleButtonPressed = false

    @HandMode
    private var handMode = 0
    private var stabilize = false
    private var lefty = false

    /** @param dataSender Interface to send Mouse data with.
     */
    init {
        this.dataSender = Preconditions.checkNotNull<MouseDataSender>(dataSender)
    }

    override fun onOrientation(quaternion: DoubleArray?) {
				if (quaternion == null || quaternion.size != 4) {
						return
				}
        var q1 = quaternion[0] // X * sin(T/2)
        var q2 = quaternion[1] // Y * sin(T/2)
        val q3 = quaternion[2] // Z * sin(T/2)
        val q0 = quaternion[3] // cos(T/2)

        if (lefty) {
            // Rotate 180 degrees
            q1 = -q1
            q2 = -q2
        }

        if (handMode == HandMode.Companion.LEFT) {
            // Rotate 90 degrees counter-clockwise
            val x = q1
            val y = q2
            q1 = -y
            q2 = x
        } else if (handMode == HandMode.Companion.RIGHT) {
            // Rotate 90 degrees clockwise
            val x = q1
            val y = q2
            q1 = y
            q2 = -x
        } // else it's CENTER for which we do not need to rotate.


        val yaw = atan2(2 * (q0 * q3 - q1 * q2), (1 - 2 * (q1 * q1 + q3 * q3)))
        val pitch = asin(2 * (q0 * q1 + q2 * q3))

        // double roll = Math.atan2(2 * (q0 * q2 - q1 * q3), (1 - 2 * (q1 * q1 + q2 *
        // q2)));
        if (yaw.isNaN() || pitch.isNaN()) {
            // NaN case, skip it
            return
        }

        if (firstRead) {
            this.yaw = yaw
            this.pitch = pitch
            firstRead = false
        } else {
            val newYaw = highpass(this.yaw, yaw)
            val newPitch = highpass(this.pitch, pitch)

            val dYaw: kotlin.Double = clamp(this.yaw - newYaw)
            val dPitch = this.pitch - newPitch
            this.yaw = newYaw
            this.pitch = newPitch

            // Accumulate the error locally.
            this.dYaw += dYaw
            this.dPitch += dPitch
        }

        sendCurrentState()
    }

    /** Should be called in the controller's onCreate() method.  */
    fun onCreate() {
        pendingEvents.clear()
        firstRead = true
        yaw = 0.0
        pitch = 0.0
        dYaw = 0.0
        dPitch = 0.0
    }

    /**
     * Enqueue a button press event.
     *
     * @param button Button index. Can be one of LEFT, RIGHT, MIDDLE.
     * @param state  `true` if the button is pressed, `false` otherwise.
     */
    fun sendButtonEvent(@MouseButton button: Int, state: Boolean) {
        synchronized(pendingEvents) {
            pendingEvents.add(ButtonEvent(button, state))
        }
    }

    /**
     * Adjust the enqueued Mouse data with an offset.
     *
     * @param x     Extra displacement along X axis.
     * @param y     Extra displacement along Y axis.
     * @param wheel Extra Wheel rotation.
     */
    fun sendMouseMove(x: kotlin.Double, y: kotlin.Double, wheel: kotlin.Double) {
        dYaw += x / CURSOR_SPEED
        dPitch += y / CURSOR_SPEED
        dWheel += wheel
    }

    /**
     * Sets the current watch location: left/right wrist, or in the hand.
     *
     * @param hand Can be one of LEFT, CENTER, RIGHT.
     */
    fun setHand(@HandMode hand: Int) {
        handMode = hand
        firstRead = true
    }

    /**
     * Set the pointer stabilization setting state.
     *
     * @param stabilize `true` if pointer stabilization is enabled,
     * `false` otherwise.
     */
    fun setStabilize(stabilize: Boolean) {
        this.stabilize = stabilize
    }

    /**
     * Sets the "lefty" mode for the mouse data. This inverts all movements along Y
     * axis.
     *
     * @param isLefty `true` if "lefty" mode is active, `false` if not.
     */
    fun setLefty(isLefty: Boolean) {
        lefty = isLefty
    }

    /**
     * Applies an adaptive high-pass filter if mStability is `true`. Otherwise
     * simple returns
     * the new value.
     */
    private fun highpass(oldVal: kotlin.Double, newVal: kotlin.Double): kotlin.Double {
        if (!stabilize) {
            return newVal
        }
        val delta: kotlin.Double = clamp(oldVal - newVal)
        val alpha = max(0.0, 1 - (abs(delta) * CURSOR_SPEED / STABILIZE_BIAS).pow(3.0))
        return newVal + alpha * delta
    }

    /**
     * Returns `true` if we couldn't send the full displacement in one go (if
     * it didn't fit in
     * one byte), `false` otherwise.
     */
    private fun sendCurrentState(): Boolean {
        var overflow = false
        var dX: kotlin.Double = dYaw * CURSOR_SPEED
        var dY: kotlin.Double = dPitch * CURSOR_SPEED
        var dZ = dWheel

        // Scale the shift down to fit the protocol.
        if (dX > 127) {
            dY *= 127.0 / dX
            dX = 127.0
            overflow = true
        }
        if (dX < -127) {
            dY *= -127.0 / dX
            dX = -127.0
            overflow = true
        }
        if (dY > 127) {
            dX *= 127.0 / dY
            dY = 127.0
            overflow = true
        }
        if (dY < -127) {
            dX *= -127.0 / dY
            dY = -127.0
            overflow = true
        }
        if (dZ > 127) {
            dZ = 127.0
            overflow = true
        }
        if (dZ < -127) {
            dZ = -127.0
            overflow = true
        }

        val x = Math.round(dX).toByte()
        val y = Math.round(dY).toByte()
        val z = Math.round(dZ).toByte()
        sendData(x, y, z)

        // Only subtract the part of the error that was already sent.
        if (x.toInt() != 0) {
            dYaw -= x / CURSOR_SPEED
        }
        if (y.toInt() != 0) {
            dPitch -= y / CURSOR_SPEED
        }
        if (z.toInt() != 0) {
            dWheel -= z.toDouble()
        }

        return overflow
    }

    private fun sendData(x: Byte, y: Byte, wheel: Byte) {
        synchronized(pendingEvents) {
            if (!pendingEvents.isEmpty()) {
                val event = pendingEvents.removeAt(0)
                if (event.button == MouseButton.Companion.LEFT) {
                    leftButtonPressed = event.state
                } else if (event.button == MouseButton.Companion.RIGHT) {
                    rightButtonPressed = event.state
                } else if (event.button == MouseButton.Companion.MIDDLE) {
                    middleButtonPressed = event.state
                }
            }
        }

        dataSender.sendMouse(
            leftButtonPressed,
            rightButtonPressed,
            middleButtonPressed,
            x.toInt(),
            y.toInt(),
            wheel.toInt()
        )
    }

    companion object {
        private val CURSOR_SPEED = 1024.0 / (Math.PI / 4)
        private const val STABILIZE_BIAS = 16.0

        private fun clamp(`_val`: kotlin.Double): kotlin.Double {
            var `val` = `_val`
            while (`val` <= -Math.PI) {
                `val` += 2 * Math.PI
            }
            while (`val` >= Math.PI) {
                `val` -= 2 * Math.PI
            }
            return `val`
        }
    }
}
