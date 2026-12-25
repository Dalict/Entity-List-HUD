package com.dalict.elist.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Locale;

/**
 * Distance text and Meteor Nametags style gradient.
 *
 * Near 0 blocks is red, 30 blocks is yellow, 60 blocks and beyond is green.
 * The displayed value is rounded to one decimal and is never bracketed.
 */
public final class DistanceFormat {
    private DistanceFormat() {
    }

    /** Eye-to-camera distance, so freecam /灵魂出窍 sees the same values as the camera. */
    public static double cameraDistance(Minecraft mc, AbstractClientPlayer player) {
        return player.getEyePosition().distanceTo(mc.gameRenderer.getMainCamera().getPosition());
    }

    /** Same eye-to-camera distance for any tracked entity, used by hover tooltips. */
    public static double entityDistance(Minecraft mc, Entity entity) {
        return entity.getEyePosition().distanceTo(mc.gameRenderer.getMainCamera().getPosition());
    }

    public static String text(double distance) {
        double rounded = Math.round(distance * 10.0) / 10.0;

        return String.format(Locale.ROOT, "%.1f", rounded) + "m";
    }

    public static int color(double distance) {
        double percent = distance / 60.0;

        if (percent < 0 || percent > 1) {
            return 0xFF00FF00;
        }

        int r;
        int g;

        if (percent < 0.5) {
            r = 255;
            g = (int) (255 * percent / 0.5);
        } else {
            g = 255;
            r = 255 - (int) (255 * (percent - 0.5) / 0.5);
        }

        return 0xFF000000 | (r << 16) | (g << 8);
    }
}
