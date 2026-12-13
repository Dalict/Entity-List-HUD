package com.dalict.elist.config;

import com.dalict.elist.util.PlayerSpec;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * All settings live in config/entitylist.json. The in-game screens edit this object directly and
 * call {@link #save()} when they close.
 */
public final class EntityListConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LoggerFactory.getLogger("entitylist");
    private static EntityListConfig instance = new EntityListConfig();
    private static int configVersion;
    private static boolean savePending;
    private static long lastSaveErrorLogAt;

    /** Bumped when a one-time migration has already been applied. */
    public int schemaVersion = 2;

    // hud
    public String anchor = "LEFT_MIDDLE";
    public int offsetX = 0;
    public int offsetY = 0;
    public double scale = 1.0;
    public String sort = "AUTO";
    // AUTO, TOP or BOTTOM; where player rows appear relative to the other rows
    public String playerZone = "AUTO";
    // DOWN or UP; which side of the other-row list is hidden when over the limit
    public String limitHide = "DOWN";
    // BOTH, DISTANCE, HEALTH or NONE; distance is shown as 26.0m without brackets
    public String playerSpec = "BOTH";
    public int maxPlayerLines = 10;
    public int maxOtherLines = 20;

    // sections
    public boolean showPlayers = true;
    public boolean showDrops = true;
    public boolean showEntities = true;

    // master switch: OFF disables the whole mod, ON enables the HUD switch and the H screen
    public String master = "ON";
    // HUD switch: OFF only hides the HUD, the H screen still works
    public boolean hudEnabled = true;

    // screens in which the hud keeps rendering, MiniHUD defaults: chat yes, containers no
    public boolean showInChat = true;
    public boolean showInInventory = false;

    // colors, RRGGBB
    public String playerColor = "FFFFFF";
    public String friendlyColor = "55FF55";
    public String hostileColor = "FF5555";
    public String otherColor = "AA55FF";
    public String dropsColor = "FFFF55";
    public String countColor = "FFFFFF";
    public String bracketColor = "FFFFFF";
    public String healthHighColor = "55FF55";
    public String healthMediumColor = "FFAA00";
    public String healthLowColor = "FF5555";
    public String distanceColor = "AAAAAA";
    public String hiddenHintColor = "AAAAAA";
    // use the Meteor Nametags red -> yellow -> green gradient instead of distanceColor
    public boolean distanceDynamicColor = true;

    // animation
    public boolean animate = true;
    public int animationDurationMs = 500;
    public int slidePixels = 16;

    // misc
    public boolean shadow = true;
    public String countStyle = "x3";
    public boolean hideOnDebug = true;

    // advanced
    public boolean tickCache = true;
    // the "remaining N, press [H]" line under the hud list
    public boolean showHiddenHint = true;

    // full list
    public boolean keepFreeze = false;
    public boolean showDisabled = false;

    // empty list plus "all" true means everything, an empty list with "all" false means nothing
    public List<String> selectedEntities = new ArrayList<>();
    public List<String> selectedDrops = new ArrayList<>();
    public boolean allEntities = true;
    public boolean allDrops = true;

    private EntityListConfig() {
    }

    public static EntityListConfig get() {
        return instance;
    }

    public static void load() {
        Path path = path();

        if (!Files.exists(path)) {
            save();
            return;
        }

        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            boolean legacy = !hasSchemaVersion(json);
            EntityListConfig loaded = GSON.fromJson(json, EntityListConfig.class);
            if (loaded == null) {
                LOGGER.warn("Config {} is empty or null, keeping defaults", path);
                backupBroken(path);
                return;
            }

            if (loaded.selectedEntities == null) loaded.selectedEntities = new ArrayList<>();
            if (loaded.selectedDrops == null) loaded.selectedDrops = new ArrayList<>();

            // Migration must run exactly once. Older files had no schemaVersion; newer
            // files may legitimately contain all=true together with a non-empty list.
            if (legacy) {
                // old files only had the list: a non-empty list was a real selection
                if (loaded.allEntities && !loaded.selectedEntities.isEmpty()) loaded.allEntities = false;
                if (loaded.allDrops && !loaded.selectedDrops.isEmpty()) loaded.allDrops = false;

                // the old default blue is now purple
                if ("55AAFF".equals(loaded.otherColor)) loaded.otherColor = "AA55FF";
            }

            loaded.schemaVersion = 2;
            loaded.sort = normalizeSort(loaded.sort);
            loaded.playerZone = normalizePlayerZone(loaded.playerZone);
            loaded.limitHide = normalizeLimitHide(loaded.limitHide);

            loaded.playerColor = normalizeColor(loaded.playerColor, "FFFFFF");
            loaded.friendlyColor = normalizeColor(loaded.friendlyColor, "55FF55");
            loaded.hostileColor = normalizeColor(loaded.hostileColor, "FF5555");
            loaded.otherColor = normalizeColor(loaded.otherColor, "AA55FF");
            loaded.dropsColor = normalizeColor(loaded.dropsColor, "FFFF55");
            loaded.countColor = normalizeColor(loaded.countColor, "FFFFFF");
            loaded.bracketColor = normalizeColor(loaded.bracketColor, "FFFFFF");
            loaded.healthHighColor = normalizeColor(loaded.healthHighColor, "55FF55");
            loaded.healthMediumColor = normalizeColor(loaded.healthMediumColor, "FFAA00");
            loaded.healthLowColor = normalizeColor(loaded.healthLowColor, "FF5555");
            loaded.distanceColor = normalizeColor(loaded.distanceColor, "AAAAAA");
            loaded.hiddenHintColor = normalizeColor(loaded.hiddenHintColor, "AAAAAA");

            // the master switch only has ON and OFF now
            if (!"ON".equals(loaded.master) && !"OFF".equals(loaded.master)) loaded.master = "ON";

            loaded.playerSpec = PlayerSpec.parse(loaded.playerSpec).name();

            // keep manual config edits inside the same ranges the settings screen uses
            loaded.scale = clampDouble(loaded.scale, 0.5, 2.0, 1.0);
            loaded.offsetX = clampInt(loaded.offsetX, -4096, 4096);
            loaded.offsetY = clampInt(loaded.offsetY, -4096, 4096);
            loaded.maxPlayerLines = clampInt(loaded.maxPlayerLines, 0, 100);
            loaded.maxOtherLines = clampInt(loaded.maxOtherLines, 0, 200);
            loaded.animationDurationMs = clampInt(loaded.animationDurationMs, 50, 3000);
            loaded.slidePixels = clampInt(loaded.slidePixels, 0, 128);

            instance = loaded;
        } catch (Exception e) {
            LOGGER.warn("Failed to load {}, keeping defaults", path, e);
            backupBroken(path);
        }
    }

    private static boolean hasSchemaVersion(String json) {
        try {
            JsonElement element = JsonParser.parseString(json);
            if (!element.isJsonObject()) return false;

            JsonObject object = element.getAsJsonObject();
            return object.has("schemaVersion") && !object.get("schemaVersion").isJsonNull();
        } catch (Exception e) {
            return false;
        }
    }

    private static void backupBroken(Path path) {
        try {
            if (!Files.exists(path) || Files.size(path) == 0) return;

            Path backup = path.resolveSibling(path.getFileName() + ".broken");
            Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Saved a copy of the broken config to {}", backup);
        } catch (IOException e) {
            LOGGER.warn("Could not back up the broken config", e);
        }
    }

    /** @return true when the file was written successfully. */
    public static boolean save() {
        configVersion++;

        Path path = path();
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");

        try {
            Files.createDirectories(path.getParent());
            Files.writeString(temp, GSON.toJson(instance), StandardCharsets.UTF_8);

            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }

            savePending = false;
            return true;
        } catch (Exception e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
            }

            savePending = true;

            long now = System.currentTimeMillis();
            if (now - lastSaveErrorLogAt >= 5000) {
                LOGGER.warn("Failed to save config to {}", path, e);
                lastSaveErrorLogAt = now;
            }

            return false;
        }
    }

    /** True when a previous save failed and should be retried by the tick loop. */
    public static boolean isSavePending() {
        return savePending;
    }

    /** Increments whenever the config is saved, used to invalidate render caches. */
    public static int configVersion() {
        return configVersion;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("entitylist.json");
    }

    public int color(String hex, int fallback) {
        if (hex == null) return fallback;

        try {
            int rgb = Integer.parseInt(hex.replace("#", "").trim(), 16) & 0xFFFFFF;
            return 0xFF000000 | rgb;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String normalizeSort(String value) {
        if ("LONGEST_TOP".equals(value) || "LONGEST_BOTTOM".equals(value)) return value;

        return "AUTO";
    }

    private static String normalizePlayerZone(String value) {
        if ("TOP".equals(value) || "BOTTOM".equals(value)) return value;

        return "AUTO";
    }

    private static String normalizeLimitHide(String value) {
        return "UP".equals(value) ? "UP" : "DOWN";
    }

    private static String normalizeColor(String value, String fallback) {
        if (value == null) return fallback;

        String hex = value.replace("#", "").trim().toUpperCase(java.util.Locale.ROOT);

        return hex.matches("[0-9A-F]{6}") ? hex : fallback;
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) return fallback;

        return Math.max(min, Math.min(max, value));
    }
}
