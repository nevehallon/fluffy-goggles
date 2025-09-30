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

package com.ginkage.wearmouse.ui.devices;

import static android.Manifest.permission.BLUETOOTH;
import static android.Manifest.permission.BLUETOOTH_ADVERTISE;
import static android.Manifest.permission.BLUETOOTH_CONNECT;
import static android.Manifest.permission.BLUETOOTH_SCAN;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.splashscreen.SplashScreen;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.ui.onboarding.OnboardingController.ScreenKey;
import com.ginkage.wearmouse.ui.onboarding.OnboardingRequest;
import com.google.android.material.snackbar.Snackbar;
import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;

/** Main activity that is started from launcher. */
public class WelcomeActivity extends AppCompatActivity implements PreferenceHost {
    private static final int PERMISSION_REQUEST_CODE = 1;
    private static final List<String> REQUIRED_PERMISSIONS =
            ImmutableList.of(BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, BLUETOOTH_SCAN, BLUETOOTH);

    private OnboardingRequest onboardingRequest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        Toolbar toolbar = findViewById(R.id.welcome_toolbar);
        setSupportActionBar(toolbar);
    toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(false);
        }

        getSupportFragmentManager()
                .addOnBackStackChangedListener(
                        () -> {
                            if (getSupportActionBar() != null) {
                                boolean hasBackStack =
                                        getSupportFragmentManager().getBackStackEntryCount() > 0;
                                getSupportActionBar().setDisplayHomeAsUpEnabled(hasBackStack);
                            }
                        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            List<String> missingPermissions = new ArrayList<>();
            for (String permission : REQUIRED_PERMISSIONS) {
                if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                    missingPermissions.add(permission);
                }
            }
            if (!missingPermissions.isEmpty()) {
                requestPermissions(
                        missingPermissions.toArray(new String[0]), PERMISSION_REQUEST_CODE);
                return;
            }
        }

        maybeStartOnboarding();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                maybeStartOnboarding();
            } else {
                Snackbar.make(
                                findViewById(R.id.welcome_container),
                                R.string.pref_bluetooth_unavailable,
                                Snackbar.LENGTH_LONG)
                        .show();
                finish();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (onboardingRequest != null && onboardingRequest.isMyResult(requestCode, data)) {
            if (resultCode == RESULT_OK) {
                onboardingRequest.setComplete();
                navigateTo(new PairedDevicesFragment(), true);
            } else {
                finish();
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void maybeStartOnboarding() {
        onboardingRequest = new OnboardingRequest(this, ScreenKey.WELCOME);
        if (onboardingRequest.isComplete()) {
            navigateTo(new PairedDevicesFragment(), false);
        } else {
            onboardingRequest.start();
        }
    }

    @Override
    public void navigateTo(Fragment fragment, boolean addToBackStack) {
        FragmentTransaction transaction =
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.welcome_container, fragment);
        if (addToBackStack) {
            transaction.addToBackStack(null);
        }
        transaction.commit();
    }
}
