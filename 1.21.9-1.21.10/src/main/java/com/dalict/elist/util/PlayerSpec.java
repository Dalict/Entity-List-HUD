package com.dalict.elist.util;

import java.util.Locale;

/**
 * What a player line shows after the name. Distance is shown as e.g. {@code 26.0m}, without brackets.
 */
public enum PlayerSpec {
    BOTH(true, true),
    DISTANCE(false, true),
    HEALTH(true, false),
    NONE(false, false);

    private final boolean health;
    private final boolean distance;

    PlayerSpec(boolean health, boolean distance) {
        this.health = health;
        this.distance = distance;
    }

    public boolean showHealth() {
        return health;
    }

    public boolean showDistance() {
        return distance;
    }

    public PlayerSpec next() {
        PlayerSpec[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public String translationKey() {
        return "entitylist.playerSpec." + name().toLowerCase(Locale.ROOT);
    }

    public static PlayerSpec parse(String value) {
        if (value != null) {
            for (PlayerSpec spec : values()) {
                if (spec.name().equals(value)) return spec;
            }
        }

        return BOTH;
    }
}
