package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.hud.Anchor;
import com.dalict.elist.util.PlayerSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Settings page built on the vanilla options screen: scrollable options list, standard buttons
 * and sliders, and the usual Done button. No custom drawn rows.
 */
public class MainConfigScreen extends OptionsSubScreen {
    private static final String[] SORTS = {"AUTO", "LONGEST_TOP", "LONGEST_BOTTOM"};
    private long ignoreClicksUntil;

    public MainConfigScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("entitylist.screen.settings"));
    }

    @Override
    public void added() {
        super.added();

        // Returning from a child screen (picker/colors) can deliver the second half of a
        // double-click to this footer. Swallow that first press; the reset action is guarded too.
        ignoreClicksUntil = System.currentTimeMillis() + 300;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (System.currentTimeMillis() < ignoreClicksUntil) return true;

        return super.mouseClicked(click, doubled);
    }

    @Override
    protected void addOptions() {
        EntityListConfig cfg = EntityListConfig.get();

        list.addHeader(Component.translatable("entitylist.header.master"));
        list.addSmall(masterButton(cfg), hudButton(cfg));

        list.addHeader(Component.translatable("entitylist.header.sections"));
        list.addSmall(
            toggle("entitylist.setting.players", () -> cfg.showPlayers, v -> cfg.showPlayers = v),
            toggle("entitylist.setting.drops", () -> cfg.showDrops, v -> cfg.showDrops = v));
        list.addSmall(
            toggle("entitylist.setting.entities", () -> cfg.showEntities, v -> cfg.showEntities = v),
            toggle("entitylist.setting.showInChat", () -> cfg.showInChat, v -> cfg.showInChat = v));
        list.addSmall(
            toggle("entitylist.setting.showInInventory", () -> cfg.showInInventory, v -> cfg.showInInventory = v),
            Button.builder(Component.translatable("entitylist.setting.pickEntities"),
                b -> this.minecraft.gui.setScreen(new EntityPickerScreen(this)))
                .tooltip(tip("entitylist.setting.pickEntities.tooltip")).build());
        list.addSmall(
            Button.builder(Component.translatable("entitylist.setting.pickDrops"),
                b -> this.minecraft.gui.setScreen(new DropPickerScreen(this)))
                .tooltip(tip("entitylist.setting.pickDrops.tooltip")).build(),
            Button.builder(Component.translatable("entitylist.setting.colors"),
                b -> this.minecraft.gui.setScreen(new ColorConfigScreen(this)))
                .tooltip(tip("entitylist.setting.colors.tooltip")).build());

        list.addHeader(Component.translatable("entitylist.header.layout"));
        list.addSmall(anchorButton(cfg), sortButton(cfg));
        list.addSmall(
            intOption("entitylist.setting.maxPlayers", 0, 100, cfg.maxPlayerLines, v -> cfg.maxPlayerLines = v),
            intOption("entitylist.setting.maxOthers", 0, 200, cfg.maxOtherLines, v -> cfg.maxOtherLines = v));
        list.addSmall(scaleOption(cfg), debugOption(cfg));
        list.addSmall(playerSpecButton(cfg), countButton(cfg));
        list.addSmall(playerZoneButton(cfg), limitHideButton(cfg));

        list.addHeader(Component.translatable("entitylist.header.offsets"));
        list.addSmall(new StringWidget(Component.literal("X"), this.font),
            new StringWidget(Component.literal("Y"), this.font));
        list.addSmall(offsetBox(cfg, true), offsetBox(cfg, false));

        list.addHeader(Component.translatable("entitylist.header.animation"));
        list.addSmall(
            toggle("entitylist.setting.animate", () -> cfg.animate, v -> cfg.animate = v),
            toggle("entitylist.setting.shadow", () -> cfg.shadow, v -> cfg.shadow = v));
        list.addSmall(
            intOption("entitylist.setting.duration", 50, 3000, cfg.animationDurationMs, v -> cfg.animationDurationMs = v),
            intOption("entitylist.setting.slide", 0, 128, cfg.slidePixels, v -> cfg.slidePixels = v));

        list.addHeader(Component.translatable("entitylist.header.fullList"));
        list.addSmall(
            toggle("entitylist.setting.keepFreeze", () -> cfg.keepFreeze, v -> cfg.keepFreeze = v),
            toggle("entitylist.setting.showDisabled", () -> cfg.showDisabled, v -> cfg.showDisabled = v));

        list.addHeader(Component.translatable("entitylist.header.advanced"));
        list.addSmall(
            toggle("entitylist.setting.tickCache", () -> cfg.tickCache, v -> cfg.tickCache = v),
            toggle("entitylist.setting.hiddenHint", () -> cfg.showHiddenHint, v -> cfg.showHiddenHint = v));
    }

    @Override
    protected void addFooter() {
        int gap = 8;
        int available = Math.max(1, this.width - 20);
        int buttonWidth = Math.max(1, Math.min(150, (available - gap) / 2));
        LinearLayout row = LinearLayout.horizontal().spacing(gap);
        row.addChild(Button.builder(Component.translatable("entitylist.setting.resetAll"), b -> this.confirmReset())
            .width(buttonWidth).tooltip(tip("entitylist.setting.resetAll.tooltip")).build());
        row.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(buttonWidth).build());
        this.layout.addToFooter(row);
    }

    private static Tooltip tip(String key) {
        return Tooltip.create(Component.translatable(key));
    }

    private void confirmReset() {
        ConfirmScreen confirm = new ConfirmScreen(result -> {
            if (result) {
                this.resetAll();
            } else {
                this.minecraft.gui.setScreen(new MainConfigScreen(this.lastScreen));
            }
        }, Component.translatable("entitylist.reset.confirm.title"),
            Component.translatable("selectServer.deleteWarning",
                Component.translatable("entitylist.reset.confirm.target")));

        this.minecraft.gui.setScreen(confirm);

        // Ignore an accidental double-click / double-Esc for a few ticks. setDelay needs the
        // buttons created by the screen's init(), so it must run after setScreen().
        confirm.setDelay(10);
    }

    private Button masterButton(EntityListConfig cfg) {
        Button button = Button.builder(masterText(cfg.master), b -> {
            cfg.master = "ON".equals(cfg.master) ? "OFF" : "ON";
            b.setMessage(masterText(cfg.master));
        }).tooltip(tip("entitylist.setting.master.tooltip")).build();

        return button;
    }

    private static Component masterText(String master) {
        String key = "OFF".equals(master) ? "off" : "on";

        return Component.translatable("entitylist.setting.master").append(colon())
            .append(Component.translatable("entitylist.master." + key));
    }

    private Button hudButton(EntityListConfig cfg) {
        Button button = Button.builder(hudText(cfg.hudEnabled), b -> {
            cfg.hudEnabled = !cfg.hudEnabled;
            b.setMessage(hudText(cfg.hudEnabled));
        }).tooltip(tip("entitylist.setting.hud.tooltip")).build();

        return button;
    }

    private static Component hudText(boolean value) {
        return Component.translatable("entitylist.setting.hud").append(colon())
            .append(Component.translatable(value ? "entitylist.setting.on" : "entitylist.setting.off"));
    }

    private Button toggle(String key, BooleanSupplier get, Consumer<Boolean> set) {
        Button button = Button.builder(toggleText(key, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(toggleText(key, get.getAsBoolean()));
        }).tooltip(tip(key + ".tooltip")).build();

        return button;
    }

    private static Component toggleText(String key, boolean value) {
        return Component.translatable(key).append(colon())
            .append(Component.translatable(value ? "entitylist.setting.on" : "entitylist.setting.off"));
    }

    private Button anchorButton(EntityListConfig cfg) {
        Button button = Button.builder(anchorText(cfg.anchor), b -> {
            Anchor current = Anchor.parse(cfg.anchor);
            Anchor[] values = Anchor.values();
            cfg.anchor = values[(current.ordinal() + 1) % values.length].name();
            b.setMessage(anchorText(cfg.anchor));
        }).tooltip(tip("entitylist.setting.anchor.tooltip")).build();

        return button;
    }

    private static Component anchorText(String anchor) {
        return Component.translatable("entitylist.setting.anchor").append(colon())
            .append(Component.translatable("entitylist.anchor." + Anchor.parse(anchor).name().toLowerCase(Locale.ROOT)));
    }

    private EditBox offsetBox(EntityListConfig cfg, boolean horizontal) {
        ValidatedEditBox box = new ValidatedEditBox(this.font, 150, 20, Component.empty(), MainConfigScreen::validOffset);
        box.setMaxLength(6);
        box.setTooltip(tip(horizontal
            ? "entitylist.setting.offsetX.tooltip"
            : "entitylist.setting.offsetY.tooltip"));
        box.setValue(Integer.toString(horizontal ? cfg.offsetX : cfg.offsetY));
        box.setResponder(text -> {
            if (text == null || text.isEmpty() || text.equals("+") || text.equals("-")) {
                if (horizontal) cfg.offsetX = 0;
                else cfg.offsetY = 0;
                return;
            }

            int fallback = horizontal ? cfg.offsetX : cfg.offsetY;
            int value = clamp(parse(text, fallback), -4096, 4096);

            if (horizontal) cfg.offsetX = value;
            else cfg.offsetY = value;
        });

        return box;
    }

    private OptionInstance<Integer> scaleOption(EntityListConfig cfg) {
        OptionInstance.CaptionBasedToString<Integer> caption =
            (text, value) -> text.copy().append(colon()).append(Component.literal(value + "%"));

        return new OptionInstance<>("entitylist.setting.scale",
            OptionInstance.cachedConstantTooltip(Component.translatable("entitylist.setting.scale.tooltip")), caption,
            new OptionInstance.IntRange(50, 200), clamp((int) Math.round(cfg.scale * 100), 50, 200),
            v -> cfg.scale = v / 100.0);
    }

    private OptionInstance<Boolean> debugOption(EntityListConfig cfg) {
        // CycleButton adds the caption itself, so this must only provide the on/off value.
        return OptionInstance.createBoolean("entitylist.setting.hideOnDebug",
            OptionInstance.cachedConstantTooltip(Component.translatable("entitylist.setting.hideOnDebug.tooltip")),
            cfg.hideOnDebug, v -> cfg.hideOnDebug = v);
    }


    private Button playerZoneButton(EntityListConfig cfg) {
        Button button = Button.builder(playerZoneText(cfg.playerZone), b -> {
            String current = cfg.playerZone;
            cfg.playerZone = "AUTO".equals(current) ? "TOP" : "TOP".equals(current) ? "BOTTOM" : "AUTO";
            b.setMessage(playerZoneText(cfg.playerZone));
        }).tooltip(tip("entitylist.setting.playerZone.tooltip")).build();

        return button;
    }

    private static Component playerZoneText(String zone) {
        String key = "entitylist.playerZone." + ("TOP".equals(zone) ? "top" : "BOTTOM".equals(zone) ? "bottom" : "auto");
        return Component.translatable("entitylist.setting.playerZone").append(colon())
            .append(Component.translatable(key));
    }

    private Button limitHideButton(EntityListConfig cfg) {
        Button button = Button.builder(limitHideText(cfg.limitHide), b -> {
            cfg.limitHide = "UP".equals(cfg.limitHide) ? "DOWN" : "UP";
            b.setMessage(limitHideText(cfg.limitHide));
        }).tooltip(tip("entitylist.setting.limitHide.tooltip")).build();

        return button;
    }

    private static Component limitHideText(String hide) {
        return Component.translatable("entitylist.setting.limitHide").append(colon())
            .append(Component.translatable("UP".equals(hide) ? "entitylist.limitHide.up" : "entitylist.limitHide.down"));
    }

    private Button sortButton(EntityListConfig cfg) {
        Button button = Button.builder(sortText(cfg.sort), b -> {
            int index = 0;
            for (int i = 0; i < SORTS.length; i++) {
                if (SORTS[i].equals(cfg.sort)) index = i;
            }

            cfg.sort = SORTS[(index + 1) % SORTS.length];
            b.setMessage(sortText(cfg.sort));
        }).tooltip(tip("entitylist.setting.sort.tooltip")).build();

        return button;
    }

    private static Component sortText(String sort) {
        return Component.translatable("entitylist.setting.sort").append(colon())
            .append(Component.translatable("entitylist.setting.sort." + sortKey(sort)));
    }

    private Button countButton(EntityListConfig cfg) {
        Button button = Button.builder(countText(cfg.countStyle), b -> {
            cfg.countStyle = cfg.countStyle != null && cfg.countStyle.startsWith("[") ? "x3" : "[x3]";
            b.setMessage(countText(cfg.countStyle));
        }).tooltip(tip("entitylist.setting.countStyle.tooltip")).build();

        return button;
    }

    private Button playerSpecButton(EntityListConfig cfg) {
        Button button = Button.builder(playerSpecText(cfg.playerSpec), b -> {
            cfg.playerSpec = PlayerSpec.parse(cfg.playerSpec).next().name();
            b.setMessage(playerSpecText(cfg.playerSpec));
        }).tooltip(tip("entitylist.setting.playerSpec.tooltip")).build();

        return button;
    }

    private static Component playerSpecText(String spec) {
        return Component.translatable("entitylist.setting.playerSpec").append(colon())
            .append(Component.translatable(PlayerSpec.parse(spec).translationKey()));
    }

    private static Component countText(String style) {
        return Component.translatable("entitylist.setting.countStyle").append(colon())
            .append(Component.literal(style == null ? "x3" : style));
    }

    private OptionInstance<Integer> intOption(String key, int min, int max, int initial, IntConsumer setter) {
        OptionInstance.CaptionBasedToString<Integer> caption =
            (text, value) -> text.copy().append(colon()).append(Component.literal(Integer.toString(value)));

        return new OptionInstance<>(key,
            OptionInstance.cachedConstantTooltip(Component.translatable(key + ".tooltip")), caption,
            new OptionInstance.IntRange(min, max), clamp(initial, min, max), setter::accept);
    }

    private void resetAll() {
        EntityListConfig cfg = EntityListConfig.get();

        cfg.schemaVersion = 2;
        FullListScreen.resetFreezeState();
        cfg.anchor = "LEFT_MIDDLE";
        cfg.offsetX = 0;
        cfg.offsetY = 0;
        cfg.scale = 1.0;
        cfg.sort = "AUTO";
        cfg.playerZone = "AUTO";
        cfg.limitHide = "DOWN";
        cfg.maxPlayerLines = 10;
        cfg.maxOtherLines = 20;
        cfg.showPlayers = true;
        cfg.showDrops = true;
        cfg.showEntities = true;
        cfg.master = "ON";
        cfg.hudEnabled = true;
        cfg.showInChat = true;
        cfg.showInInventory = false;
        cfg.tickCache = true;
        cfg.showHiddenHint = true;
        cfg.keepFreeze = false;
        cfg.showDisabled = false;
        cfg.playerSpec = "BOTH";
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
        cfg.distanceDynamicColor = true;
        cfg.hiddenHintColor = "AAAAAA";
        cfg.animate = true;
        cfg.animationDurationMs = 500;
        cfg.slidePixels = 16;
        cfg.shadow = true;
        cfg.countStyle = "x3";
        cfg.hideOnDebug = true;
        cfg.allEntities = true;
        cfg.allDrops = true;
        cfg.selectedEntities.clear();
        cfg.selectedDrops.clear();

        EntityListConfig.save();
        this.minecraft.gui.setScreen(new MainConfigScreen(this.lastScreen));
    }

    @Override
    public void removed() {
        EntityListConfig.save();
        super.removed();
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

    private static boolean validOffset(String text) {
        if (text == null) return false;
        if (text.isEmpty() || text.equals("+") || text.equals("-")) return true;
        if (!text.matches("[+-]?\\d{1,5}")) return false;

        try {
            int value = Integer.parseInt(text);
            return value >= -4096 && value <= 4096;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String sortKey(String sort) {
        if (sort == null) return "auto";

        return switch (sort) {
            case "LONGEST_TOP" -> "top";
            case "LONGEST_BOTTOM" -> "bottom";
            default -> "auto";
        };
    }

    private static int parse(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
