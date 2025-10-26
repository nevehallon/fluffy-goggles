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

import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings

enum class HidDescriptorVariant {
    STANDARD,
    MAC_DIGITIZER
}

/** Handy constants for the HID Report Descriptor and SDP configuration. */
internal object Constants {
    const val ID_KEYBOARD: Byte = 1
    const val ID_MOUSE: Byte = 2
    const val ID_TOUCHPAD: Byte = 3
    const val ID_BATTERY: Byte = 32

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { idx -> values[idx].toByte() }

		private val KEYBOARD_DESCRIPTOR = bytes(
			0x05, 0x01,  // Usage page (Generic Desktop)
			0x09, 0x06,  // Usage (Keyboard)
			0xA1, 0x01,  // Collection (Application)
				0x85, ID_KEYBOARD.toInt(),  // Report ID
				0x05, 0x07,  // Usage page (Key Codes)
				0x19, 0xE0,  // Usage minimum (224)
				0x29, 0xE7,  // Usage maximum (231)
				0x15, 0x00,  // Logical minimum (0)
				0x25, 0x01,  // Logical maximum (1)
				0x75, 0x01,  // Report size (1)
				0x95, 0x08,  // Report count (8)
				0x81, 0x02,  // Input (Data, Variable, Absolute) ; Modifier byte
				0x75, 0x08,  // Report size (8)
				0x95, 0x01,  // Report count (1)
				0x81, 0x01,  // Input (Constant) ; Reserved byte
				0x75, 0x08,  // Report size (8)
				0x95, 0x06,  // Report count (6)
				0x15, 0x00,  // Logical Minimum (0)
				0x25, 0x65,  // Logical Maximum (101)
				0x05, 0x07,  // Usage page (Key Codes)
				0x19, 0x00,  // Usage Minimum (0)
				0x29, 0x65,  // Usage Maximum (101)
				0x81, 0x00,  // Input (Data, Array) ; Key array (6 keys)
			0xC0  // End Collection
		)

		private val MOUSE_DESCRIPTOR = bytes(
			0x05, 0x01,  // Usage Page (Generic Desktop)
			0x09, 0x02,  // Usage (Mouse)
			0xA1, 0x01,  // Collection (Application)
				0x85, ID_MOUSE.toInt(),  // Report ID
				0x09, 0x01,  // Usage (Pointer)
				0xA1, 0x00,  // Collection (Physical)
				0x05, 0x09,  // Usage Page (Buttons)
				0x19, 0x01,  // Usage minimum (1)
				0x29, 0x03,  // Usage maximum (3)
				0x15, 0x00,  // Logical minimum (0)
				0x25, 0x01,  // Logical maximum (1)
				0x75, 0x01,  // Report size (1)
				0x95, 0x03,  // Report count (3)
				0x81, 0x02,  // Input (Data, Variable, Absolute)
				0x75, 0x05,  // Report size (5)
				0x95, 0x01,  // Report count (1)
				0x81, 0x01,  // Input (Constant) ; 5 bit padding
				0x05, 0x01,  // Usage Page (Generic Desktop)
				0x09, 0x30,  // Usage (X)
				0x09, 0x31,  // Usage (Y)
				0x09, 0x38,  // Usage (Wheel - Vertical)
				0x15, 0x81,  // Logical minimum (-127)
				0x25, 0x7F,  // Logical maximum (127)
				0x75, 0x08,  // Report size (8)
				0x95, 0x03,  // Report count (3) - X, Y, Wheel
				0x81, 0x06,  // Input (Data, Variable, Relative)
				0x05, 0x0C,  // Usage Page (Consumer)
				0x0A, 0x38, 0x02,  // Usage (AC Pan) - 0x0238
				0x15, 0x81,  // Logical minimum (-127)
				0x25, 0x7F,  // Logical maximum (127)
				0x75, 0x08,  // Report size (8)
				0x95, 0x01,  // Report count (1)
				0x81, 0x06,  // Input (Data, Variable, Relative)
				0xC0,  // End Collection (Physical)
			0xC0  // End Collection (Application)
		)

