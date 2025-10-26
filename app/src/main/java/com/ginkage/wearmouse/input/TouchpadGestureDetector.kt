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
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import com.google.common.base.Preconditions
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Detects advanced multi-touch gestures on touchpad including:
 * - Single and two-finger tap/click
 * - Two-finger scroll (vertical and horizontal)
 * - Three-finger swipe gestures
 * - Pinch-to-zoom
 * - Palm rejection
 */
private data class PointerSnapshot(val x: Float, val y: Float)

private enum class TwoFingerGestureType {
    UNKNOWN,
    SCROLL,
    PINCH
}

class TouchpadGestureDetector(context: Context, gestureListener: GestureListener?) {

    /** Gesture directions for swipes */
    enum class SwipeDirection {
        UP, DOWN, LEFT, RIGHT
    }

    /** Callback for the detected gestures.  */
    interface GestureListener {
        fun onLeftDown()
        fun onRightDown()
        fun onLeftUp()
        fun onRightUp()
        fun onMove(dX: Float, dY: Float)
        fun onScroll(dWheel: Float)
        fun onHorizontalScroll(dHWheel: Float)
        fun onThreeFingerSwipe(direction: SwipeDirection, distance: Float)
        fun onPinchZoom(scaleFactor: Float)
        fun onTwoFingerDoubleTap()
        fun onFourFingerTap()
        /** Called with raw touch data for digitizer mode. */
        fun onRawTouchData(e: MotionEvent)
    }

    private val gestureListener: GestureListener =
        Preconditions.checkNotNull<GestureListener>(gestureListener)
    private val touchpadListener: TouchpadGestureListener = TouchpadGestureListener(context)

    /** Should be called in the View's onTouchEvent() method. */
    fun onTouchEvent(e: MotionEvent) {
        // Pass raw touch data first for digitizer mode
        gestureListener.onRawTouchData(e)
        touchpadListener.onTouchEvent(e)
    }

