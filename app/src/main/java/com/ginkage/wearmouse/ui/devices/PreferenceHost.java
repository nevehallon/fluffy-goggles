package com.ginkage.wearmouse.ui.devices;

import androidx.fragment.app.Fragment;

/**
 * Host contract for fragments that originated as WearablePreferenceActivity
 * pages.
 */
public interface PreferenceHost {
	void navigateTo(Fragment fragment, boolean addToBackStack);
}
