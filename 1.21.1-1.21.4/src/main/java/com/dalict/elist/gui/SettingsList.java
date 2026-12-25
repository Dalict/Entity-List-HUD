package com.dalict.elist.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Full-width responsive settings list in the style of ShulkerBoxTooltip / Create World:
 * a left-aligned setting label and right-aligned control whose spacing grows with the window.
 */
final class SettingsList extends ContainerObjectSelectionList<SettingsList.Entry> {
    private static final int ROW_HEIGHT = 24;
    private static final int CONTROL_WIDTH = 150;
    private static final int CONTROL_GAP = 4;
    private static final int PREVIEW_SIZE = 20;

    private final Screen screen;

    SettingsList(Minecraft minecraft, int width, int height, int y, Screen screen) {
        super(minecraft, width, height, y, ROW_HEIGHT);
        this.screen = screen;
        this.centerListVertically = false;
    }

    @Override
    public int getRowWidth() {
        return Math.max(120, this.width - 80);
    }

    void addRow(Component label, AbstractWidget control) {
        control.setWidth(CONTROL_WIDTH);
        this.addEntry(new RowEntry(this.screen, label, List.of(control), null));
    }

    void addColorRow(Component label, AbstractWidget input, Supplier<String> previewColor) {
        input.setWidth(CONTROL_WIDTH - PREVIEW_SIZE - CONTROL_GAP);
        this.addEntry(new RowEntry(this.screen, label, List.of(input), previewColor));
    }

    static abstract class Entry extends ContainerObjectSelectionList.Entry<Entry> {
        final Screen screen;

        Entry(Screen screen) {
            this.screen = screen;
        }
    }

    static final class RowEntry extends Entry {
        private final Component label;
        private final List<AbstractWidget> controls;
        private final Supplier<String> previewColor;

        RowEntry(Screen screen, Component label, List<AbstractWidget> controls, Supplier<String> previewColor) {
            super(screen);
            this.label = label;
            this.controls = controls;
            this.previewColor = previewColor;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean isHovering, float partialTick) {
            Font font = Minecraft.getInstance().font;
            int contentX = left + 2;
            int contentY = top + 2;
            int contentRight = left + width - 2;

            int controlsWidth = 0;
            for (AbstractWidget control : this.controls) controlsWidth += control.getWidth();
            controlsWidth += CONTROL_GAP * Math.max(0, this.controls.size() - 1);
            if (this.previewColor != null) controlsWidth += PREVIEW_SIZE + CONTROL_GAP;
            int controlsX = contentRight - controlsWidth;

            if (this.previewColor != null) {
                int color = parseColor(this.previewColor.get());
                graphics.fill(controlsX, contentY, controlsX + PREVIEW_SIZE, contentY + PREVIEW_SIZE, 0xFF000000);
                graphics.fill(controlsX + 1, contentY + 1,
                    controlsX + PREVIEW_SIZE - 1, contentY + PREVIEW_SIZE - 1, color);
            }

            int widgetX = controlsX + (this.previewColor != null ? PREVIEW_SIZE + CONTROL_GAP : 0);
            for (AbstractWidget control : this.controls) {
                control.setPosition(widgetX, contentY);
                control.render(graphics, mouseX, mouseY, partialTick);
                widgetX += control.getWidth() + CONTROL_GAP;
            }

            int labelX = contentX + 2;
            int labelY = top + (height - font.lineHeight) / 2;
            int maxLabelWidth = Math.max(0, controlsX - 8 - labelX);
            graphics.drawString(font, fitText(font, this.label.getString(), maxLabelWidth),
                labelX, labelY, 0xFFFFFFFF, true);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.controls;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.controls;
        }
    }

    private static int parseColor(String value) {
        if (value == null) return 0xFFAAAAAA;
        try {
            int rgb = Integer.parseInt(value.replace("#", "").trim(), 16) & 0xFFFFFF;
            return 0xFF000000 | rgb;
        } catch (NumberFormatException e) {
            return 0xFFAAAAAA;
        }
    }

    private static String fitText(Font font, String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (font.width(text) <= maxWidth) return text;

        int ellipsis = font.width("...");
        if (maxWidth <= ellipsis) return font.plainSubstrByWidth(text, maxWidth);

        return font.plainSubstrByWidth(text, maxWidth - ellipsis) + "...";
    }
}
