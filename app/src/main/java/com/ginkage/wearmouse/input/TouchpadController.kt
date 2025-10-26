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

import android.Manifest.permission
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import android.view.MotionEvent
import androidx.annotation.MainThread
import androidx.annotation.RequiresPermission
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener
import com.ginkage.wearmouse.bluetooth.HidDescriptorVariant
import com.ginkage.wearmouse.bluetooth.HidDeviceApp
import com.ginkage.wearmouse.input.MouseSensorListener.ButtonEvent
import com.ginkage.wearmouse.input.MouseSensorListener.MouseButton
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.google.common.base.Preconditions
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class TouchpadController(ui: Ui?) {
    /** Callback for the UI. */
    fun interface Ui {
        /** Called when the connection with the current device has been lost. */
        fun onDeviceDisconnected()
    }

    private val profileListener: ProfileListener = object : ProfileListener {
        @MainThread
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) {
                ui!!.onDeviceDisconnected()
            }
        }

        @MainThread
        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                ui!!.onDeviceDisconnected()
            }
        }

        @MainThread
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
        }
    }

    private val ui: Ui = Preconditions.checkNotNull<Ui>(ui)
    private val hidDataSender: HidDataSender = HidDataSender.getInstance()
    private val pendingEvents: MutableList<ButtonEvent> = ArrayList()
    private val contactSlots: Array<ContactSlot> = Array(MAX_CONTACTS) { ContactSlot() }

    private var dX = 0f
    private var dY = 0f
    private var dWheel = 0f
    private var dHWheel = 0f  // Horizontal wheel
    private var dPinchZoom = 0f  // Separate accumulator for pinch zoom
    private var leftButton = false
    private var rightButton = false
    private var lastLeftButtonSent = false
    private var lastRightButtonSent = false

    private var scheduledFuture: ScheduledFuture<*>? = null
    private var executor: ScheduledThreadPoolExecutor? = null
    private var settings: SettingsUtil? = null
    private var scanBaseTimeMs: Long = -1L
    private var lastEventTimeMs: Long = -1L
    private var lastScanTick: Int = 0

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onCreate(context: Context): TouchpadGestureDetector.GestureListener {
        hidDataSender.register(context, profileListener)
        settings = SettingsUtil(context)

        if (scheduledFuture == null) {
            val reducedRate = settings!!.getBoolean(SettingKey.REDUCED_RATE)
            val samplingPeriodUs =
                (if (reducedRate) DATA_RATE_LOW_US else DATA_RATE_HIGH_US).toLong()
            executor = ScheduledThreadPoolExecutor(1)
            scheduledFuture = executor!!.scheduleWithFixedDelay(
                { this.sendData() }, 0, samplingPeriodUs, TimeUnit.MICROSECONDS
            )
        }

        return TouchpadGestureListener()
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    fun onDestroy(context: Context) {
        if (scheduledFuture != null) {
            executor!!.shutdownNow()
            scheduledFuture!!.cancel(true)
            scheduledFuture = null
        }
        hidDataSender.unregister(context, profileListener)
    }

    fun onRotaryInput(delta: Float) {
        val multiplier = if (settings != null) settings!!.scrollSensitivity else 1.0f
        synchronized(pendingEvents) {
            dWheel += delta * multiplier
        }
    }

    private inner class TouchpadGestureListener : TouchpadGestureDetector.GestureListener {
        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        override fun onRawTouchData(e: MotionEvent) {
            // Always send raw touch data in MAC_DIGITIZER mode
            if (hidDataSender.getDescriptorVariant() == HidDescriptorVariant.MAC_DIGITIZER) {
                sendTouchpadDigitizerData(e)
            }
        }

        override fun onLeftDown() {
            sendButtonEvent(MouseButton.LEFT, true)
        }

        override fun onRightDown() {
            sendButtonEvent(MouseButton.RIGHT, true)
        }

        override fun onLeftUp() {
            sendButtonEvent(MouseButton.LEFT, false)
        }

        override fun onRightUp() {
            sendButtonEvent(MouseButton.RIGHT, false)
        }

        override fun onMove(dX: Float, dY: Float) {
            // Only interpret movement in STANDARD mode
            // In MAC_DIGITIZER mode, raw touch data is already sent
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                val sens = if (settings != null) settings!!.sensitivity else 1.0f
                synchronized(pendingEvents) {
                    this@TouchpadController.dX += dX * sens
                    this@TouchpadController.dY += dY * sens
                }
            }
        }

        override fun onScroll(dWheel: Float) {
            // Only interpret scroll in STANDARD mode
            // In MAC_DIGITIZER mode, macOS interprets two-finger movement as scroll
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                val scrollSens = if (settings != null) settings!!.scrollSensitivity else 1.0f
                synchronized(pendingEvents) {
                    this@TouchpadController.dWheel += dWheel * scrollSens
                }
            }
        }

        override fun onHorizontalScroll(dHWheel: Float) {
            // Only interpret horizontal scroll in STANDARD mode
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                val scrollSens = if (settings != null) settings!!.scrollSensitivity else 1.0f
                synchronized(pendingEvents) {
                    this@TouchpadController.dHWheel += dHWheel * scrollSens
                }
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        override fun onThreeFingerSwipe(
            direction: TouchpadGestureDetector.SwipeDirection,
            distance: Float
        ) {
            // Only send keyboard shortcuts in STANDARD mode
            // In MAC_DIGITIZER mode, macOS interprets three-finger gestures natively
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                Log.d(TAG, "Three-finger swipe detected: $direction, distance: $distance")

                when (direction) {
                    TouchpadGestureDetector.SwipeDirection.LEFT -> {
                        sendKeyboardShortcut(0x04, 0x50) // Alt + Left
                    }
                    TouchpadGestureDetector.SwipeDirection.RIGHT -> {
                        sendKeyboardShortcut(0x04, 0x4F) // Alt + Right
                    }
                    TouchpadGestureDetector.SwipeDirection.UP -> {
                        Log.d(TAG, "Three-finger swipe up - implement desired action")
                    }
                    TouchpadGestureDetector.SwipeDirection.DOWN -> {
                        Log.d(TAG, "Three-finger swipe down - implement desired action")
                    }
                }
            } else {
                Log.d(TAG, "Three-finger swipe in native mode: $direction (macOS will interpret)")
            }
        }

        override fun onPinchZoom(scaleFactor: Float) {
            // Only interpret pinch in STANDARD mode
            // In MAC_DIGITIZER mode, macOS interprets two-finger pinch natively
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                val zoomAmount = (scaleFactor - 1.0f) * 15.0f

                synchronized(pendingEvents) {
                    dPinchZoom += zoomAmount
                }

                Log.d(TAG, "Pinch zoom: scale=$scaleFactor, amount=$zoomAmount, accumulated=$dPinchZoom")
            } else {
                Log.d(TAG, "Pinch detected in native mode: $scaleFactor (macOS will interpret)")
            }
        }

        override fun onTwoFingerDoubleTap() {
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                Log.d(TAG, "Two-finger double-tap detected (no action)")
            }
        }

        override fun onFourFingerTap() {
            // In MAC_DIGITIZER mode, four-finger gestures are handled by macOS
            if (hidDataSender.getDescriptorVariant() != HidDescriptorVariant.MAC_DIGITIZER) {
                Log.d(TAG, "Four-finger tap detected")
            } else {
                Log.d(TAG, "Four-finger tap in native mode (macOS will interpret)")
            }
        }

        private fun sendButtonEvent(@MouseButton button: Int, state: Boolean) {
            synchronized(pendingEvents) {
                val event = ButtonEvent(button, state)
                pendingEvents.add(event)
                pendingEvents.add(event)
            }
        }

        @RequiresPermission(permission.BLUETOOTH_CONNECT)
        private fun sendKeyboardShortcut(modifier: Int, key: Int) {
            // Send key press
            hidDataSender.sendKeyboard(modifier, key, 0, 0, 0, 0, 0)
            // Send key release (small delay happens naturally in next cycle)
            Thread {
                Thread.sleep(50) // 50ms delay
                hidDataSender.sendKeyboard(0, 0, 0, 0, 0, 0, 0)
            }.start()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun sendData() {
        // In MAC_DIGITIZER mode, skip all interpreted mouse/keyboard commands
        // Only raw touch data should be sent (handled in onRawTouchData)
        if (hidDataSender.getDescriptorVariant() == HidDescriptorVariant.MAC_DIGITIZER) {
            drainAllButtonEvents()
            synchronized(pendingEvents) {
                // Clear accumulated movements/scrolls since they're not used in native mode
                dX = 0f
                dY = 0f
                dWheel = 0f
                dHWheel = 0f
                dPinchZoom = 0f
            }
            return
        }

        // STANDARD mode: Send interpreted mouse/keyboard commands
        val x: Int
        val y: Int
        val wheel: Int
        val hWheel: Int
        val pinchZoom: Int

        synchronized(pendingEvents) {
            x = dX.toInt()
            y = dY.toInt()
            wheel = dWheel.toInt()
            hWheel = dHWheel.toInt()
            pinchZoom = dPinchZoom.toInt()

            dX -= x.toFloat()
            dY -= y.toFloat()
            dWheel -= wheel.toFloat()
            dHWheel -= hWheel.toFloat()
            dPinchZoom -= pinchZoom.toFloat()

            if (!pendingEvents.isEmpty()) {
                val event = pendingEvents.removeAt(0)
                if (event.button == MouseButton.LEFT) {
                    leftButton = event.state
                } else {
                    rightButton = event.state
                }
            }
        }

        if (pinchZoom != 0) {
            val previousLeft = lastLeftButtonSent
            val previousRight = lastRightButtonSent

            hidDataSender.sendKeyboard(0x01, 0, 0, 0, 0, 0, 0) // Press Left Ctrl
            hidDataSender.sendMouse(previousLeft, previousRight, false, 0, 0, pinchZoom, 0)
            hidDataSender.sendKeyboard(0, 0, 0, 0, 0, 0, 0) // Release modifiers

            Log.d(TAG, "Sent Ctrl+Wheel for pinch zoom: $pinchZoom")
        }

        hidDataSender.sendMouse(leftButton, rightButton, false, x, y, wheel, hWheel)
        lastLeftButtonSent = leftButton
        lastRightButtonSent = rightButton
    }

    private var viewWidth = DEFAULT_VIEW_WIDTH
    private var viewHeight = DEFAULT_VIEW_HEIGHT

    /**
     * Set the touchpad view dimensions for coordinate mapping.
     * Should be called when the view size changes.
     */
    fun setViewDimensions(width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
    }

    private fun drainAllButtonEvents() {
        synchronized(pendingEvents) {
            if (pendingEvents.isEmpty()) {
                return
            }
            while (pendingEvents.isNotEmpty()) {
                val event = pendingEvents.removeAt(0)
                if (event.button == MouseButton.LEFT) {
                    leftButton = event.state
                } else {
                    rightButton = event.state
                }
            }
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun sendTouchpadDigitizerData(event: MotionEvent) {
        drainAllButtonEvents()

        when (event.actionMasked) {
            MotionEvent.ACTION_CANCEL -> {
                leftButton = false
                rightButton = false
                markAllSlotsForRelease()
                emitTouchpadSequence(event.eventTime)
                resetScanTimingIfIdle(forceReset = true)
                return
            }
        }

        val action = event.actionMasked
        val pointerGoingUp = action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP
        val liftedPointerIndex = if (pointerGoingUp) event.actionIndex else INVALID_POINTER_INDEX
        val liftedPointerId = if (pointerGoingUp && liftedPointerIndex in 0 until event.pointerCount) {
            event.getPointerId(liftedPointerIndex)
        } else {
            INVALID_POINTER_ID
        }

        var processed = 0
        for (i in 0 until event.pointerCount) {
            if (pointerGoingUp && i == liftedPointerIndex) {
                continue
            }
            if (processed >= MAX_CONTACTS) {
                break
            }

            val pointerId = event.getPointerId(i)
            val slotIndex = obtainSlotIndex(pointerId)
            val slot = contactSlots[slotIndex]
            slot.pointerId = pointerId
            slot.x = mapToHid(event.getX(i), viewWidth, MAX_X_POSITION)
            slot.y = mapToHid(event.getY(i), viewHeight, MAX_Y_POSITION)
            slot.tipSwitch = true
            slot.confidence = true
            slot.stage = ReleaseStage.NONE
            processed++
        }

        if (pointerGoingUp && liftedPointerId != INVALID_POINTER_ID) {
            val slotIndex = contactSlots.indexOfFirst { it.pointerId == liftedPointerId }
            if (slotIndex >= 0) {
                val slot = contactSlots[slotIndex]
                slot.x = mapToHid(event.getX(liftedPointerIndex), viewWidth, MAX_X_POSITION)
                slot.y = mapToHid(event.getY(liftedPointerIndex), viewHeight, MAX_Y_POSITION)
                slot.tipSwitch = false
                slot.confidence = true
                slot.stage = ReleaseStage.TIP_LIFTED
            }
        }

        emitTouchpadSequence(event.eventTime)
        resetScanTimingIfIdle()
    }

    private fun emitTouchpadSequence(eventTime: Long) {
        val scanTick = computeScanTick(eventTime)
        dispatchContactFrame(scanTick)
        maybeDispatchFollowUpFrame()
        finalizeReleasedSlots()
    }

    private fun computeScanTick(eventTime: Long): Int {
        if (scanBaseTimeMs < 0) {
            scanBaseTimeMs = eventTime
            lastEventTimeMs = eventTime
            lastScanTick = 0
            return lastScanTick
        }

        val elapsedMs = (eventTime - scanBaseTimeMs).coerceAtLeast(0L)
        var candidate = (elapsedMs % SCAN_TIME_MODULO).toInt()

        if (lastEventTimeMs >= 0) {
            if (eventTime == lastEventTimeMs) {
                candidate = (lastScanTick + 1) and 0xFFFF
            } else if (eventTime > lastEventTimeMs && candidate == lastScanTick) {
                candidate = (lastScanTick + 1) and 0xFFFF
            }
        }

        lastEventTimeMs = eventTime
        lastScanTick = candidate
        return candidate
    }

    private fun nextScanTick(): Int {
        lastScanTick = (lastScanTick + 1) and 0xFFFF
        return lastScanTick
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    private fun dispatchContactFrame(scanTick: Int) {
        hidDataSender.sendTouchpad(
            scanTime = scanTick,
            primaryButton = leftButton,
            secondaryButton = rightButton,
            contacts = collectContactData()
        )
    }

    private fun collectContactData(): List<HidDeviceApp.ContactData> {
        val contacts = ArrayList<HidDeviceApp.ContactData>(MAX_CONTACTS)
        contactSlots.forEach { slot ->
            contacts.add(
                HidDeviceApp.ContactData(
                    tipSwitch = slot.tipSwitch,
                    confidence = slot.confidence,
                    x = slot.x,
                    y = slot.y
                )
            )
        }
        return contacts
    }

    private fun maybeDispatchFollowUpFrame() {
        val requiresFollowUp = contactSlots.any { it.stage == ReleaseStage.TIP_LIFTED }
        if (!requiresFollowUp) {
            return
        }

        // Send the second liftoff frame with confidence cleared after the host sees tip-up.
        contactSlots.forEach { slot ->
            if (slot.stage == ReleaseStage.TIP_LIFTED) {
                slot.confidence = false
            }
        }
        dispatchContactFrame(nextScanTick())
        contactSlots.forEach { slot ->
            if (slot.stage == ReleaseStage.TIP_LIFTED) {
                slot.stage = ReleaseStage.COMPLETE
            }
        }
    }

    private fun finalizeReleasedSlots() {
        contactSlots.forEach { slot ->
            if (slot.stage == ReleaseStage.COMPLETE) {
                slot.reset()
            }
        }
    }

    private fun markAllSlotsForRelease() {
        contactSlots.forEach { slot ->
            if (slot.pointerId != null || slot.tipSwitch || slot.confidence) {
                slot.tipSwitch = false
                slot.confidence = true
                slot.stage = ReleaseStage.TIP_LIFTED
            }
        }
    }

    private fun resetScanTimingIfIdle(forceReset: Boolean = false) {
        if (forceReset || !hasLiveTouches()) {
            scanBaseTimeMs = -1L
            lastEventTimeMs = -1L
            lastScanTick = 0
        }
    }

    private fun hasLiveTouches(): Boolean = contactSlots.any {
        it.pointerId != null || it.stage == ReleaseStage.TIP_LIFTED
    }

    private enum class ReleaseStage {
        NONE,
        TIP_LIFTED,
        COMPLETE
    }

    private data class ContactSlot(
        var pointerId: Int? = null,
        var x: Int = 0,
        var y: Int = 0,
        var tipSwitch: Boolean = false,
        var confidence: Boolean = false,
        var stage: ReleaseStage = ReleaseStage.NONE
    ) {
        fun reset() {
            pointerId = null
            x = 0
            y = 0
            tipSwitch = false
            confidence = false
            stage = ReleaseStage.NONE
        }
    }

    private fun obtainSlotIndex(pointerId: Int): Int {
        val existingIndex = contactSlots.indexOfFirst { it.pointerId == pointerId }
        if (existingIndex >= 0) {
            return existingIndex
        }

        val availableIndex = contactSlots.indexOfFirst {
            it.pointerId == null && it.stage == ReleaseStage.NONE
        }
        if (availableIndex >= 0) {
            contactSlots[availableIndex].pointerId = pointerId
            return availableIndex
        }

        val reusableIndex = contactSlots.indexOfFirst { it.stage == ReleaseStage.COMPLETE }
        if (reusableIndex >= 0) {
            contactSlots[reusableIndex].reset()
            contactSlots[reusableIndex].pointerId = pointerId
            return reusableIndex
        }

        val inactiveIndex = contactSlots.indexOfFirst {
            !it.tipSwitch && !it.confidence && it.stage == ReleaseStage.NONE
        }
        if (inactiveIndex >= 0) {
            contactSlots[inactiveIndex].pointerId = pointerId
            return inactiveIndex
        }

        val fallback = pointerId.absoluteValue % MAX_CONTACTS
        contactSlots[fallback].reset()
        contactSlots[fallback].pointerId = pointerId
        return fallback
    }

    private fun mapToHid(value: Float, viewSize: Int, logicalMax: Int): Int {
        if (viewSize <= 0) {
            return 0
        }
        val normalized = (value / viewSize.toFloat()).coerceIn(0f, 1f)
        val scaled = normalized * logicalMax.toFloat()
        return scaled.roundToInt().coerceIn(0, logicalMax)
    }

    companion object {
        private const val TAG = "TouchpadController"
        private const val DATA_RATE_LOW_US = 20000
        private const val DATA_RATE_HIGH_US = 11250
        private const val MAX_CONTACTS = 5
        private const val MAX_X_POSITION = 1105
        private const val MAX_Y_POSITION = 607
        private const val DEFAULT_VIEW_WIDTH = 1920
        private const val DEFAULT_VIEW_HEIGHT = 1080
        private const val SCAN_TIME_MODULO = 0x10000L
        private const val INVALID_POINTER_ID = -1
        private const val INVALID_POINTER_INDEX = -1
    }
}
