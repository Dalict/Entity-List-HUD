package com.dalict.elist.util;

import net.minecraft.client.player.AbstractClientPlayer;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Player health text and colour. Formatting truncates to one decimal (19.99 -> 19.9), the colour
 * thresholds match Meteor: health / max(1, maxHealth), no absorption.
 */
public final class HealthFormat {
    private HealthFormat() {
    }

    public static String format(double health) {
        float value = (float) health;
        if (!Float.isFinite(value)) return "0.0";

        return new BigDecimal(Float.toString(value)).setScale(1, RoundingMode.DOWN).toPlainString();
    }

    /** Display health: real health plus absorption, the colour still uses real health only. */
    public static String formatFor(AbstractClientPlayer player) {
        return format(player.getHealth() + player.getAbsorptionAmount());
    }

    public static double ratio(AbstractClientPlayer player) {
        return (double) player.getHealth() / Math.max(1.0F, player.getMaxHealth());
    }

    public static int color(double ratio, int high, int medium, int low) {
        return ratio > 0.66 ? high : ratio > 0.33 ? medium : low;
    }

    public static int colorFor(AbstractClientPlayer player, int high, int medium, int low) {
        return color(ratio(player), high, medium, low);
    }
}
