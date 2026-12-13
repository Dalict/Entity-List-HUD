package com.dalict.elist.hud;

public enum Anchor {
    LEFT_TOP(true, 0),
    LEFT_MIDDLE(true, 1),
    LEFT_BOTTOM(true, 2),
    RIGHT_TOP(false, 0),
    RIGHT_MIDDLE(false, 1),
    RIGHT_BOTTOM(false, 2);

    public final boolean left;
    /** 0 top, 1 middle, 2 bottom. */
    public final int row;

    Anchor(boolean left, int row) {
        this.left = left;
        this.row = row;
    }

    public static Anchor parse(String name) {
        try {
            return valueOf(name);
        } catch (Exception e) {
            return LEFT_MIDDLE;
        }
    }
}
