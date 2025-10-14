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
import android.view.ViewConfiguration
import com.google.common.base.Preconditions

class TouchpadGestureDetector(context: Context, gestureListener: GestureListener?) {
    /** Callback for the detected gestures.  */
    interface GestureListener {
        fun onLeftDown()

        fun onRightDown()

        fun onLeftUp()

        fun onRightUp()

        fun onMove(dX: Float, dY: Float)

        fun onScroll(dWheel: Float)
    }

    private val gestureListener: GestureListener
    private val touchpadListener: TouchpadGestureListener

    /**
     * @param context         Context for getting some device-specific measurements.
     * @param gestureListener Callback to listen for the detected gestures.
     */
    init {
        this.gestureListener = Preconditions.checkNotNull<GestureListener>(gestureListener)
        this.touchpadListener = TouchpadGestureListener(context)
    }

    /** Should be called in the View's onTouchEvent() method.  */
    fun onTouchEvent(e: MotionEvent) {
        touchpadListener.onTouchEvent(e)
    }

    private inner class TouchpadGestureListener(context: Context) : SimpleOnGestureListener() {
        private val gestureDetector: GestureDetector
        private val slopSquare: Int
        private val tapTimeout: Int

        private var lastX = 0f
        private var lastY = 0f
        private var downFocusX = 0f
        private var downFocusY = 0f
        private var alwaysInTapRegion = false
        private var inDoubleTap = false
        private var inRightClick = false

        init {
            gestureDetector = GestureDetector(context, this)
            gestureDetector.setIsLongpressEnabled(false)

            val configuration = ViewConfiguration.get(context)
            val touchSlop = configuration.getScaledTouchSlop()
            slopSquare = touchSlop * touchSlop
            tapTimeout = ViewConfiguration.getTapTimeout()
        }

        fun onTouchEvent(e: MotionEvent) {
            val action = e.getActionMasked()
            val pointerUp = action == MotionEvent.ACTION_POINTER_UP
            val skipIndex = if (pointerUp) e.getActionIndex() else -1
            var sumX = 0f
            var sumY = 0f
            val count = e.getPointerCount()
						for (i in 0 until count) {
                if (skipIndex == i) continue
                sumX += e.getX(i)
                sumY += e.getY(i)
            }
            val div = if (pointerUp) count - 1 else count
            val focusX = sumX / div
            val focusY = sumY / div

            if (count > 1 && !pointerUp) {
                inRightClick = true
            }

            when (action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    downFocusX = focusX
                    downFocusY = focusY
                    alwaysInTapRegion = true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (alwaysInTapRegion) {
                        val deltaX = (focusX - downFocusX).toInt()
                        val deltaY = (focusY - downFocusY).toInt()
                        val distance = (deltaX * deltaX) + (deltaY * deltaY)
                        if (distance > slopSquare) {
                            alwaysInTapRegion = false
                        }
                    }

                    if (inRightClick && !alwaysInTapRegion && count > 1) {
                        gestureListener.onScroll((lastY - focusY) / 10.0f)
                    } else {
                        gestureListener.onMove(focusX - lastX, focusY - lastY)
                    }
                }

                MotionEvent.ACTION_POINTER_UP -> if (alwaysInTapRegion) {
                    press()
                }

                MotionEvent.ACTION_UP -> if (inRightClick) {
                    release()
                } else if (alwaysInTapRegion && !inDoubleTap) {
                    press()
                }

                else -> {}
            }
            lastX = focusX
            lastY = focusY

            gestureDetector.onTouchEvent(e)
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            release()
            return false
        }

        override fun onDoubleTapEvent(e: MotionEvent): Boolean {
            when (e.getActionMasked()) {
                MotionEvent.ACTION_DOWN -> inDoubleTap = true
                MotionEvent.ACTION_UP -> {
                    inDoubleTap = false
                    release()
                    if (alwaysInTapRegion && (e.getEventTime() - e.getDownTime()) <= tapTimeout) {
                        press()
                        release()
                    }
                }

                else -> {}
            }
            return false
        }

        fun press() {
            if (inRightClick) {
                gestureListener.onRightDown()
            } else {
                gestureListener.onLeftDown()
            }
        }

        fun release() {
            if (inRightClick) {
                gestureListener.onRightUp()
                inRightClick = false
            } else {
                gestureListener.onLeftUp()
            }
        }
    }

    companion object {
        private const val TAG = "TouchpadGesture"
    }
}
