/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.dolby;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.widget.Toast;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.widget.MainSwitchPreference;
import com.android.settingslib.widget.SettingsBasePreferenceFragment;

public class DolbyFragment extends SettingsBasePreferenceFragment
        implements Preference.OnPreferenceChangeListener {

    private DolbyController mController;
    private MainSwitchPreference mEnablePref;
    private ListPreference mProfilePref;
    private SwitchPreferenceCompat mVolumeLevelerPref;
    private SwitchPreferenceCompat mDialogueEnhancerPref;
    private SwitchPreferenceCompat mBassEnhancerPref;
    private SwitchPreferenceCompat mIeqPref;
    private SwitchPreferenceCompat mVirtualizerPref;
    private Preference mResetPref;

    private final BroadcastReceiver mStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncUi();
        }
    };

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.dolby_settings, rootKey);
        mController = DolbyController.getInstance(requireContext());

        mEnablePref = findPreference(DolbyController.PREF_ENABLED);
        mProfilePref = findPreference(DolbyController.PREF_PROFILE);
        mVolumeLevelerPref = findPreference(DolbyController.PREF_VOLUME_LEVELER);
        mDialogueEnhancerPref = findPreference(DolbyController.PREF_DIALOGUE_ENHANCER);
        mBassEnhancerPref = findPreference(DolbyController.PREF_BASS_ENHANCER);
        mIeqPref = findPreference(DolbyController.PREF_IEQ);
        mVirtualizerPref = findPreference(DolbyController.PREF_VIRTUALIZER);
        mResetPref = findPreference("dolby_reset");

        if (!mController.isAvailable()) {
            if (mEnablePref != null) {
                mEnablePref.setEnabled(false);
                mEnablePref.setSummary(R.string.dolby_unavailable);
            }
            return;
        }

        if (mEnablePref != null) mEnablePref.setOnPreferenceChangeListener(this);
        if (mProfilePref != null) mProfilePref.setOnPreferenceChangeListener(this);
        if (mVolumeLevelerPref != null) mVolumeLevelerPref.setOnPreferenceChangeListener(this);
        if (mDialogueEnhancerPref != null) mDialogueEnhancerPref.setOnPreferenceChangeListener(this);
        if (mBassEnhancerPref != null) mBassEnhancerPref.setOnPreferenceChangeListener(this);
        if (mIeqPref != null) mIeqPref.setOnPreferenceChangeListener(this);
        if (mVirtualizerPref != null) mVirtualizerPref.setOnPreferenceChangeListener(this);
        if (mResetPref != null) {
            mResetPref.setOnPreferenceClickListener(pref -> {
                mController.resetCurrentProfile();
                Toast.makeText(requireContext(), R.string.dolby_reset_toast, Toast.LENGTH_SHORT).show();
                return true;
            });
        }

        syncUi();
    }

    @Override
    public void onResume() {
        super.onResume();
        requireContext().registerReceiver(mStateReceiver,
                new IntentFilter(DolbyController.ACTION_STATE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED);
        syncUi();
    }

    @Override
    public void onPause() {
        super.onPause();
        requireContext().unregisterReceiver(mStateReceiver);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        String key = preference.getKey();
        if (DolbyController.PREF_ENABLED.equals(key)) {
            mController.setEnabled((Boolean) newValue);
            return true;
        } else if (DolbyController.PREF_PROFILE.equals(key)) {
            int profileId = Integer.parseInt((String) newValue);
            mController.setProfile(profileId);
            updateProfileSummary((String) newValue);
            return true;
        } else if (DolbyController.PREF_VOLUME_LEVELER.equals(key)
                || DolbyController.PREF_DIALOGUE_ENHANCER.equals(key)
                || DolbyController.PREF_BASS_ENHANCER.equals(key)
                || DolbyController.PREF_IEQ.equals(key)
                || DolbyController.PREF_VIRTUALIZER.equals(key)) {
            mController.setEnhancement(key, (Boolean) newValue);
            return true;
        }
        return false;
    }

    private void syncUi() {
        if (mEnablePref != null) {
            mEnablePref.setChecked(mController.isEnabled());
        }
        if (mProfilePref != null) {
            String value = String.valueOf(mController.getProfile());
            mProfilePref.setValue(value);
            updateProfileSummary(value);
        }
        if (mVolumeLevelerPref != null) {
            mVolumeLevelerPref.setChecked(mVolumeLevelerPref.getSharedPreferences()
                    .getBoolean(DolbyController.PREF_VOLUME_LEVELER, false));
        }
        if (mDialogueEnhancerPref != null) {
            mDialogueEnhancerPref.setChecked(mDialogueEnhancerPref.getSharedPreferences()
                    .getBoolean(DolbyController.PREF_DIALOGUE_ENHANCER, true));
        }
        if (mBassEnhancerPref != null) {
            mBassEnhancerPref.setChecked(mBassEnhancerPref.getSharedPreferences()
                    .getBoolean(DolbyController.PREF_BASS_ENHANCER, false));
        }
        if (mIeqPref != null) {
            mIeqPref.setChecked(mIeqPref.getSharedPreferences()
                    .getBoolean(DolbyController.PREF_IEQ, false));
        }
        if (mVirtualizerPref != null) {
            mVirtualizerPref.setChecked(mVirtualizerPref.getSharedPreferences()
                    .getBoolean(DolbyController.PREF_VIRTUALIZER, true));
        }
    }

    private void updateProfileSummary(String value) {
        if (mProfilePref == null) return;
        int idx = mProfilePref.findIndexOfValue(value);
        CharSequence[] entries = mProfilePref.getEntries();
        if (idx >= 0 && entries != null && idx < entries.length) {
            mProfilePref.setSummary(entries[idx]);
        }
    }
}
