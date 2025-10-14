package com.ginkage.wearmouse.ui.devices

import androidx.fragment.app.Fragment

/**
 * Host contract for fragments that originated as WearablePreferenceActivity
 * pages.
 */
interface PreferenceHost {
    fun navigateTo(fragment: Fragment?, addToBackStack: Boolean)
}
