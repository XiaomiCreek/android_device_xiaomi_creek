/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.dolby;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class DolbyTileService extends TileService {

    private DolbyController mController;

    private final BroadcastReceiver mStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateTile();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        mController = DolbyController.getInstance(this);
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        registerReceiver(mStateReceiver,
                new IntentFilter(DolbyController.ACTION_STATE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED);
        updateTile();
    }

    @Override
    public void onStopListening() {
        super.onStopListening();
        unregisterReceiver(mStateReceiver);
    }

    @Override
    public void onClick() {
        super.onClick();
        if (!mController.isAvailable()) {
            updateTile();
            return;
        }
        mController.setEnabled(!mController.isEnabled());
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_dolby));
        if (!mController.isAvailable()) {
            tile.setState(Tile.STATE_UNAVAILABLE);
            tile.setSubtitle(getString(R.string.dolby_off));
        } else if (mController.isEnabled()) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(getProfileLabel(mController.getProfile()));
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setSubtitle(getString(R.string.dolby_off));
        }
        tile.updateTile();
    }

    private String getProfileLabel(int profileId) {
        switch (profileId) {
            case 1:
                return getString(R.string.dolby_profile_movie);
            case 2:
                return getString(R.string.dolby_profile_music);
            case 8:
                return getString(R.string.dolby_profile_voice);
            case 3:
                return getString(R.string.dolby_profile_custom);
            default:
                return getString(R.string.dolby_profile_dynamic);
        }
    }
}
