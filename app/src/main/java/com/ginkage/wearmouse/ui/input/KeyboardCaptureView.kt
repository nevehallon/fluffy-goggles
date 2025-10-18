package com.ginkage.wearmouse.ui.input

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.text.InputType
import android.text.InputType.*
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService
import androidx.core.view.ViewCompat
import com.ginkage.wearmouse.input.HidKeyboardDispatcher
import androidx.core.graphics.toColorInt

/**
 * Simple focusable surface that exposes an [InputConnection] without holding local text state.
 */
class KeyboardCaptureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var dispatcher: HidKeyboardDispatcher? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        ViewCompat.setAccessibilityDelegate(this, null)
        setOnClickListener {
            requestFocus()
            showKeyboard()
        }

        // Ensure onDraw is called and we can receive MOVE events.
        // This does not change layout; it only allows custom drawing.
        setWillNotDraw(false)
        isClickable = true
        isLongClickable = true
    }
    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.imeOptions = outAttrs.imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        outAttrs.inputType = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        return CaptureInputConnection()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val handled = dispatcher?.sendKeyEvent(event) ?: false
        return handled || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val handled = dispatcher?.sendKeyEvent(event) ?: false
        return handled || super.onKeyUp(keyCode, event)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        dispatcher?.clearState()
    }

    private fun showKeyboard() {
        context.getSystemService<InputMethodManager>()?.showSoftInput(
            this,
            InputMethodManager.SHOW_IMPLICIT
        )
    }

    private inner class CaptureInputConnection : android.view.inputmethod.BaseInputConnection(
        this@KeyboardCaptureView,
        true
    ) {
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            if (text.isNullOrEmpty()) {
                return true
            }
            return dispatcher?.commitText(text) ?: true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            return dispatcher?.deleteSurroundingText(beforeLength, afterLength) ?: true
        }

        override fun sendKeyEvent(event: KeyEvent): Boolean {
            val handled = dispatcher?.sendKeyEvent(event) ?: false
            return handled || super.sendKeyEvent(event)
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            return dispatcher?.performEditorAction(actionCode) ?: true
        }

        override fun finishComposingText(): Boolean {
            dispatcher?.finishComposingText()
            return super.finishComposingText()
        }

        override fun closeConnection() {
            dispatcher?.clearState()
            super.closeConnection()
        }
    }



    fun attachDispatcher(dispatcher: HidKeyboardDispatcher) {
        this.dispatcher = dispatcher
    }


    // Scrub state
    private var lastTouchX: Float = 0f
    private var accumulatedDx: Float = 0f
    private var scrubbing: Boolean = false

    // Tweakable constants
    private val SCRUB_STEP_PX = 24f          // pixels per emitted arrow key
    private val TOP_SWIPE_ZONE_FRACTION = 0.20f // top 20% of the view is an alternative swipe zone
    private val BOTTOM_SPACEBAR_ZONE_FRACTION = 0.40f // bottom 40% will be treated as "spacebar area" for scrubbing
    private val TOP_AFFORDANCE_PADDING_DP = 8f // affordance padding in dp


    // Drawing helpers for the top affordance
    private val affordancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = "#22000000".toColorInt()
    }
    private val affordanceActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = "#404CAF50".toColorInt()
    }
    private val affordanceBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = "#66000000".toColorInt()
    }
    private val affordanceTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * resources.displayMetrics.density
    }
    private val affordanceRect = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)

        // Compute density-aware padding and the top zone height.
        val density = resources.displayMetrics.density
        val pad = (TOP_AFFORDANCE_PADDING_DP * density).coerceAtLeast(1f)
        val topZoneHeight = (h * TOP_SWIPE_ZONE_FRACTION).coerceAtLeast(1f)

        // Keep the affordance fully inside the view's content area (respect padding).
        affordanceRect.set(
            paddingLeft.toFloat() + pad,
            paddingTop.toFloat() + pad,
            (w - paddingRight).toFloat() - pad,
            paddingTop.toFloat() + topZoneHeight - pad
        )
    }

    // Decide whether the touch should start a scrub gesture.
    // We only use the top area so the rest of the view behaves like a keyboard input surface.
    private fun touchShouldStartScrub(x: Float, y: Float): Boolean {
        // Use the affordanceRect's bottom as the top zone boundary so drawing and hit-test stay in sync.
        return y <= affordanceRect.bottom
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastTouchX = ev.x
                accumulatedDx = 0f
                val shouldStart = touchShouldStartScrub(ev.x, ev.y)
                if (shouldStart != scrubbing) {
                    scrubbing = shouldStart
                    invalidate()
                } else {
                    scrubbing = shouldStart
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (!scrubbing) {
                    if (touchShouldStartScrub(ev.x, ev.y)) {
                        scrubbing = true
                        lastTouchX = ev.x
                        accumulatedDx = 0f
                        invalidate()
                    } else {
                        lastTouchX = ev.x
                        return super.onTouchEvent(ev)
                    }
                }

                val dx = ev.x - lastTouchX
                accumulatedDx += dx
                while (accumulatedDx <= -SCRUB_STEP_PX) {
                    sendDpad(KeyEvent.KEYCODE_DPAD_LEFT)
                    maybePerformHaptic()
                    accumulatedDx += SCRUB_STEP_PX
                }
                while (accumulatedDx >= SCRUB_STEP_PX) {
                    sendDpad(KeyEvent.KEYCODE_DPAD_RIGHT)
                    maybePerformHaptic()
                    accumulatedDx -= SCRUB_STEP_PX
                }
                lastTouchX = ev.x
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (scrubbing) {
                    scrubbing = false
                    invalidate()
                }
                accumulatedDx = 0f
            }
        }
        return scrubbing || super.onTouchEvent(ev)
    }


    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Draw a subtle top band to show where to swipe.
        // Active scrubbing highlights the band more prominently.
        val paint = if (scrubbing) affordanceActivePaint else affordancePaint
        canvas.drawRoundRect(affordanceRect, 8f, 8f, paint)
        canvas.drawRoundRect(affordanceRect, 8f, 8f, affordanceBorderPaint)

        // Draw short affordance text, centered vertically in the top band, aligned left with some padding.
        val text = "Swipe here to move cursor"
        val textX = affordanceRect.left + 12f
        // center text vertically in affordanceRect
        val fm = affordanceTextPaint.fontMetrics
        val textY = affordanceRect.centerY() - (fm.ascent + fm.descent) / 2
        canvas.drawText(text, textX, textY, affordanceTextPaint)
    }




    // Create and dispatch a synthetic DPAD key press (down + up) through the dispatcher so
    // existing AndroidKeyToHidMapper -> HidKeyboardDispatcher mapping will send HID arrow keys.
    private fun sendDpad(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        // Dispatcher expects KeyEvent objects and will map them to HID usages.
        dispatcher?.sendKeyEvent(down)
        dispatcher?.sendKeyEvent(up)
    }

    // Haptic feedback tuning
    private val HAPTIC_MIN_MS: Long = 30L     // minimum ms between haptic pulses
    private var lastHapticTime: Long = 0L

    // Throttled small haptic pulse used for each scrub "step".
    // We use View.performHapticFeedback to keep things simple and avoid runtime permission issues.
    private fun maybePerformHaptic() {
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticTime >= HAPTIC_MIN_MS) {
            // HapticFeedbackConstants.KEYBOARD_TAP is a light, short pulse suitable for scrubbing feedback.
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            lastHapticTime = now
        }
    }
}
