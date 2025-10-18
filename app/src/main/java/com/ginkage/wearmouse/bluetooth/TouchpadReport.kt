package com.ginkage.wearmouse.bluetooth

import kotlin.math.max
import kotlin.math.min

/**
 * Maintains the input and feature reports for the optional HID Digitizer touchpad collection.
 * The layout matches the descriptor declared in [Constants.TOUCHPAD_DESCRIPTOR].
 */
class TouchpadReport {
    val inputReport: ByteArray = ByteArray(INPUT_REPORT_LENGTH)
    val featureReport: ByteArray = ByteArray(FEATURE_REPORT_LENGTH)

    init {
        reset()
    }

    fun reset() {
        inputReport.fill(0)
        featureReport.fill(0)

        inputReport[REPORT_ID_OFFSET] = Constants.ID_TOUCHPAD
        setScanTime(0)
        setButtons(primary = false, secondary = false)

        for (index in 0 until MAX_CONTACTS) {
            writeContact(
                contactIndex = index,
                tipSwitch = false,
                confidence = false,
                transducerIndex = index,
                x = 0,
                y = 0
            )
        }

        featureReport[REPORT_ID_OFFSET] = Constants.ID_TOUCHPAD
        setSurfaceSwitch(enabled = true)
        setReportRateHz(DEFAULT_REPORT_RATE_HZ)
    }

    fun setScanTime(value: Int) {
        val clamped = clamp(value, 0, 0xFFFF)
        inputReport[SCAN_TIME_OFFSET] = (clamped and 0xFF).toByte()
        inputReport[SCAN_TIME_OFFSET + 1] = ((clamped shr 8) and 0xFF).toByte()
    }

    fun setButtons(primary: Boolean, secondary: Boolean) {
        var byte = 0
        if (primary) {
            byte = byte or 0x01
        }
        if (secondary) {
            byte = byte or 0x02
        }
        inputReport[BUTTONS_OFFSET] = byte.toByte()
    }

    fun updateContact(
        contactIndex: Int,
        tipSwitch: Boolean,
        confidence: Boolean,
        x: Int,
        y: Int
    ) {
        val clampedIndex = clamp(contactIndex, 0, MAX_CONTACTS - 1)
        writeContact(
            contactIndex = clampedIndex,
            tipSwitch = tipSwitch,
            confidence = confidence,
            transducerIndex = clampedIndex,
            x = x,
            y = y
        )
    }

    fun clearContact(contactIndex: Int) {
        updateContact(contactIndex, tipSwitch = false, confidence = false, x = 0, y = 0)
    }

    fun setSurfaceSwitch(enabled: Boolean) {
        val existing = featureWord()
        val cleared = existing and FEATURE_SURFACE_SWITCH_MASK.inv()
        val updated = cleared or (if (enabled) FEATURE_SURFACE_SWITCH_MASK else 0)
        writeFeatureWord(updated)
    }

    fun setReportRateHz(rateHz: Int) {
        val clamped = clamp(rateHz, 0, MAX_REPORT_RATE)
        val existing = featureWord()
        val cleared = existing and FEATURE_REPORT_RATE_MASK.inv()
        val updated = cleared or ((clamped shl FEATURE_REPORT_RATE_SHIFT) and FEATURE_REPORT_RATE_MASK)
        writeFeatureWord(updated)
    }

    private fun writeContact(
        contactIndex: Int,
        tipSwitch: Boolean,
        confidence: Boolean,
        transducerIndex: Int,
        x: Int,
        y: Int
    ) {
        val offset = CONTACT_DATA_OFFSET + contactIndex * CONTACT_DATA_SIZE

        val idBits = clamp(transducerIndex, 0, MAX_TRANSDUCER_INDEX)
        val tipBit = if (tipSwitch) 1 else 0
        val confidenceBit = if (confidence) 1 else 0
        inputReport[offset] = ((tipBit) or (confidenceBit shl 1) or (idBits shl 2)).toByte()

        val clampedX = clamp(x, 0, MAX_X_POSITION)
        val clampedY = clamp(y, 0, MAX_Y_POSITION)

        inputReport[offset + 1] = (clampedX and 0xFF).toByte()
        inputReport[offset + 2] = (((clampedX shr 8) and 0x0F) or ((clampedY and 0x0F) shl 4)).toByte()
        inputReport[offset + 3] = ((clampedY shr 4) and 0xFF).toByte()
    }

    private fun featureWord(): Int {
        val lsb = featureReport.getOrElse(FEATURE_DATA_OFFSET) { 0 }.toInt() and 0xFF
        val msb = featureReport.getOrElse(FEATURE_DATA_OFFSET + 1) { 0 }.toInt() and 0xFF
        return lsb or (msb shl 8)
    }

    private fun writeFeatureWord(value: Int) {
        val clamped = value and 0xFFFF
        ensureFeatureCapacity()
        featureReport[REPORT_ID_OFFSET] = Constants.ID_TOUCHPAD
        featureReport[FEATURE_DATA_OFFSET] = (clamped and 0xFF).toByte()
        featureReport[FEATURE_DATA_OFFSET + 1] = ((clamped shr 8) and 0xFF).toByte()
    }

    private fun ensureFeatureCapacity() {
        if (featureReport.size >= FEATURE_REPORT_LENGTH) {
            return
        }
        throw IllegalStateException("Feature report length mismatch: expected $FEATURE_REPORT_LENGTH bytes")
    }

    private fun clamp(value: Int, minimum: Int, maximum: Int): Int = max(minimum, min(value, maximum))

    companion object {
        private const val MAX_CONTACTS = 5
        private const val MAX_TRANSDUCER_INDEX = MAX_CONTACTS - 1
        private const val MAX_X_POSITION = 0x0451
        private const val MAX_Y_POSITION = 0x025F
        private const val MAX_REPORT_RATE = 0x7FFF
        private const val DEFAULT_REPORT_RATE_HZ = 60

        private const val REPORT_ID_OFFSET = 0
        private const val SCAN_TIME_OFFSET = REPORT_ID_OFFSET + 1
        private const val BUTTONS_OFFSET = SCAN_TIME_OFFSET + 2
        private const val CONTACT_DATA_OFFSET = BUTTONS_OFFSET + 1
        private const val CONTACT_DATA_SIZE = 4
        private const val INPUT_REPORT_LENGTH = CONTACT_DATA_OFFSET + (CONTACT_DATA_SIZE * MAX_CONTACTS)

        private const val FEATURE_DATA_OFFSET = 1
        private const val FEATURE_REPORT_LENGTH = FEATURE_DATA_OFFSET + 2
        private const val FEATURE_SURFACE_SWITCH_MASK = 0x0001
        private const val FEATURE_REPORT_RATE_SHIFT = 1
        private const val FEATURE_REPORT_RATE_MASK = 0xFFFE
    }
}
