package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.util.SearchQuery;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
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
 * Two pane picker: enabled entries on the left, disabled entries on the right. Each pane is a
 * native selection list with an in-list title, hover highlights, real buttons and scrollbar,
 * laid out like vanilla language/resource-pack selection screens.
 */
public abstract class PickerScreen extends Screen {
    public record Entry(String id, String name, String group) {
    }

    private static final int LIST_GAP = 8;
    private static final int LIST_MAX_WIDTH = 200;
    private static final int TITLE_H = 13;
    private static final int HEADER_H = 25;
    private static final int ROW_H = 22;
    private static final int ACTION_W = 46;
    private static final int ACTION_H = 20;
    private static final int BULK_W = 64;
    private static final int BULK_H = 20;
    private static final int COLLAPSE_SIZE = 20;
    private static final int NAME_COLOR = 0xFFFFFFFF;
    private static final int MUTED_COLOR = 0xFFAAAAAA;
    private static final int HOVER_COLOR = 0xA0909090;

    private static final Map<Class<?>, Memory> MEMORY = new HashMap<>();

    /** Session-only UI state so reopening a picker restores its search and collapsed groups. */
    private static final class Memory {
        String query = "";
        final Set<String> collapsedEnabled = new HashSet<>();
        final Set<String> collapsedDisabled = new HashSet<>();
    }

    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private final Set<String> selected = new HashSet<>();
    private Set<String> collapsedEnabled = new HashSet<>();
    private Set<String> collapsedDisabled = new HashSet<>();
    private Memory memory;
    private SearchQuery queryExpr = SearchQuery.parse("");
    private final Map<String, List<Entry>> sortedGroups = new LinkedHashMap<>();
    private final Set<String> knownIds = new HashSet<>();

    private List<Entry> allEntries;
    private boolean loaded;
    private String query = "";
    private EditBox search;
    private PickerList enabledList;
    private PickerList disabledList;
    private int cachedConfigVersion = -1;
    private boolean rowsDirty = true;
    private boolean closing;
    private long ignoreClicksUntil;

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
    protected void setInitialFocus() {
        if (this.search != null) this.setInitialFocus(this.search);
        else super.setInitialFocus();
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

        if (memory == null) {
            memory = MEMORY.computeIfAbsent(this.getClass(), key -> new Memory());
            query = memory.query == null ? "" : memory.query;
            collapsedEnabled = memory.collapsedEnabled;
            collapsedDisabled = memory.collapsedDisabled;
        }
        queryExpr = SearchQuery.parse(query);

        this.layout.setHeaderHeight((int) (12.0 + this.font.lineHeight + 15.0));
        LinearLayout header = this.layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(this.title, this.font));

        search = header.addChild(new EditBox(this.font, 0, 0, 200, 15, Component.empty()));
        search.setHint(Component.translatable("gui.recipebook.search_hint").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        search.setValue(query);
        search.setResponder(text -> {
            query = text == null ? "" : text.trim();
            queryExpr = SearchQuery.parse(query);
            if (memory != null) memory.query = query;
            if (enabledList != null) enabledList.setScrollAmount(0);
            if (disabledList != null) disabledList.setScrollAmount(0);
            rowsDirty = true;
        });

        enabledList = new PickerList(this.minecraft, LIST_MAX_WIDTH, 100, 36);
        disabledList = new PickerList(this.minecraft, LIST_MAX_WIDTH, 100, 36);
        this.layout.addToContents(enabledList);
        this.layout.addToContents(disabledList);

        int gap = 8;
        int available = Math.max(1, this.width - 20);
        int buttonWidth = Math.max(1, Math.min(150, (available - gap) / 2));
        LinearLayout footer = this.layout.addToFooter(LinearLayout.horizontal().spacing(gap));
        footer.addChild(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
            .width(buttonWidth).build());
        footer.addChild(Button.builder(Component.translatable("gui.done"), b -> this.saveAndClose())
            .width(buttonWidth).build());

        this.layout.visitWidgets(widget -> this.addRenderableWidget(widget));
        this.rowsDirty = true;
        this.cachedConfigVersion = -1;
        this.repositionElements();
        this.rebuildLists();
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        if (enabledList == null || disabledList == null) return;

        int listWidth = this.listWidth();
        int totalWidth = listWidth * 2 + LIST_GAP;
        int leftX = (this.width - totalWidth) / 2;
        int listY = this.layout.getHeaderHeight();
        int listHeight = this.layout.getContentHeight();

        enabledList.updateSizeAndPosition(listWidth, listHeight, leftX, listY);
        disabledList.updateSizeAndPosition(listWidth, listHeight, leftX + listWidth + LIST_GAP, listY);
    }

    private int listWidth() {
        return Math.min(LIST_MAX_WIDTH, Math.max(80, (this.width - LIST_GAP - 8) / 2));
    }

