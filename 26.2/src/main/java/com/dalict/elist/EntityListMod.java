package com.dalict.elist;

import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.data.EntityCollector;
import com.dalict.elist.gui.FullListScreen;
import com.dalict.elist.hud.EntityListHud;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EntityListMod implements ClientModInitializer {
    public static final String MOD_ID = "entitylist";
    public static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(MOD_ID, "list");
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final KeyMapping.Category KEY_CATEGORY =
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    public static final KeyMapping OPEN_LIST = new KeyMapping(
        "key.entitylist.open",
        InputConstants.Type.KEYSYM,
        InputConstants.KEY_H,
        KEY_CATEGORY
    );

    /** Unbound by default, toggles the HUD without disabling the H screen. */
    public static final KeyMapping TOGGLE_HUD = new KeyMapping(
        "key.entitylist.hud",
        InputConstants.Type.KEYSYM,
        InputConstants.UNKNOWN.getValue(),
        KEY_CATEGORY
    );

    private static EntityCollector collector;
    private static boolean configDirty;
    private static long configSavedAt;
    private static long tickVersion;

    @Override
    public void onInitializeClient() {
        EntityListConfig.load();

        collector = new EntityCollector();

        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (level == Minecraft.getInstance().level) collector.onLoad(entity);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (level == Minecraft.getInstance().level) collector.onUnload(entity);
        });

        KeyMappingHelper.registerKeyMapping(OPEN_LIST);
        KeyMappingHelper.registerKeyMapping(TOGGLE_HUD);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickVersion++;

            EntityListConfig cfg = EntityListConfig.get();
            boolean masterOn = !"OFF".equals(cfg.master);

            FullListScreen.onClientLevelChanged(client.level);

            if (collector != null) collector.tick(client, masterOn);
            FullListScreen.tickFrozenList(client);

            while (OPEN_LIST.consumeClick()) {
                if (client.gui.screen() == null) openList(client);
            }

            while (TOGGLE_HUD.consumeClick()) {
                if (client.gui.screen() == null) {
                    if (masterOn) {
                        cfg.hudEnabled = !cfg.hudEnabled;
                        configDirty = true;
                    } else {
                        hint(client);
                    }
                }
            }

            // debounce disk writes; retry a failed write once a second
            if ((configDirty || EntityListConfig.isSavePending())
                && System.currentTimeMillis() - configSavedAt >= 1000) {
                if (EntityListConfig.save()) configDirty = false;
                configSavedAt = System.currentTimeMillis();
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (configDirty || EntityListConfig.isSavePending()) EntityListConfig.save();
        });

        HudElementRegistry.addLast(HUD_ID, new EntityListHud());

        LOGGER.info("EntityList loaded");
    }

    private static void openList(Minecraft client) {
        client.gui.setScreen(new FullListScreen());
    }

    private static void hint(Minecraft client) {
        client.gui.hud.setOverlayMessage(Component.translatable("entitylist.master.disabled"), false);
    }

    public static EntityCollector collector() {
        return collector;
    }

    /** Increments once per client tick, used by the optional tick level caches. */
    public static long tickVersion() {
        return tickVersion;
    }
}
