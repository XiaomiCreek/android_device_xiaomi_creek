/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.dolby;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.audiofx.AudioEffect;
import android.util.Log;

import androidx.preference.PreferenceManager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.UUID;

/**
 * Manages the stock Qualcomm/Dolby DAX3 AudioEffect (libhwdap.so) on global session 0
 * and persists state to vendor.dolby.hardware.dms@2.0-service via EFFECT_PARAM_CPDP_VALUES.
 */
public final class DolbyController {
    private static final String TAG = "DolbyController";

    public static final String ACTION_STATE_CHANGED = "com.xiaomi.dolby.STATE_CHANGED";

    public static final String PREF_ENABLED = "dolby_enabled";
    public static final String PREF_PROFILE = "dolby_profile";
    public static final String PREF_VOLUME_LEVELER = "dolby_volume_leveler";
    public static final String PREF_DIALOGUE_ENHANCER = "dolby_dialogue_enhancer";
    public static final String PREF_BASS_ENHANCER = "dolby_bass_enhancer";
    public static final String PREF_IEQ = "dolby_ieq";
    public static final String PREF_VIRTUALIZER = "dolby_virtualizer";

    public static final int PROFILE_DYNAMIC = 0;

    // Effect descriptor from vendor/lib64/soundfx/libhwdap.so
    private static final UUID EFFECT_TYPE_DAP =
            UUID.fromString("46d279d9-9be7-453d-9d7c-ef937f675587");
    private static final UUID EFFECT_UUID_DAP =
            UUID.fromString("9d4921da-8225-4f29-aefa-39537a04bcaa");

    // EFFECT_PARAM_CPDP_VALUES forwards directly to IDms::setDapParam
    private static final int EFFECT_PARAM_CPDP_VALUES = 5;

    // DolbyManagerService::EventHandler::parseAndSendParam command IDs
    private static final int CPDP_CMD_DS_ON = 0;
    private static final int CPDP_CMD_SET_PARAM = 1;
    private static final int CPDP_CMD_SET_PROFILE = 10;
    private static final int CPDP_CMD_RESET_PROFILE = 12;

    // FourCC parameter IDs from libhwdap.so / dax-default.xml
    public static final int PARAM_VOLUME_LEVELER = 0x656c7664;    // "dvle"
    public static final int PARAM_DIALOGUE_ENHANCER = 0x6e6f6564; // "deon"
    public static final int PARAM_BASS_ENHANCER = 0x6e6f6562;     // "beon"
    public static final int PARAM_IEQ_ENABLE = 0x6e6f6569;        // "ieon"
    public static final int PARAM_HP_VIRTUALIZER = 0x6e6f7068;    // "hpon"
    public static final int PARAM_SPK_VIRTUALIZER = 0x6e6f6276;   // "vbon"

    private static DolbyController sInstance;

    private final Context mContext;
    private final SharedPreferences mPrefs;
    private AudioEffect mEffect;

    private DolbyController(Context context) {
        mContext = context.getApplicationContext();
        mPrefs = PreferenceManager.getDefaultSharedPreferences(mContext);
    }

