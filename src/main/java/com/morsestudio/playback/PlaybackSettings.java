package com.morsestudio.playback;

public record PlaybackSettings(boolean soundEnabled, boolean lightEnabled, int dotDurationMillis) {
    public PlaybackSettings {
        if (dotDurationMillis < 40 || dotDurationMillis > 1000) {
            throw new IllegalArgumentException("Dot duration must be between 40 and 1000 ms");
        }
    }
}
