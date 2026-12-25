package com.dalict.elist.gui;

import com.dalict.elist.EntityListMod;
import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.util.SearchQuery;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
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

    private record BuiltEntries(List<PickerEntry> entries, int total) {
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

        enabledList = new PickerList(this.minecraft, LIST_MAX_WIDTH, 100, 36, 0);
        disabledList = new PickerList(this.minecraft, LIST_MAX_WIDTH, 100, 36, 1);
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

        enabledList.updateSizeAndPosition(listWidth, listHeight, listY);
        enabledList.setX(leftX);
        disabledList.updateSizeAndPosition(listWidth, listHeight, listY);
        disabledList.setX(leftX + listWidth + LIST_GAP);
    }

    private int listWidth() {
        return Math.min(LIST_MAX_WIDTH, Math.max(80, (this.width - LIST_GAP - 8) / 2));
    }

    private void rebuildLists() {
        if (enabledList == null || disabledList == null) return;

        double leftScroll = enabledList.currentScroll();
        double rightScroll = disabledList.currentScroll();
        BuiltEntries left = buildEntries(0);
        BuiltEntries right = buildEntries(1);
        enabledList.setTotal(left.total());
        disabledList.setTotal(right.total());
        enabledList.replaceAllEntries(left.entries());
        disabledList.replaceAllEntries(right.entries());
        enabledList.setScrollAmount(leftScroll);
        disabledList.setScrollAmount(rightScroll);
        if (enabledList.getFocused() != null) enabledList.setFocused(null);
        if (disabledList.getFocused() != null) disabledList.setFocused(null);

        rowsDirty = false;
        cachedConfigVersion = EntityListConfig.configVersion();
    }

    private BuiltEntries buildEntries(int side) {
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

        List<PickerEntry> entries = new ArrayList<>(total + groups.size());

        for (Map.Entry<String, List<Entry>> group : groups.entrySet()) {
            String groupName = group.getKey();
            List<Entry> list = group.getValue();
            boolean isCollapsed = query.isEmpty() && collapsed.contains(groupName);
            entries.add(new HeaderEntry(side, groupName, list.size(), showHeaderButtons, isCollapsed));

            if (!isCollapsed) {
                for (Entry entry : list) entries.add(new ItemEntry(side, entry));
            }
        }

        return new BuiltEntries(entries, total);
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (enabledList != null && disabledList != null) {
            if (rowsDirty || cachedConfigVersion != EntityListConfig.configVersion()) rebuildLists();
        }

        super.render(g, mouseX, mouseY, delta);
    }

    private boolean matches(Entry entry) {
        return queryExpr.matches(entry.name(), entry.id(), entry.group());
    }

    /** Escape clears a non-empty search first; only an empty search closes the picker. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && search != null && !search.getValue().isEmpty()) {
            search.setValue("");
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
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
        private final int side;
        private int total;

        PickerList(Minecraft minecraft, int width, int height, int y, int side) {
            super(minecraft, width, height, y, ROW_H);
            this.side = side;
            this.centerListVertically = false;
            if (!enableHeader()) {
                EntityListMod.LOGGER.warn("Picker header could not be enabled on this version");
            }
        }

        /**
         * 1.21.1 exposes setRenderHeader; 1.21.4 uses a constructor/private flag instead.
         * Resolve by signature/field type so one source file compiles and runs on both.
         */
        private boolean enableHeader() {
            try {
                for (Method method : AbstractSelectionList.class.getDeclaredMethods()) {
                    Class<?>[] parameters = method.getParameterTypes();
                    if (!method.isSynthetic() && parameters.length == 2
                        && parameters[0] == boolean.class && parameters[1] == int.class
                        && method.getReturnType() == void.class) {
                        method.setAccessible(true);
                        method.invoke(this, true, TITLE_H);
                        return true;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }

            List<Field> candidates = new ArrayList<>();
            for (Field field : AbstractSelectionList.class.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())
                    && field.getType() == boolean.class
                    && Modifier.isPrivate(field.getModifiers())) {
                    candidates.add(field);
                }
            }
            if (candidates.size() == 1) {
                try {
                    Field field = candidates.get(0);
                    field.setAccessible(true);
                    field.setBoolean(this, true);
                    this.headerHeight = TITLE_H;
                    if (field.getBoolean(this)) return true;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }

            this.headerHeight = 0;
            return false;
        }

        void setTotal(int total) {
            this.total = total;
        }

        @Override
        protected void renderHeader(GuiGraphics graphics, int x, int y) {
            Component text = Component.translatable(
                    this.side == 0 ? "entitylist.picker.enabled" : "entitylist.picker.disabled", this.total)
                .withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD);
            int textX = this.getX() + this.getWidth() / 2 - font.width(text) / 2;
            int textY = Math.min(this.getY() + 3, y);
            graphics.drawString(font, text, textX, textY, 0xFFFFFFFF, false);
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

        void replaceAllEntries(List<PickerEntry> entries) {
            super.replaceEntries(entries);
        }

        double currentScroll() {
            return scrollOf(this);
        }

        boolean scrollbarAt(double x, double y) {
            int barX = this.scrollBarX();
            return this.scrollbarVisible() && x >= barX && x < barX + 6
                && y >= this.getY() && y < this.getBottom();
        }
    }

    private static abstract class PickerEntry extends ContainerObjectSelectionList.Entry<PickerEntry> {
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
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean isHovering, float partialTick) {
            if (isHovering || this.isFocused()) {
                graphics.fill(left + 1, top + 1, left + width - 1, top + ROW_H - 1, HOVER_COLOR);
            }

            int contentX = left + 2;
            int contentY = top + 2;
            int contentRight = left + width - 2;

            this.collapse.setPosition(contentX, contentY);
            this.collapse.render(graphics, mouseX, mouseY, partialTick);

            this.bulk.setPosition(contentRight - BULK_W, contentY);
            this.bulk.render(graphics, mouseX, mouseY, partialTick);

            int labelX = contentX + (this.showHeaderButtons ? COLLAPSE_SIZE + 4 : 2);
            int labelY = contentY + 6;
            int rightLimit = this.showHeaderButtons ? this.bulk.getX() - 4 : contentRight;
            int maxWidth = Math.max(0, rightLimit - labelX);
            String label = Component.translatable("entitylist.group." + this.group).getString();
            String countText = " (" + this.count + ")";

            if (font.width(label + countText) > maxWidth) {
                graphics.drawString(font, fitText(font, label + countText, maxWidth),
                    labelX, labelY, categoryColor(this.group), true);
            } else {
                graphics.drawString(font, label, labelX, labelY, categoryColor(this.group), true);
                graphics.drawString(font, countText, labelX + font.width(label), labelY, MUTED_COLOR, true);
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
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean isHovering, float partialTick) {
            if (isHovering || this.isFocused()) {
                graphics.fill(left + 1, top + 1, left + width - 1, top + ROW_H - 1, HOVER_COLOR);
            }

            int contentX = left + 2;
            int contentY = top + 2;
            int contentRight = left + width - 2;
            int actionX = contentRight - ACTION_W;

            Button button = this.action();
            button.setPosition(actionX, contentY);
            button.render(graphics, mouseX, mouseY, partialTick);

            int nameX = contentX + 2;
            int maxWidth = Math.max(0, actionX - 4 - nameX);
            String name = fitText(font, this.entry.name(), maxWidth);
            graphics.drawString(font, name, nameX, contentY + 6, NAME_COLOR, true);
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (System.currentTimeMillis() < ignoreClicksUntil) return true;

        boolean searchWasFocused = search != null && search.isFocused();
        PickerList clickedList = null;
        boolean scrollbarClick = false;
        if (searchWasFocused) {
            for (PickerList list : new PickerList[]{this.enabledList, this.disabledList}) {
                if (list == null || !list.visible) continue;
                if (mouseX >= list.getX() && mouseX < list.getRight()
                    && mouseY >= list.getY() && mouseY < list.getBottom()) {
                    clickedList = list;
                    scrollbarClick = list.scrollbarAt(mouseX, mouseY);
                    break;
                }
            }
        }

        boolean handled = super.mouseClicked(mouseX, mouseY, button);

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
