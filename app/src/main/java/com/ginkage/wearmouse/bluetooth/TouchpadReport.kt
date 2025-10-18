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
        inputReport[0] = Constants.ID_TOUCHPAD
        featureReport[0] = Constants.ID_TOUCHPAD
        featureReport[1] = MAX_CONTACTS.toByte()
        reset()
    }

    fun reset() {
        updateContact(
            isTipActive = false,
            inRange = false,
            contactId = 0,
            x = 0,
            y = 0,
            contactCount = 0
        )
    }

    fun updateContact(
        isTipActive: Boolean,
        inRange: Boolean,
        contactId: Int,
        x: Int,
        y: Int,
        contactCount: Int
    ) {
        inputReport[0] = Constants.ID_TOUCHPAD
        inputReport[1] = composeFlags(isTipActive, inRange)
        inputReport[2] = clamp(contactId, 0, MAX_CONTACT_ID).toByte()
        writeCoordinate(3, clamp(x, COORD_MIN, COORD_MAX))
        writeCoordinate(5, clamp(y, COORD_MIN, COORD_MAX))
        inputReport[7] = clamp(contactCount, 0, MAX_CONTACTS).toByte()
    }

    private fun composeFlags(isTipActive: Boolean, inRange: Boolean): Byte {
        var flags = 0
        if (isTipActive) {
            flags = flags or 0x01
        }
        if (inRange) {
            flags = flags or 0x02
        }
        return flags.toByte()
    }

    private fun writeCoordinate(offset: Int, value: Int) {
        inputReport[offset] = (value and 0xFF).toByte()
        inputReport[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun clamp(value: Int, minimum: Int, maximum: Int): Int = max(minimum, min(value, maximum))

    companion object {
        private const val INPUT_REPORT_LENGTH = 8
        private const val FEATURE_REPORT_LENGTH = 2
        private const val MAX_CONTACTS = 5
        private const val MAX_CONTACT_ID = 0x0F
        private const val COORD_MIN = 0
        private const val COORD_MAX = 0x0FFF
    }
}