		// Apple Magic Trackpad compatible descriptor with 5-contact multi-touch support
		// Report structure: 25 bytes total
		// - Byte 0: Report ID (3)
		// - Bytes 1-2: Scan Time (16-bit)
		// - Byte 3: Button states
		// - Bytes 4-23: Five 4-byte contact records (12-bit X/Y coordinates each)
		// - Byte 24: Contact count
		private val TOUCHPAD_DESCRIPTOR = bytes(
			0x05, 0x0D, // USAGE PAGE (Digitizer Device Page)
			0x09, 0x05, // USAGE (Touch Pad)
			0xA1, 0x01, // COLLECTION (Application)
				0x85, ID_TOUCHPAD.toInt(), // REPORT_ID (3)
				0x27, 0xFF, 0xFF, 0x00, 0x00, // LOGICAL MAXIMUM (65535)
				0x09, 0x56, // USAGE (Relative Scan Time)
				0x75, 0x10, // REPORT SIZE (16)
				0x95, 0x01, // REPORT COUNT (1)
				0x81, 0x02, // INPUT (Data,Var,Abs)
				0x25, 0x01, // LOGICAL MAXIMUM (1)
				0x75, 0x01, // REPORT SIZE (1)
				0x09, 0x57, // USAGE (Surface Switch)
				0xB1, 0x02, // FEATURE (Data,Var,Abs)
				0x26, 0xFF, 0x7F, // LOGICAL MAXIMUM (32767)
				0x75, 0x0F, // REPORT SIZE (15)
				0x09, 0xA1, // USAGE (Report Rate)
				0xB1, 0x02, // FEATURE (Data,Var,Abs)
				0x05, 0x09, // USAGE PAGE (Button Page)
				0x25, 0x01, // LOGICAL MAXIMUM (1)
				0x19, 0x01, // USAGE MINIMUM (Button 1)
				0x29, 0x02, // USAGE MAXIMUM (Button 2)
				0x95, 0x02, // REPORT COUNT (2)
				0x75, 0x01, // REPORT SIZE (1)
				0x81, 0x02, // INPUT (Data,Var,Abs)
				0x95, 0x06, // REPORT COUNT (6)
				0x81, 0x01, // INPUT (Const,Ary,Abs)
				// Finger 1
				0x05, 0x0D, // USAGE PAGE (Digitizer Device Page)
				0x09, 0x22, // USAGE (Finger)
				0xA1, 0x00, // COLLECTION (Physical)
					0x09, 0x42, // USAGE (Tip Switch)
					0x09, 0x47, // USAGE (Confidence)
					0x95, 0x02, // REPORT COUNT (2)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x25, 0x05, // LOGICAL MAXIMUM (5)
					0x09, 0x38, // USAGE (Transducer Index)
					0x75, 0x06, // REPORT SIZE (6)
					0x95, 0x01, // REPORT COUNT (1)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x05, 0x01, // USAGE PAGE (Generic Desktop Page)
					0x46, 0x99, 0x03, // PHYSICAL MAXIMUM (921)
					0x35, 0x00, // PHYSICAL MINIMUM (0)
					0x26, 0x51, 0x04, // LOGICAL MAXIMUM (1105)
					0x75, 0x0C, // REPORT SIZE (12)
					0x55, 0x0E, // UNIT EXPONENT (Unit Value x .01)
					0x65, 0x11, // GLOBAL UNIT (Distance in centimeters)
					0x09, 0x30, // USAGE (X)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x46, 0xFA, 0x01, // PHYSICAL MAXIMUM (506)
					0x26, 0x5F, 0x02, // LOGICAL MAXIMUM (607)
					0x09, 0x31, // USAGE (Y)
					0x81, 0x02, // INPUT (Data,Var,Abs)
				0xC0, // END COLLECTION (Physical)
				// Finger 2
				0x05, 0x0D, // USAGE PAGE (Digitizer Device Page)
				0x09, 0x22, // USAGE (Finger)
				0xA1, 0x00, // COLLECTION (Physical)
					0x25, 0x01, // LOGICAL MAXIMUM (1)
					0x09, 0x42, // USAGE (Tip Switch)
					0x09, 0x47, // USAGE (Confidence)
					0x75, 0x01, // REPORT SIZE (1)
					0x95, 0x02, // REPORT COUNT (2)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x09, 0x38, // USAGE (Transducer Index)
					0x25, 0x05, // LOGICAL MAXIMUM (5)
					0x75, 0x06, // REPORT SIZE (6)
					0x95, 0x01, // REPORT COUNT (1)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x05, 0x01, // USAGE PAGE (Generic Desktop Page)
					0x46, 0x99, 0x03, // PHYSICAL MAXIMUM (921)
					0x26, 0x51, 0x04, // LOGICAL MAXIMUM (1105)
					0x75, 0x0C, // REPORT SIZE (12)
					0x09, 0x30, // USAGE (X)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x46, 0xFA, 0x01, // PHYSICAL MAXIMUM (506)
					0x26, 0x5F, 0x02, // LOGICAL MAXIMUM (607)
					0x09, 0x31, // USAGE (Y)
					0x81, 0x02, // INPUT (Data,Var,Abs)
				0xC0, // END COLLECTION (Physical)
				// Finger 3
				0x05, 0x0D, // USAGE PAGE (Digitizer Device Page)
				0x09, 0x22, // USAGE (Finger)
				0xA1, 0x00, // COLLECTION (Physical)
					0x25, 0x01, // LOGICAL MAXIMUM (1)
					0x09, 0x42, // USAGE (Tip Switch)
					0x09, 0x47, // USAGE (Confidence)
					0x75, 0x01, // REPORT SIZE (1)
					0x95, 0x02, // REPORT COUNT (2)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x09, 0x38, // USAGE (Transducer Index)
					0x25, 0x05, // LOGICAL MAXIMUM (5)
					0x75, 0x06, // REPORT SIZE (6)
					0x95, 0x01, // REPORT COUNT (1)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x05, 0x01, // USAGE PAGE (Generic Desktop Page)
					0x46, 0x99, 0x03, // PHYSICAL MAXIMUM (921)
					0x26, 0x51, 0x04, // LOGICAL MAXIMUM (1105)
					0x75, 0x0C, // REPORT SIZE (12)
					0x09, 0x30, // USAGE (X)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x46, 0xFA, 0x01, // PHYSICAL MAXIMUM (506)
					0x26, 0x5F, 0x02, // LOGICAL MAXIMUM (607)
					0x09, 0x31, // USAGE (Y)
					0x81, 0x02, // INPUT (Data,Var,Abs)
				0xC0, // END COLLECTION (Physical)
				// Finger 4
				0x05, 0x0D, // USAGE PAGE (Digitizer Device Page)
				0x09, 0x22, // USAGE (Finger)
				0xA1, 0x00, // COLLECTION (Physical)
					0x25, 0x01, // LOGICAL MAXIMUM (1)
					0x09, 0x42, // USAGE (Tip Switch)
					0x09, 0x47, // USAGE (Confidence)
					0x75, 0x01, // REPORT SIZE (1)
					0x95, 0x02, // REPORT COUNT (2)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x09, 0x38, // USAGE (Transducer Index)
					0x25, 0x05, // LOGICAL MAXIMUM (5)
					0x75, 0x06, // REPORT SIZE (6)
					0x95, 0x01, // REPORT COUNT (1)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x05, 0x01, // USAGE PAGE (Generic Desktop Page)
					0x46, 0x99, 0x03, // PHYSICAL MAXIMUM (921)
					0x26, 0x51, 0x04, // LOGICAL MAXIMUM (1105)
					0x75, 0x0C, // REPORT SIZE (12)
					0x09, 0x30, // USAGE (X)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x46, 0xFA, 0x01, // PHYSICAL MAXIMUM (506)
					0x26, 0x5F, 0x02, // LOGICAL MAXIMUM (607)
					0x09, 0x31, // USAGE (Y)
					0x81, 0x02, // INPUT (Data,Var,Abs)
				0xC0, // END COLLECTION (Physical)
				// Finger 5
				0x05, 0x0D, // USAGE PAGE (Digitizer Device Page)
				0x09, 0x22, // USAGE (Finger)
				0xA1, 0x00, // COLLECTION (Physical)
					0x25, 0x01, // LOGICAL MAXIMUM (1)
					0x09, 0x42, // USAGE (Tip Switch)
					0x09, 0x47, // USAGE (Confidence)
					0x75, 0x01, // REPORT SIZE (1)
					0x95, 0x02, // REPORT COUNT (2)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x09, 0x38, // USAGE (Transducer Index)
					0x25, 0x05, // LOGICAL MAXIMUM (5)
					0x75, 0x06, // REPORT SIZE (6)
					0x95, 0x01, // REPORT COUNT (1)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x05, 0x01, // USAGE PAGE (Generic Desktop Page)
					0x46, 0x99, 0x03, // PHYSICAL MAXIMUM (921)
					0x26, 0x51, 0x04, // LOGICAL MAXIMUM (1105)
					0x75, 0x0C, // REPORT SIZE (12)
					0x09, 0x30, // USAGE (X)
					0x81, 0x02, // INPUT (Data,Var,Abs)
					0x46, 0xFA, 0x01, // PHYSICAL MAXIMUM (506)
					0x26, 0x5F, 0x02, // LOGICAL MAXIMUM (607)
					0x09, 0x31, // USAGE (Y)
					0x81, 0x02, // INPUT (Data,Var,Abs)
				0xC0, // END COLLECTION (Physical)
			0xC0, // END COLLECTION (Application)
			)

