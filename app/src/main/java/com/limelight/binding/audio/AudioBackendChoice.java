package com.limelight.binding.audio;

import java.util.function.BooleanSupplier;

final class AudioBackendChoice {
    private AudioBackendChoice() {}

    static boolean useAAudio(boolean enabled, int channels, boolean effects, int sdk, BooleanSupplier open) {
        return enabled && channels == 2 && !effects && sdk >= 26 && open.getAsBoolean();
    }
}
