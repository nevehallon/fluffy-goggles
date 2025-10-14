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
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import com.google.common.base.Preconditions
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/** Detects key presses and swipes on 4-way or 8-way cursor Keypad.  */
class KeypadGestureDetector(
    context: Context,
    gestureListener: GestureListener?,
    width: Int,
    height: Int
) {
    /** Callback for the detected gestures.  */
    interface GestureListener {
        /** Called when a long-press on the center button is detected.  */
        fun onCenterLongPress()

        /** Called when a single tap on the center button is detected.  */
        fun onCenterSingleTap()

        /** Called when a double-tap on the center button is detected.  */
        fun onCenterDoubleTap()

        /**
         * Called when the user pressed down in one of the areas, or moved the pointer.
         * This method
         * is never called when the pointer is on the center button.
         *
         * @param x    X coordinate of the pointer's top-left corner.
         * @param y    Y coordinate of the pointer's top-left corner.
         * @param area One of 16 shared areas that corresponds to this pointer location.
         */
        fun onAreaTouchDown(x: Float, y: Float, area: Int)

        /**
         * Called to inform the UI about the ongoing swipe gesture (that is, when the
         * user pressed
         * down in the center and moved the pointer outside).
         *
         * @param area One of 16 shared areas that corresponds to this pointer location,
         * or -1 if
         * the current pointer location does not correspond to a finished
         * swipe.
         */
        fun onAreaSwipe(area: Int)

        /** Called when the user is not pressing the Keypad anymore.  */
        fun onTouchUp()
    }

    private val gestureDetector: GestureDetector
    private val gestureListener: GestureListener
    private val centerX: Int
    private val centerY: Int
    private val centerSize: Float
    private val maxDist: Float

    private var fromCenter = false

    /**
     * @param context         Context for getting some device-specific measurements.
     * @param gestureListener Callback to listen for the detected gestures.
     * @param width           Width of the Keypad View.
     * @param height          Height of the Keypad View.
     */
    init {
        this.gestureListener = Preconditions.checkNotNull<GestureListener>(gestureListener)
        centerX = width / 2
        centerY = height / 2

        val radius = min(centerX, centerY).toFloat()
        centerSize = radius * 0.4f
        maxDist = radius * 0.8f

        gestureDetector = GestureDetector(context, KeypadGestureListener())
    }

    /** Should be called in the View's onTouchEvent() method.  */
    fun onTouchEvent(e: MotionEvent) {
        when (e.getActionMasked()) {
            MotionEvent.ACTION_DOWN -> {
                fromCenter = isInCenter(e)
                if (!fromCenter) {
                    gestureListener.onAreaSwipe(-1)
                }
                onTouchDown(e.getX(), e.getY())
            }

            MotionEvent.ACTION_MOVE -> onTouchDown(e.getX(), e.getY())
            MotionEvent.ACTION_UP -> {
                fromCenter = false
                onTouchUp()
            }

            else -> {}
        }
        gestureDetector.onTouchEvent(e)
    }

    private fun onTouchDown(x: Float, y: Float) {
        var x = x
        var y = y
        val diffX = x - centerX
        val diffY = y - centerY
        val dist = calcDistFromCenter(x, y)
        if (isInCenter(dist)) {
            if (fromCenter) {
                gestureListener.onAreaSwipe(-1)
            }
            onTouchUp()
            return
        } else if (fromCenter) {
            gestureListener.onAreaSwipe(calcArea(x, y))
        }

        if (dist > maxDist) {
            x = centerX + (diffX / dist) * maxDist
            y = centerY + (diffY / dist) * maxDist
        }

        gestureListener.onAreaTouchDown(x, y, calcArea(x, y))
    }

    private fun onTouchUp() {
        gestureListener.onTouchUp()
    }

    private fun isInCenter(dist: Float): Boolean {
        return dist <= centerSize
    }

    private fun isInCenter(e: MotionEvent): Boolean {
        return isInCenter(calcDistFromCenter(e.getX(), e.getY()))
    }

    private fun calcDistFromCenter(x: Float, y: Float): Float {
        val diffX = x - centerX
        val diffY = y - centerY
        return hypot(diffX.toDouble(), diffY.toDouble()).toFloat()
    }

    // Calculates the area index based on the angle, mapping it to one of 16
    // segments.
    private fun calcArea(x: Float, y: Float): Int {
        val diffX = x - centerX
        val diffY = y - centerY
        var theta = atan2(-diffY.toDouble(), diffX.toDouble())
        if (theta < 0) {
            theta += 2 * Math.PI
        }
        return (theta / (Math.PI / 8)).toInt()
    }

    private inner class KeypadGestureListener : SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) {
            if (isInCenter(e)) {
                gestureListener.onCenterLongPress()
            }
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (isInCenter(e)) {
                gestureListener.onCenterSingleTap()
                return true
            }
            return false
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (isInCenter(e)) {
                gestureListener.onCenterDoubleTap()
                return true
            }
            return false
        }
    }
}
