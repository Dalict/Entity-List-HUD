package com.dalict.elist.gui;

import com.dalict.elist.EntityListMod;
import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.data.EntityCollector;
import com.dalict.elist.util.DistanceFormat;
import com.dalict.elist.util.HealthFormat;
import com.dalict.elist.util.PlayerSpec;
import com.dalict.elist.util.SearchQuery;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The full list behind the H key: search, category columns, and native scrollable lists over
 * the vanilla menu background.
 */
public class FullListScreen extends Screen {
    private static final String[] CATEGORIES = {"players", "drops", "hostile", "friendly", "other"};
    private static final int LIST_TOP = 34;
    private static final int LIST_BOTTOM_MARGIN = 54;
    private static final int ITEM_HEIGHT = 14;
    private static final int GRID_MARGIN = 12;
    private static final int GRID_GAP = 8;
    private static final int MIN_COLUMN_WIDTH = 110;
    private static final int MAX_COLUMN_WIDTH = 420;
    private static final int HINT_COLOR = 0xFFAAAAAA;
    private static final int FREEZE_COLOR = 0xFF55AAFF;
    private static final int DEPARTED_ALPHA = 0x80;
    private static final DateTimeFormatter FREEZE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private enum FreezeMode {
        NONE(null, null, null),
        SORT("entitylist.freeze.sort", "entitylist.freeze.sort.short", "entitylist.freeze.sort.tooltip"),
        SCREEN("entitylist.freeze.screen", "entitylist.freeze.screen.short", "entitylist.freeze.screen.tooltip"),
        LIST("entitylist.freeze.list", "entitylist.freeze.list.short", "entitylist.freeze.list.tooltip");

        final String labelKey;
        final String shortKey;
        final String tooltipKey;

        FreezeMode(String labelKey, String shortKey, String tooltipKey) {
            this.labelKey = labelKey;
            this.shortKey = shortKey;
            this.tooltipKey = tooltipKey;
        }
    }

    private enum RowKind {
        PLAYER,
        DROP,
        ENTITY
    }

    private record Seg(String text, int color) {
    }

    private record Info(String name, String id, String group, int count,
                        double x, double y, double z, boolean hasPosition, double distance,
                        boolean hasHealth, String healthText) {
    }

    private record Row(String group, boolean header, List<Seg> segs, String id, boolean departed, Info info) {
        Row(String group, boolean header, List<Seg> segs, String id) {
            this(group, header, segs, id, false, null);
        }

        Row(String group, boolean header, List<Seg> segs, String id, boolean departed) {
            this(group, header, segs, id, departed, null);
        }
    }

    private record Build(List<Row> visible, List<Row> all, Map<String, Integer> counts) {
    }

    private record Pane(String group, int x, int y, int width, int height) {
    }

    private static final class FrozenEntry {
        final String group;
        final String id;
        final String name;
        final RowKind kind;
        Row snapshot;
        String playerNameText;
        String playerHealthText;
        double playerHealthRatio;
        double playerDistance = Double.NaN;

        FrozenEntry(Row row) {
            this.group = row.group();
            this.id = row.id();
            this.snapshot = row;
            this.kind = switch (row.group()) {
                case "players" -> RowKind.PLAYER;
                case "drops" -> RowKind.DROP;
                default -> RowKind.ENTITY;
            };

            Seg first = row.segs().isEmpty() ? new Seg("", 0xFFFFFFFF) : row.segs().get(0);
            this.name = first.text();
        }

        String selectionId() {
            if (kind == RowKind.PLAYER) return id;
            int sep = id.indexOf('|');
            return sep >= 0 ? id.substring(0, sep) : id;
        }

        Row playerRow(PlayerSpec spec, EntityListConfig cfg, boolean departed) {
            return playerRow(spec, cfg, departed, this.snapshot == null ? null : this.snapshot.info());
        }

        Row playerRow(PlayerSpec spec, EntityListConfig cfg, boolean departed, Info info) {
            List<Seg> segs = new ArrayList<>(3);
            String displayName = playerNameText != null ? playerNameText : name;
            segs.add(new Seg(displayName, cfg.color(cfg.playerColor, 0xFFFFFFFF)));

            if (spec.showHealth() && playerHealthText != null) {
                int healthColor = HealthFormat.color(playerHealthRatio,
                    cfg.color(cfg.healthHighColor, 0xFF55FF55),
                    cfg.color(cfg.healthMediumColor, 0xFFFFAA00),
                    cfg.color(cfg.healthLowColor, 0xFFFF5555));
                segs.add(new Seg(" " + playerHealthText, healthColor));
            }

            if (spec.showDistance() && !Double.isNaN(playerDistance)) {
                int distanceColor = cfg.distanceDynamicColor
                    ? DistanceFormat.color(playerDistance)
                    : cfg.color(cfg.distanceColor, 0xFFAAAAAA);
                segs.add(new Seg(" " + DistanceFormat.text(playerDistance), distanceColor));
            }

            return new Row(group, false, segs, id, departed, info);
        }
    }

    private static FreezeMode freezeMode = FreezeMode.NONE;
    private static long freezeAt;
    private static final Map<String, List<String>> frozenOrder = new HashMap<>();
    private static List<FrozenEntry> frozenEntries;
    private static Level lastFreezeLevel;

    private String query = "";
    private SearchQuery queryExpr = SearchQuery.parse("");
    private final Map<String, HudList> lists = new LinkedHashMap<>();
    private final Map<String, List<Row>> syncedGroups = new HashMap<>();
    private List<Pane> panes = List.of();
    private EditBox search;
    private Button freezeSortButton;
    private Button freezeScreenButton;
    private Button freezeListButton;
    private FreezeMode shownFreezeMode = FreezeMode.NONE;
    private String hoverRowId;
    private String copiedRowId;
    private long copiedUntil;
    private boolean hoverSeenThisFrame;
    private long cachedTick = Long.MIN_VALUE;
    private int cachedConfigVersion = -1;
    private FreezeMode cachedFreezeMode;
    private Build cachedBuild;
    private Build syncedBuild;
    private boolean rowsDirty = true;
    private boolean shownBefore;
    private boolean skipBackground;
    private Info pendingTooltip;
    private boolean pendingTooltipCopied;
    private int pendingTooltipX;
    private int pendingTooltipY;
    private long textScrollStartAt = System.currentTimeMillis();
    private long ignoreClicksUntil;

