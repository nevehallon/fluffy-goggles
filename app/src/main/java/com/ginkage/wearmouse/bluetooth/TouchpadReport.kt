package com.ginkage.wearmouse.bluetooth

import kotlin.math.max
import kotlin.math.min

/**
 * Maintains the input and feature reports for the optional HID Digitizer touchpad collection.
 * The layout matches Apple's official MFi specification descriptor.
 *
 * Input Report Structure (24 bytes):
 * - Byte 0: Report ID (3)
 * - Bytes 1-2: Scan Time (16-bit, little-endian)
 * - Byte 3: Button 1 (bit 0) | Button 2 (bit 1) | padding (bits 2-7)
 * - Bytes 4-23: Five 4-byte contact records, each containing:
 *   - Bits 0-1: Tip Switch (bit 0) | Confidence (bit 1)
 *   - Bits 2-7: Transducer Index (0-5)
 *   - Bits 8-19: X coordinate (12-bit, 0-1105)
 *   - Bits 20-31: Y coordinate (12-bit, 0-607)
 *
 * Feature Report Structure (3 bytes):
 * - Byte 0: Report ID (3)
 * - Bytes 1-2: Surface Switch (bit 0) | Report Rate (bits 1-15)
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
            clearContact(index)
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
        if (primary) byte = byte or 0x01
        if (secondary) byte = byte or 0x02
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
            contactId = clampedIndex,
            x = x,
            y = y
        )
    }

    fun clearContact(contactIndex: Int) {
        val offset = CONTACT_DATA_OFFSET + contactIndex * CONTACT_DATA_SIZE
        // Zero all 4 bytes for this contact
        for (i in 0 until CONTACT_DATA_SIZE) {
            inputReport[offset + i] = 0
        }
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

    fun applyFeatureReport(data: ByteArray) {
        if (data.isEmpty()) {
            return
        }
        val offset = if (data[0] == Constants.ID_TOUCHPAD && data.size >= 3) 1 else 0
        if (data.size - offset < 2) {
            return
        }
        val value = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
        writeFeatureWord(value)
    }

    private fun writeContact(
        contactIndex: Int,
        tipSwitch: Boolean,
        confidence: Boolean,
        contactId: Int,
        x: Int,
        y: Int
    ) {
        val offset = CONTACT_DATA_OFFSET + contactIndex * CONTACT_DATA_SIZE

        // Byte 0: Tip Switch (bit 0) | Confidence (bit 1) | Transducer Index (bits 2-7)
        val tipBit = if (tipSwitch) 1 else 0
        val confidenceBit = if (confidence) 1 else 0
        val clampedId = clamp(contactId, 0, MAX_TRANSDUCER_INDEX)
        inputReport[offset] = (tipBit or (confidenceBit shl 1) or (clampedId shl 2)).toByte()

        // Bytes 1-3: X (12 bits) | Y (12 bits) - packed into 3 bytes
        val clampedX = clamp(x, 0, MAX_X_POSITION)
        val clampedY = clamp(y, 0, MAX_Y_POSITION)

        // Pack 12-bit X and 12-bit Y into 3 bytes (24 bits total)
        // Byte 1: X[7:0] (lower 8 bits of X)
        // Byte 2: Y[3:0] (lower 4 bits of Y) | X[11:8] (upper 4 bits of X)
        // Byte 3: Y[11:4] (upper 8 bits of Y)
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
        featureReport[REPORT_ID_OFFSET] = Constants.ID_TOUCHPAD
        featureReport[FEATURE_DATA_OFFSET] = (clamped and 0xFF).toByte()
        featureReport[FEATURE_DATA_OFFSET + 1] = ((clamped shr 8) and 0xFF).toByte()
    }

    private fun clamp(value: Int, minimum: Int, maximum: Int): Int = max(minimum, min(value, maximum))

    companion object {
        private const val MAX_CONTACTS = 5
        private const val MAX_TRANSDUCER_INDEX = 5  // Logical maximum for Transducer Index
        private const val MAX_X_POSITION = 0x0451  // 1105
        private const val MAX_Y_POSITION = 0x025F  // 607
        private const val MAX_REPORT_RATE = 0x7FFF
        private const val DEFAULT_REPORT_RATE_HZ = 60

        private const val REPORT_ID_OFFSET = 0
        private const val SCAN_TIME_OFFSET = REPORT_ID_OFFSET + 1
        private const val BUTTONS_OFFSET = SCAN_TIME_OFFSET + 2
        private const val CONTACT_DATA_OFFSET = BUTTONS_OFFSET + 1
        private const val CONTACT_DATA_SIZE = 4  // 1 byte (tip+conf+index) + 3 bytes (12-bit X + 12-bit Y packed)
        private const val INPUT_REPORT_LENGTH = CONTACT_DATA_OFFSET + (CONTACT_DATA_SIZE * MAX_CONTACTS)  // 24 bytes

        private const val FEATURE_DATA_OFFSET = 1
        private const val FEATURE_REPORT_LENGTH = FEATURE_DATA_OFFSET + 2  // 3 bytes
        private const val FEATURE_SURFACE_SWITCH_MASK = 0x0001
        private const val FEATURE_REPORT_RATE_SHIFT = 1
        private const val FEATURE_REPORT_RATE_MASK = 0xFFFE
    }
}
