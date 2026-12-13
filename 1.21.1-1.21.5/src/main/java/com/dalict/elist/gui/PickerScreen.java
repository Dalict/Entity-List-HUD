package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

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
 * Two pane picker: enabled entries on the left, disabled entries on the right. Rows are plain
 * text plus one real button, group headers are buttons and can be collapsed on both sides.
 */
public abstract class PickerScreen extends Screen {
    public record Entry(String id, String name, String group) {
    }

    private record Row(String group, boolean header, Entry entry, int count) {
    }

    private static final int TOP = 68;
    private static final int HEADER_H = 16;
    private static final int ROW_H = 16;
    private static final int BOTTOM = 34;
    private static final int GAP = 12;
    private static final int SCROLL_W = 6;
    private static final int ACTION_W = 46;
    private static final int ACTION_H = 14;
    private static final int BULK_W = 58;
    private static final int NAME_COLOR = 0xFFFFFFFF;
    private static final int MUTED_COLOR = 0xFFAAAAAA;
    private static final int HOVER_COLOR = 0x30FFFFFF;
    private static final int ENABLED_COLOR = 0xFF55FF55;
    private static final int DISABLED_COLOR = 0xFFFF5555;

    private final Set<String> selected = new HashSet<>();
    private final Set<String> collapsedEnabled = new HashSet<>();
    private final Set<String> collapsedDisabled = new HashSet<>();
    private final Map<String, Button> enabledBulk = new HashMap<>();
    private final Map<String, Button> disabledBulk = new HashMap<>();
    private final List<Button> enabledActions = new ArrayList<>();
    private final List<Button> disabledActions = new ArrayList<>();
    private final List<String> enabledIds = new ArrayList<>();
    private final List<String> disabledIds = new ArrayList<>();
    private final Map<String, List<Entry>> sortedGroups = new LinkedHashMap<>();
    private final Set<String> knownIds = new HashSet<>();

    private final Scrollbar enabledBar = new Scrollbar();
    private final Scrollbar disabledBar = new Scrollbar();

    private List<Entry> allEntries;
    private boolean loaded;
    private String query = "";
    private int scrollEnabled;
    private int scrollDisabled;
    private int draggingSide = -1;
    private EditBox search;
    private int cachedConfigVersion = -1;
    private boolean rowsDirty = true;
    private boolean closing;
    private double lastClickX;
    private double lastClickY;
    private long lastActionAt;
    private double lastActionX;
    private double lastActionY;
    private List<Row> cachedEnabledRows;
    private List<Row> cachedDisabledRows;
    private long ignoreClicksUntil;
    private boolean skipBackground;
    private boolean keyboardAction;

    protected PickerScreen(Component title) {
        super(title);
    }

    @Override
    public void added() {
        super.added();

        // A double-click that opens this screen can deliver its second press to a row or header.
        ignoreClicksUntil = System.currentTimeMillis() + 300;
    }

    protected abstract List<Entry> entries();

    /** True when the saved config means "everything", as opposed to reading the id list. */
    protected abstract boolean loadAll();

    protected abstract List<String> savedSelection();

    protected abstract void storeSelection(boolean all, Set<String> values);

    protected abstract Screen parent();

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        if (allEntries == null) {
            allEntries = entries();

            for (Entry entry : allEntries) {
                sortedGroups.computeIfAbsent(entry.group(), k -> new ArrayList<>()).add(entry);
            }

            for (List<Entry> list : sortedGroups.values()) {
                list.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
            }

            for (Entry entry : allEntries) knownIds.add(entry.id());
        }

        if (!loaded) {
            if (loadAll()) {
                for (Entry entry : allEntries) selected.add(entry.id());
            } else {
                List<String> saved = savedSelection();
                if (saved != null) selected.addAll(saved);
            }

            // Drop ids from removed mods; otherwise they keep allSelected() false forever.
            selected.retainAll(knownIds);
            loaded = true;
        }

        search = new EditBox(this.font, this.width / 2 - 120, 30, 240, 18, Component.empty());
        search.setHint(Component.translatable("gui.recipebook.search_hint"));
        search.setValue(query);
        search.setResponder(text -> {
            query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
            scrollEnabled = 0;
            scrollDisabled = 0;
            rowsDirty = true;
        });
        addRenderableWidget(search);