		private val BATTERY_DESCRIPTOR = bytes(
				0x05, 0x0C,  // Usage page (Consumer)
				0x09, 0x01,  // Usage (Consumer Control)
				0xA1, 0x01,  // Collection (Application)
					0x85, ID_BATTERY.toInt(),  // Report ID
					0x05, 0x01,  // Usage page (Generic Desktop)
					0x09, 0x06,  // Usage (Keyboard)
					0xA1, 0x02,  // Collection (Logical)
						0x05, 0x06,  // Usage page (Generic Device Controls)
						0x09, 0x20,  // Usage (Battery Strength)
						0x15, 0x00,  // Logical minimum (0)
						0x26, 0xFF, 0x00,  // Logical maximum (255)
						0x75, 0x08,  // Report size (8)
						0x95, 0x01,  // Report count (1)
						0x81, 0x02,  // Input (Data, Variable, Absolute)
					0xC0,  // End Collection (Logical)
				0xC0  // End Collection (Application)
			)


		private val HIDD_REPORT_DESC_STANDARD = KEYBOARD_DESCRIPTOR + MOUSE_DESCRIPTOR + BATTERY_DESCRIPTOR
		private val HIDD_REPORT_DESC_MAC =
			TOUCHPAD_DESCRIPTOR + KEYBOARD_DESCRIPTOR + MOUSE_DESCRIPTOR + BATTERY_DESCRIPTOR

