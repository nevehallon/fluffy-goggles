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

package com.ginkage.wearmouse.ui.input;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.input.KeyboardInputController;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Phone-friendly host activity for mouse, touchpad, and keypad modes. */
public class InputActivity extends AppCompatActivity {
    public static final String EXTRA_INPUT_MODE = "input_mode";

    @Retention(RetentionPolicy.SOURCE)
    @IntDef({InputMode.MOUSE, InputMode.KEYPAD, InputMode.TOUCHPAD})
    public @interface InputMode {
        int MOUSE = 1;
        int KEYPAD = 2;
        int TOUCHPAD = 3;
    }

    private static final int INPUT_REQUEST_CODE = 1;

    private KeyboardInputController keyboardController;
    private @InputMode int currentMode;
    private ExtendedFloatingActionButton keyboardFab;
    private MaterialToolbar toolbar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_input);

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setOnMenuItemClickListener(this::onMenuItemClick);

        keyboardFab = findViewById(R.id.keyboard_fab);

        keyboardController = new KeyboardInputController(this::finish);
        keyboardController.onCreate(this);

        Intent intent = getIntent();
        @InputMode int requestedMode = intent != null
                ? intent.getIntExtra(EXTRA_INPUT_MODE, InputMode.MOUSE)
                : InputMode.MOUSE;
        currentMode = savedInstanceState != null
                ? savedInstanceState.getInt(
                        EXTRA_INPUT_MODE, InputMode.MOUSE)
                : requestedMode;

        setupKeyboardFab();
        swapToMode(currentMode, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        keyboardController.onResume();
        Fragment fragment = getVisibleFragment();
        if (fragment != null && fragment.getView() != null) {
            fragment.getView().requestFocus();
        }
    }

    @Override
    protected void onDestroy() {
        keyboardController.onDestroy(this);
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(EXTRA_INPUT_MODE, currentMode);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_UP) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP) {
                swapToMode(InputMode.MOUSE, true);
                return true;
            } else if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN) {
                swapToMode(InputMode.TOUCHPAD, true);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == INPUT_REQUEST_CODE && resultCode == Activity.RESULT_OK) {
            keyboardController.onActivityResult(data);
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        Fragment fragment = getVisibleFragment();
        boolean handled = fragment instanceof SupportsGenericMotion
                && ((SupportsGenericMotion) fragment).onGenericMotionEvent(ev);
        return handled || super.onGenericMotionEvent(ev);
    }

    private void setupKeyboardFab() {
    Intent keyboardIntent = keyboardController.getInputIntent(this);
        if (keyboardIntent == null) {
            keyboardFab.setEnabled(false);
            keyboardFab.setAlpha(0.4f);
            return;
        }
        keyboardFab.setOnClickListener(
                v -> startActivityForResult(keyboardIntent, INPUT_REQUEST_CODE));
    }

    private boolean onMenuItemClick(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.action_mode_mouse:
                swapToMode(InputMode.MOUSE, true);
                return true;
            case R.id.action_mode_touchpad:
                swapToMode(InputMode.TOUCHPAD, true);
                return true;
            case R.id.action_mode_keypad:
                swapToMode(InputMode.KEYPAD, true);
                return true;
            default:
                return false;
        }
    }

    private void swapToMode(@InputMode int mode, boolean animate) {
        if (currentMode == mode && getVisibleFragment() != null) {
            return;
        }

        currentMode = mode;
        Fragment fragment = createFragmentForMode(mode);
        FragmentManager fragmentManager = getSupportFragmentManager();
        fragmentManager
                .beginTransaction()
                .setCustomAnimations(
                        animate ? R.animator.card_flip_right_in : 0,
                        animate ? R.animator.card_flip_right_out : 0)
                .replace(R.id.fragment_container, fragment)
                .commit();

        Menu menu = toolbar.getMenu();
        if (menu != null) {
            for (int i = 0; i < menu.size(); i++) {
                MenuItem menuItem = menu.getItem(i);
                menuItem.setChecked(matchesItem(menuItem.getItemId(), mode));
            }
        }
        toolbar.setSubtitle(getSubtitleForMode(mode));
    }

    private boolean matchesItem(int itemId, @InputMode int mode) {
        return (itemId == R.id.action_mode_mouse && mode == InputMode.MOUSE)
                || (itemId == R.id.action_mode_touchpad && mode == InputMode.TOUCHPAD)
                || (itemId == R.id.action_mode_keypad && mode == InputMode.KEYPAD);
    }

    private String getSubtitleForMode(@InputMode int mode) {
        switch (mode) {
            case InputMode.MOUSE:
                return getString(R.string.pref_inputMouse);
            case InputMode.TOUCHPAD:
                return getString(R.string.pref_inputTouchpad);
            case InputMode.KEYPAD:
                return getString(R.string.pref_inputCursor);
            default:
                return "";
        }
    }

    private Fragment getVisibleFragment() {
        return getSupportFragmentManager().findFragmentById(R.id.fragment_container);
    }

    private Fragment createFragmentForMode(@InputMode int mode) {
        switch (mode) {
            case InputMode.KEYPAD:
                return new KeypadFragment();
            case InputMode.TOUCHPAD:
                return new TouchpadFragment();
            case InputMode.MOUSE:
            default:
                return new MouseFragment();
        }
    }

    /**
     * Fragments can implement this to receive generic motion events (trackpad/scroll).
     */
    public interface SupportsGenericMotion {
        boolean onGenericMotionEvent(MotionEvent ev);
    }
}
