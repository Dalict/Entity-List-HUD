package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class EntityPickerScreen extends PickerScreen {
    private final Screen parent;

    public EntityPickerScreen(Screen parent) {
        super(Component.translatable("entitylist.setting.pickEntities"));

        this.parent = parent;
    }

    @Override
    protected List<Entry> entries() {
        List<Entry> out = new ArrayList<>();

        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (key == null) continue;
            if (key.getNamespace().equals("minecraft") && key.getPath().equals("player")) continue;
            // Item entities are drops, not rows in the entity section; selecting "Item" here
            // would have no effect.
            if (key.getNamespace().equals("minecraft") && key.getPath().equals("item")) continue;

            out.add(new Entry(key.toString(), type.getDescription().getString(), group(type)));
        }

        return out;
    }

    private static String group(EntityType<?> type) {
        MobCategory category = type.getCategory();
        if (category == null) return "other";

        return switch (category) {
            case MONSTER -> "hostile";
            case CREATURE, AMBIENT, AXOLOTLS, WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE -> "friendly";
            default -> "other";
        };
    }

    @Override
    protected boolean loadAll() {
        return EntityListConfig.get().allEntities;
    }

    @Override
    protected List<String> savedSelection() {
        return EntityListConfig.get().selectedEntities;
    }

    @Override
    protected void storeSelection(boolean all, Set<String> values) {
        EntityListConfig cfg = EntityListConfig.get();
        cfg.allEntities = all;
        cfg.selectedEntities = all ? new ArrayList<>() : new ArrayList<>(values);
        EntityListConfig.save();
    }

    @Override
    protected Screen parent() {
        return parent;
    }
}
