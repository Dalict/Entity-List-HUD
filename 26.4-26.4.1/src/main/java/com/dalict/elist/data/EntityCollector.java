package com.dalict.elist.data;

import com.dalict.elist.util.DistanceFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * Keeps the entities the client currently knows about and rebuilds the per type counts once a
 * tick, so the hud never has to walk the world while drawing.
 */
public class EntityCollector {
    /** Item plus the name shown on the stack, same grouping Meteor uses. */
    public record DropKey(Item item, String name) {
    }

    /** One named entity group: the real entity type keeps category colours and selection ids. */
    public record NamedEntityKey(EntityType<?> type, String name) {
    }

    /** Closest tracked entity of a group and its position. */
    public record Nearest(double x, double y, double z, double distance) {
    }

    private final Map<Integer, Entity> others = new HashMap<>();
    private final Map<Integer, ItemEntity> items = new HashMap<>();

    private Level lastLevel;

    private Map<EntityType<?>, Integer> entityCounts = new HashMap<>();
    private Map<EntityType<?>, Integer> unnamedEntityCounts = new HashMap<>();
    private Map<NamedEntityKey, Integer> namedEntityCounts = new HashMap<>();
    private Map<DropKey, Integer> dropCounts = new HashMap<>();
    private Map<EntityType<?>, Nearest> entityNearest = new HashMap<>();
    private Map<NamedEntityKey, Nearest> namedEntityNearest = new HashMap<>();
    private Map<DropKey, Nearest> dropNearest = new HashMap<>();

    public void onLoad(Entity entity) {
        if (entity instanceof ItemEntity item) {
            items.put(entity.getId(), item);
        } else if (!(entity instanceof Player)) {
            others.put(entity.getId(), entity);
        }
    }

    public void onUnload(Entity entity) {
        items.remove(entity.getId());
        others.remove(entity.getId());
    }

    public void tick(Minecraft client) {
        tick(client, true);
    }

    /**
     * Handles level changes even when the master switch is off, so old levels and their entities
     * are not kept alive. Count rebuilding can be skipped while the mod is paused.
     */
    public void tick(Minecraft client, boolean rebuildCounts) {
        if (client.level != lastLevel) {
            lastLevel = client.level;
            clearMaps();
            repopulate(client.level);
        }

        if (rebuildCounts) rebuild(client);
    }

    private void repopulate(ClientLevel level) {
        if (level == null) return;

        for (Entity entity : level.entitiesForRendering()) {
            onLoad(entity);
        }
    }

    private void clearMaps() {
        others.clear();
        items.clear();
        entityCounts.clear();
        unnamedEntityCounts.clear();
        namedEntityCounts.clear();
        dropCounts.clear();
        entityNearest.clear();
        namedEntityNearest.clear();
        dropNearest.clear();
    }

    private void rebuild(Minecraft client) {
        // drop entities that were removed without an unload event, they would pile up forever
        others.entrySet().removeIf(entry -> entry.getValue().isRemoved());
        items.entrySet().removeIf(entry -> entry.getValue().isRemoved());

        entityCounts.clear();
        unnamedEntityCounts.clear();
        namedEntityCounts.clear();
        entityNearest.clear();
        namedEntityNearest.clear();
        for (Entity entity : others.values()) {
            if (entity.isRemoved()) continue;

            EntityType<?> type = entity.getType();
            entityCounts.merge(type, 1, Integer::sum);
            updateNearest(this.entityNearest, type, entity, client);

            Component customName = entity.getCustomName();
            String name = customName == null ? "" : customName.getString();

            if (name.isEmpty()) {
                unnamedEntityCounts.merge(type, 1, Integer::sum);
            } else {
                NamedEntityKey key = new NamedEntityKey(type, name);
                namedEntityCounts.merge(key, 1, Integer::sum);
                updateNearest(this.namedEntityNearest, key, entity, client);
            }
        }

        dropCounts.clear();
        dropNearest.clear();
        for (ItemEntity itemEntity : items.values()) {
            if (itemEntity.isRemoved()) continue;

            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty()) continue;

            // the hover name already contains the custom name when there is one
            DropKey key = new DropKey(stack.getItem(), stack.getHoverName().getString());
            dropCounts.merge(key, stack.getCount(), Integer::sum);
            updateNearest(this.dropNearest, key, itemEntity, client);
        }
    }

    private static <K> void updateNearest(Map<K, Nearest> map, K key, Entity entity, Minecraft client) {
        double distance = client == null ? 0 : DistanceFormat.entityDistance(client, entity);
        Nearest current = map.get(key);

        if (current == null || distance < current.distance()) {
            map.put(key, new Nearest(entity.getX(), entity.getY(), entity.getZ(), distance));
        }
    }

    public Map<EntityType<?>, Integer> entityCounts() {
        return entityCounts;
    }

    /** Counts for entities without a custom name, used when custom names are displayed. */
    public Map<EntityType<?>, Integer> unnamedEntityCounts() {
        return unnamedEntityCounts;
    }

    /** Counts grouped by custom name, used when custom names are displayed. */
    public Map<NamedEntityKey, Integer> namedEntityCounts() {
        return namedEntityCounts;
    }

    public Map<DropKey, Integer> dropCounts() {
        return dropCounts;
    }

    public Map<EntityType<?>, Nearest> entityNearest() {
        return entityNearest;
    }

    public Map<NamedEntityKey, Nearest> namedEntityNearest() {
        return namedEntityNearest;
    }

    public Map<DropKey, Nearest> dropNearest() {
        return dropNearest;
    }
}
