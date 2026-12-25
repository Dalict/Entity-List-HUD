package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.hud.Anchor;
import com.dalict.elist.hud.EntityListHud;
import com.dalict.elist.util.DistanceFormat;
import com.dalict.elist.util.PlayerSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen drag preview for the HUD position and size. The preview block shows representative
 * rows in the same order and alignment the live HUD uses, snaps vertically to the middle band,
 * and writes the resulting anchor and X/Y offsets back to the config.
 */
public class PositionDragScreen extends Screen {
    private static final double[] SCALE_PRESETS = {0.5, 0.75, 1.0, 1.25, 1.5, 2.0};

    private record Seg(String text, int color) {
    }

    private record SampleLine(String key, String sortName, int sortWidth, List<Seg> segs, int width) {
    }

    private final Screen returnParent;
    private final List<SampleLine> sectionLines = new ArrayList<>();
    private SampleLine playerLine;
    private double blockWidth;
    private double blockHeight;
    private double scale = 1.0;
    private double dragX;
    private double dragY;
    private double grabX;
    private double grabY;
    private boolean dragging;
    private boolean skipBackground;

    public PositionDragScreen(Screen returnParent) {
        super(Component.translatable("entitylist.setting.positionSize"));
        this.returnParent = returnParent;
    }

    @Override
    protected void init() {
        this.dragging = false;
        this.buildSample();
        this.updateBlockSize();

        int gap = 8;
        int available = Math.max(1, this.width - 20);
        int buttonWidth = Math.max(1, Math.min(150, (available - gap) / 2));
        int totalWidth = buttonWidth * 2 + gap;
        int buttonX = (this.width - totalWidth) / 2;
        int buttonY = this.height - 28;

        Button sizeButton = Button.builder(this.sizeText(), button -> this.cycleSize(button))
            .bounds(buttonX, buttonY, buttonWidth, 20)
            .build();
        this.addRenderableWidget(sizeButton);
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
            .bounds(buttonX + buttonWidth + gap, buttonY, buttonWidth, 20)
            .build());

