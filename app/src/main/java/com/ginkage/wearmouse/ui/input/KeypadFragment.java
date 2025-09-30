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
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.input.KeyboardHelper.Key;
import com.ginkage.wearmouse.input.KeypadController;
import com.ginkage.wearmouse.input.KeypadGestureDetector;
import com.ginkage.wearmouse.ui.input.InputActivity.SupportsGenericMotion;
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey;
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;
import com.google.common.collect.ImmutableMap;
import java.util.Map;

/** The Cursor Keypad UI fragment adapted for phones. */
public class KeypadFragment extends Fragment implements SupportsGenericMotion {
    private ImageView pointerView;
    private ImageView crossView;
    private LayoutParams defaultLayout;
    private LayoutParams layoutParams;
    private TextView swipeName;
    private MaterialCardView keypadHint;
    private KeypadGestureDetector gestureDetector;
    private KeypadGestureDetector.GestureListener gestureListener;
    private KeypadController controller;
    private OnboardingRequest onboardingRequest;
    private int frameWidth;
    private int frameHeight;
    private int pointerWidth;
    private int pointerHeight;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Context context = requireContext();
        controller = new KeypadController(context, new KeypadUi(), new DefaultKeyNameProvider());
        gestureListener = controller.onCreate(context);

        onboardingRequest = new OnboardingRequest(requireActivity(), ScreenKey.KEYPAD);
        if (!onboardingRequest.isComplete()) {
            onboardingRequest.start(this);
        }
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_keypad, container, false);

        root.findViewById(R.id.container)
                .addOnLayoutChangeListener(
                        (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                            if (gestureDetector == null) {
                                frameWidth = v.getMeasuredWidth();
                                frameHeight = v.getMeasuredHeight();
                                gestureDetector =
                                        new KeypadGestureDetector(
                                                requireContext(),
                                                gestureListener,
                                                frameWidth,
                                                frameHeight);
                                defaultLayout = (LayoutParams) pointerView.getLayoutParams();
                                layoutParams = new LayoutParams(defaultLayout);
                                pointerWidth = pointerView.getMeasuredWidth();
                                pointerHeight = pointerView.getMeasuredHeight();
                                v.setOnTouchListener(
                                        (view, motionEvent) -> onTouchEvent(motionEvent));
                            }
                        });

        swipeName = root.findViewById(R.id.swipe_name);
        pointerView = root.findViewById(R.id.pointer_image);
        crossView = root.findViewById(R.id.cross);

        keypadHint = root.findViewById(R.id.keypad_hint);
        keypadHint.setOnClickListener(v -> keypadHint.setVisibility(View.GONE));

        return root;
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (onboardingRequest.isMyResult(requestCode, data) && resultCode == Activity.RESULT_OK) {
            keypadHint.setVisibility(View.VISIBLE);
            onboardingRequest.setComplete();
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onResume() {
        super.onResume();
        controller.onResume();
        View view = getView();
        if (view != null) {
            view.requestFocus();
        }
    }

    @Override
    public void onDestroy() {
        controller.onDestroy(requireContext());
        super.onDestroy();
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        return false;
    }

    public boolean onTouchEvent(MotionEvent e) {
        gestureDetector.onTouchEvent(e);
        return true;
    }

    private class KeypadUi implements KeypadController.Ui {
        @Override
        public void showUsageHint() {
            keypadHint.setVisibility(View.VISIBLE);
        }

        @Override
        public void showDismissOverlay() {
            View root = getView();
            if (root != null) {
                Snackbar.make(root, R.string.pref_inputCursor, Snackbar.LENGTH_SHORT).show();
            }
        }

        @Override
        public void setPointerPosition(float x, float y) {
            layoutParams.horizontalBias = (x - pointerWidth * 0.5f) / (frameWidth - pointerWidth);
            layoutParams.verticalBias = (y - pointerHeight * 0.5f) / (frameHeight - pointerHeight);
            pointerView.setLayoutParams(layoutParams);
        }

        @Override
        public void resetPointerPosition() {
            pointerView.setLayoutParams(defaultLayout);
        }

        @Override
        public void setCenterText(String text, boolean is8Way) {
            swipeName.setText(text);
        crossView.setImageDrawable(
            ContextCompat.getDrawable(
                requireContext(),
                is8Way ? R.drawable.kp_cross_8_way : R.drawable.kp_cross_4_way));
        }

        @Override
        public void onDeviceDisconnected() {
            requireActivity().finish();
        }
    }

    private class DefaultKeyNameProvider implements KeypadController.KeyNameProvider {
        private final Map<Integer, String> swipeName =
                new ImmutableMap.Builder<Integer, String>()
                        .put(Key.ESCAPE, getString(R.string.key_name_escape))
                        .put(Key.BACKSPACE, getString(R.string.key_name_backspace))
                        .put(Key.TAB, getString(R.string.key_name_tab))
                        .put(Key.SPACE, getString(R.string.key_name_space))
                        .build();

        @Override
        public String getKeyName(int scanCode) {
            return swipeName.get(scanCode);
        }
    }
}