    public FullListScreen() {
        super(Component.translatable("entitylist.name"));
    }

    @Override
    public void added() {
        super.added();
        this.textScrollStartAt = System.currentTimeMillis();

        // The settings screen can be closed with a double-click whose second press lands on this
        // footer's freeze buttons. Swallow the first press after returning to this screen.
        if (shownBefore) ignoreClicksUntil = System.currentTimeMillis() + 300;
        shownBefore = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        lists.clear();
        syncedGroups.clear();
        panes = List.of();

        int settingsX = this.width - 92;
        int searchRightLimit = settingsX - 6;
        int searchWidth = Math.min(200, Math.max(80, searchRightLimit - 10));
        int searchX = (this.width - searchWidth) / 2;
        if (searchX + searchWidth > searchRightLimit) searchX = Math.max(10, searchRightLimit - searchWidth);
        search = new EditBox(this.font, searchX, 10, searchWidth, 18, Component.empty());
        search.setHint(Component.translatable("gui.recipebook.search_hint").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        search.setValue(query);
        search.setResponder(text -> {
            query = text == null ? "" : text.trim();
            queryExpr = SearchQuery.parse(query);
            for (HudList list : lists.values()) list.setScrollAmount(0);
            rowsDirty = true;
        });
        addRenderableWidget(search);

        addRenderableWidget(Button.builder(Component.translatable("entitylist.list.settings"), b ->
            this.minecraft.setScreen(new MainConfigScreen(this)))
            .bounds(settingsX, 10, 82, 16)
            .tooltip(Tooltip.create(Component.translatable("entitylist.list.settings.tooltip")))
            .build());

        int buttonGap = 6;
        int buttonY = this.height - 26;
        int available = Math.max(1, this.width - 20);
        int perButtonWidth = Math.max(1, (available - buttonGap * 2) / 3);
        int labelWidth = Math.max(
            this.font.width(Component.translatable("entitylist.freeze.sort").getString()),
            Math.max(
                this.font.width(Component.translatable("entitylist.freeze.screen").getString()),
                this.font.width(Component.translatable("entitylist.freeze.list").getString())));
        int buttonWidth = Math.min(perButtonWidth, Math.max(100, labelWidth + 16));
        int rowWidth = buttonWidth * 3 + buttonGap * 2;
        int buttonX = (this.width - rowWidth) / 2;

        freezeSortButton = freezeButton(FreezeMode.SORT, buttonX, buttonY, buttonWidth);
        freezeScreenButton = freezeButton(FreezeMode.SCREEN, buttonX + buttonWidth + buttonGap, buttonY, buttonWidth);
        freezeListButton = freezeButton(FreezeMode.LIST, buttonX + (buttonWidth + buttonGap) * 2, buttonY, buttonWidth);

        addRenderableWidget(freezeSortButton);
        addRenderableWidget(freezeScreenButton);
        addRenderableWidget(freezeListButton);
        shownFreezeMode = freezeMode;
        updateFreezeButtons();

        if (!"OFF".equals(EntityListConfig.get().master) && EntityListMod.collector() != null) {
            EntityListMod.collector().tick(this.minecraft);
        }

        for (String group : CATEGORIES) {
            HudList column = new HudList(this.minecraft, this.width, 40, LIST_TOP);
            column.visible = false;
            lists.put(group, column);
            addRenderableWidget(column);
        }

        rowsDirty = true;
        cachedBuild = null;
        syncedBuild = null;
        if (!"OFF".equals(EntityListConfig.get().master)) {
            syncEntries(rows());
        }
    }

    private Button freezeButton(FreezeMode mode, int x, int y, int width) {
        return Button.builder(freezeLabel(mode), b -> toggleFreeze(mode))
            .bounds(x, y, width, 20)
            .tooltip(Tooltip.create(Component.translatable(mode.tooltipKey)))
            .build();
    }

    private static Component freezeLabel(FreezeMode mode) {
        Component label = Component.translatable(mode.labelKey);
        return freezeMode == mode ? label.copy().withStyle(ChatFormatting.GRAY) : label;
    }

    private void updateFreezeButtons() {
        if (freezeSortButton != null) freezeSortButton.setMessage(freezeLabel(FreezeMode.SORT));
        if (freezeScreenButton != null) freezeScreenButton.setMessage(freezeLabel(FreezeMode.SCREEN));
        if (freezeListButton != null) freezeListButton.setMessage(freezeLabel(FreezeMode.LIST));
    }

    private void setFreezeButtonsVisible(boolean visible) {
        if (freezeSortButton != null) freezeSortButton.visible = visible;
        if (freezeScreenButton != null) freezeScreenButton.visible = visible;
        if (freezeListButton != null) freezeListButton.visible = visible;
    }

    private void toggleFreeze(FreezeMode mode) {
        if (freezeMode == mode) {
            clearFreeze();
        } else {
            freezeMode = FreezeMode.NONE;

            String savedQuery = query;
            SearchQuery savedExpr = queryExpr;
            query = "";
            queryExpr = SearchQuery.parse("");
            Build raw;
            try {
                raw = buildRows(this.minecraft, this.font);
            } finally {
                query = savedQuery;
                queryExpr = savedExpr;
            }

            freezeMode = mode;
            freezeAt = System.currentTimeMillis();
            frozenOrder.clear();
            frozenEntries = null;

            if (mode == FreezeMode.SORT) {
                captureFrozenOrder(raw);
            } else {
                frozenEntries = captureFrozenEntries(this.minecraft, raw);
            }
        }

        rowsDirty = true;
        cachedBuild = null;
        shownFreezeMode = freezeMode;
        updateFreezeButtons();
    }

    private static void captureFrozenOrder(Build raw) {
        for (Row row : raw.all()) {
            if (row.header()) continue;

            frozenOrder.computeIfAbsent(row.group(), key -> new ArrayList<>()).add(row.id());
        }
    }

    private static List<FrozenEntry> captureFrozenEntries(Minecraft mc, Build raw) {
        EntityListConfig cfg = EntityListConfig.get();
        Map<String, AbstractClientPlayer> playersById = new HashMap<>();
        if (mc.level != null && mc.player != null) {
            for (AbstractClientPlayer player : mc.level.players()) {
                if (player == null || player == mc.player || player.isRemoved()) continue;
                playersById.put(player.getUUID().toString(), player);
            }
        }

        List<FrozenEntry> entries = new ArrayList<>();
        for (Row row : raw.all()) {
            if (row.header()) continue;

            FrozenEntry entry = new FrozenEntry(row);
            if (entry.kind == RowKind.PLAYER) {
                AbstractClientPlayer player = playersById.get(entry.id);
                if (player != null) updatePlayerSnapshot(entry, mc, cfg, player);
            }
            entries.add(entry);
        }

        return entries;
    }

    public static void resetFreezeState() {
        clearFreeze();
    }

    private static void clearFreeze() {
        freezeMode = FreezeMode.NONE;
        freezeAt = 0;
        frozenOrder.clear();
        frozenEntries = null;
    }

    /** Called from the client tick; freeze state is session-only and must not cross levels. */
    public static void onClientLevelChanged(Level level) {
        if (level == lastFreezeLevel) return;

        lastFreezeLevel = level;
        clearFreeze();
    }

    /** Keeps frozen-list player snapshots fresh even while the H screen is closed. */
    public static void tickFrozenList(Minecraft mc) {
        if (freezeMode != FreezeMode.LIST || frozenEntries == null || frozenEntries.isEmpty()) return;
        if (mc.level == null || mc.player == null) return;

        boolean hasPlayerEntry = false;
        for (FrozenEntry entry : frozenEntries) {
            if (entry.kind == RowKind.PLAYER) {
                hasPlayerEntry = true;
                break;
            }
        }
        if (!hasPlayerEntry) return;

        Map<String, AbstractClientPlayer> playersById = new HashMap<>();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player == null || player == mc.player || player.isRemoved()) continue;
            playersById.put(player.getUUID().toString(), player);
        }