        this.positionFromConfig();
    }

    /**
     * Fixed representative sample (one player plus the four category rows). Section switches,
     * picker filters and line limits intentionally do not affect the preview; it only shows how
     * position, sorting and player-zone placement behave while dragging.
     */
    private void buildSample() {
        EntityListConfig cfg = EntityListConfig.get();
        this.sectionLines.clear();

        int playerColor = cfg.color(cfg.playerColor, 0xFFFFFFFF);
        int healthColor = cfg.color(cfg.healthHighColor, 0xFF55FF55);
        int distanceColor = cfg.distanceDynamicColor
            ? DistanceFormat.color(12.4)
            : cfg.color(cfg.distanceColor, 0xFFAAAAAA);
        PlayerSpec spec = PlayerSpec.parse(cfg.playerSpec);

        List<Seg> playerSegs = new ArrayList<>();
        playerSegs.add(new Seg("Alex", playerColor));
        if (spec.showHealth()) playerSegs.add(new Seg(" 20", healthColor));
        if (spec.showDistance()) playerSegs.add(new Seg(" 12.4m", distanceColor));
        this.playerLine = this.makeLine("p:alex", "Alex", playerSegs);

        this.addCountLine(cfg, "i:drops", "entitylist.group.drops", cfg.color(cfg.dropsColor, 0xFFFFFF55), 12);
        this.addCountLine(cfg, "e:hostile", "entitylist.group.hostile", cfg.color(cfg.hostileColor, 0xFFFF5555), 4);
        this.addCountLine(cfg, "e:friendly", "entitylist.group.friendly", cfg.color(cfg.friendlyColor, 0xFF55FF55), 2);
        this.addCountLine(cfg, "e:other", "entitylist.group.other", cfg.color(cfg.otherColor, 0xFFAA55FF), 1);
    }

    private void addCountLine(EntityListConfig cfg, String key, String groupKey, int nameColor, int count) {
        String name = Component.translatable(groupKey).getString();
        int countColor = cfg.color(cfg.countColor, 0xFFFFFFFF);
        this.sectionLines.add(this.makeLine(key, name, List.of(
            new Seg(name, nameColor),
            new Seg(" x" + count, countColor))));
    }

    private SampleLine makeLine(String key, String sortName, List<Seg> segs) {
        int width = 0;
        for (Seg seg : segs) width += this.font.width(seg.text());
        return new SampleLine(key, sortName, this.font.width(sortName), List.copyOf(segs), width);
    }

    private void updateBlockSize() {
        EntityListConfig cfg = EntityListConfig.get();
        this.scale = cfg.scale <= 0 ? 1.0 : Math.max(0.5, Math.min(2.0, cfg.scale));

        int maxWidth = Math.max(1, this.playerLine == null ? 1 : this.playerLine.width());
        for (SampleLine line : this.sectionLines) maxWidth = Math.max(maxWidth, line.width());
        this.blockWidth = maxWidth * this.scale;
        this.blockHeight = Math.max(1, this.sectionLines.size() + 1) * this.font.lineHeight * this.scale;
    }

    private List<SampleLine> orderedLines() {
        EntityListConfig cfg = EntityListConfig.get();
        Anchor anchor = Anchor.parse(cfg.anchor);
        boolean longestTop = "LONGEST_TOP".equals(cfg.sort)
            || (!"LONGEST_BOTTOM".equals(cfg.sort) && anchor.row != 2);

        Comparator<SampleLine> order = Comparator.comparingInt(SampleLine::sortWidth);
        if (longestTop) order = order.reversed();
        order = order
            .thenComparing(SampleLine::sortName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(SampleLine::key);

        List<SampleLine> section = new ArrayList<>(this.sectionLines);
        section.sort(order);

        boolean playersBottom = "BOTTOM".equals(cfg.playerZone)
            || (!"TOP".equals(cfg.playerZone) && anchor.row == 2);
        List<SampleLine> lines = new ArrayList<>(section.size() + 1);
        if (playersBottom) {
            lines.addAll(section);
            if (this.playerLine != null) lines.add(this.playerLine);
        } else {
            if (this.playerLine != null) lines.add(this.playerLine);
            lines.addAll(section);
        }
        return lines;
    }

    private void positionFromConfig() {
        EntityListConfig cfg = EntityListConfig.get();
        Anchor anchor = Anchor.parse(cfg.anchor);

        double x = anchor.left
            ? EntityListHud.EDGE_PADDING + cfg.offsetX
            : this.width - EntityListHud.EDGE_PADDING - this.blockWidth + cfg.offsetX;
        double baseY = switch (anchor.row) {
            case 0 -> EntityListHud.EDGE_PADDING;
            case 2 -> this.height - EntityListHud.EDGE_PADDING - this.blockHeight;
            default -> (this.height - this.blockHeight) / 2.0;
        };
        double y = baseY + cfg.offsetY;

        this.dragX = this.clampX(x);
        this.dragY = this.clampY(y);
    }

    private double clampX(double x) {
        double min = EntityListHud.EDGE_PADDING;
        double max = this.width - EntityListHud.EDGE_PADDING - this.blockWidth;
        if (max < min) return Math.max(0, Math.min(x, Math.max(0, this.width - this.blockWidth)));
        return Math.max(min, Math.min(x, max));
    }

    private double clampY(double y) {
        double min = EntityListHud.EDGE_PADDING;
        double max = this.height - EntityListHud.EDGE_PADDING - this.blockHeight;
        if (max < min) return Math.max(0, Math.min(y, Math.max(0, this.height - this.blockHeight)));
        return Math.max(min, Math.min(y, max));
    }

    private boolean overPreview(double mouseX, double mouseY) {
        return mouseX >= this.dragX - 3 && mouseX < this.dragX + this.blockWidth + 3
            && mouseY >= this.dragY - 3 && mouseY < this.dragY + this.blockHeight + 3;
    }

    private Component sizeText() {
        return Component.translatable("entitylist.position.size")
            .append(colon())
            .append(Component.literal(formatScale(EntityListConfig.get().scale)));
    }

    private void cycleSize(Button button) {
        EntityListConfig cfg = EntityListConfig.get();
        int nearest = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < SCALE_PRESETS.length; i++) {
            double diff = Math.abs(SCALE_PRESETS[i] - cfg.scale);
            if (diff < best) {
                best = diff;
                nearest = i;
            }
        }

        int direction = Screen.hasShiftDown() ? -1 : 1;
        cfg.scale = SCALE_PRESETS[(nearest + direction + SCALE_PRESETS.length) % SCALE_PRESETS.length];
        EntityListConfig.save();
        this.updateBlockSize();
        this.positionFromConfig();
        button.setMessage(this.sizeText());
    }

    private static String formatScale(double value) {
        if (Math.abs(value * 10 - Math.round(value * 10)) < 0.0001) {
            return String.format(Locale.ROOT, "%.1fx", value);
        }
        String text = String.format(Locale.ROOT, "%.2f", value);
        if (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        return text + "x";
    }

    /** Vanilla colon style: full-width with no spaces in Chinese/Japanese/Wenyan, spaced in French. */
    private static String colon() {
        String code = Minecraft.getInstance().getLanguageManager().getSelected();
        if (code == null) return ": ";
        String lang = code.toLowerCase(Locale.ROOT);
        if (lang.startsWith("zh") || lang.startsWith("ja") || lang.equals("lzh")) return "：";
        if (lang.startsWith("fr")) return " : ";
        return ": ";
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (!this.skipBackground) super.renderBackground(g, mouseX, mouseY, delta);
    }

    private void renderWidgets(GuiGraphics g, int mouseX, int mouseY, float delta) {
        this.skipBackground = true;
        try {
            super.render(g, mouseX, mouseY, delta);
        } finally {
            this.skipBackground = false;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        EntityListConfig cfg = EntityListConfig.get();
        Font font = this.font;

        int guide = 0x30FFFFFF;
        g.fill(0, this.height / 3, this.width, this.height / 3 + 1, guide);
        g.fill(0, this.height * 2 / 3, this.width, this.height * 2 / 3 + 1, guide);
        g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x55FFFFFF);

        int boxX = (int) Math.round(this.dragX);
        int boxY = (int) Math.round(this.dragY);
        int boxW = (int) Math.round(this.blockWidth);
        int boxH = (int) Math.round(this.blockHeight);
        g.fill(
            Math.max(0, boxX - 3), Math.max(0, boxY - 3),
            Math.min(this.width, boxX + boxW + 3), Math.min(this.height, boxY + boxH + 3),
            this.dragging ? 0x66FFFFFF : 0x55000000);

        Anchor anchor = Anchor.parse(cfg.anchor);
        List<SampleLine> lines = this.orderedLines();
        for (int i = 0; i < lines.size(); i++) {
            SampleLine line = lines.get(i);
            double lineX = anchor.left
                ? this.dragX
                : this.dragX + this.blockWidth - line.width() * this.scale;
            this.drawSampleLine(g, line, lineX, this.dragY + i * font.lineHeight * this.scale, cfg.shadow);
        }

        this.renderWidgets(g, mouseX, mouseY, delta);
    }

    private void drawSampleLine(GuiGraphics g, SampleLine line, double x, double y, boolean shadow) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate((float) x, (float) y, 0.0f);
        pose.scale((float) this.scale, (float) this.scale, 1.0f);

        int cursor = 0;
        for (Seg seg : line.segs()) {
            g.drawString(this.font, seg.text(), cursor, 0, seg.color(), shadow);
            cursor += this.font.width(seg.text());
        }

        pose.popPose();
    }

    private void applyDragToConfig() {
        applyDragToConfig(true);
    }

    /**
     * Converts the preview position to anchor and offsets. Mouse drags snap to the middle band;
     * keyboard nudges keep the exact drag position so a 1px step is never swallowed by snapping.
     */
    private void applyDragToConfig(boolean snap) {
        EntityListConfig cfg = EntityListConfig.get();
        double centerX = this.dragX + this.blockWidth / 2.0;
        double centerY = this.dragY + this.blockHeight / 2.0;

        boolean left = centerX <= this.width / 2.0;
        int row;
        if (snap && Math.abs(centerY - this.height / 2.0) <= 10) {
            row = 1;
            this.dragY = (this.height - this.blockHeight) / 2.0;
        } else if (centerY <= this.height / 3.0) {
            row = 0;
        } else if (centerY >= this.height * 2.0 / 3.0) {
            row = 2;
        } else {
            row = 1;
        }

        int offsetX = left
            ? (int) Math.round(this.dragX - EntityListHud.EDGE_PADDING)
            : (int) Math.round((this.dragX + this.blockWidth) - (this.width - EntityListHud.EDGE_PADDING));
        int offsetY = switch (row) {
            case 0 -> (int) Math.round(this.dragY - EntityListHud.EDGE_PADDING);
            case 2 -> (int) Math.round((this.dragY + this.blockHeight) - (this.height - EntityListHud.EDGE_PADDING));
            default -> (int) Math.round((this.dragY + this.blockHeight / 2.0) - this.height / 2.0);
        };

        // Edge alignment is offset 0 at the 2px HUD padding boundary; never push text onto
        // the physical screen edge.
        if (left) offsetX = Math.max(0, offsetX);
        else offsetX = Math.min(0, offsetX);
        if (row == 0) offsetY = Math.max(0, offsetY);
        else if (row == 2) offsetY = Math.min(0, offsetY);

        cfg.offsetX = Math.max(-4096, Math.min(4096, offsetX));
        cfg.offsetY = Math.max(-4096, Math.min(4096, offsetY));
        cfg.anchor = (left ? "LEFT_" : "RIGHT_") + switch (row) {
            case 0 -> "TOP";
            case 2 -> "BOTTOM";
            default -> "MIDDLE";
        };
    }

    /** Arrow keys nudge the preview by 1px, or 10px while Shift is held. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        double step = Screen.hasShiftDown() ? 10.0 : 1.0;
        int left = com.mojang.blaze3d.platform.InputConstants.KEY_LEFT;
        int right = com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT;
        int up = com.mojang.blaze3d.platform.InputConstants.KEY_UP;
        int down = com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;

        if (keyCode == left) {
            this.nudge(-step, 0);
            return true;
        }
        if (keyCode == right) {
            this.nudge(step, 0);
            return true;
        }
        if (keyCode == up) {
            this.nudge(0, -step);
            return true;
        }
        if (keyCode == down) {
            this.nudge(0, step);
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void nudge(double dx, double dy) {
        this.dragX = this.clampX(this.dragX + dx);
        this.dragY = this.clampY(this.dragY + dy);
        this.applyDragToConfig(false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.dragging = false;
        if (super.mouseClicked(mouseX, mouseY, button)) return true;

        if (button == 0 && this.overPreview(mouseX, mouseY)) {
            this.dragging = true;
            this.grabX = mouseX - this.dragX;
            this.grabY = mouseY - this.dragY;
            return true;
        }

        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double offsetX, double offsetY) {
        if (this.dragging && button == 0) {
            this.dragX = this.clampX(mouseX - this.grabX);
            this.dragY = this.clampY(mouseY - this.grabY);
            this.applyDragToConfig();
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.dragging && button == 0) {
            this.dragging = false;
            EntityListConfig.save();
            return true;
        }

        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        EntityListConfig.save();
        if (this.returnParent != null) this.minecraft.setScreen(this.returnParent);
        else super.onClose();
    }

    @Override
    public void removed() {
        EntityListConfig.save();
        super.removed();
    }
}
