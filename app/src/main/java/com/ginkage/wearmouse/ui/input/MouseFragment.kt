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
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.PopupMenu
import androidx.annotation.RequiresPermission
import androidx.fragment.app.Fragment
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.MouseController
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode
import com.ginkage.wearmouse.ui.input.InputActivity.SupportsGenericMotion
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.button.MaterialButtonToggleGroup.OnButtonCheckedListener
import com.google.android.material.card.MaterialCardView
import kotlin.math.max
import kotlin.math.min

/** Phone-friendly Air Mouse fragment.  */
class MouseFragment : Fragment(), SupportsGenericMotion {
    private var controller: MouseController? = null
    private var onboardingRequest: OnboardingRequest? = null
    private var mouseHint: MaterialCardView? = null
    private var pointerImage: ImageView? = null
    private var handToggleGroup: MaterialButtonToggleGroup? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context = requireContext()
        controller = MouseController(context) { requireActivity().finish() }
        controller!!.onCreate(context)

        onboardingRequest = OnboardingRequest(requireActivity(), ScreenKey.MOUSE)
        if (!onboardingRequest!!.isComplete) {
            onboardingRequest!!.start(this)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_mouse, container, false)

        pointerImage = root.findViewById<ImageView>(R.id.pointer_direction)
        handToggleGroup = root.findViewById<MaterialButtonToggleGroup>(R.id.hand_toggle_group)
        mouseHint = root.findViewById<MaterialCardView>(R.id.mouse_hint)

        val contentFrame = root.findViewById<View>(R.id.content_frame)
        contentFrame.setOnClickListener { _: View? ->
            mouseHint!!.visibility = View.GONE
        }

        root.findViewById<View?>(R.id.left_button)
            .setOnTouchListener(fun(_: View?, event: MotionEvent?): Boolean {
                return this.onButtonTouch(
                    requireView(), event!!
                )
            })
        root.findViewById<View?>(R.id.right_button)
            .setOnTouchListener(fun(_: View?, event: MotionEvent?): Boolean {
                return this.onButtonTouch(
                    requireView(), event!!
                )
            })
        root.findViewById<View?>(R.id.more_actions)
            .setOnClickListener { anchor: View? -> this.showExtraActions(anchor) }

        setupHandToggle()

        return root
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (onboardingRequest!!.isMyResult(requestCode, data) && resultCode == Activity.RESULT_OK) {
            mouseHint!!.visibility = View.VISIBLE
            onboardingRequest!!.setComplete()
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onStart() {
        super.onStart()
        controller!!.onStart()
    }

    override fun onResume() {
        super.onResume()
        val view = getView()
        view?.requestFocus()
    }

    override fun onStop() {
        controller!!.onStop()
        super.onStop()
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        controller!!.onDestroy(requireContext())
        super.onDestroy()
    }

    private fun setupHandToggle() {
        controller?.mouseHand?.let { currentHand ->
            val buttonId: Int = HAND_BUTTON_IDS[max(0, min(HAND_BUTTON_IDS.size - 1, currentHand))]
            handToggleGroup!!.check(buttonId)
            updatePointerRotation(currentHand)

            handToggleGroup!!.addOnButtonCheckedListener(
                OnButtonCheckedListener { _: MaterialButtonToggleGroup?, checkedId: Int, isChecked: Boolean ->
                    if (!isChecked) {
                        return@OnButtonCheckedListener
                    }
                    for (i in HAND_BUTTON_IDS.indices) {
                        if (HAND_BUTTON_IDS[i] == checkedId) {
                            controller?.mouseHand = i
                            updatePointerRotation(i)
                            break
                        }
                    }
                })
        }
    }

    private fun onButtonTouch(view: View, event: MotionEvent): Boolean {
        controller!!.onTouch(event, view.id == R.id.left_button)
        return true
    }

    private fun showExtraActions(anchor: View?) {
        val popupMenu = PopupMenu(requireContext(), anchor)
        popupMenu.inflate(R.menu.action_drawer_menu)
        popupMenu.setOnMenuItemClickListener(
            PopupMenu.OnMenuItemClickListener { item: MenuItem? ->
                val itemId = item!!.itemId
                when (itemId) {
                    R.id.menu_click_hold -> {
                        controller!!.leftClickAndHold()
                        return@OnMenuItemClickListener true
                    }

                    R.id.menu_right_click -> {
                        controller!!.rightClickAndHold()
                        return@OnMenuItemClickListener true
                    }

                    R.id.menu_middle_click -> {
                        controller!!.middleClick()
                        return@OnMenuItemClickListener true
                    }

                    else -> false
                }
            })
        popupMenu.show()
    }

    private fun updatePointerRotation(@HandMode hand: Int) {
        when (hand) {
            HandMode.Companion.LEFT -> pointerImage!!.rotation = 90f
            HandMode.Companion.CENTER -> pointerImage!!.rotation = 0f
            HandMode.Companion.RIGHT -> pointerImage!!.rotation = -90f
            else -> pointerImage!!.rotation = 0f
        }
    }

    override fun onGenericMotionEvent(ev: MotionEvent?): Boolean {
        // Rotary input is not available on phones; nothing to handle here.
        return false
    }

    companion object {
        private val HAND_BUTTON_IDS = intArrayOf(
            R.id.hand_left,
            R.id.hand_center,
            R.id.hand_right
        )
    }
}