        enabledBulk.clear();
        disabledBulk.clear();
        enabledActions.clear();
        disabledActions.clear();
        enabledIds.clear();
        disabledIds.clear();

        for (String group : sortedGroups.keySet()) {
            Button leftBulk = bulkButton(0, group);
            Button rightBulk = bulkButton(1, group);

            leftBulk.visible = false;
            rightBulk.visible = false;
            enabledBulk.put(group, leftBulk);
            disabledBulk.put(group, rightBulk);
            addRenderableWidget(leftBulk);
            addRenderableWidget(rightBulk);
        }

        int panelH = Math.max(0, this.height - TOP - BOTTOM);
        int pool = Math.max(6, panelH / ROW_H + 2);

        for (int i = 0; i < pool; i++) {
            Button left = actionButton(0, i);
            Button right = actionButton(1, i);

            left.visible = false;
            right.visible = false;
            enabledActions.add(left);
            disabledActions.add(right);
            enabledIds.add(null);
            disabledIds.add(null);
            addRenderableWidget(left);
            addRenderableWidget(right);
        }

        int buttonY = this.height - 26;
        int buttonGap = 4;
        int buttonWidth = Math.max(1, Math.min(100, (this.width - buttonGap) / 2));
        int buttonX = (this.width - buttonWidth * 2 - buttonGap) / 2;

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.saveAndClose())
            .bounds(buttonX, buttonY, buttonWidth, 20)
            .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
            .bounds(buttonX + buttonWidth + buttonGap, buttonY, buttonWidth, 20)
            .build());

        rowsDirty = true;
        cachedEnabledRows = null;
        cachedDisabledRows = null;
    }

    private Button actionButton(int side, int index) {
        return Button.builder(Component.empty(), b -> toggleAt(side, index))
            .bounds(0, 0, ACTION_W, ACTION_H)
            .build();
    }

    private Button bulkButton(int side, String group) {
        return Button.builder(Component.empty(), b -> bulk(side, group))
            .bounds(0, 0, BULK_W, HEADER_H - 2)
            .build();
    }

    private void bulk(int side, String group) {
        long now = System.currentTimeMillis();
        if (isRepeatClick(now)) return;

        boolean enable = side == 1;

        for (Entry entry : sortedGroups.getOrDefault(group, List.of())) {
            if (enable) selected.add(entry.id());
            else selected.remove(entry.id());
        }

        rememberAction(now);
        rowsDirty = true;
    }

    private boolean isRepeatClick(long now) {
        if (keyboardAction) return false;

        return now - lastActionAt < 500
            && Math.abs(lastClickX - lastActionX) < 8
            && Math.abs(lastClickY - lastActionY) < 8;
    }

    private void rememberAction(long now) {
        lastActionAt = now;
        lastActionX = lastClickX;
        lastActionY = lastClickY;
    }

    private Component actionText(boolean enabled) {
        MutableComponent text = Component.translatable(enabled ? "entitylist.picker.remove" : "entitylist.picker.enable");

        if (this.font.width(text.getString()) > ACTION_W - 8) {
            text = Component.literal(enabled ? "Remove" : "Enable");

            if (this.font.width(text.getString()) > ACTION_W - 8) {
                text = Component.literal(enabled ? "Del" : "On");
            }
        }

        return text.withStyle(enabled ? ChatFormatting.RED : ChatFormatting.GREEN);
    }

    private Component bulkText(boolean enabled) {
        MutableComponent text = Component.translatable(enabled ? "entitylist.picker.disableAll" : "entitylist.picker.enableAll");

        if (this.font.width(text.getString()) > BULK_W - 8) {
            text = Component.literal(enabled ? "Disable all" : "Enable all");

            if (this.font.width(text.getString()) > BULK_W - 8) {
                text = Component.literal(enabled ? "All off" : "All on");
            }
        }

        return text.withStyle(enabled ? ChatFormatting.RED : ChatFormatting.GREEN);
    }

    private void toggleCollapsed(int side, String group) {
        if (!query.isEmpty()) return;

        Set<String> set = side == 0 ? collapsedEnabled : collapsedDisabled;

        if (!set.add(group)) set.remove(group);
        rowsDirty = true;
    }

    private void toggleAt(int side, int index) {
        long now = System.currentTimeMillis();
        if (isRepeatClick(now)) return;

        List<String> ids = side == 0 ? enabledIds : disabledIds;
        if (index < 0 || index >= ids.size()) return;

        String id = ids.get(index);
        if (id == null) return;

        if (selected.contains(id)) selected.remove(id);
        else selected.add(id);

        rememberAction(now);
        rowsDirty = true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (!skipBackground) super.renderBackground(g, mouseX, mouseY, delta);
    }

    private void renderWidgets(GuiGraphics g, int mouseX, int mouseY, float delta) {
        skipBackground = true;
        try {
            super.render(g, mouseX, mouseY, delta);
        } finally {
            skipBackground = false;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.drawString(this.font, this.title, this.width / 2 - this.font.width(this.title) / 2, 12, 0xFFFFFFFF, true);

        int paneW = (this.width - 3 * GAP) / 2;
        int leftX = GAP;
        int rightX = 2 * GAP + paneW;

        renderPane(g, 0, leftX, paneW, mouseX, mouseY);
        renderPane(g, 1, rightX, paneW, mouseX, mouseY);

        renderWidgets(g, mouseX, mouseY, delta);
    }

    private void renderPane(GuiGraphics g, int side, int x, int paneW, int mouseX, int mouseY) {
        boolean enabled = side == 0;
        List<Row> rows = rowsFor(enabled);
        int panelH = Math.max(0, this.height - TOP - BOTTOM);
        int contentH = contentHeight(rows);
        int scroll = enabled ? scrollEnabled : scrollDisabled;
        int maxScroll = Math.max(0, contentH - panelH);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        if (enabled) scrollEnabled = scroll;
        else scrollDisabled = scroll;

        int contentW = paneW - SCROLL_W - 2;
        int actionX = x + paneW - SCROLL_W - 4 - ACTION_W;
        int count = countFor(enabled);
        Component actionLabel = actionText(enabled);
        Component bulkLabel = bulkText(enabled);

        String title = Component.translatable(
            enabled ? "entitylist.picker.enabled" : "entitylist.picker.disabled", count).getString();
        g.drawString(this.font, title, x, 54, enabled ? ENABLED_COLOR : DISABLED_COLOR, true);

        Map<String, Button> bulks = enabled ? enabledBulk : disabledBulk;
        List<Button> actions = enabled ? enabledActions : disabledActions;
        List<String> ids = enabled ? enabledIds : disabledIds;
        Set<String> collapsed = enabled ? collapsedEnabled : collapsedDisabled;

        for (Button button : bulks.values()) button.visible = false;
        for (Button button : actions) button.visible = false;

        int y = TOP - scroll;
        int actionIndex = 0;

        g.enableScissor(x, TOP, x + paneW, TOP + panelH);

        for (Row row : rows) {
            int rowH = row.header() ? HEADER_H : ROW_H;
            boolean visible = y + rowH > TOP && y < TOP + panelH;
            boolean fullyVisible = y >= TOP && y + rowH <= TOP + panelH;

            if (row.header()) {
                if (visible) {
                    int headerW = query.isEmpty() ? Math.max(1, contentW - BULK_W - 2) : contentW;
                    boolean hovered = query.isEmpty()
                        && mouseX >= x && mouseX < x + headerW && mouseY >= y && mouseY < y + rowH;

                    if (hovered) g.fill(x, y, x + contentW, y + rowH, HOVER_COLOR);

                    boolean isCollapsed = query.isEmpty() && collapsed.contains(row.group());
                    String label = Component.translatable("entitylist.group." + row.group()).getString();
                    int labelX = x + 16;

                    drawCollapseSymbol(g, this.font, isCollapsed, x + 2, y + 4, hovered);
                    g.drawString(this.font, label, labelX, y + 4, categoryColor(row.group()), true);
                    g.drawString(this.font, " (" + row.count() + ")", labelX + this.font.width(label), y + 4, MUTED_COLOR, true);

                    Button bulk = bulks.get(row.group());

                    if (bulk != null) {
                        bulk.visible = query.isEmpty() && fullyVisible;

                        if (bulk.visible) {
                            bulk.setX(x + contentW - BULK_W);
                            bulk.setY(y + 1);
                            bulk.setWidth(BULK_W);
                            bulk.setMessage(bulkLabel);
                        }
                    }
                }
            } else if (visible) {
                if (fullyVisible && actionIndex < actions.size()) {
                    Button action = actions.get(actionIndex);
                    action.visible = true;
                    action.setX(actionX);
                    action.setY(y + 1);
                    action.setWidth(ACTION_W);
                    action.setMessage(actionLabel);

                    ids.set(actionIndex, row.entry().id());
                    actionIndex++;
                }

                String name = row.entry().name();
                int nameX = x + 8;
                int maxWidth = actionX - nameX - 6;

                if (this.font.width(name) > maxWidth) {
                    name = this.font.plainSubstrByWidth(name, Math.max(0, maxWidth - this.font.width("..."))) + "...";
                }

                g.drawString(this.font, name, nameX, y + 4, NAME_COLOR, true);
            }

            y += rowH;
        }

        g.disableScissor();

        while (actionIndex < ids.size()) {
            ids.set(actionIndex, null);
            actionIndex++;
        }

        Scrollbar bar = enabled ? enabledBar : disabledBar;
        bar.geometry(x + paneW - SCROLL_W, TOP, panelH);
        bar.state(scroll, maxScroll);
        bar.render(g, mouseX, mouseY);
    }

    private List<Row> rowsFor(boolean enabled) {
        EntityListConfig cfg = EntityListConfig.get();

        if (!cfg.tickCache) return buildRows(enabled);

        // The picker entry list is static; only selection/search/config changes rebuild it.
        if (rowsDirty || cachedEnabledRows == null || cachedDisabledRows == null
            || cachedConfigVersion != EntityListConfig.configVersion()) {
            cachedEnabledRows = buildRows(true);
            cachedDisabledRows = buildRows(false);
            cachedConfigVersion = EntityListConfig.configVersion();
            rowsDirty = false;
        }

        return enabled ? cachedEnabledRows : cachedDisabledRows;
    }

    private List<Row> buildRows(boolean enabled) {
        List<Row> rows = new ArrayList<>();

        for (Map.Entry<String, List<Entry>> group : sortedGroups.entrySet()) {
            List<Entry> list = new ArrayList<>();

            for (Entry entry : group.getValue()) {
                if (selected.contains(entry.id()) == enabled && matches(entry)) list.add(entry);
            }

            if (list.isEmpty()) continue;

            rows.add(new Row(group.getKey(), true, null, list.size()));

            Set<String> collapsed = enabled ? collapsedEnabled : collapsedDisabled;
            if (!collapsed.contains(group.getKey()) || !query.isEmpty()) {
                for (Entry entry : list) rows.add(new Row(group.getKey(), false, entry, 0));
            }
        }

        return rows;
    }

    private static int contentHeight(List<Row> rows) {
        int height = 0;
        for (Row row : rows) height += row.header() ? HEADER_H : ROW_H;

        return height;
    }

    private int countFor(boolean enabled) {
        int count = 0;
        for (Entry entry : allEntries) {
            if (selected.contains(entry.id()) == enabled && matches(entry)) count++;
        }

        return count;
    }

    private boolean matches(Entry entry) {
        if (query.isEmpty()) return true;

        return entry.name().toLowerCase(Locale.ROOT).contains(query)
            || entry.id().toLowerCase(Locale.ROOT).contains(query);
    }

    private static void drawCollapseSymbol(GuiGraphics g, Font font, boolean collapsed,
                                           int x, int y, boolean hovered) {
        g.drawString(font, collapsed ? "+" : "-", x, y, hovered ? 0xFFFFFF55 : 0xFFFFFFFF, true);
    }

    private static int categoryColor(String group) {
        EntityListConfig cfg = EntityListConfig.get();

        return switch (group) {
            case "drops" -> cfg.color(cfg.dropsColor, 0xFFFFFF55);
            case "hostile" -> cfg.color(cfg.hostileColor, 0xFFFF5555);
            case "friendly" -> cfg.color(cfg.friendlyColor, 0xFF55FF55);
            default -> cfg.color(cfg.otherColor, 0xFFAA55FF);
        };
    }

    /** Returns the group whose flat header row is under the mouse, or null. */
    private String headerAt(int side, double mouseX, double mouseY) {
        if (!query.isEmpty()) return null;

        int paneW = (this.width - 3 * GAP) / 2;
        int x = side == 0 ? GAP : 2 * GAP + paneW;
        int contentW = paneW - SCROLL_W - 2;
        int headerW = Math.max(1, contentW - BULK_W - 2);

        if (mouseX < x || mouseX >= x + headerW || mouseY < TOP || mouseY >= this.height - BOTTOM) return null;

        List<Row> rows = rowsFor(side == 0);
        int panelH = Math.max(0, this.height - TOP - BOTTOM);
        int maxScroll = Math.max(0, contentHeight(rows) - panelH);
        int scroll = side == 0 ? scrollEnabled : scrollDisabled;
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (side == 0) scrollEnabled = scroll;
        else scrollDisabled = scroll;
        int y = TOP - scroll;

        for (Row row : rows) {
            int rowH = row.header() ? HEADER_H : ROW_H;

            if (row.header() && mouseY >= y && mouseY < y + rowH) return row.group();
            y += rowH;
        }

        return null;
    }

    private boolean allSelected() {
        for (Entry entry : allEntries) {
            if (!selected.contains(entry.id())) return false;
        }

        return true;
    }

    private void clearSearchFocus(double mouseX, double mouseY) {
        if (search != null && search.isFocused() && !search.isMouseOver(mouseX, mouseY)) {
            search.setFocused(false);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        keyboardAction = true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        keyboardAction = false;
        if (System.currentTimeMillis() < ignoreClicksUntil) return true;

        clearSearchFocus(mouseX, mouseY);

        if (button == 0) {
            lastClickX = mouseX;
            lastClickY = mouseY;
            if (enabledBar.contains(mouseX, mouseY)) {
                enabledBar.beginDrag(mouseY);
                scrollEnabled = enabledBar.scrollForMouse(mouseY);
                draggingSide = 0;
                return true;
            }

            if (disabledBar.contains(mouseX, mouseY)) {
                disabledBar.beginDrag(mouseY);
                scrollDisabled = disabledBar.scrollForMouse(mouseY);
                draggingSide = 1;
                return true;
            }

            draggingSide = -1;
            String leftGroup = headerAt(0, mouseX, mouseY);
            if (leftGroup != null) {
                toggleCollapsed(0, leftGroup);
                return true;
            }

            String rightGroup = headerAt(1, mouseX, mouseY);
            if (rightGroup != null) {
                toggleCollapsed(1, rightGroup);
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double offsetX, double offsetY) {
        if (draggingSide == 0) {
            scrollEnabled = enabledBar.scrollForMouse(mouseY);
            return true;
        }
        if (draggingSide == 1) {
            scrollDisabled = disabledBar.scrollForMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingSide >= 0 && button == 0) {
            draggingSide = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseY >= TOP && mouseY < this.height - BOTTOM) {
            int delta = (int) (vertical * ROW_H * 3);
            if (mouseX < this.width / 2.0) scrollEnabled -= delta;
            else scrollDisabled -= delta;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private void saveAndClose() {
        storeSelection(allSelected(), selected);
        closing = true;
        returnToParent();
    }

    /** Escape and the Cancel button discard staged selection changes. */
    @Override
    public void onClose() {
        closing = true;
        returnToParent();
    }

    private void returnToParent() {
        Screen parent = parent();
        if (parent != null) this.minecraft.setScreen(parent);
        else super.onClose();
    }

    /** A screen replaced by death/disconnect still keeps the changes made so far. */
    @Override
    public void removed() {
        if (!closing) storeSelection(allSelected(), selected);

        super.removed();
    }
}