    private inner class TouchpadGestureListener(context: Context) : SimpleOnGestureListener() {
        private val gestureDetector: GestureDetector = GestureDetector(context, this)
        private val scaleGestureDetector: ScaleGestureDetector =
            ScaleGestureDetector(context, ScaleListener())

        private val slopSquare: Int
        private val tapTimeout: Int
        private val minimumFlingVelocity: Int
        private val maximumFlingVelocity: Int

        // Touch tracking
        private var lastX = 0f
        private var lastY = 0f
        private var downFocusX = 0f
        private var downFocusY = 0f
        private var alwaysInTapRegion = false
        private var inDoubleTap = false

        // Multi-finger gesture states
        private var currentPointerCount = 0
        private var initialPointerCount = 0  // Pointer count at start of gesture
        private var maxPointerCountInGesture = 0  // Track max fingers during gesture
        private var twoFingerMode = false
        private var threeFingerMode = false
        private var fourFingerMode = false

        // Scroll tracking
        private var twoFingerScrollStartX = 0f
        private var twoFingerScrollStartY = 0f
        private var isScrolling = false
        private var hasScrolled = false  // Track if we actually scrolled during this gesture

        // Three-finger swipe tracking
        private var threeFingerSwipeStartX = 0f
        private var threeFingerSwipeStartY = 0f
        private var threeFingerSwipeStartTime = 0L

        // Two-finger tap tracking
        private var twoFingerTapCount = 0
        private var lastTwoFingerTapTime = 0L
        private val doubleTapTimeout = 300L // ms

        // Palm rejection
        private val maxTouchSize = 50f // Adjust based on testing

        // Pinch zoom
        private var isScaling = false
        private var hasScaled = false  // Track if we actually scaled during this gesture
        private var scaleGestureActive = false  // Track if scale detector thinks gesture is active

        // Distance tracking for pinch detection
        private var initialTwoFingerDistance = 0f
    private val pinchThreshold = 12f  // Minimum distance change to be considered a pinch
        private val pointerSnapshots: MutableMap<Int, PointerSnapshot> = mutableMapOf()
        private var twoFingerGestureType = TwoFingerGestureType.UNKNOWN
        private var suppressTapUntilNextDown = false
    private val handler = Handler(Looper.getMainLooper())
    private var pendingTwoFingerContextClick: Runnable? = null

        init {
            @Suppress("UsePropertyAccessSyntax")
            gestureDetector.setIsLongpressEnabled(false)

            val configuration = ViewConfiguration.get(context)
            val touchSlop = configuration.scaledTouchSlop
            slopSquare = touchSlop * touchSlop
            tapTimeout = ViewConfiguration.getTapTimeout()
            minimumFlingVelocity = configuration.scaledMinimumFlingVelocity
            maximumFlingVelocity = configuration.scaledMaximumFlingVelocity
        }

        fun onTouchEvent(e: MotionEvent) {
            val action = e.actionMasked
            val pointerUp = action == MotionEvent.ACTION_POINTER_UP

            currentPointerCount = e.pointerCount

            // Handle scale gesture detector (pinch-to-zoom) first
            scaleGestureDetector.onTouchEvent(e)

            // Palm rejection: ignore touches with very large size
            if (e.pointerCount > 0 && e.getSize(0) > maxTouchSize) {
                return
            }

            // Calculate focus point (average of all pointers)
            val skipIndex = if (pointerUp) e.actionIndex else -1
            var sumX = 0f
            var sumY = 0f
            val count = e.pointerCount
            for (i in 0 until count) {
                if (skipIndex == i) continue
                sumX += e.getX(i)
                sumY += e.getY(i)
            }
            val div = if (pointerUp) count - 1 else count
            val focusX = if (div > 0) sumX / div else 0f
            val focusY = if (div > 0) sumY / div else 0f

            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    downFocusX = focusX
                    downFocusY = focusY
                    lastX = focusX
                    lastY = focusY
                    alwaysInTapRegion = true
                    currentPointerCount = 1
                    initialPointerCount = 1
                    maxPointerCountInGesture = 1

                    pointerSnapshots.clear()
                    suppressTapUntilNextDown = false
                    cancelTwoFingerContextClick()

                    // Reset gesture modes
                    twoFingerMode = false
                    threeFingerMode = false
                    fourFingerMode = false
                    isScrolling = false
                    hasScrolled = false
                    isScaling = false
                    hasScaled = false
                    scaleGestureActive = false

                    Log.d(TAG, "ACTION_DOWN: Reset all states")
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    downFocusX = focusX
                    downFocusY = focusY
                    alwaysInTapRegion = true

                    // Track maximum number of fingers used in this gesture
                    if (currentPointerCount > maxPointerCountInGesture) {
                        maxPointerCountInGesture = currentPointerCount
                    }

                    // Set initial pointer count if first multi-finger action
                    if (initialPointerCount == 1) {
                        initialPointerCount = currentPointerCount
                    }

                    suppressTapUntilNextDown = true

                    when (currentPointerCount) {
                        2 -> {
                            twoFingerMode = true
                            twoFingerScrollStartX = focusX
                            twoFingerScrollStartY = focusY

                            // Calculate initial distance between two fingers
                            if (e.pointerCount >= 2) {
                                val dx = e.getX(0) - e.getX(1)
                                val dy = e.getY(0) - e.getY(1)
                                initialTwoFingerDistance = hypot(dx, dy)
                            }

                            Log.d(TAG, "Two-finger mode activated, initial distance: $initialTwoFingerDistance")
                        }
                        3 -> {
                            threeFingerMode = true
                            threeFingerSwipeStartX = focusX
                            threeFingerSwipeStartY = focusY
                            threeFingerSwipeStartTime = e.eventTime
                            Log.d(TAG, "Three-finger mode activated")
                        }
                        4 -> {
                            fourFingerMode = true
                            Log.d(TAG, "Four-finger mode activated")
                        }
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    // Check if we've moved out of tap region
                    if (alwaysInTapRegion) {
                        val deltaX = (focusX - downFocusX).toInt()
                        val deltaY = (focusY - downFocusY).toInt()
                        val distance = (deltaX * deltaX) + (deltaY * deltaY)
                        if (distance > slopSquare) {
                            alwaysInTapRegion = false
                        }
                    }

                    when (currentPointerCount) {
                        1 -> {
                            // Single finger - normal cursor movement
                            // Only move if we started with one finger and never had more
                            if (!suppressTapUntilNextDown && initialPointerCount == 1 && maxPointerCountInGesture == 1) {
                                gestureListener.onMove(focusX - lastX, focusY - lastY)
                            }
                        }
                        2 -> {
                            // Two fingers - could be scroll or pinch
                            // Check if scale gesture is active first
                            if (scaleGestureActive || twoFingerGestureType == TwoFingerGestureType.PINCH) {
                                // It's a pinch, don't scroll
                                Log.d(TAG, "Pinch active, not scrolling")
                            } else if (!alwaysInTapRegion) {
                                // Check if fingers are moving apart/together (pinch) or parallel (scroll)
                                if (e.pointerCount >= 2) {
                                    val dx = e.getX(0) - e.getX(1)
                                    val dy = e.getY(0) - e.getY(1)
                                    val currentDistance = hypot(dx, dy)
                                    val distanceChange = abs(currentDistance - initialTwoFingerDistance)

                                    // If distance changed significantly, it's likely a pinch, not scroll
                                    if (twoFingerGestureType == TwoFingerGestureType.UNKNOWN) {
                                        val gesture = classifyTwoFingerGesture(e, distanceChange)
                                        if (gesture != TwoFingerGestureType.UNKNOWN) {
                                            twoFingerGestureType = gesture
                                            Log.d(TAG, "Two-finger gesture classified as $twoFingerGestureType")
                                        }
                                    }

                                    if ((distanceChange > pinchThreshold || twoFingerGestureType == TwoFingerGestureType.PINCH) && !hasScrolled) {
                                        twoFingerGestureType = TwoFingerGestureType.PINCH
                                        Log.d(TAG, "Distance change detected: $distanceChange, likely pinch")
                                    } else if (!hasScaled) {
                                        if (twoFingerGestureType == TwoFingerGestureType.UNKNOWN) {
                                            twoFingerGestureType = TwoFingerGestureType.SCROLL
                                        }

                                        if (twoFingerGestureType == TwoFingerGestureType.SCROLL) {
                                        // It's a scroll
                                        isScrolling = true
                                        hasScrolled = true
                                        val deltaX = focusX - lastX
                                        val deltaY = focusY - lastY

                                        // Send vertical scroll
                                        if (abs(deltaY) > 0.5f) {
                                            gestureListener.onScroll(-deltaY / 10.0f)
                                        }

                                        // Send horizontal scroll
                                        if (abs(deltaX) > 0.5f) {
                                            gestureListener.onHorizontalScroll(deltaX / 10.0f)
                                        }
                                        }
                                    }
                                }
                            }
                        }
                        3 -> {
                            // Three-finger gesture detection
                            if (!alwaysInTapRegion) {
                                // Track for swipe detection
                                val deltaX = focusX - threeFingerSwipeStartX
                                val deltaY = focusY - threeFingerSwipeStartY
                                val distance = hypot(deltaX, deltaY)

                                // Detect swipe when movement exceeds threshold
                                if (distance > 100f) { // Minimum swipe distance
                                    val angle = atan2(deltaY, deltaX) * 180 / Math.PI
                                    val direction = when {
                                        angle > -45 && angle <= 45 -> SwipeDirection.RIGHT
                                        angle > 45 && angle <= 135 -> SwipeDirection.DOWN
                                        angle > -135 && angle <= -45 -> SwipeDirection.UP
                                        else -> SwipeDirection.LEFT
                                    }

                                    gestureListener.onThreeFingerSwipe(direction, distance)

                                    // Reset to prevent continuous triggering
                                    threeFingerSwipeStartX = focusX
                                    threeFingerSwipeStartY = focusY
                                }
                            }
                        }
                    }

                    lastX = focusX
                    lastY = focusY
                }

                MotionEvent.ACTION_POINTER_UP -> {
                    // Handle multi-finger tap detection
                    if (alwaysInTapRegion && currentPointerCount == 2 &&
                        initialPointerCount == 2 && !hasScaled && !hasScrolled) {
                        // Two-finger tap
                        val currentTime = e.eventTime
                        if (currentTime - lastTwoFingerTapTime < doubleTapTimeout) {
                            // Two-finger double-tap
                            cancelTwoFingerContextClick()
                            gestureListener.onTwoFingerDoubleTap()
                            twoFingerTapCount = 0
                            lastTwoFingerTapTime = 0
                            Log.d(TAG, "Two-finger double-tap")
                        } else {
                            // First tap
                            scheduleTwoFingerContextClick()
                            twoFingerTapCount = 1
                            lastTwoFingerTapTime = currentTime
                            Log.d(TAG, "Two-finger single tap")
                        }
                    }

                    if (alwaysInTapRegion && currentPointerCount == 4 && initialPointerCount == 4) {
                        // Four-finger tap
                        gestureListener.onFourFingerTap()
                        Log.d(TAG, "Four-finger tap")
                    }

                    twoFingerGestureType = TwoFingerGestureType.UNKNOWN
                    initialTwoFingerDistance = 0f
                }

                MotionEvent.ACTION_UP -> {
                    Log.d(TAG, "ACTION_UP: inTapRegion=$alwaysInTapRegion, initial=$initialPointerCount, " +
                            "max=$maxPointerCountInGesture, hasScrolled=$hasScrolled, hasScaled=$hasScaled, " +
                            "inDoubleTap=$inDoubleTap")

                    // Only process clicks if we're still in tap region and didn't scroll/scale
                    if (!suppressTapUntilNextDown && alwaysInTapRegion && !inDoubleTap && !hasScrolled && !hasScaled) {
                        when (initialPointerCount) {
                            1 -> {
                                // Single finger tap - left click
                                // Only if we started and ended with one finger
                                if (maxPointerCountInGesture == 1) {
                                    gestureListener.onLeftDown()
                                    gestureListener.onLeftUp()
                                    Log.d(TAG, "Left click")
                                }
                            }
                            2 -> {
                                // Two-finger tap - right click
                                // Only if we started with two fingers and didn't scroll or pinch
                                if (maxPointerCountInGesture == 2) {
                                    gestureListener.onRightDown()
                                    gestureListener.onRightUp()
                                    Log.d(TAG, "Right click")
                                }
                            }
                            // 3+ fingers handled in POINTER_UP
                        }
                    }

                    // Reset all states
                    twoFingerMode = false
                    threeFingerMode = false
                    fourFingerMode = false
                    isScrolling = false
                    hasScrolled = false
                    isScaling = false
                    hasScaled = false
                    scaleGestureActive = false
                    currentPointerCount = 0
                    initialPointerCount = 0
                    maxPointerCountInGesture = 0
                    initialTwoFingerDistance = 0f
                    twoFingerGestureType = TwoFingerGestureType.UNKNOWN
                    suppressTapUntilNextDown = false
                    pointerSnapshots.clear()
                }

                else -> {}
            }

            gestureDetector.onTouchEvent(e)
            updatePointerSnapshots(e)
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            // Already handled in ACTION_UP
            return false
        }

