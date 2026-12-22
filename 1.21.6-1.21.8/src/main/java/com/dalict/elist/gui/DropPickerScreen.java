package com.dalict.elist.gui;

import com.dalict.elist.config.EntityListConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class DropPickerScreen extends PickerScreen {
    private final Screen parent;

    public DropPickerScreen(Screen parent) {
        super(Component.translatable("entitylist.setting.pickDrops"));

        this.parent = parent;
    }

    @Override
    protected List<Entry> entries() {
        List<Entry> out = new ArrayList<>();

        for (Item item : BuiltInRegistries.ITEM) {
            if (item == net.minecraft.world.item.Items.AIR) continue;

            ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
            if (key == null) continue;

            // Use the item description key directly: on the title screen (Mod Menu -> settings)
            // item components are not bound yet, so constructing an ItemStack there would throw.
            out.add(new Entry(key.toString(), Component.translatable(item.getDescriptionId()).getString(), "drops"));
        }

        return out;
    }

    @Override
    protected boolean loadAll() {
        return EntityListConfig.get().allDrops;
    }

    @Override
    protected List<String> savedSelection() {
        return EntityListConfig.get().selectedDrops;
    }

    @Override
    protected void storeSelection(boolean all, Set<String> values) {
        EntityListConfig cfg = EntityListConfig.get();
        cfg.allDrops = all;
        cfg.selectedDrops = all ? new ArrayList<>() : new ArrayList<>(values);
        EntityListConfig.save();
    }

    @Override
    protected Screen parent() {
        return parent;
    }
}
