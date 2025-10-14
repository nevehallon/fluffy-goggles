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
package com.ginkage.wearmouse.ui.devices

import android.Manifest.permission
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.text.TextUtils
import androidx.annotation.RequiresPermission
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDataSender.ProfileListener

/**
 * Service that shows an ongoing notification if there is a device connected.
 * Android P requires
 * that for HID profile app to remain registered, it should be "visible", i.e.
 * have a running
 * activity or a foreground service. We don't want to become unregistered with
 * an active connection,
 * so we'll display a notification to stay "visible".
 */
class NotificationService : Service() {
    private var isForeground = false
    private var notificationManager: NotificationManager? = null
    private var hidDataSender: HidDataSender? = null

    private val profileListener: ProfileListener = object : ProfileListener {
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) {
                stopSelf()
            }
        }

        override fun onAppStatusChanged(registered: Boolean) {
        }

        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
        }
    }

    private val notificationChannel = NotificationChannel(
        NOTIFICATION_CHANNEL_ID,
        NOTIFICATION_CHANNEL_NAME,
        NotificationManager.IMPORTANCE_LOW
    )

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null && ACTION_START == intent.getAction()) {
            val device = intent.getStringExtra(EXTRA_DEVICE)
            val state = intent.getIntExtra(EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
            updateNotification(device, state)
        }

        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()

        hidDataSender = HidDataSender.Companion.getInstance()
        hidDataSender!!.register(this, profileListener)

        notificationManager =
            getSystemService<NotificationManager?>(NotificationManager::class.java)
        if (notificationManager != null) {
            notificationManager!!.createNotificationChannel(notificationChannel)
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        if (isForeground) {
            stopForeground(true)
            isForeground = false
        }

        hidDataSender!!.unregister(this, profileListener)

        super.onDestroy()
    }

    private fun updateNotification(device: String?, state: Int) {
        var text = getStateName(state)
        if (!TextUtils.isEmpty(device)) {
            text += ": " + device
        }

        val notification = buildNotification(text)

        if (isForeground) {
            if (notificationManager != null) {
                notificationManager!!.notify(ONGOING_NOTIFICATION_ID, notification)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            }
            isForeground = true
        }
    }

    private fun buildNotification(text: String?): Notification {
        val intent = Intent(this, WelcomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)

        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        return Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setLocalOnly(true)
            .setOngoing(true)
            .setSmallIcon(getApplicationInfo().icon)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun getStateName(state: Int): String {
        when (state) {
            BluetoothProfile.STATE_CONNECTED -> return getString(R.string.pref_bluetooth_connected)
            BluetoothProfile.STATE_CONNECTING -> return getString(R.string.pref_bluetooth_connecting)
            BluetoothProfile.STATE_DISCONNECTING -> return getString(R.string.pref_bluetooth_disconnecting)
            BluetoothProfile.STATE_DISCONNECTED -> return getString(R.string.pref_bluetooth_disconnected)
            else -> return getString(R.string.pref_bluetooth_unavailable)
        }
    }

    companion object {
        private const val ONGOING_NOTIFICATION_ID = 0x1111
        private const val NOTIFICATION_CHANNEL_ID = "WearMouseNotif"
        private const val NOTIFICATION_CHANNEL_NAME = "All notifications"
        private const val ACTION_START = "com.ginkage.wearmouse.START_NOTIF"
        private const val EXTRA_DEVICE = "EXTRA_DEVICE"
        private const val EXTRA_STATE = "EXTRA_STATE"

        /**
         * Returns an intent that should be passed to startService() to create or update
         * the ongoing
         * notification.
         *
         * @param device Name of the device we are connected to, if any (may be
         * `null`)
         * @param state  Device connection state
         * @return Intent that will update the notification text
         */
        fun buildIntent(device: String?, state: Int): Intent {
            return Intent(ACTION_START).putExtra(EXTRA_DEVICE, device).putExtra(EXTRA_STATE, state)
        }
    }
}