    private const val SDP_NAME = "Wear Input"
    private const val SDP_DESCRIPTION = "Wear OS HID Device"
    private const val SDP_PROVIDER = "Google Inc."
    private const val QOS_TOKEN_RATE = 800
    private const val QOS_TOKEN_BUCKET_SIZE = 10  // Increased from 9 to 10 for 5-byte mouse report
    private const val QOS_PEAK_BANDWIDTH = 0
    private const val QOS_LATENCY = 11250

    private val SDP_RECORD_STANDARD: BluetoothHidDeviceAppSdpSettings = BluetoothHidDeviceAppSdpSettings(
        SDP_NAME,
        SDP_DESCRIPTION,
        SDP_PROVIDER,
        BluetoothHidDevice.SUBCLASS1_COMBO,
        HIDD_REPORT_DESC_STANDARD
    )
    private val SDP_RECORD_MAC: BluetoothHidDeviceAppSdpSettings = BluetoothHidDeviceAppSdpSettings(
        SDP_NAME,
        SDP_DESCRIPTION,
        SDP_PROVIDER,
        BluetoothHidDevice.SUBCLASS1_COMBO,
        HIDD_REPORT_DESC_MAC
    )

    fun sdpRecord(variant: HidDescriptorVariant): BluetoothHidDeviceAppSdpSettings =
        when (variant) {
            HidDescriptorVariant.STANDARD -> SDP_RECORD_STANDARD
            HidDescriptorVariant.MAC_DIGITIZER -> SDP_RECORD_MAC
        }

    val QOS_OUT: BluetoothHidDeviceAppQosSettings = BluetoothHidDeviceAppQosSettings(
        BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
        QOS_TOKEN_RATE,
        QOS_TOKEN_BUCKET_SIZE,
        QOS_PEAK_BANDWIDTH,
        QOS_LATENCY,
        BluetoothHidDeviceAppQosSettings.MAX
    )
}
