package com.morsestudio.model;

public record UserSettings(boolean soundEnabled, boolean lightEnabled, int speed) {
    public UserSettings {
        if (speed < 1 || speed > 3) throw new IllegalArgumentException("Speed must be 1, 2, or 3");
    }

    public static UserSettings defaults() {
        return new UserSettings(true, true, 2);
    }
}