    private void rebuildLists() {
        if (enabledList == null || disabledList == null) return;

        double leftScroll = enabledList.scrollAmount();
        double rightScroll = disabledList.scrollAmount();
        enabledList.replaceEntries(buildEntries(0));
        disabledList.replaceEntries(buildEntries(1));
        enabledList.setScrollAmount(leftScroll);
        disabledList.setScrollAmount(rightScroll);
        if (enabledList.getFocused() != null) enabledList.setFocused(null);
        if (disabledList.getFocused() != null) disabledList.setFocused(null);

        rowsDirty = false;
        cachedConfigVersion = EntityListConfig.configVersion();
    }

    private List<PickerEntry> buildEntries(int side) {
        boolean enabled = side == 0;
        Set<String> collapsed = collapsedSet(side);
        boolean showHeaderButtons = query.isEmpty();
        Map<String, List<Entry>> groups = new LinkedHashMap<>();
        int total = 0;

        for (Map.Entry<String, List<Entry>> group : sortedGroups.entrySet()) {
            List<Entry> list = new ArrayList<>();

            for (Entry entry : group.getValue()) {
                if (selected.contains(entry.id()) == enabled && matches(entry)) list.add(entry);
            }

            if (list.isEmpty()) continue;
            groups.put(group.getKey(), list);
            total += list.size();
        }

        List<PickerEntry> entries = new ArrayList<>(total + groups.size() + 1);
        entries.add(new ListTitleEntry(side, total));

        for (Map.Entry<String, List<Entry>> group : groups.entrySet()) {
            String groupName = group.getKey();
            List<Entry> list = group.getValue();
            boolean isCollapsed = query.isEmpty() && collapsed.contains(groupName);
            entries.add(new HeaderEntry(side, groupName, list.size(), showHeaderButtons, isCollapsed));

            if (!isCollapsed) {
                for (Entry entry : list) entries.add(new ItemEntry(side, entry));
            }
        }

        return entries;
    }

