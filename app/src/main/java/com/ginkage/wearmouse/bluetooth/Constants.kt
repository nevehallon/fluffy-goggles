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

/** Handy constants for the HID Report Descriptor and SDP configuration.  */
internal object Constants {
    const val ID_KEYBOARD: Byte = 1
    const val ID_MOUSE: Byte = 2
    const val ID_BATTERY: Byte = 32

    private val HIDD_REPORT_DESC = byteArrayOf(
        // Keyboard
        0x05.toByte(), 0x01.toByte(),  // Usage page (Generic Desktop)
        0x09.toByte(), 0x06.toByte(),  // Usage (Keyboard)
        0xA1.toByte(), 0x01.toByte(),  // Collection (Application)
        0x85.toByte(), ID_KEYBOARD,  // Report ID
        0x05.toByte(), 0x07.toByte(),  // Usage page (Key Codes)
        0x19.toByte(), 0xE0.toByte(),  // Usage minimum (224)
        0x29.toByte(), 0xE7.toByte(),  // Usage maximum (231)
        0x15.toByte(), 0x00.toByte(),  // Logical minimum (0)
        0x25.toByte(), 0x01.toByte(),  // Logical maximum (1)
        0x75.toByte(), 0x01.toByte(),  // Report size (1)
        0x95.toByte(), 0x08.toByte(),  // Report count (8)
        0x81.toByte(), 0x02.toByte(),  // Input (Data, Variable, Absolute) ; Modifier byte
        0x75.toByte(), 0x08.toByte(),  // Report size (8)
        0x95.toByte(), 0x01.toByte(),  // Report count (1)
        0x81.toByte(), 0x01.toByte(),  // Input (Constant) ; Reserved byte
        0x75.toByte(), 0x08.toByte(),  // Report size (8)
        0x95.toByte(), 0x06.toByte(),  // Report count (6)
        0x15.toByte(), 0x00.toByte(),  // Logical Minimum (0)
        0x25.toByte(), 0x65.toByte(),  // Logical Maximum (101)
        0x05.toByte(), 0x07.toByte(),  // Usage page (Key Codes)
        0x19.toByte(), 0x00.toByte(),  // Usage Minimum (0)
        0x29.toByte(), 0x65.toByte(),  // Usage Maximum (101)
        0x81.toByte(), 0x00.toByte(),  // Input (Data, Array) ; Key array (6 keys)
        0xC0.toByte(),  // End Collection
        // Mouse

        0x05.toByte(), 0x01.toByte(),  // Usage Page (Generic Desktop)
        0x09.toByte(), 0x02.toByte(),  // Usage (Mouse)
        0xA1.toByte(), 0x01.toByte(),  // Collection (Application)
        0x85.toByte(), ID_MOUSE,  // Report ID
        0x09.toByte(), 0x01.toByte(),  // Usage (Pointer)
        0xA1.toByte(), 0x00.toByte(),  // Collection (Physical)
        0x05.toByte(), 0x09.toByte(),  // Usage Page (Buttons)
        0x19.toByte(), 0x01.toByte(),  // Usage minimum (1)
        0x29.toByte(), 0x03.toByte(),  // Usage maximum (3)
        0x15.toByte(), 0x00.toByte(),  // Logical minimum (0)
        0x25.toByte(), 0x01.toByte(),  // Logical maximum (1)
        0x75.toByte(), 0x01.toByte(),  // Report size (1)
        0x95.toByte(), 0x03.toByte(),  // Report count (3)
        0x81.toByte(), 0x02.toByte(),  // Input (Data, Variable, Absolute)
        0x75.toByte(), 0x05.toByte(),  // Report size (5)
        0x95.toByte(), 0x01.toByte(),  // Report count (1)
        0x81.toByte(), 0x01.toByte(),  // Input (constant) ; 5 bit padding
        0x05.toByte(), 0x01.toByte(),  // Usage page (Generic Desktop)
        0x09.toByte(), 0x30.toByte(),  // Usage (X)
        0x09.toByte(), 0x31.toByte(),  // Usage (Y)
        0x09.toByte(), 0x38.toByte(),  // Usage (Wheel)
        0x15.toByte(), 0x81.toByte(),  // Logical minimum (-127)
        0x25.toByte(), 0x7F.toByte(),  // Logical maximum (127)
        0x75.toByte(), 0x08.toByte(),  // Report size (8)
        0x95.toByte(), 0x03.toByte(),  // Report count (3)
        0x81.toByte(), 0x06.toByte(),  // Input (Data, Variable, Relative)
        0xC0.toByte(),  // End Collection
        0xC0.toByte(),  // End Collection
        // Battery

        0x05.toByte(), 0x0C.toByte(),  // Usage page (Consumer)
        0x09.toByte(), 0x01.toByte(),  // Usage (Consumer Control)
        0xA1.toByte(), 0x01.toByte(),  // Collection (Application)
        0x85.toByte(), ID_BATTERY,  // Report ID
        0x05.toByte(), 0x01.toByte(),  // Usage page (Generic Desktop)
        0x09.toByte(), 0x06.toByte(),  // Usage (Keyboard)
        0xA1.toByte(), 0x02.toByte(),  // Collection (Logical)
        0x05.toByte(), 0x06.toByte(),  // Usage page (Generic Device Controls)
        0x09.toByte(), 0x20.toByte(),  // Usage (Battery Strength)
        0x15.toByte(), 0x00.toByte(),  // Logical minimum (0)
        0x26.toByte(), 0xff.toByte(), 0x00.toByte(),  // Logical maximum (255)
        0x75.toByte(), 0x08.toByte(),  // Report size (8)
        0x95.toByte(), 0x01.toByte(),  // Report count (3)
        0x81.toByte(), 0x02.toByte(),  // Input (Data, Variable, Absolute)
        0xC0.toByte(),  // End Collection
        0xC0.toByte(),  // End Collection
    )

    private const val SDP_NAME = "Wear Input"
    private const val SDP_DESCRIPTION = "Wear OS HID Device"
    private const val SDP_PROVIDER = "Google Inc."
    private const val QOS_TOKEN_RATE = 800 // 9 bytes * 1000000 us / 11250 us
    private const val QOS_TOKEN_BUCKET_SIZE = 9 // size of a single report
    private const val QOS_PEAK_BANDWIDTH =
        0 // controls maximum number of bytes sent in a burst - 0 = no limit
    private const val QOS_LATENCY = 11250 // polling interval of the HID report

    val SDP_RECORD: BluetoothHidDeviceAppSdpSettings = BluetoothHidDeviceAppSdpSettings(
        SDP_NAME,
        SDP_DESCRIPTION,
        SDP_PROVIDER,
        BluetoothHidDevice.SUBCLASS1_COMBO,
        HIDD_REPORT_DESC
    )

    val QOS_OUT: BluetoothHidDeviceAppQosSettings = BluetoothHidDeviceAppQosSettings(
        BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
        QOS_TOKEN_RATE,
        QOS_TOKEN_BUCKET_SIZE,
        QOS_PEAK_BANDWIDTH,
        QOS_LATENCY,
        BluetoothHidDeviceAppQosSettings.MAX
    )
}