        EntityListConfig cfg = EntityListConfig.get();
        for (FrozenEntry entry : frozenEntries) {
            if (entry.kind != RowKind.PLAYER) continue;
            AbstractClientPlayer player = playersById.get(entry.id);
            if (player != null) {
                updatePlayerSnapshot(entry, mc, cfg, player);
            }
        }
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
        this.hoverSeenThisFrame = false;
        this.pendingTooltip = null;
        this.pendingTooltipCopied = false;
        Font font = this.font;

        if ("OFF".equals(EntityListConfig.get().master)) {
            renderDisabled(g, font);
            this.renderWidgets(g, mouseX, mouseY, delta);
            this.clearHoverCopyIfUnseen();
            return;
        }

        if (search != null) search.visible = true;
        setFreezeButtonsVisible(true);

        if (shownFreezeMode != freezeMode) {
            shownFreezeMode = freezeMode;
            updateFreezeButtons();
        }

        Build build = rows();
        syncEntries(build);

        drawFreezeBanner(g, font);

        this.renderWidgets(g, mouseX, mouseY, delta);
        if (this.pendingTooltip != null) {
            g.renderComponentTooltip(this.font, infoTooltipLines(this.pendingTooltip, this.pendingTooltipCopied),
                this.pendingTooltipX, this.pendingTooltipY);
            this.pendingTooltip = null;
        }
        this.clearHoverCopyIfUnseen();
    }

    private void syncEntries(Build build) {
        if (build.equals(syncedBuild)) {
            applyPaneStates();
            return;
        }

        syncedBuild = build;
        Map<String, List<Row>> grouped = new LinkedHashMap<>();
        for (String group : CATEGORIES) grouped.put(group, new ArrayList<>());

        for (Row row : build.visible()) {
            if (row.header()) continue;
            grouped.computeIfAbsent(row.group(), key -> new ArrayList<>()).add(row);
        }

        for (String group : CATEGORIES) {
            HudList list = lists.get(group);
            if (list == null) continue;

            List<Row> rows = grouped.getOrDefault(group, List.of());
            List<Row> previous = syncedGroups.get(group);
            if (rows.equals(previous)) continue;
            syncedGroups.put(group, List.copyOf(rows));

            List<HudEntry> entries = new ArrayList<>(rows.size() + 1);
            if (!rows.isEmpty()) {
                entries.add(new HeaderEntry(list, group, rows.size()));
                for (Row row : rows) entries.add(new ItemEntry(list, row));
            }

            double scroll = list.currentScroll();
            list.replaceAllEntries(entries);
            list.setScrollAmount(scroll);
            if (list.getFocused() != null) list.setFocused(null);
        }

        layoutPanes(grouped);
    }

    private void layoutPanes(Map<String, List<Row>> grouped) {
        List<String> active = new ArrayList<>();
        for (String group : CATEGORIES) {
            if (!grouped.getOrDefault(group, List.of()).isEmpty()) active.add(group);
        }

        panes = List.of();
        if (active.isEmpty()) {
            applyPaneStates();
            return;
        }

        int usableWidth = Math.max(80, this.width - GRID_MARGIN * 2);
        int maxColumns = Math.max(1, (usableWidth + GRID_GAP) / (MIN_COLUMN_WIDTH + GRID_GAP));
        int columns = Math.min(active.size(), maxColumns);
        int rawColumnWidth = (usableWidth - (columns - 1) * GRID_GAP) / columns;
        int columnWidth = Math.max(60, Math.min(MAX_COLUMN_WIDTH, rawColumnWidth));

        int availableHeight = Math.max(40, this.height - LIST_TOP - LIST_BOTTOM_MARGIN);
        int gridRows = (active.size() + columns - 1) / columns;
        int rowHeight = Math.max(20, (availableHeight - (gridRows - 1) * GRID_GAP) / gridRows);

        List<Pane> laidOut = new ArrayList<>(active.size());
        for (int index = 0; index < active.size(); index++) {
            int row = index / columns;
            int column = index % columns;
            int rowStart = row * columns;
            int rowItems = Math.min(columns, active.size() - rowStart);
            int rowWidth = rowItems * columnWidth + (rowItems - 1) * GRID_GAP;
            int rowX = (this.width - rowWidth) / 2;

            int x = rowX + column * (columnWidth + GRID_GAP);
            int y = LIST_TOP + row * (rowHeight + GRID_GAP);
            String group = active.get(index);
            laidOut.add(new Pane(group, x, y, columnWidth, rowHeight));
        }

        panes = laidOut;
        applyPaneStates();
    }

    private void applyPaneStates() {
        for (HudList list : lists.values()) list.visible = false;

        for (Pane pane : panes) {
            HudList list = lists.get(pane.group());
            if (list == null) continue;

            list.visible = true;
            if (list.getX() != pane.x() || list.getY() != pane.y()
                || list.getWidth() != pane.width() || list.getHeight() != pane.height()) {
                list.updateSizeAndPosition(pane.width(), pane.height(), pane.y());
                list.setX(pane.x());
            }
        }
    }

    private void drawSegments(GuiGraphics g, List<Seg> segs, boolean departed,
                              int x, int y, int maxWidth) {
        if (maxWidth <= 0 || segs.isEmpty()) return;

        int totalWidth = 0;
        for (Seg seg : segs) totalWidth += this.font.width(seg.text());

        if (totalWidth <= maxWidth) {
            drawSegmentRow(g, segs, departed, x, y);
            return;
        }

        int travel = totalWidth - maxWidth;
        double speed = 0.024;
        double pause = 1000.0;
        double cycle = pause * 2.0 + travel / speed;
        double phase = Math.max(0, System.currentTimeMillis() - this.textScrollStartAt) % cycle;
        double shift;
        if (phase < pause) {
            shift = 0;
        } else if (phase < pause + travel / speed) {
            shift = (phase - pause) * speed;
        } else {
            shift = travel;
        }

        int startX = x - (int) Math.round(shift);
        g.enableScissor(x, Math.max(0, y - 1), x + maxWidth, y + this.font.lineHeight + 1);
        drawSegmentRow(g, segs, departed, startX, y);
        g.disableScissor();
    }

    private void drawSegmentRow(GuiGraphics g, List<Seg> segs, boolean departed, int x, int y) {
        int cursor = x;
        for (Seg seg : segs) {
            String text = seg.text();
            if (text.isEmpty()) continue;

            if (departed) {
                Component fadedText = Component.literal(text).withStyle(ChatFormatting.ITALIC);
                int faded = (seg.color() & 0xFFFFFF) | (DEPARTED_ALPHA << 24);
                g.drawString(this.font, fadedText, cursor, y, faded, true);
            } else {
                g.drawString(this.font, text, cursor, y, seg.color(), true);
            }
            cursor += this.font.width(text);
        }
    }

    private void drawFreezeBanner(GuiGraphics g, Font font) {
        if (freezeMode == FreezeMode.NONE) return;

        String label = Component.translatable(freezeMode.shortKey).getString();
        String time = FREEZE_TIME.format(Instant.ofEpochMilli(freezeAt).atZone(ZoneId.systemDefault()));
        String text = Component.translatable("entitylist.freeze.banner", label, time).getString();

        g.drawString(font, text, this.width / 2 - font.width(text) / 2, this.height - 43, FREEZE_COLOR, true);
    }

    private void copyNearestPosition(Row row) {
        Info info = row == null ? null : row.info();
        if (info == null || !info.hasPosition()) return;

        String coords = formatCoord(info.x()) + ", " + formatCoord(info.y()) + ", " + formatCoord(info.z());
        this.minecraft.keyboardHandler.setClipboard(coords);
        this.hoverRowId = row.id();
        this.copiedRowId = row.id();
        this.copiedUntil = System.currentTimeMillis() + 3000L;
        this.hoverSeenThisFrame = true;
    }

    private boolean markHover(Row row) {
        this.hoverSeenThisFrame = true;
        String id = row.id();

        if (!id.equals(this.hoverRowId)) {
            this.hoverRowId = id;
            this.copiedRowId = null;
            this.copiedUntil = 0;
        }

        return id.equals(this.copiedRowId) && System.currentTimeMillis() < this.copiedUntil;
    }

    private void clearHoverCopyIfUnseen() {
        if (this.hoverSeenThisFrame) return;

        this.hoverRowId = null;
        this.copiedRowId = null;
        this.copiedUntil = 0;
    }

    private void showInfoTooltip(GuiGraphics g, Row row, int mouseX, int mouseY) {
        if (row == null || row.info() == null || !row.info().hasPosition()) return;

        this.pendingTooltip = row.info();
        this.pendingTooltipCopied = this.markHover(row);
        this.pendingTooltipX = mouseX;
        this.pendingTooltipY = mouseY;
    }

    private static List<Component> infoTooltipLines(Info info, boolean copied) {
        List<Component> lines = new ArrayList<>();
        if (info != null && info.hasPosition()) {
            lines.add(Component.translatable("entitylist.tooltip.nearest",
                formatCoord(info.x()), formatCoord(info.y()), formatCoord(info.z())));
            net.minecraft.network.chat.MutableComponent action = Component.translatable(copied
                ? "entitylist.list.copied" : "entitylist.tooltip.copyCoords");
            lines.add(action.withStyle(copied ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        return lines;
    }

    private static String formatCoord(double value) {
        // Truncate the fractional part instead of rounding it to the nearest block.
        return String.valueOf((long) value);
    }

    private void renderDisabled(GuiGraphics g, Font font) {
        if (search != null) search.visible = false;
        for (HudList list : lists.values()) list.visible = false;
        setFreezeButtonsVisible(false);

        this.clearFocus();

        g.drawString(font, this.title, this.width / 2 - font.width(this.title) / 2, 16, 0xFFFFFFFF, true);

        String disabled = Component.translatable("entitylist.master.disabled").getString();
        g.drawString(font, disabled, this.width / 2 - font.width(disabled) / 2, this.height / 2 - 12, 0xFFFFAA00, true);

        String hint = Component.translatable("entitylist.master.disabledHint").getString();
        g.drawString(font, hint, this.width / 2 - font.width(hint) / 2, this.height / 2 + 4, HINT_COLOR, true);

    }

    private final class HudList extends ContainerObjectSelectionList<HudEntry> {
        HudList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, ITEM_HEIGHT);
            this.centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return Math.max(80, this.width - 12);
        }

        protected int scrollBarX() {
            return this.getRight() - 6;
        }

        protected int getDefaultScrollbarPosition() {
            return this.getRight() - 6;
        }

        void replaceAllEntries(List<HudEntry> entries) {
            super.replaceEntries(entries);
        }

        double currentScroll() {
            return scrollOf(this);
        }

        boolean isScrollable() {
            return this.scrollbarVisible();
        }

        boolean scrollbarAt(double x, double y) {
            int barX = this.scrollBarX();
            return this.scrollbarVisible() && x >= barX && x < barX + 6
                && y >= this.getY() && y < this.getBottom();
        }
    }

    private abstract class HudEntry extends ContainerObjectSelectionList.Entry<HudEntry> {
        final HudList owner;

        HudEntry(HudList owner) {
            this.owner = owner;
        }
    }

    private final class HeaderEntry extends HudEntry {
        private final Component text;

        HeaderEntry(HudList owner, String group, int count) {
            super(owner);
            this.text = Component.translatable("entitylist.group." + group)
                .append(" (" + count + ")")
                .withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD);
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean isHovering, float partialTick) {
            graphics.drawCenteredString(font, this.text,
                left + width / 2, top + 2, 0xFFFFFFFF);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    private final class ItemEntry extends HudEntry {
        private final Row row;

        ItemEntry(HudList owner, Row row) {
            super(owner);
            this.row = row;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0 && this.isMouseOver(mouseX, mouseY)
                && this.row.info() != null && this.row.info().hasPosition()) {
                FullListScreen.this.copyNearestPosition(this.row);
                return true;
            }

            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean isHovering, float partialTick) {
            drawSegments(graphics, this.row.segs(), this.row.departed(), left + 2, top + 2, width - 4);
            if (isHovering) showInfoTooltip(graphics, this.row, mouseX, mouseY);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    private static double scrollOf(ContainerObjectSelectionList<?> list) {
        for (Class<?> type = list.getClass(); type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers())
                    || method.isSynthetic()
                    || method.getParameterCount() != 0
                    || method.getReturnType() != double.class) {
                    continue;
                }
                try {
                    method.setAccessible(true);
                    return (double) method.invoke(list);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }
        }
        return 0;
    }

    private Build rows() {
        EntityListConfig cfg = EntityListConfig.get();
        long tick = EntityListMod.tickVersion();

        FreezeMode mode = freezeMode;
        if ((mode == FreezeMode.SCREEN || mode == FreezeMode.LIST) && frozenEntries == null) {
            clearFreeze();
            mode = FreezeMode.NONE;
        }

        if (!cfg.tickCache || rowsDirty || cachedBuild == null || cachedTick != tick
            || cachedConfigVersion != EntityListConfig.configVersion() || cachedFreezeMode != mode) {
            cachedBuild = (mode == FreezeMode.SCREEN || mode == FreezeMode.LIST)
                ? buildFrozenRows(Minecraft.getInstance(), this.font, mode == FreezeMode.LIST)
                : buildRows(Minecraft.getInstance(), this.font);
            cachedTick = tick;
            cachedConfigVersion = EntityListConfig.configVersion();
            cachedFreezeMode = mode;
            rowsDirty = false;
        }

        return cachedBuild;
    }

    private Build buildRows(Minecraft mc, Font font) {
        List<Row> visible = new ArrayList<>();
        List<Row> all = new ArrayList<>();
        Map<String, Integer> counts = new HashMap<>();
        EntityListConfig cfg = EntityListConfig.get();
        EntityCollector collector = EntityListMod.collector();

        // parse the five colours once per build instead of once per row
        int playerColor = cfg.color(cfg.playerColor, 0xFFFFFFFF);
        int dropsColor = cfg.color(cfg.dropsColor, 0xFFFFFF55);
        int hostileColor = cfg.color(cfg.hostileColor, 0xFFFF5555);
        int friendlyColor = cfg.color(cfg.friendlyColor, 0xFF55FF55);
        int otherColor = cfg.color(cfg.otherColor, 0xFFAA55FF);
        int healthHighColor = cfg.color(cfg.healthHighColor, 0xFF55FF55);
        int healthMediumColor = cfg.color(cfg.healthMediumColor, 0xFFFFAA00);
        int healthLowColor = cfg.color(cfg.healthLowColor, 0xFFFF5555);
        int distanceColor = cfg.color(cfg.distanceColor, 0xFFAAAAAA);
        boolean distanceDynamic = cfg.distanceDynamicColor;
        PlayerSpec playerSpec = PlayerSpec.parse(cfg.playerSpec);

        if (mc.level == null || mc.player == null) return new Build(visible, all, counts);

        if (cfg.showPlayers) {
            List<AbstractClientPlayer> players = new ArrayList<>(mc.level.players());
            players.removeIf(p -> p == null || p == mc.player || p.isRemoved());
            players.sort(Comparator
                .comparingDouble((AbstractClientPlayer p) -> DistanceFormat.cameraDistance(mc, p))
                .thenComparing(p -> p.getName().getString(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(p -> p.getUUID().toString()));

            List<Row> playerRows = new ArrayList<>();
            for (AbstractClientPlayer player : players) {
                String name = player.getName().getString();
                String id = player.getUUID().toString();

                if (!matches(name, id, "players")) continue;

                List<Seg> segs = new ArrayList<>(3);
                segs.add(new Seg(name, playerColor));

                if (playerSpec.showHealth()) {
                    int healthColor = HealthFormat.colorFor(player, healthHighColor, healthMediumColor, healthLowColor);
                    segs.add(new Seg(" " + HealthFormat.formatFor(player), healthColor));
                }

                if (playerSpec.showDistance()) {
                    double distance = DistanceFormat.cameraDistance(mc, player);
                    int color = distanceDynamic ? DistanceFormat.color(distance) : distanceColor;
                    segs.add(new Seg(" " + DistanceFormat.text(distance), color));
                }

                playerRows.add(new Row("players", false, segs, id, false, playerInfo(mc, player, id)));
            }
            playerRows = applyFrozenOrder("players", playerRows);
            addGroup(visible, all, counts, "players", playerRows);
        }

        if (collector != null) {
            if (cfg.showDrops) {
                List<Row> dropRows = new ArrayList<>();
                for (Map.Entry<EntityCollector.DropKey, Integer> entry : collector.dropCounts().entrySet()) {
                    EntityCollector.DropKey key = entry.getKey();
                    ResourceLocation registryId = BuiltInRegistries.ITEM.getKey(key.item());
                    if (registryId == null) continue;

                    String id = registryId.toString();
                    String name = key.name();
                    String rowId = id + "|" + name;

                    if (!matches(name, rowId, "drops")) continue;
                    if (!cfg.showDisabled && !selected(cfg.allDrops, cfg.selectedDrops, id)) continue;

                    List<Seg> segs = new ArrayList<>(4);
                    segs.add(new Seg(name, dropsColor));
                    addCountSegs(segs, cfg, entry.getValue());
                    EntityCollector.Nearest nearest = collector.dropNearest().get(key);
                    dropRows.add(new Row("drops", false, segs, rowId, false,
                        nearestInfo(name, rowId, "drops", entry.getValue(), nearest)));
                }
                dropRows.sort(rowOrder(font));
                dropRows = applyFrozenOrder("drops", dropRows);
                addGroup(visible, all, counts, "drops", dropRows);
            }

            if (cfg.showEntities) {
                Map<String, List<Row>> byCategory = new LinkedHashMap<>();
                byCategory.put("hostile", new ArrayList<>());
                byCategory.put("friendly", new ArrayList<>());
                byCategory.put("other", new ArrayList<>());

                if (cfg.useCustomEntityNames) {
                    for (Map.Entry<EntityType<?>, Integer> entry : collector.unnamedEntityCounts().entrySet()) {
                        EntityType<?> type = entry.getKey();
                        ResourceLocation registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                        if (registryId == null) continue;

                        String id = registryId.toString();
                        String name = type.getDescription().getString();
                        String group = categoryKey(type);

                        if (!matches(name, id, group)) continue;
                        if (!cfg.showDisabled && !selected(cfg.allEntities, cfg.selectedEntities, id)) continue;

                        List<Seg> segs = new ArrayList<>(4);
                        segs.add(new Seg(name, categoryColor(type, hostileColor, friendlyColor, otherColor)));
                        addCountSegs(segs, cfg, entry.getValue());
                        byCategory.get(group).add(new Row(group, false, segs, id, false,
                            nearestInfo(name, id, group, entry.getValue(), collector.entityNearest().get(type))));
                    }

                    for (Map.Entry<EntityCollector.NamedEntityKey, Integer> entry : collector.namedEntityCounts().entrySet()) {
                        EntityCollector.NamedEntityKey key = entry.getKey();
                        EntityType<?> type = key.type();
                        ResourceLocation registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                        if (registryId == null) continue;

                        String id = registryId.toString();
                        String name = key.name();
                        String rowId = id + "|" + name;
                        String group = categoryKey(type);

                        if (!matches(name, rowId, group)) continue;
                        if (!cfg.showDisabled && !selected(cfg.allEntities, cfg.selectedEntities, id)) continue;

                        List<Seg> segs = new ArrayList<>(4);
                        segs.add(new Seg(name, categoryColor(type, hostileColor, friendlyColor, otherColor)));
                        addCountSegs(segs, cfg, entry.getValue());
                        byCategory.get(group).add(new Row(group, false, segs, rowId, false,
                            nearestInfo(name, rowId, group, entry.getValue(),
                                collector.namedEntityNearest().get(key))));
                    }
                } else {
                    for (Map.Entry<EntityType<?>, Integer> entry : collector.entityCounts().entrySet()) {
                        EntityType<?> type = entry.getKey();
                        ResourceLocation registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                        if (registryId == null) continue;

                        String id = registryId.toString();
                        String name = type.getDescription().getString();
                        String group = categoryKey(type);

                        if (!matches(name, id, group)) continue;
                        if (!cfg.showDisabled && !selected(cfg.allEntities, cfg.selectedEntities, id)) continue;

                        List<Seg> segs = new ArrayList<>(4);
                        segs.add(new Seg(name, categoryColor(type, hostileColor, friendlyColor, otherColor)));
                        addCountSegs(segs, cfg, entry.getValue());
                        byCategory.get(group).add(new Row(group, false, segs, id, false,
                            nearestInfo(name, id, group, entry.getValue(), collector.entityNearest().get(type))));
                    }
                }

                for (Map.Entry<String, List<Row>> entry : byCategory.entrySet()) {
                    List<Row> content = entry.getValue();
                    content.sort(rowOrder(font));
                    content = applyFrozenOrder(entry.getKey(), content);
                    addGroup(visible, all, counts, entry.getKey(), content);
                }
            }
        }

        return new Build(visible, all, counts);
    }

    private Build buildFrozenRows(Minecraft mc, Font font, boolean liveValues) {
        List<Row> visible = new ArrayList<>();
        List<Row> all = new ArrayList<>();
        Map<String, Integer> counts = new HashMap<>();
        EntityListConfig cfg = EntityListConfig.get();

        if (frozenEntries == null || frozenEntries.isEmpty() || mc.level == null || mc.player == null) {
            return new Build(visible, all, counts);
        }

        Map<String, AbstractClientPlayer> playersById = new HashMap<>();
        Map<String, Integer> dropsById = new HashMap<>();
        Map<String, Integer> entitiesById = new HashMap<>();
        Map<String, EntityCollector.Nearest> dropNearestById = new HashMap<>();
        Map<String, EntityCollector.Nearest> entityNearestById = new HashMap<>();

        if (liveValues) {
            for (AbstractClientPlayer player : mc.level.players()) {
                if (player == null || player == mc.player || player.isRemoved()) continue;
                playersById.put(player.getUUID().toString(), player);
            }

            EntityCollector collector = EntityListMod.collector();
            if (collector != null) {
                for (Map.Entry<EntityCollector.DropKey, Integer> entry : collector.dropCounts().entrySet()) {
                    EntityCollector.DropKey key = entry.getKey();
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(key.item());
                    if (id == null) continue;

                    String rowId = id + "|" + key.name();
                    dropsById.put(rowId, entry.getValue());
                    EntityCollector.Nearest nearest = collector.dropNearest().get(key);
                    if (nearest != null) dropNearestById.put(rowId, nearest);
                }

                for (Map.Entry<EntityType<?>, Integer> entry : collector.entityCounts().entrySet()) {
                    ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entry.getKey());
                    if (id == null) continue;

                    String rowId = id.toString();
                    entitiesById.put(rowId, entry.getValue());
                    EntityCollector.Nearest nearest = collector.entityNearest().get(entry.getKey());
                    if (nearest != null) entityNearestById.put(rowId, nearest);
                }

                for (Map.Entry<EntityCollector.NamedEntityKey, Integer> entry : collector.namedEntityCounts().entrySet()) {
                    EntityCollector.NamedEntityKey key = entry.getKey();
                    ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(key.type());
                    if (id == null) continue;

                    String rowId = id + "|" + key.name();
                    entitiesById.put(rowId, entry.getValue());
                    EntityCollector.Nearest nearest = collector.namedEntityNearest().get(key);
                    if (nearest != null) entityNearestById.put(rowId, nearest);
                }
            }
        }

        Map<String, List<Row>> groups = new LinkedHashMap<>();

        PlayerSpec spec = PlayerSpec.parse(cfg.playerSpec);
        for (FrozenEntry entry : frozenEntries) {
            if (!matchesFrozen(entry)) continue;
            if (liveValues && !frozenListVisible(cfg, entry)) continue;

            Row row;
            if (!liveValues) {
                row = entry.snapshot;
            } else {
                row = switch (entry.kind) {
                    case PLAYER -> {
                        AbstractClientPlayer player = playersById.get(entry.id);
                        if (player != null) {
                            updatePlayerSnapshot(entry, mc, cfg, player);
                            yield entry.snapshot;
                        }

                        yield entry.playerRow(spec, cfg, true);
                    }
                    case DROP -> countRow(entry, dropsById.getOrDefault(entry.id, 0), cfg,
                        dropNearestById.get(entry.id));
                    case ENTITY -> countRow(entry, entitiesById.getOrDefault(entry.id, 0), cfg,
                        entityNearestById.get(entry.id));
                };
            }

            groups.computeIfAbsent(entry.group, key -> new ArrayList<>()).add(row);
        }

        for (Map.Entry<String, List<Row>> group : groups.entrySet()) {
            addGroup(visible, all, counts, group.getKey(), group.getValue());
        }

        return new Build(visible, all, counts);
    }

    private static Row countRow(FrozenEntry entry, int count, EntityListConfig cfg,
                                EntityCollector.Nearest nearest) {
        List<Seg> segs = new ArrayList<>(4);
        segs.add(new Seg(entry.name, frozenNameColor(entry, cfg)));
        addCountSegs(segs, cfg, count);

        Info old = entry.snapshot == null ? null : entry.snapshot.info();
        Info info = old;
        if (old != null) {
            info = nearest != null
                ? new Info(old.name(), old.id(), old.group(), count,
                    nearest.x(), nearest.y(), nearest.z(), true, nearest.distance(),
                    old.hasHealth(), old.healthText())
                : new Info(old.name(), old.id(), old.group(), count,
                    old.x(), old.y(), old.z(), old.hasPosition(), old.distance(),
                    old.hasHealth(), old.healthText());
        }

        return new Row(entry.group, false, segs, entry.id, false, info);
    }

    private static int frozenNameColor(FrozenEntry entry, EntityListConfig cfg) {
        if (entry.kind == RowKind.DROP) return cfg.color(cfg.dropsColor, 0xFFFFFF55);
        return switch (entry.group) {
            case "hostile" -> cfg.color(cfg.hostileColor, 0xFFFF5555);
            case "friendly" -> cfg.color(cfg.friendlyColor, 0xFF55FF55);
            default -> cfg.color(cfg.otherColor, 0xFFAA55FF);
        };
    }

    private static boolean frozenListVisible(EntityListConfig cfg, FrozenEntry entry) {
        return switch (entry.kind) {
            case PLAYER -> cfg.showPlayers;
            case DROP -> cfg.showDrops
                && (cfg.showDisabled || selected(cfg.allDrops, cfg.selectedDrops, entry.selectionId()));
            case ENTITY -> cfg.showEntities
                && (cfg.showDisabled || selected(cfg.allEntities, cfg.selectedEntities, entry.selectionId()));
        };
    }

    private boolean matchesFrozen(FrozenEntry entry) {
        return queryExpr.matches(entry.name, entry.id, entry.group);
    }

    private static void updatePlayerSnapshot(FrozenEntry entry, Minecraft mc, EntityListConfig cfg, AbstractClientPlayer player) {
        entry.playerNameText = player.getName().getString();
        entry.playerHealthText = HealthFormat.formatFor(player);
        entry.playerHealthRatio = HealthFormat.ratio(player);
        entry.playerDistance = DistanceFormat.cameraDistance(mc, player);
        entry.snapshot = entry.playerRow(PlayerSpec.parse(cfg.playerSpec), cfg, false,
            playerInfo(mc, player, entry.id));
    }

    private static Info playerInfo(Minecraft mc, AbstractClientPlayer player, String id) {
        double distance = DistanceFormat.cameraDistance(mc, player);
        String health = HealthFormat.formatFor(player) + " / " + HealthFormat.format(player.getMaxHealth());

        return new Info(player.getName().getString(), id, "players", 1,
            player.getX(), player.getY(), player.getZ(), true, distance, true, health);
    }

    private static Info nearestInfo(String name, String id, String group, int count,
                                    EntityCollector.Nearest nearest) {
        if (nearest == null) return new Info(name, id, group, count, 0, 0, 0, false, 0, false, "");

        return new Info(name, id, group, count, nearest.x(), nearest.y(), nearest.z(),
            true, nearest.distance(), false, "");
    }

    /**
     * Freeze sort keeps the established order per group and puts rows that were never seen before
     * at the front of that group. Values in those rows remain live.
     */
    private static List<Row> applyFrozenOrder(String group, List<Row> content) {
        if (freezeMode != FreezeMode.SORT) return content;

        List<String> order = frozenOrder.computeIfAbsent(group, key -> new ArrayList<>());
        Set<String> known = new HashSet<>(order);
        List<Row> fresh = new ArrayList<>();

        for (Row row : content) {
            if (!known.contains(row.id())) fresh.add(row);
        }

        List<Row> result = new ArrayList<>(fresh);
        Map<String, Row> byId = new HashMap<>();
        for (Row row : content) byId.put(row.id(), row);

        for (String id : order) {
            Row row = byId.get(id);
            if (row != null) result.add(row);
        }

        if (!fresh.isEmpty()) {
            List<String> freshIds = new ArrayList<>(fresh.size());
            for (Row row : fresh) freshIds.add(row.id());
            order.addAll(0, freshIds);
        }

        return result;
    }

    /** Sort by the name only, counts change often and must not reorder the list. */
    private static Comparator<Row> rowOrder(Font font) {
        return Comparator.comparingInt((Row row) -> -font.width(row.segs().isEmpty() ? "" : row.segs().get(0).text()))
            .thenComparing(row -> row.segs().isEmpty() ? "" : row.segs().get(0).text(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Row::id);
    }

    private void addGroup(List<Row> visible, List<Row> all, Map<String, Integer> counts, String group, List<Row> content) {
        if (content.isEmpty()) return;

        counts.merge(group, content.size(), Integer::sum);
        all.add(new Row(group, true, List.of(), ""));
        all.addAll(content);

        visible.add(new Row(group, true, List.of(), ""));
        visible.addAll(content);
    }

    private boolean matches(String name, String id, String group) {
        return queryExpr.matches(name, id, group);
    }

    private static boolean selected(boolean all, List<String> ids, String id) {
        return all || (ids != null && ids.contains(id));
    }

    private static String categoryKey(EntityType<?> type) {
        MobCategory category = type.getCategory();
        if (category == null) return "other";

        return switch (category) {
            case MONSTER -> "hostile";
            case CREATURE, AMBIENT, AXOLOTLS, WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE -> "friendly";
            default -> "other";
        };
    }

    private static int categoryColor(EntityType<?> type, int hostileColor, int friendlyColor, int otherColor) {
        return switch (categoryKey(type)) {
            case "hostile" -> hostileColor;
            case "friendly" -> friendlyColor;
            default -> otherColor;
        };
    }

    private static void addCountSegs(List<Seg> segs, EntityListConfig cfg, int count) {
        int countColor = cfg.color(cfg.countColor, 0xFFFFFFFF);
        segs.add(new Seg(" x" + count, countColor));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (System.currentTimeMillis() < ignoreClicksUntil) return true;

        boolean searchWasFocused = search != null && search.isFocused();
        HudList clickedList = null;
        boolean scrollbarClick = false;
        if (searchWasFocused) {
            for (Pane pane : panes) {
                if (mouseX >= pane.x() && mouseX < pane.x() + pane.width()
                    && mouseY >= pane.y() && mouseY < pane.y() + pane.height()) {
                    clickedList = lists.get(pane.group());
                    if (clickedList != null) scrollbarClick = clickedList.scrollbarAt(mouseX, mouseY);
                    break;
                }
            }
        }

        boolean handled = super.mouseClicked(mouseX, mouseY, button);

        // Keep search focused when clicking non-interactive row text; only controls and the
        // scrollbar should take focus away from it.
        if (searchWasFocused && clickedList != null && !scrollbarClick) {
            this.setDragging(false);
            this.setFocused(search);
        }

        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!"OFF".equals(EntityListConfig.get().master)) {
            for (Pane pane : panes) {
                if (mouseX >= pane.x() && mouseX < pane.x() + pane.width()
                    && mouseY >= pane.y() && mouseY < pane.y() + pane.height()) {
                    HudList column = lists.get(pane.group());
                    if (column != null && column.visible) {
                        return column.mouseScrolled(mouseX, mouseY, horizontal, vertical);
                    }
                }
            }
        }

        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((search == null || !search.isFocused()) && EntityListMod.OPEN_LIST.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        if (!EntityListConfig.get().keepFreeze) clearFreeze();

        super.removed();
    }
}