    public static synchronized DolbyController getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new DolbyController(context);
        }
        return sInstance;
    }

    private synchronized boolean ensureEffect() {
        if (mEffect != null) {
            return true;
        }
        try {
            mEffect = new AudioEffect(EFFECT_TYPE_DAP, EFFECT_UUID_DAP, 0, 0);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to create Dolby AudioEffect", t);
            mEffect = null;
            return false;
        }
    }

    public synchronized boolean isAvailable() {
        return ensureEffect();
    }

    public boolean isEnabled() {
        return mPrefs.getBoolean(PREF_ENABLED, true);
    }

    public int getProfile() {
        try {
            return Integer.parseInt(mPrefs.getString(PREF_PROFILE, String.valueOf(PROFILE_DYNAMIC)));
        } catch (NumberFormatException e) {
            return PROFILE_DYNAMIC;
        }
    }

    public synchronized void restoreSavedState() {
        if (!ensureEffect()) {
            return;
        }
        boolean enabled = isEnabled();
        int profile = getProfile();
        applyEnabled(enabled);
        if (enabled) {
            applyProfile(profile);
            applyEnhancements(profile);
        }
    }

    public synchronized void setEnabled(boolean enabled) {
        mPrefs.edit().putBoolean(PREF_ENABLED, enabled).apply();
        if (ensureEffect()) {
            applyEnabled(enabled);
            if (enabled) {
                int profile = getProfile();
                applyProfile(profile);
                applyEnhancements(profile);
            }
        }
        notifyStateChanged();
    }

    public synchronized void setProfile(int profileId) {
        mPrefs.edit().putString(PREF_PROFILE, String.valueOf(profileId)).apply();
        if (ensureEffect() && isEnabled()) {
            applyProfile(profileId);
            applyEnhancements(profileId);
        }
        notifyStateChanged();
    }

    public synchronized void setEnhancement(String prefKey, boolean enabled) {
        mPrefs.edit().putBoolean(prefKey, enabled).apply();
        if (ensureEffect() && isEnabled()) {
            applySingleEnhancement(getProfile(), prefKey, enabled);
        }
    }

    public synchronized void resetCurrentProfile() {
        int profile = getProfile();
        mPrefs.edit()
                .putBoolean(PREF_VOLUME_LEVELER, false)
                .putBoolean(PREF_DIALOGUE_ENHANCER, true)
                .putBoolean(PREF_BASS_ENHANCER, false)
                .putBoolean(PREF_IEQ, false)
                .putBoolean(PREF_VIRTUALIZER, true)
                .apply();
        if (ensureEffect()) {
            sendDapCommand(CPDP_CMD_RESET_PROFILE, profile);
            if (isEnabled()) {
                applyProfile(profile);
            }
        }
        notifyStateChanged();
    }

    private void applyEnabled(boolean enabled) {
        try {
            mEffect.setEnabled(enabled);
            sendDapCommand(CPDP_CMD_DS_ON, enabled ? 1 : 0);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to toggle Dolby state", t);
        }
    }

    private void applyProfile(int profileId) {
        sendDapCommand(CPDP_CMD_SET_PROFILE, profileId);
    }

    private void applyEnhancements(int profileId) {
        applySingleEnhancement(profileId, PREF_VOLUME_LEVELER,
                mPrefs.getBoolean(PREF_VOLUME_LEVELER, false));
        applySingleEnhancement(profileId, PREF_DIALOGUE_ENHANCER,
                mPrefs.getBoolean(PREF_DIALOGUE_ENHANCER, true));
        applySingleEnhancement(profileId, PREF_BASS_ENHANCER,
                mPrefs.getBoolean(PREF_BASS_ENHANCER, false));
        applySingleEnhancement(profileId, PREF_IEQ,
                mPrefs.getBoolean(PREF_IEQ, false));
        applySingleEnhancement(profileId, PREF_VIRTUALIZER,
                mPrefs.getBoolean(PREF_VIRTUALIZER, true));
    }

    private void applySingleEnhancement(int profileId, String prefKey, boolean enabled) {
        int val = enabled ? 1 : 0;
        switch (prefKey) {
            case PREF_VOLUME_LEVELER:
                sendDapParam(profileId, PARAM_VOLUME_LEVELER, val);
                break;
            case PREF_DIALOGUE_ENHANCER:
                sendDapParam(profileId, PARAM_DIALOGUE_ENHANCER, val);
                break;
            case PREF_BASS_ENHANCER:
                sendDapParam(profileId, PARAM_BASS_ENHANCER, val);
                break;
            case PREF_IEQ:
                sendDapParam(profileId, PARAM_IEQ_ENABLE, val);
                break;
            case PREF_VIRTUALIZER:
                sendDapParam(profileId, PARAM_HP_VIRTUALIZER, enabled ? 2 : 0);
                sendDapParam(profileId, PARAM_SPK_VIRTUALIZER, val);
                break;
            default:
                break;
        }
    }

    private void sendDapCommand(int cmd, int arg) {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(cmd);
        buf.putInt(0);
        buf.putInt(arg);
        setCpdpParam(buf.array());
    }

    private void sendDapParam(int profileId, int paramId, int value) {
        ByteBuffer buf = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(CPDP_CMD_SET_PARAM);
        buf.putInt(0);
        buf.putInt(profileId);
        buf.putInt(paramId);
        buf.putInt(value);
        setCpdpParam(buf.array());
    }

    private void setCpdpParam(byte[] payload) {
        if (mEffect == null) {
            return;
        }
        try {
            int ret = mEffect.setParameter(EFFECT_PARAM_CPDP_VALUES, payload);
            if (ret != AudioEffect.SUCCESS) {
                Log.w(TAG, "setParameter returned " + ret);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setParameter failed", t);
        }
    }

    private void notifyStateChanged() {
        Intent intent = new Intent(ACTION_STATE_CHANGED);
        intent.setPackage(mContext.getPackageName());
        mContext.sendBroadcast(intent);
    }
}
