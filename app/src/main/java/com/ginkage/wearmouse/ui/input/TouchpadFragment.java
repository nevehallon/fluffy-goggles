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

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.input.TouchpadController;
import com.ginkage.wearmouse.input.TouchpadGestureDetector;
import com.ginkage.wearmouse.ui.input.InputActivity.SupportsGenericMotion;

public class TouchpadFragment extends Fragment implements SupportsGenericMotion {

    private TouchpadGestureDetector gestureDetector;
    private TouchpadGestureDetector.GestureListener gestureListener;
    private TouchpadController controller;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        controller = new TouchpadController(() -> requireActivity().finish());
        gestureListener = controller.onCreate(requireContext());
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_touchpad, container, false);
    gestureDetector = new TouchpadGestureDetector(requireContext(), gestureListener);
        root.findViewById(R.id.container)
                .setOnTouchListener((view, motionEvent) -> onTouchEvent(motionEvent));
        return root;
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
    public void onDestroy() {
        controller.onDestroy(requireContext());
        super.onDestroy();
    }

    public boolean onTouchEvent(MotionEvent e) {
        gestureDetector.onTouchEvent(e);
        return true;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        return false;
    }
}
