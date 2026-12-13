package com.dalict.elist.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A thin vertical scrollbar with a proportional thumb. It is drawn by hand and driven by the
 * screen's mouse handlers, so it stays independent of the widget stack.
 */
final class Scrollbar {
    private static final int MIN_THUMB = 12;
    private static final int HIT_PADDING = 2;

    private int x;
    private int y;
    private int width = 6;
    private int height;
    private int scroll;
    private int maxScroll;
    private double grab;

    void geometry(int x, int y, int height) {
        this.x = x;
        this.y = y;
        this.height = Math.max(1, height);
    }

    void state(int scroll, int maxScroll) {
        this.scroll = Math.max(0, scroll);
        this.maxScroll = Math.max(0, maxScroll);
    }

    boolean contains(double mouseX, double mouseY) {
        return maxScroll > 0
            && mouseX >= x - HIT_PADDING && mouseX < x + width + HIT_PADDING
            && mouseY >= y && mouseY < y + height;
    }

    private int thumbHeight() {
        int total = height + maxScroll;
        if (total <= 0) return height;

        int thumb = Math.max(MIN_THUMB, (int) Math.round(height * (height / (double) total)));

        return Math.max(1, Math.min(height, thumb));
    }

    private int thumbTop() {
        int travel = height - thumbHeight();
        if (travel <= 0) return y;

        return y + (int) Math.round(travel * (scroll / (double) Math.max(1, maxScroll)));
    }

    /** Starts a drag; clicking the track jumps the thumb to the mouse first. */
    void beginDrag(double mouseY) {
        int thumb = thumbHeight();
        int top = thumbTop();

        grab = (mouseY >= top && mouseY < top + thumb) ? mouseY - top : thumb / 2.0;
    }

    int scrollForMouse(double mouseY) {
        int travel = height - thumbHeight();
        if (travel <= 0) return 0;

        double relative = (mouseY - grab - y) / travel;
        int value = (int) Math.round(relative * maxScroll);

        return Math.max(0, Math.min(maxScroll, value));
    }

    void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (maxScroll <= 0) return;

        g.fill(x, y, x + width, y + height, 0x40000000);

        int top = thumbTop();
        int color = contains(mouseX, mouseY) ? 0xFFDDDDDD : 0xFF999999;
        g.fill(x, top, x + width, top + thumbHeight(), color);
    }
}