    private void bulk(int side, String group) {
        boolean enable = side == 1;

        for (Entry entry : sortedGroups.getOrDefault(group, List.of())) {
            if (enable) selected.add(entry.id());
            else selected.remove(entry.id());
        }

        rowsDirty = true;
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

    private Set<String> collapsedSet(int side) {
        return side == 0 ? collapsedEnabled : collapsedDisabled;
    }

    private void toggleCollapsed(int side, String group) {
        if (!query.isEmpty()) return;

        Set<String> set = collapsedSet(side);

        if (!set.add(group)) set.remove(group);
        rowsDirty = true;
    }

    private void toggleEntry(int side, String id) {
        if (selected.contains(id)) selected.remove(id);
        else selected.add(id);

        rowsDirty = true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (enabledList != null && disabledList != null) {
            if (rowsDirty || cachedConfigVersion != EntityListConfig.configVersion()) rebuildLists();
        }

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private boolean matches(Entry entry) {
        return queryExpr.matches(entry.name(), entry.id(), entry.group());
    }

    /** Escape clears a non-empty search first; only an empty search closes the picker. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && search != null && !search.getValue().isEmpty()) {
            search.setValue("");
            return true;
        }

        return super.keyPressed(event);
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

    private static String fitText(Font font, String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (font.width(text) <= maxWidth) return text;

        int ellipsis = font.width("...");
        if (maxWidth <= ellipsis) return font.plainSubstrByWidth(text, maxWidth);

        return font.plainSubstrByWidth(text, maxWidth - ellipsis) + "...";
    }

    private boolean allSelected() {
        for (Entry entry : allEntries) {
            if (!selected.contains(entry.id())) return false;
        }

        return true;
    }

    private final class PickerList extends ContainerObjectSelectionList<PickerEntry> {
        PickerList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, ROW_H);
            this.centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return Math.max(80, this.width - 12);
        }

        @Override
        protected int scrollBarX() {
            return this.getRight() - 6;
        }

        boolean scrollbarAt(double x, double y) {
            return this.isOverScrollbar(x, y);
        }
    }

    private static abstract class PickerEntry extends ContainerObjectSelectionList.Entry<PickerEntry> {
    }

    private final class ListTitleEntry extends PickerEntry {
        private final Component text;

        ListTitleEntry(int side, int count) {
            this.text = Component.translatable(
                    side == 0 ? "entitylist.picker.enabled" : "entitylist.picker.disabled", count)
                .withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD);
        }

        @Override
        public int getHeight() {
            return TITLE_H;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean isHovering, float partialTick) {
            graphics.centeredText(font, this.text, this.getX() + this.getWidth() / 2, this.getContentY(), 0xFFFFFFFF);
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

    private final class HeaderEntry extends PickerEntry {
        private final int side;
        private final String group;
        private final int count;
        private final boolean showHeaderButtons;
        private final Button collapse;
        private final Button bulk;
        private final List<AbstractWidget> widgets;

        HeaderEntry(int side, String group, int count, boolean showHeaderButtons, boolean collapsed) {
            this.side = side;
            this.group = group;
            this.count = count;
            this.showHeaderButtons = showHeaderButtons;
            this.collapse = Button.builder(Component.literal(collapsed ? "+" : "-"), button -> {
                toggleCollapsed(this.side, this.group);
                button.setMessage(Component.literal(collapsedSet(this.side).contains(this.group) ? "+" : "-"));
            }).bounds(0, 0, COLLAPSE_SIZE, COLLAPSE_SIZE).build();
            this.collapse.visible = showHeaderButtons;
            this.bulk = Button.builder(bulkText(side == 0), button -> bulk(this.side, this.group))
                .bounds(0, 0, BULK_W, BULK_H).build();
            this.bulk.visible = showHeaderButtons;
            this.widgets = List.of(this.collapse, this.bulk);
        }

        @Override
        public int getHeight() {
            return HEADER_H;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean isHovering, float partialTick) {
            if (isHovering || this.isFocused()) {
                graphics.fill(this.getX() + 1, this.getY() + 1,
                    this.getX() + this.getWidth() - 1, this.getY() + this.getHeight() - 1, HOVER_COLOR);
            }

            int contentX = this.getContentX();
            int contentY = this.getContentY();

            this.collapse.setPosition(contentX, contentY);
            this.collapse.extractRenderState(graphics, mouseX, mouseY, partialTick);

            this.bulk.setPosition(this.getContentRight() - BULK_W, contentY);
            this.bulk.extractRenderState(graphics, mouseX, mouseY, partialTick);

            int labelX = contentX + (this.showHeaderButtons ? COLLAPSE_SIZE + 4 : 2);
            int labelY = contentY + 6;
            int rightLimit = this.showHeaderButtons ? this.bulk.getX() - 4 : this.getContentRight();
            int maxWidth = Math.max(0, rightLimit - labelX);
            String label = Component.translatable("entitylist.group." + this.group).getString();
            String countText = " (" + this.count + ")";

            if (font.width(label + countText) > maxWidth) {
                graphics.text(font, fitText(font, label + countText, maxWidth),
                    labelX, labelY, categoryColor(this.group), true);
            } else {
                graphics.text(font, label, labelX, labelY, categoryColor(this.group), true);
                graphics.text(font, countText, labelX + font.width(label), labelY, MUTED_COLOR, true);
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

    private final class ItemEntry extends PickerEntry {
        private final int side;
        private final Entry entry;
        private Button action;

        ItemEntry(int side, Entry entry) {
            this.side = side;
            this.entry = entry;
        }

        private Button action() {
            if (this.action == null) {
                this.action = Button.builder(actionText(this.side == 0),
                        button -> toggleEntry(this.side, this.entry.id()))
                    .bounds(0, 0, ACTION_W, ACTION_H).build();
            }
            return this.action;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean isHovering, float partialTick) {
            if (isHovering || this.isFocused()) {
                graphics.fill(this.getX() + 1, this.getY() + 1,
                    this.getX() + this.getWidth() - 1, this.getY() + this.getHeight() - 1, HOVER_COLOR);
            }

            int actionX = this.getContentRight() - ACTION_W;
            int contentY = this.getContentY();

            Button button = this.action();
            button.setPosition(actionX, contentY);
            button.extractRenderState(graphics, mouseX, mouseY, partialTick);

            int nameX = this.getContentX() + 2;
            int maxWidth = Math.max(0, actionX - 4 - nameX);
            String name = fitText(font, this.entry.name(), maxWidth);
            graphics.text(font, name, nameX, contentY + 6, NAME_COLOR, true);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.action == null ? List.of() : List.of(this.action);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.action == null ? List.of() : List.of(this.action);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (System.currentTimeMillis() < ignoreClicksUntil) return true;

        boolean searchWasFocused = search != null && search.isFocused();
        PickerList clickedList = null;
        boolean scrollbarClick = false;
        if (searchWasFocused) {
            for (PickerList list : new PickerList[]{this.enabledList, this.disabledList}) {
                if (list == null || !list.visible) continue;
                if (click.x() >= list.getX() && click.x() < list.getRight()
                    && click.y() >= list.getY() && click.y() < list.getBottom()) {
                    clickedList = list;
                    scrollbarClick = list.scrollbarAt(click.x(), click.y());
                    break;
                }
            }
        }

        boolean handled = super.mouseClicked(click, doubled);

        // Clicking plain row text should not steal focus from the search box; row buttons and
        // the scrollbar are real controls and keep the normal focus behavior.
        if (searchWasFocused && clickedList != null && !scrollbarClick && clickedList.getFocused() == null) {
            this.setDragging(false);
            this.setFocused(search);
        }

        return handled;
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
        if (parent != null) this.minecraft.gui.setScreen(parent);
        else super.onClose();
    }

    /** A screen replaced by death/disconnect still keeps the changes made so far. */
    @Override
    public void removed() {
        if (!closing) storeSelection(allSelected(), selected);

        super.removed();
    }
}
