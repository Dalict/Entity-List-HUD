package com.dalict.elist.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Settings list matching the layout used by Ok Zoomer: a 310px wide column, full-width
 * controls or two 150px controls, and left-aligned section headers with their own row height.
 */
final class SettingsList extends ContainerObjectSelectionList<SettingsList.Entry> {
    private static final int ROW_WIDTH = 310;
    private static final int BUTTON_WIDTH = 150;
    private static final int BUTTON_OFFSET = 160;

    private final Screen screen;

    SettingsList(Minecraft minecraft, int width, int height, int y, Screen screen) {
        super(minecraft, width, height, y, 25);
        this.screen = screen;
        this.centerListVertically = false;
    }

    @Override
    public int getRowWidth() {
        return ROW_WIDTH;
    }

    void addCategory(Component title) {
        int baseline = 9;
        int padding = this.children().isEmpty() ? 0 : baseline * 2;
        this.addEntry(new CategoryEntry(title, this.screen, padding), padding + baseline + 4);
    }

    void addFull(AbstractWidget widget) {
        widget.setWidth(ROW_WIDTH);
        this.addEntry(new ButtonEntry(widget, null, this.screen), widget.getHeight() + 4);
    }

    void addPair(AbstractWidget left, AbstractWidget right) {
        left.setWidth(BUTTON_WIDTH);
        right.setWidth(BUTTON_WIDTH);
        this.addEntry(new ButtonEntry(left, right, this.screen),
            Math.max(left.getHeight(), right.getHeight()) + 4);
    }

    static abstract class Entry extends ContainerObjectSelectionList.Entry<Entry> {
        final Screen screen;

        Entry(Screen screen) {
            this.screen = screen;
        }
    }

    static final class CategoryEntry extends Entry {
        private final int paddingTop;
        private final StringWidget widget;

        CategoryEntry(Component title, Screen screen, int paddingTop) {
            super(screen);
            this.widget = new StringWidget(title, screen.getFont());
            this.paddingTop = paddingTop;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean isHovering, float partialTick) {
            this.widget.setPosition(this.screen.width / 2 - ROW_WIDTH / 2, this.getContentY() + this.paddingTop);
            this.widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.widget);
        }
    }

    static final class ButtonEntry extends Entry {
        private final AbstractWidget left;
        private final AbstractWidget right;
        private final List<AbstractWidget> widgets;

        ButtonEntry(AbstractWidget left, AbstractWidget right, Screen screen) {
            super(screen);
            this.left = left;
            this.right = right;
            this.widgets = right == null ? List.of(left) : List.of(left, right);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean isHovering, float partialTick) {
            int x = this.screen.width / 2 - ROW_WIDTH / 2;
            int y = this.getContentY();
            this.left.setPosition(x, y);
            this.left.extractRenderState(graphics, mouseX, mouseY, partialTick);
            if (this.right != null) {
                this.right.setPosition(x + BUTTON_OFFSET, y);
                this.right.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.widgets;
        }
    }
}
