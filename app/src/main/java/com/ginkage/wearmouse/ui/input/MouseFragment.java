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
import android.widget.PopupMenu;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.input.MouseController;
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode;
import com.ginkage.wearmouse.ui.input.InputActivity.SupportsGenericMotion;
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey;
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;

/** Phone-friendly Air Mouse fragment. */
public class MouseFragment extends Fragment implements SupportsGenericMotion {

    private static final int[] HAND_BUTTON_IDS = {
        R.id.hand_left,
        R.id.hand_center,
        R.id.hand_right
    };

    private MouseController controller;
    private OnboardingRequest onboardingRequest;
    private MaterialCardView mouseHint;
    private ImageView pointerImage;
    private MaterialButtonToggleGroup handToggleGroup;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Context context = requireContext();
        controller = new MouseController(context, () -> requireActivity().finish());
        controller.onCreate(context);

        onboardingRequest = new OnboardingRequest(requireActivity(), ScreenKey.MOUSE);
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
        View root = inflater.inflate(R.layout.fragment_mouse, container, false);

        pointerImage = root.findViewById(R.id.pointer_direction);
        handToggleGroup = root.findViewById(R.id.hand_toggle_group);
        mouseHint = root.findViewById(R.id.mouse_hint);

        View contentFrame = root.findViewById(R.id.content_frame);
        contentFrame.setOnClickListener(v -> mouseHint.setVisibility(View.GONE));

        root.findViewById(R.id.left_button).setOnTouchListener(this::onButtonTouch);
        root.findViewById(R.id.right_button).setOnTouchListener(this::onButtonTouch);
        root.findViewById(R.id.more_actions).setOnClickListener(this::showExtraActions);

        setupHandToggle();

        return root;
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (onboardingRequest.isMyResult(requestCode, data) && resultCode == Activity.RESULT_OK) {
            mouseHint.setVisibility(View.VISIBLE);
            onboardingRequest.setComplete();
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onStart() {
        super.onStart();
        controller.onStart();
    }

    @Override
    public void onResume() {
        super.onResume();
        View view = getView();
        if (view != null) {
            view.requestFocus();
        }
    }

    @Override
    public void onStop() {
        controller.onStop();
        super.onStop();
    }

    @Override
    public void onDestroy() {
        controller.onDestroy(requireContext());
        super.onDestroy();
    }

    private void setupHandToggle() {
        int currentHand = controller.getMouseHand();
        int buttonId = HAND_BUTTON_IDS[Math.max(0, Math.min(HAND_BUTTON_IDS.length - 1, currentHand))];
        handToggleGroup.check(buttonId);
        updatePointerRotation(currentHand);

        handToggleGroup.addOnButtonCheckedListener(
                (group, checkedId, isChecked) -> {
                    if (!isChecked) {
                        return;
                    }
                    for (int i = 0; i < HAND_BUTTON_IDS.length; i++) {
                        if (HAND_BUTTON_IDS[i] == checkedId) {
                            controller.setMouseHand(i);
                            updatePointerRotation(i);
                            break;
                        }
                    }
                });
    }

    private boolean onButtonTouch(View view, MotionEvent event) {
        controller.onTouch(event, view.getId() == R.id.left_button);
        return true;
    }

    private void showExtraActions(View anchor) {
        PopupMenu popupMenu = new PopupMenu(requireContext(), anchor);
        popupMenu.inflate(R.menu.action_drawer_menu);
        popupMenu.setOnMenuItemClickListener(
                item -> {
                    int itemId = item.getItemId();
                    if (itemId == R.id.menu_click_hold) {
                        controller.leftClickAndHold();
                        return true;
                    } else if (itemId == R.id.menu_right_click) {
                        controller.rightClickAndHold();
                        return true;
                    } else if (itemId == R.id.menu_middle_click) {
                        controller.middleClick();
                        return true;
                    }
                    return false;
                });
        popupMenu.show();
    }

    private void updatePointerRotation(@HandMode int hand) {
        switch (hand) {
            case HandMode.LEFT:
                pointerImage.setRotation(90f);
                break;
            case HandMode.CENTER:
                pointerImage.setRotation(0f);
                break;
            case HandMode.RIGHT:
                pointerImage.setRotation(-90f);
                break;
            default:
                pointerImage.setRotation(0f);
                break;
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        // Rotary input is not available on phones; nothing to handle here.
        return false;
    }
}