        override fun onDoubleTapEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> inDoubleTap = true
                MotionEvent.ACTION_UP -> {
                    inDoubleTap = false
                    if (alwaysInTapRegion && (e.eventTime - e.downTime) <= tapTimeout) {
                        // Double-click
                        gestureListener.onLeftDown()
                        gestureListener.onLeftUp()
                        gestureListener.onLeftDown()
                        gestureListener.onLeftUp()
                        Log.d(TAG, "Double-click")
                    }
                }
                else -> {}
            }
            return false
        }

        // Scale gesture listener for pinch-to-zoom
        private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                scaleGestureActive = true
                twoFingerGestureType = TwoFingerGestureType.PINCH
                Log.d(TAG, "Scale gesture BEGIN")
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val scaleFactor = detector.scaleFactor
                // Only send significant scale changes
                if (abs(scaleFactor - 1.0f) > 0.05f) {
                    hasScaled = true
                    gestureListener.onPinchZoom(scaleFactor)
                    Log.d(TAG, "Scale: $scaleFactor")
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
                scaleGestureActive = false
                if (currentPointerCount < 2) {
                    twoFingerGestureType = TwoFingerGestureType.UNKNOWN
                }
                Log.d(TAG, "Scale gesture END, hasScaled=$hasScaled")
            }
        }

        private fun updatePointerSnapshots(e: MotionEvent) {
            pointerSnapshots.entries.retainAll { entry ->
                (0 until e.pointerCount).any { e.getPointerId(it) == entry.key }
            }
            for (i in 0 until e.pointerCount) {
                val id = e.getPointerId(i)
                pointerSnapshots[id] = PointerSnapshot(e.getX(i), e.getY(i))
            }

            if (e.pointerCount <= 1) {
                twoFingerGestureType = TwoFingerGestureType.UNKNOWN
            }
        }

        private fun scheduleTwoFingerContextClick() {
            cancelTwoFingerContextClick()
            val runnable = Runnable {
                pendingTwoFingerContextClick = null
                gestureListener.onRightDown()
                gestureListener.onRightUp()
                twoFingerTapCount = 0
                lastTwoFingerTapTime = 0
                Log.d(TAG, "Two-finger tap context click dispatched")
            }
            pendingTwoFingerContextClick = runnable
            handler.postDelayed(runnable, doubleTapTimeout)
        }

        private fun cancelTwoFingerContextClick() {
            val pending = pendingTwoFingerContextClick ?: return
            handler.removeCallbacks(pending)
            pendingTwoFingerContextClick = null
        }

        private fun classifyTwoFingerGesture(e: MotionEvent, distanceChange: Float): TwoFingerGestureType {
            if (e.pointerCount < 2) return TwoFingerGestureType.UNKNOWN
            val prev0 = pointerSnapshots[e.getPointerId(0)] ?: return TwoFingerGestureType.UNKNOWN
            val prev1 = pointerSnapshots[e.getPointerId(1)] ?: return TwoFingerGestureType.UNKNOWN

            val delta0X = e.getX(0) - prev0.x
            val delta0Y = e.getY(0) - prev0.y
            val delta1X = e.getX(1) - prev1.x
            val delta1Y = e.getY(1) - prev1.y

            val mag0 = hypot(delta0X, delta0Y)
            val mag1 = hypot(delta1X, delta1Y)
            if (mag0 < MOVEMENT_THRESHOLD_PX || mag1 < MOVEMENT_THRESHOLD_PX) {
                return TwoFingerGestureType.UNKNOWN
            }

            val dot = delta0X * delta1X + delta0Y * delta1Y
            val cosTheta = dot / (mag0 * mag1)

            if (cosTheta >= PARALLEL_DOT_THRESHOLD) {
                return TwoFingerGestureType.SCROLL
            }

            if (cosTheta <= DIVERGENT_DOT_THRESHOLD || distanceChange > pinchThreshold) {
                return TwoFingerGestureType.PINCH
            }

            return TwoFingerGestureType.UNKNOWN
        }
    }

    companion object {
        private const val TAG = "TouchpadGesture"
        private const val MOVEMENT_THRESHOLD_PX = 2f
        private const val PARALLEL_DOT_THRESHOLD = 0.6f
        private const val DIVERGENT_DOT_THRESHOLD = -0.35f
    }
}
