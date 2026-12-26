package com.limelight.preferences;

/** Settings whose default depends on the device: none on the desktop (app/, DeviceDefaults). */
public final class DeviceDefaults {
    public static final String ULTRA_LOW_LATENCY = "checkbox_ultra_low_latency";

    private DeviceDefaults() {
    }

    public static Boolean toggle(String key) {
        return null;
    }
}
