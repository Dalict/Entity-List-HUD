package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * All colour fields, using the same Ok Zoomer-style list layout as the main settings page.
 */
public class ColorConfigScreen extends Screen {
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private final Screen parent;
    private SettingsList list;

    public ColorConfigScreen(Screen parent) {
        super(Component.translatable("entitylist.screen.colors"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        SettingsList settings = new SettingsList(this.minecraft, this.width, this.height - 64, 32, this);
        this.list = settings;
        this.addOptions();

        this.addRenderableWidget(settings);
        this.layout.addTitleHeader(this.title, this.font);
        this.layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(200).build());
        this.layout.visitWidgets(widget -> this.addRenderableWidget(widget));
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        if (this.list != null) this.list.updateSize(this.width, this.layout);
    }

    private void addHeader(String key) {
        this.list.addCategory(Component.translatable(key));
    }

    private void addOptions() {
        EntityListConfig cfg = EntityListConfig.get();

        addHeader("entitylist.setting.color.player");
        this.list.addFull(colorBox(() -> cfg.playerColor, value -> cfg.playerColor = value, "FFFFFF"));

        addHeader("entitylist.setting.color.friendly");
        this.list.addFull(colorBox(() -> cfg.friendlyColor, value -> cfg.friendlyColor = value, "55FF55"));

        addHeader("entitylist.setting.color.hostile");
        this.list.addFull(colorBox(() -> cfg.hostileColor, value -> cfg.hostileColor = value, "FF5555"));

        addHeader("entitylist.setting.color.other");
        this.list.addFull(colorBox(() -> cfg.otherColor, value -> cfg.otherColor = value, "AA55FF"));

        addHeader("entitylist.setting.color.drops");
        this.list.addFull(colorBox(() -> cfg.dropsColor, value -> cfg.dropsColor = value, "FFFF55"));

        addHeader("entitylist.setting.color.count");
        this.list.addFull(colorBox(() -> cfg.countColor, value -> cfg.countColor = value, "FFFFFF"));

        addHeader("entitylist.setting.color.healthHigh");
        this.list.addFull(colorBox(() -> cfg.healthHighColor, value -> cfg.healthHighColor = value, "55FF55"));

        addHeader("entitylist.setting.color.healthMedium");
        this.list.addFull(colorBox(() -> cfg.healthMediumColor, value -> cfg.healthMediumColor = value, "FFAA00"));

        addHeader("entitylist.setting.color.healthLow");
        this.list.addFull(colorBox(() -> cfg.healthLowColor, value -> cfg.healthLowColor = value, "FF5555"));

        EditBox distanceBox = colorBox(() -> cfg.distanceColor, value -> cfg.distanceColor = value, "AAAAAA");
        Button distanceMode = distanceModeButton(cfg, () -> distanceBox.setEditable(!cfg.distanceDynamicColor));
        distanceBox.setEditable(!cfg.distanceDynamicColor);

        addHeader("entitylist.setting.distanceMode");
        this.list.addFull(distanceMode);

        addHeader("entitylist.setting.color.distance");
        this.list.addFull(distanceBox);

        addHeader("entitylist.setting.color.hiddenHint");
        this.list.addFull(colorBox(() -> cfg.hiddenHintColor, value -> cfg.hiddenHintColor = value, "AAAAAA"));

        this.list.addFull(Button.builder(Component.translatable("entitylist.setting.resetColors"), b -> {
            cfg.playerColor = "FFFFFF";
            cfg.friendlyColor = "55FF55";
            cfg.hostileColor = "FF5555";
            cfg.otherColor = "AA55FF";
            cfg.dropsColor = "FFFF55";
            cfg.countColor = "FFFFFF";
            cfg.healthHighColor = "55FF55";
            cfg.healthMediumColor = "FFAA00";
            cfg.healthLowColor = "FF5555";
            cfg.distanceColor = "AAAAAA";
            cfg.hiddenHintColor = "AAAAAA";
            cfg.distanceDynamicColor = true;

            this.minecraft.gui.setScreen(new ColorConfigScreen(this.parent));
        }).tooltip(Tooltip.create(Component.translatable("entitylist.setting.resetColors.tooltip"))).build());
    }

    private Button distanceModeButton(EntityListConfig cfg, Runnable onToggle) {
        return Button.builder(distanceModeText(cfg), b -> {
            cfg.distanceDynamicColor = !cfg.distanceDynamicColor;
            onToggle.run();
            b.setMessage(distanceModeText(cfg));
        }).tooltip(Tooltip.create(Component.translatable("entitylist.setting.distanceMode.tooltip"))).build();
    }

    private static Component distanceModeText(EntityListConfig cfg) {
        return Component.translatable(cfg.distanceDynamicColor
            ? "entitylist.distanceMode.dynamic"
            : "entitylist.distanceMode.flat");
    }

    private EditBox colorBox(Supplier<String> get, Consumer<String> set, String defaultHex) {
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
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public void removed() {
        EntityListConfig.save();
        super.removed();
    }
}
