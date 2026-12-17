/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.dolby;

import android.app.Application;

public class DolbyApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DolbyController.getInstance(this).restoreSavedState();
    }
}
