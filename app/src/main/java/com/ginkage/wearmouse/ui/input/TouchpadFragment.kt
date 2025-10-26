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
package com.ginkage.wearmouse.ui.input

import android.Manifest.permission
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import androidx.annotation.RequiresPermission
import androidx.fragment.app.Fragment
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.TouchpadController
import com.ginkage.wearmouse.input.TouchpadGestureDetector
import com.ginkage.wearmouse.ui.input.InputActivity.SupportsGenericMotion

class TouchpadFragment : Fragment(), SupportsGenericMotion {
    private var gestureDetector: TouchpadGestureDetector? = null
    private var gestureListener: TouchpadGestureDetector.GestureListener? = null
    private var controller: TouchpadController? = null

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = TouchpadController { requireActivity().finish() }
        gestureListener = controller!!.onCreate(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_touchpad, container, false)
        gestureDetector = TouchpadGestureDetector(requireContext(), gestureListener)
        val touchSurface = root.findViewById<View>(R.id.container)
        touchSurface.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val width = touchSurface.width
            val height = touchSurface.height
            if (width > 0 && height > 0) {
                controller?.setViewDimensions(width, height)
            }
        }
        touchSurface.post {
            val width = touchSurface.width
            val height = touchSurface.height
            if (width > 0 && height > 0) {
                controller?.setViewDimensions(width, height)
            }
        }
        touchSurface.setOnTouchListener(OnTouchListener(fun(_: View?, motionEvent: MotionEvent?): Boolean {
            return onTouchEvent(
                motionEvent
            )
        }))
        return root
    }

    override fun onResume() {
        super.onResume()
        val view = getView()
        view?.requestFocus()
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        controller!!.onDestroy(requireContext())
        super.onDestroy()
    }

    fun onTouchEvent(e: MotionEvent?): Boolean {
        if (e != null) {
            gestureDetector?.onTouchEvent(e)
        }
        return true
    }

    override fun onGenericMotionEvent(ev: MotionEvent?): Boolean {
        return false
    }
}
