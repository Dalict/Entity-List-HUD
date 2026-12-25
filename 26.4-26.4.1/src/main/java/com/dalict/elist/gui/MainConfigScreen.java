package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.util.PlayerSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Tabbed settings screen styled after ShulkerBoxTooltip / Create World: setting-type tabs on
 * top, full-width rows with left-aligned labels and right-aligned controls, footer buttons.
 */
public class MainConfigScreen extends Screen {
    private static final String[] SORTS = {"AUTO", "LONGEST_TOP", "LONGEST_BOTTOM"};

    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 24, 33);
    private final Screen parent;
    private final List<Tab> tabs = new ArrayList<>();
    private TabManager tabManager;
    private TabNavigationBar tabNavigationBar;
    private int selectedTabIndex;
    private long ignoreClicksUntil;

    public MainConfigScreen(Screen parent) {
        this(parent, 0);
    }

    private MainConfigScreen(Screen parent, int tabIndex) {
        super(Component.translatable("entitylist.screen.settings"));
        this.parent = parent;
        this.selectedTabIndex = tabIndex;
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
    protected void init() {
        if (this.tabManager != null && !this.tabs.isEmpty()) {
            Tab current = this.tabManager.getCurrentTab();
            for (int i = 0; i < this.tabs.size(); i++) {
                if (this.tabs.get(i) == current) {
                    this.selectedTabIndex = i;
                    break;
                }
            }
        }

        this.tabs.clear();
        this.layout.removeChildren();
        this.tabManager = new TabManager(this::addRenderableWidget, this::removeWidget);

        EntityListConfig cfg = EntityListConfig.get();
        SettingsTab general = new SettingsTab(Component.translatable("entitylist.tab.general"),
            settingsList(list -> this.addGeneralRows(list, cfg)));
        SettingsTab layout = new SettingsTab(Component.translatable("entitylist.tab.layout"),
            settingsList(list -> this.addLayoutRows(list, cfg)));
        SettingsTab animation = new SettingsTab(Component.translatable("entitylist.tab.animation"),
            settingsList(list -> this.addAnimationRows(list, cfg)));
        SettingsTab advanced = new SettingsTab(Component.translatable("entitylist.tab.advanced"),
            settingsList(list -> this.addAdvancedRows(list, cfg)));
        SettingsTab colors = new SettingsTab(Component.translatable("entitylist.tab.colors"),
            settingsList(list -> this.addColorRows(list, cfg)));

        Tab[] builtTabs = {general, layout, animation, advanced, colors};
        for (Tab tab : builtTabs) this.tabs.add(tab);

        this.selectedTabIndex = Math.max(0, Math.min(this.selectedTabIndex, this.tabs.size() - 1));
        MenuTabBar.Builder builder = MenuTabBar.builder(this.tabManager, this.width);
        for (Tab tab : builtTabs) {
            builder.addTab(((SettingsTab) tab).title, tab);
        }
        this.tabNavigationBar = builder.build();
        this.addRenderableWidget(this.tabNavigationBar);

        int gap = 8;
        int available = Math.max(1, this.width - 20);
        int buttonWidth = Math.max(1, Math.min(150, (available - gap) / 2));
        LinearLayout footer = LinearLayout.horizontal().spacing(gap);
        footer.addChild(Button.builder(Component.translatable("entitylist.setting.resetAll"), b -> this.confirmReset())
            .width(buttonWidth).tooltip(tip("entitylist.setting.resetAll.tooltip")).build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
            .width(buttonWidth).build());
        this.layout.addToFooter(footer);

        this.layout.visitWidgets(widget -> this.addRenderableWidget(widget));
        this.tabNavigationBar.selectTab(this.selectedTabIndex, false);
        this.repositionElements();
    }

    private SettingsList settingsList(Consumer<SettingsList> builder) {
        SettingsList list = new SettingsList(this.minecraft, this.width, this.height, 24, this);
        builder.accept(list);
        return list;
    }

    @Override
    protected void repositionElements() {
        if (this.tabNavigationBar == null) return;

        this.tabNavigationBar.arrangeElements(this.width);
        int tabBarBottom = this.tabNavigationBar.getRectangle().bottom();
        ScreenRectangle area = new ScreenRectangle(0, tabBarBottom, this.width,
            Math.max(0, this.height - tabBarBottom - this.layout.getFooterHeight()));
        this.tabManager.setTabArea(area);
        this.layout.setHeaderHeight(tabBarBottom);
        this.layout.arrangeElements();
    }

    private void addGeneralRows(SettingsList list, EntityListConfig cfg) {
        list.addRow(Component.translatable("entitylist.setting.master"),
            onOffButton(() -> "ON".equals(cfg.master), value -> cfg.master = value ? "ON" : "OFF",
                "entitylist.setting.master.tooltip"));
        list.addRow(Component.translatable("entitylist.setting.hud"),
            onOffButton(() -> cfg.hudEnabled, value -> cfg.hudEnabled = value, "entitylist.setting.hud.tooltip"));

        toggleRow(list, "entitylist.setting.players", () -> cfg.showPlayers, value -> cfg.showPlayers = value);
        toggleRow(list, "entitylist.setting.drops", () -> cfg.showDrops, value -> cfg.showDrops = value);
        toggleRow(list, "entitylist.setting.entities", () -> cfg.showEntities, value -> cfg.showEntities = value);
        toggleRow(list, "entitylist.setting.customEntityNames", () -> cfg.useCustomEntityNames,
            value -> cfg.useCustomEntityNames = value);

        list.addRow(Component.translatable("entitylist.setting.entityFilter"),
            Button.builder(Component.translatable("entitylist.setting.pickEntities"),
                    b -> this.minecraft.gui.setScreen(new EntityPickerScreen(this)))
                .tooltip(tip("entitylist.setting.pickEntities.tooltip")).build());
        list.addRow(Component.translatable("entitylist.setting.dropFilter"),
            Button.builder(Component.translatable("entitylist.setting.pickDrops"),
                    b -> this.minecraft.gui.setScreen(new DropPickerScreen(this)))
                .tooltip(tip("entitylist.setting.pickDrops.tooltip")).build());
    }

    private void addLayoutRows(SettingsList list, EntityListConfig cfg) {
        list.addRow(Component.translatable("entitylist.setting.positionSize"),
            Button.builder(Component.translatable("entitylist.setting.open"),
                    b -> this.minecraft.gui.setScreen(new PositionDragScreen(this)))
                .tooltip(tip("entitylist.setting.positionSize.tooltip")).build());

        list.addRow(Component.translatable("entitylist.setting.sort"),
            cycleButton(() -> Component.translatable("entitylist.setting.sort." + sortKey(cfg.sort)),
                () -> cfg.sort = nextSort(cfg.sort), "entitylist.setting.sort.tooltip"));

        list.addRow(Component.translatable("entitylist.setting.maxPlayers"),
            this.slider("entitylist.setting.maxPlayers", 0, 100, cfg.maxPlayerLines, v -> cfg.maxPlayerLines = v));
        list.addRow(Component.translatable("entitylist.setting.maxOthers"),
            this.slider("entitylist.setting.maxOthers", 0, 200, cfg.maxOtherLines, v -> cfg.maxOtherLines = v));

        list.addRow(Component.translatable("entitylist.setting.playerSpec"),
            cycleButton(() -> Component.translatable(PlayerSpec.parse(cfg.playerSpec).translationKey()),
                () -> cfg.playerSpec = PlayerSpec.parse(cfg.playerSpec).next().name(),
                "entitylist.setting.playerSpec.tooltip"));
        list.addRow(Component.translatable("entitylist.setting.playerZone"),
            cycleButton(() -> Component.translatable(playerZoneKey(cfg.playerZone)),
                () -> cfg.playerZone = nextPlayerZone(cfg.playerZone), "entitylist.setting.playerZone.tooltip"));
        list.addRow(Component.translatable("entitylist.setting.limitHide"),
            cycleButton(() -> Component.translatable("UP".equals(cfg.limitHide)
                    ? "entitylist.limitHide.up" : "entitylist.limitHide.down"),
                () -> cfg.limitHide = "UP".equals(cfg.limitHide) ? "DOWN" : "UP",
                "entitylist.setting.limitHide.tooltip"));

        toggleRow(list, "entitylist.setting.hideOnDebug", () -> cfg.hideOnDebug, value -> cfg.hideOnDebug = value);
    }

    private void addAnimationRows(SettingsList list, EntityListConfig cfg) {
        toggleRow(list, "entitylist.setting.animate", () -> cfg.animate, value -> cfg.animate = value);
        toggleRow(list, "entitylist.setting.shadow", () -> cfg.shadow, value -> cfg.shadow = value);

        list.addRow(Component.translatable("entitylist.setting.duration"),
            this.slider("entitylist.setting.duration", 50, 3000, cfg.animationDurationMs,
                v -> cfg.animationDurationMs = v));
        list.addRow(Component.translatable("entitylist.setting.slide"),
            this.slider("entitylist.setting.slide", 0, 128, cfg.slidePixels, v -> cfg.slidePixels = v));
    }

    private void addAdvancedRows(SettingsList list, EntityListConfig cfg) {
        toggleRow(list, "entitylist.setting.keepFreeze", () -> cfg.keepFreeze, value -> cfg.keepFreeze = value);
        toggleRow(list, "entitylist.setting.showDisabled", () -> cfg.showDisabled, value -> cfg.showDisabled = value);
        toggleRow(list, "entitylist.setting.tickCache", () -> cfg.tickCache, value -> cfg.tickCache = value);
        toggleRow(list, "entitylist.setting.hiddenHint", () -> cfg.showHiddenHint, value -> cfg.showHiddenHint = value);
    }

    private void addColorRows(SettingsList list, EntityListConfig cfg) {
        addColorRow(list, "entitylist.setting.color.player", () -> cfg.playerColor, value -> cfg.playerColor = value, "FFFFFF");
        addColorRow(list, "entitylist.setting.color.friendly", () -> cfg.friendlyColor, value -> cfg.friendlyColor = value, "55FF55");
        addColorRow(list, "entitylist.setting.color.hostile", () -> cfg.hostileColor, value -> cfg.hostileColor = value, "FF5555");
        addColorRow(list, "entitylist.setting.color.other", () -> cfg.otherColor, value -> cfg.otherColor = value, "AA55FF");
        addColorRow(list, "entitylist.setting.color.drops", () -> cfg.dropsColor, value -> cfg.dropsColor = value, "FFFF55");
        addColorRow(list, "entitylist.setting.color.count", () -> cfg.countColor, value -> cfg.countColor = value, "FFFFFF");
        addColorRow(list, "entitylist.setting.color.healthHigh", () -> cfg.healthHighColor, value -> cfg.healthHighColor = value, "55FF55");
        addColorRow(list, "entitylist.setting.color.healthMedium", () -> cfg.healthMediumColor, value -> cfg.healthMediumColor = value, "FFAA00");
        addColorRow(list, "entitylist.setting.color.healthLow", () -> cfg.healthLowColor, value -> cfg.healthLowColor = value, "FF5555");

        ValidatedEditBox distanceBox = colorBox(() -> cfg.distanceColor, value -> cfg.distanceColor = value, "AAAAAA");
        list.addColorRow(Component.translatable("entitylist.setting.color.distance"), distanceBox, () -> cfg.distanceColor);
        distanceBox.setEditable(!cfg.distanceDynamicColor);
        list.addRow(Component.translatable("entitylist.setting.distanceMode"),
            cycleButton(() -> Component.translatable(cfg.distanceDynamicColor
                    ? "entitylist.distanceMode.dynamic" : "entitylist.distanceMode.flat"),
                () -> {
                    cfg.distanceDynamicColor = !cfg.distanceDynamicColor;
                    distanceBox.setEditable(!cfg.distanceDynamicColor);
                },
                "entitylist.setting.distanceMode.tooltip"));

        addColorRow(list, "entitylist.setting.color.hiddenHint", () -> cfg.hiddenHintColor, value -> cfg.hiddenHintColor = value, "AAAAAA");

        list.addRow(Component.translatable("entitylist.setting.resetColors"),
            Button.builder(Component.translatable("entitylist.setting.reset"), b -> {
                resetColors(cfg);
                this.minecraft.gui.setScreen(new MainConfigScreen(this.parent, 4));
            }).tooltip(tip("entitylist.setting.resetColors.tooltip")).build());
    }

    private void toggleRow(SettingsList list, String key, BooleanSupplier get, Consumer<Boolean> set) {
        list.addRow(Component.translatable(key),
            onOffButton(get, set, key + ".tooltip"));
    }

    private Button onOffButton(BooleanSupplier get, Consumer<Boolean> set, String tooltipKey) {
        return Button.builder(onOff(get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(onOff(get.getAsBoolean()));
        }).tooltip(tip(tooltipKey)).build();
    }

    private static Component onOff(boolean value) {
        return Component.translatable(value ? "entitylist.setting.on" : "entitylist.setting.off");
    }

    private Button cycleButton(Supplier<Component> text, Runnable change, String tooltipKey) {
        return Button.builder(text.get(), b -> {
            change.run();
            b.setMessage(text.get());
        }).tooltip(tip(tooltipKey)).build();
    }

    private AbstractWidget slider(String key, int min, int max, int initial, IntConsumer setter) {
        OptionInstance.CaptionBasedToString<Integer> caption =
            (text, value) -> Component.literal(Integer.toString(value));

        OptionInstance<Integer> option = new OptionInstance<>(key,
            OptionInstance.cachedConstantTooltip(Component.translatable(key + ".tooltip")), caption,
            new OptionInstance.IntRange(min, max), clamp(initial, min, max), setter::accept);

        return option.createButton(this.minecraft.options, 0, 0, 150);
    }

    private void addColorRow(SettingsList list, String labelKey, Supplier<String> get,
                             Consumer<String> set, String defaultHex) {
        list.addColorRow(Component.translatable(labelKey), colorBox(get, set, defaultHex), get);
    }

    private ValidatedEditBox colorBox(Supplier<String> get, Consumer<String> set, String defaultHex) {
        ValidatedEditBox box = new ValidatedEditBox(this.font, 128, 20, Component.empty(),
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

    private static void resetColors(EntityListConfig cfg) {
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
    }

    private static Tooltip tip(String key) {
        return Tooltip.create(Component.translatable(key));
    }

    private void confirmReset() {
        ConfirmScreen confirm = new ConfirmScreen(result -> {
            if (result) {
                this.resetAll();
            } else {
                this.minecraft.gui.setScreen(new MainConfigScreen(this.parent));
            }
        }, Component.translatable("entitylist.reset.confirm.title"),
            Component.translatable("selectServer.deleteWarning",
                Component.translatable("entitylist.reset.confirm.target")));

        this.minecraft.gui.setScreen(confirm);

        // Ignore an accidental double-click / double-Esc for a few ticks. setDelay needs the
        // buttons created by the screen's init(), so it must run after setScreen().
        confirm.setDelay(10);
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
        cfg.useCustomEntityNames = false;
        cfg.master = "ON";
        cfg.hudEnabled = true;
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
        cfg.hideOnDebug = true;
        cfg.allEntities = true;
        cfg.allDrops = true;
        cfg.selectedEntities.clear();
        cfg.selectedDrops.clear();

        EntityListConfig.save();
        this.minecraft.gui.setScreen(new MainConfigScreen(this.parent));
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

    private static String nextSort(String sort) {
        int index = 0;
        for (int i = 0; i < SORTS.length; i++) {
            if (SORTS[i].equals(sort)) index = i;
        }

        return SORTS[(index + 1) % SORTS.length];
    }

    private static String sortKey(String sort) {
        if (sort == null) return "auto";

        return switch (sort) {
            case "LONGEST_TOP" -> "top";
            case "LONGEST_BOTTOM" -> "bottom";
            default -> "auto";
        };
    }

    private static String playerZoneKey(String zone) {
        if ("TOP".equals(zone)) return "entitylist.playerZone.top";
        if ("BOTTOM".equals(zone)) return "entitylist.playerZone.bottom";
        return "entitylist.playerZone.auto";
    }

    private static String nextPlayerZone(String zone) {
        if ("AUTO".equals(zone)) return "TOP";
        if ("TOP".equals(zone)) return "BOTTOM";
        return "AUTO";
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private final class SettingsTab extends GridLayoutTab {
        private final Component title;
        private final SettingsList list;

        SettingsTab(Component title, SettingsList list) {
            super();
            this.title = title;
            this.list = list;
        }

        @Override
        public void visitChildren(Consumer<AbstractWidget> consumer) {
            consumer.accept(this.list);
        }

        @Override
        public void doLayout(ScreenRectangle area) {
            this.list.updateSizeAndPosition(area.width(), area.height(), area.left(), area.top());
        }
    }
}
