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

import android.app.Dialog
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.ginkage.wearmouse.R
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.UnsupportedEncodingException

class AboutFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val root = inflater.inflate(R.layout.fragment_about, container, false)

        val context = getContext()
        val packageInfo: PackageInfo
        var versionInfo: String? = "0.01"
        try {
            packageInfo = context!!.getPackageManager()
                .getPackageInfo(context.getPackageName(), PackageManager.GET_META_DATA)
            versionInfo = packageInfo.versionName
        } catch (e: PackageManager.NameNotFoundException) {
            e.printStackTrace()
        }

        val message = root.findViewById<TextView>(R.id.message)
        message.setText(versionInfo)

        val license = root.findViewById<Button>(R.id.license)
        license.setOnClickListener(View.OnClickListener { v: View? ->
            Companion.createLicenseDialog(
                requireContext()
            )
        })

        return root
    }

    override fun onResume() {
        super.onResume()
        requireView().requestFocus()
    }

    companion object {
        private fun createLicenseDialog(context: Context) {
            val dialog = Dialog(context)
            dialog.setContentView(R.layout.dialog_open_source)
            val message = dialog.findViewById<TextView>(R.id.license_text)
            message.setText(
                getTextFromInputStream(
                    context.getResources().openRawResource(R.raw.apache_license)
                )
            )
            dialog.show()
            dialog.findViewById<View?>(R.id.root_view).requestFocus()
        }

        private fun getTextFromInputStream(stream: InputStream): String {
            val buffer = ByteArray(1024)
            val textArray = ByteArrayOutputStream()

            try {
                var bytes: Int
                while ((stream.read(buffer, 0, buffer.size).also { bytes = it }) != -1) {
                    textArray.write(buffer, 0, bytes)
                }
                stream.close()
            } catch (e: IOException) {
                throw RuntimeException("Failed to read license", e)
            }

            try {
                return textArray.toString("UTF-8")
            } catch (e: UnsupportedEncodingException) {
                throw RuntimeException(
                    "Unsupported encoding UTF8. This should always be supported.", e
                )
            }
        }
    }
}
