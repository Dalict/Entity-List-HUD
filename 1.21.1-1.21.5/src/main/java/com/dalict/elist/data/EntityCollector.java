package com.dalict.elist.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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

    private final Map<Integer, Entity> others = new HashMap<>();
    private final Map<Integer, ItemEntity> items = new HashMap<>();

    private Level lastLevel;

    private Map<EntityType<?>, Integer> entityCounts = new HashMap<>();
    private Map<DropKey, Integer> dropCounts = new HashMap<>();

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

        if (rebuildCounts) rebuild();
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
        dropCounts.clear();
    }

    private void rebuild() {
        // drop entities that were removed without an unload event, they would pile up forever
        others.entrySet().removeIf(entry -> entry.getValue().isRemoved());
        items.entrySet().removeIf(entry -> entry.getValue().isRemoved());

        entityCounts.clear();
        for (Entity entity : others.values()) {
            if (entity.isRemoved()) continue;

            // Meteor shows the entity type name, custom name tags are ignored here
            entityCounts.merge(entity.getType(), 1, Integer::sum);
        }

        dropCounts.clear();
        for (ItemEntity itemEntity : items.values()) {
            if (itemEntity.isRemoved()) continue;

            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty()) continue;

            // the hover name already contains the custom name when there is one
            dropCounts.merge(new DropKey(stack.getItem(), stack.getHoverName().getString()), stack.getCount(), Integer::sum);
        }
    }

    public Map<EntityType<?>, Integer> entityCounts() {
        return entityCounts;
    }

    public Map<DropKey, Integer> dropCounts() {
        return dropCounts;
    }
}
