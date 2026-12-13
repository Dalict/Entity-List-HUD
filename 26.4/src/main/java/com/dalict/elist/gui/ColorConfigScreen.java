package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * All colour fields, on the same vanilla options layout as the main page.
 */
public class ColorConfigScreen extends OptionsSubScreen {
    public ColorConfigScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("entitylist.screen.colors"));
    }

    @Override
    protected void addOptions() {
        EntityListConfig cfg = EntityListConfig.get();

        list.addHeader(Component.translatable("entitylist.setting.color.player"));
        list.addBig(colorBox(() -> cfg.playerColor, value -> cfg.playerColor = value, "FFFFFF"));

        list.addHeader(Component.translatable("entitylist.setting.color.friendly"));
        list.addBig(colorBox(() -> cfg.friendlyColor, value -> cfg.friendlyColor = value, "55FF55"));

        list.addHeader(Component.translatable("entitylist.setting.color.hostile"));
        list.addBig(colorBox(() -> cfg.hostileColor, value -> cfg.hostileColor = value, "FF5555"));

        list.addHeader(Component.translatable("entitylist.setting.color.other"));
        list.addBig(colorBox(() -> cfg.otherColor, value -> cfg.otherColor = value, "AA55FF"));

        list.addHeader(Component.translatable("entitylist.setting.color.drops"));
        list.addBig(colorBox(() -> cfg.dropsColor, value -> cfg.dropsColor = value, "FFFF55"));

        list.addHeader(Component.translatable("entitylist.setting.color.count"));
        list.addBig(colorBox(() -> cfg.countColor, value -> cfg.countColor = value, "FFFFFF"));

        list.addHeader(Component.translatable("entitylist.setting.color.bracket"));
        list.addBig(colorBox(() -> cfg.bracketColor, value -> cfg.bracketColor = value, "FFFFFF"));

        list.addHeader(Component.translatable("entitylist.setting.color.healthHigh"));
        list.addBig(colorBox(() -> cfg.healthHighColor, value -> cfg.healthHighColor = value, "55FF55"));

        list.addHeader(Component.translatable("entitylist.setting.color.healthMedium"));
        list.addBig(colorBox(() -> cfg.healthMediumColor, value -> cfg.healthMediumColor = value, "FFAA00"));

        list.addHeader(Component.translatable("entitylist.setting.color.healthLow"));
        list.addBig(colorBox(() -> cfg.healthLowColor, value -> cfg.healthLowColor = value, "FF5555"));

        EditBox distanceBox = colorBox(() -> cfg.distanceColor, value -> cfg.distanceColor = value, "AAAAAA");
        Button distanceMode = distanceModeButton(cfg, () -> distanceBox.setEditable(!cfg.distanceDynamicColor));
        distanceBox.setEditable(!cfg.distanceDynamicColor);

        list.addHeader(Component.translatable("entitylist.setting.distanceMode"));
        list.addBig(distanceMode);

        list.addHeader(Component.translatable("entitylist.setting.color.distance"));
        list.addBig(distanceBox);

        list.addHeader(Component.translatable("entitylist.setting.color.hiddenHint"));
        list.addBig(colorBox(() -> cfg.hiddenHintColor, value -> cfg.hiddenHintColor = value, "AAAAAA"));

        list.addBig(Button.builder(Component.translatable("entitylist.setting.resetColors"), b -> {
            cfg.playerColor = "FFFFFF";
            cfg.friendlyColor = "55FF55";
            cfg.hostileColor = "FF5555";
            cfg.otherColor = "AA55FF";
            cfg.dropsColor = "FFFF55";
            cfg.countColor = "FFFFFF";
            cfg.bracketColor = "FFFFFF";
            cfg.healthHighColor = "55FF55";
            cfg.healthMediumColor = "FFAA00";
            cfg.healthLowColor = "FF5555";
            cfg.distanceColor = "AAAAAA";
            cfg.hiddenHintColor = "AAAAAA";
            cfg.distanceDynamicColor = true;

            this.minecraft.gui.setScreen(new ColorConfigScreen(this.lastScreen));
        }).tooltip(Tooltip.create(Component.translatable("entitylist.setting.resetColors.tooltip"))).build());
    }

    private Button distanceModeButton(EntityListConfig cfg, Runnable onToggle) {
        Button button = Button.builder(distanceModeText(cfg), b -> {
            cfg.distanceDynamicColor = !cfg.distanceDynamicColor;
            onToggle.run();
            b.setMessage(distanceModeText(cfg));
        }).tooltip(Tooltip.create(Component.translatable("entitylist.setting.distanceMode.tooltip"))).build();

        return button;
    }

    private static Component distanceModeText(EntityListConfig cfg) {
        return Component.translatable(cfg.distanceDynamicColor
            ? "entitylist.distanceMode.dynamic"
            : "entitylist.distanceMode.flat");
    }

    private EditBox colorBox(java.util.function.Supplier<String> get, java.util.function.Consumer<String> set, String defaultHex) {
        ValidatedEditBox box = new ValidatedEditBox(this.font, 310, 20, Component.empty(),
            text -> text.isEmpty() || text.matches("#?[0-9a-fA-F]{0,8}"));
        box.setMaxLength(9);
        box.setTooltip(Tooltip.create(Component.translatable("entitylist.tooltip.color")));

        String value = get.get();
        box.setValue(value == null ? defaultHex : value);

        box.setResponder(text -> {
            String raw = text == null ? "" : text.trim();
            String hex = raw.startsWith("#") ? raw.substring(1) : raw;

            if (hex.isEmpty()) {
                set.accept(defaultHex);
                box.setTextColor(raw.isEmpty() ? 0xFFE0E0E0 : 0xFFFF5555);
                return;
            }

            if (hex.matches("[0-9a-fA-F]{6}")) {
                set.accept(hex.toUpperCase(Locale.ROOT));
                box.setTextColor(0xFFE0E0E0);
            } else {
                // Incomplete values are visible while editing but are not written to the config.
                box.setTextColor(0xFFFF5555);
            }
        });

        return box;
    }

    @Override
    public void removed() {
        EntityListConfig.save();
        super.removed();
    }
}
