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
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnLayoutChangeListener
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.RequiresPermission
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.KeyboardHelper
import com.ginkage.wearmouse.input.KeypadController
import com.ginkage.wearmouse.input.KeypadController.KeyNameProvider
import com.ginkage.wearmouse.input.KeypadGestureDetector
import com.ginkage.wearmouse.ui.input.InputActivity.SupportsGenericMotion
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import com.google.common.collect.ImmutableMap

/** The Cursor Keypad UI fragment adapted for phones.  */
class KeypadFragment : Fragment(), SupportsGenericMotion {
    private var pointerView: ImageView? = null
    private var crossView: ImageView? = null
    private var defaultLayout: ConstraintLayout.LayoutParams? = null
    private var layoutParams: ConstraintLayout.LayoutParams? = null
    private var swipeName: TextView? = null
    private var keypadHint: MaterialCardView? = null
    private var gestureDetector: KeypadGestureDetector? = null
    private var gestureListener: KeypadGestureDetector.GestureListener? = null
    private var controller: KeypadController? = null
    private var onboardingRequest: OnboardingRequest? = null
    private var frameWidth = 0
    private var frameHeight = 0
    private var pointerWidth = 0
    private var pointerHeight = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context = requireContext()
        controller = KeypadController(context, KeypadUi(), DefaultKeyNameProvider())
        gestureListener = controller!!.onCreate(context)

        onboardingRequest = OnboardingRequest(requireActivity(), ScreenKey.KEYPAD)
        if (!onboardingRequest!!.isComplete) {
            onboardingRequest!!.start(this)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_keypad, container, false)

        root.findViewById<View?>(R.id.container)
            .addOnLayoutChangeListener(
                OnLayoutChangeListener { v: View?, left: Int, top: Int, right: Int, bottom: Int, oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int ->
                    if (gestureDetector == null) {
                        frameWidth = v!!.getMeasuredWidth()
                        frameHeight = v.getMeasuredHeight()
                        gestureDetector = KeypadGestureDetector(
                            requireContext(),
                            gestureListener,
                            frameWidth,
                            frameHeight
                        )
                        defaultLayout =
                            pointerView!!.getLayoutParams() as ConstraintLayout.LayoutParams?
                        layoutParams = ConstraintLayout.LayoutParams(defaultLayout)
                        pointerWidth = pointerView!!.getMeasuredWidth()
                        pointerHeight = pointerView!!.getMeasuredHeight()
                        v.setOnTouchListener(
                            OnTouchListener { view: View?, motionEvent: MotionEvent? ->
                                onTouchEvent(
                                    motionEvent!!
                                )
                            })
                    }
                })

        swipeName = root.findViewById<TextView>(R.id.swipe_name)
        pointerView = root.findViewById<ImageView>(R.id.pointer_image)
        crossView = root.findViewById<ImageView>(R.id.cross)

        keypadHint = root.findViewById<MaterialCardView>(R.id.keypad_hint)
        keypadHint!!.setOnClickListener(View.OnClickListener { v: View? ->
            keypadHint!!.setVisibility(
                View.GONE
            )
        })

        return root
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (onboardingRequest!!.isMyResult(requestCode, data) && resultCode == Activity.RESULT_OK) {
            keypadHint!!.setVisibility(View.VISIBLE)
            onboardingRequest!!.setComplete()
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onResume() {
        super.onResume()
        controller!!.onResume()
        val view = getView()
        if (view != null) {
            view.requestFocus()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        controller!!.onDestroy(requireContext())
        super.onDestroy()
    }

    override fun onGenericMotionEvent(ev: MotionEvent?): Boolean {
        return false
    }

    fun onTouchEvent(e: MotionEvent): Boolean {
        gestureDetector!!.onTouchEvent(e)
        return true
    }

    private inner class KeypadUi : KeypadController.Ui {
        override fun showUsageHint() {
            keypadHint!!.setVisibility(View.VISIBLE)
        }

        override fun showDismissOverlay() {
            val root = getView()
            if (root != null) {
                Snackbar.make(root, R.string.pref_inputCursor, Snackbar.LENGTH_SHORT).show()
            }
        }

        override fun setPointerPosition(x: Float, y: Float) {
            layoutParams!!.horizontalBias = (x - pointerWidth * 0.5f) / (frameWidth - pointerWidth)
            layoutParams!!.verticalBias = (y - pointerHeight * 0.5f) / (frameHeight - pointerHeight)
            pointerView!!.setLayoutParams(layoutParams)
        }

        override fun resetPointerPosition() {
            pointerView!!.setLayoutParams(defaultLayout)
        }

        override fun setCenterText(text: String?, is8Way: Boolean) {
            swipeName!!.setText(text)
            crossView!!.setImageDrawable(
                ContextCompat.getDrawable(
                    requireContext(),
                    if (is8Way) R.drawable.kp_cross_8_way else R.drawable.kp_cross_4_way
                )
            )
        }

        override fun onDeviceDisconnected() {
            requireActivity().finish()
        }
    }

    private inner class DefaultKeyNameProvider : KeyNameProvider {
        private val swipeName: MutableMap<Int, String> = ImmutableMap.Builder<Int, String>()
            .put(KeyboardHelper.Key.Companion.ESCAPE, getString(R.string.key_name_escape))
            .put(KeyboardHelper.Key.Companion.BACKSPACE, getString(R.string.key_name_backspace))
            .put(KeyboardHelper.Key.Companion.TAB, getString(R.string.key_name_tab))
            .put(KeyboardHelper.Key.Companion.SPACE, getString(R.string.key_name_space))
            .build()

        override fun getKeyName(scanCode: Int): String? {
            return swipeName.get(scanCode)
        }
    }
}
