package com.limelight.preferences;

import android.os.Build;

/** Settings whose default depends on the device. */
public final class DeviceDefaults {
    public static final String ULTRA_LOW_LATENCY = "checkbox_ultra_low_latency";

    private DeviceDefaults() {
    }

    /** The default of the switch [key] on this device; null: the one in preferences.xml. */
    public static Boolean toggle(String key) {
        if (!ULTRA_LOW_LATENCY.equals(key)) return null;
        return ultraLowLatency(Build.VERSION.SDK_INT, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Build.SOC_MANUFACTURER : "");
    }

    /**
     * On for Snapdragon chips from Android 13 on: with Qualcomm's own options (operating rate, output fence) the AYN Odin 2 decodes a 1080p
     * frame at 120 fps in 2.0 instead of 4.2 ms, and it is shown that much sooner (docs/STREAM_QUALITY.md). Older Android versions drop the
     * decoder's fence and could show an unfinished picture; other makers' options are not measured.
     */
    static boolean ultraLowLatency(int sdk, String socMaker) {
        return sdk >= 33 && ("QTI".equalsIgnoreCase(socMaker) || "Qualcomm".equalsIgnoreCase(socMaker));
    }
}
