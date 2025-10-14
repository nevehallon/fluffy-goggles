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
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import androidx.annotation.IntDef
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.input.KeyboardInputController
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

/** Phone-friendly host activity for mouse, touchpad, and keypad modes.  */
class InputActivity : AppCompatActivity() {
    @Retention(AnnotationRetention.SOURCE)
    @IntDef(value = [InputMode.Companion.MOUSE, InputMode.Companion.KEYPAD, InputMode.Companion.TOUCHPAD])
    annotation class InputMode {
        companion object {
            const val MOUSE: Int = 1
            const val KEYPAD: Int = 2
            const val TOUCHPAD: Int = 3
        }
    }

    private var keyboardController: KeyboardInputController? = null

    @InputMode
    private var currentMode = 0
    private var keyboardFab: ExtendedFloatingActionButton? = null
    private var toolbar: MaterialToolbar? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_input)

        toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        toolbar!!.setOnMenuItemClickListener(Toolbar.OnMenuItemClickListener { item: MenuItem? ->
            this.onMenuItemClick(
                item!!
            )
        })

        keyboardFab = findViewById<ExtendedFloatingActionButton>(R.id.keyboard_fab)

        keyboardController = KeyboardInputController(KeyboardInputController.Ui { this.finish() })
        keyboardController!!.onCreate(this)

        val intent = getIntent()
        @InputMode val requestedMode = if (intent != null)
            intent.getIntExtra(EXTRA_INPUT_MODE, InputMode.Companion.MOUSE)
        else
            InputMode.Companion.MOUSE
        currentMode = if (savedInstanceState != null)
            savedInstanceState.getInt(
                EXTRA_INPUT_MODE, InputMode.Companion.MOUSE
            )
        else
            requestedMode

        setupKeyboardFab()
        swapToMode(currentMode, false)
    }

    override fun onResume() {
        super.onResume()
        keyboardController!!.onResume()
        val fragment = this.visibleFragment
        if (fragment != null && fragment.getView() != null) {
            fragment.requireView().requestFocus()
        }
    }

    @RequiresPermission(permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        keyboardController!!.onDestroy(this)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_INPUT_MODE, currentMode)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.getAction() == KeyEvent.ACTION_UP) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP) {
                swapToMode(InputMode.Companion.MOUSE, true)
                return true
            } else if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN) {
                swapToMode(InputMode.Companion.TOUCHPAD, true)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    public override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == INPUT_REQUEST_CODE && resultCode == RESULT_OK) {
            keyboardController!!.onActivityResult(data)
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onGenericMotionEvent(ev: MotionEvent?): Boolean {
        val fragment = this.visibleFragment
        val handled = fragment is SupportsGenericMotion
                && (fragment as SupportsGenericMotion).onGenericMotionEvent(ev)
        return handled || super.onGenericMotionEvent(ev)
    }

    private fun setupKeyboardFab() {
        val keyboardIntent = keyboardController!!.getInputIntent(this)
        if (keyboardIntent == null) {
            keyboardFab!!.setEnabled(false)
            keyboardFab!!.setAlpha(0.4f)
            return
        }
        keyboardFab!!.setOnClickListener(
            View.OnClickListener { v: View? ->
                startActivityForResult(
                    keyboardIntent,
                    INPUT_REQUEST_CODE
                )
            })
    }

    private fun onMenuItemClick(item: MenuItem): Boolean {
        val action = MenuAction.Companion.fromId(item.getItemId())
        return when (action) {
            MenuAction.MOUSE -> {
                swapToMode(InputMode.Companion.MOUSE, true)
                true
            }

            MenuAction.TOUCHPAD -> {
                swapToMode(InputMode.Companion.TOUCHPAD, true)
                true
            }

            MenuAction.KEYPAD -> {
                swapToMode(InputMode.Companion.KEYPAD, true)
                true
            }

            else -> false
        }
    }

    // Helper enum to map non-final resource ids to compile-time constants for
    // switch()
    private enum class MenuAction {
        MOUSE, TOUCHPAD, KEYPAD, UNKNOWN;

        companion object {
            fun fromId(id: Int): MenuAction {
                // These comparisons are fine at runtime even if R.id.* are non-final.
                if (id == R.id.action_mode_mouse) return MenuAction.MOUSE
                if (id == R.id.action_mode_touchpad) return MenuAction.TOUCHPAD
                if (id == R.id.action_mode_keypad) return MenuAction.KEYPAD
                return MenuAction.UNKNOWN
            }
        }
    }

    private fun swapToMode(@InputMode mode: Int, animate: Boolean) {
        if (currentMode == mode && this.visibleFragment != null) {
            return
        }

        currentMode = mode
        val fragment = createFragmentForMode(mode)
        val fragmentManager = getSupportFragmentManager()
        fragmentManager
            .beginTransaction()
            .setCustomAnimations(
                if (animate) R.animator.card_flip_right_in else 0,
                if (animate) R.animator.card_flip_right_out else 0
            )
            .replace(R.id.fragment_container, fragment)
            .commit()

        val menu = toolbar!!.getMenu()
        if (menu != null) {
						for (i in 0 until menu.size()) {
                val menuItem = menu.getItem(i)
                menuItem.setChecked(matchesItem(menuItem.getItemId(), mode))
            }
        }
        toolbar!!.setSubtitle(getSubtitleForMode(mode))
    }

    private fun matchesItem(itemId: Int, @InputMode mode: Int): Boolean {
        return (itemId == R.id.action_mode_mouse && mode == InputMode.Companion.MOUSE)
                || (itemId == R.id.action_mode_touchpad && mode == InputMode.Companion.TOUCHPAD)
                || (itemId == R.id.action_mode_keypad && mode == InputMode.Companion.KEYPAD)
    }

    private fun getSubtitleForMode(@InputMode mode: Int): String {
        when (mode) {
            InputMode.Companion.MOUSE -> return getString(R.string.pref_inputMouse)
            InputMode.Companion.TOUCHPAD -> return getString(R.string.pref_inputTouchpad)
            InputMode.Companion.KEYPAD -> return getString(R.string.pref_inputCursor)
            else -> return ""
        }
    }

    private val visibleFragment: Fragment?
        get() = getSupportFragmentManager().findFragmentById(R.id.fragment_container)

    private fun createFragmentForMode(@InputMode mode: Int): Fragment {
        when (mode) {
            InputMode.Companion.KEYPAD -> return KeypadFragment()
            InputMode.Companion.TOUCHPAD -> return TouchpadFragment()
            InputMode.Companion.MOUSE -> return MouseFragment()
            else -> return MouseFragment()
        }
    }

    /**
     * Fragments can implement this to receive generic motion events
     * (trackpad/scroll).
     */
    interface SupportsGenericMotion {
        fun onGenericMotionEvent(ev: MotionEvent?): Boolean
    }

    companion object {
        const val EXTRA_INPUT_MODE: String = "input_mode"

        private const val INPUT_REQUEST_CODE = 1
    }
}
