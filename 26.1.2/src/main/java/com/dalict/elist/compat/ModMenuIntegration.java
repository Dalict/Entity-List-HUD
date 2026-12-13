package com.dalict.elist.compat;

import com.dalict.elist.EntityListMod;
import com.dalict.elist.gui.MainConfigScreen;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.terraformersmc.modmenu.api.UpdateChannel;
import com.terraformersmc.modmenu.api.UpdateChecker;
import com.terraformersmc.modmenu.api.UpdateInfo;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Optional integration: config button and ModMenu update checking through Modrinth.
 * Nothing references this class unless ModMenu is installed and asks for it.
 */
public class ModMenuIntegration implements ModMenuApi {
    private static final String PROJECT_ID = "entity-list-hud";
    private static final String PROJECT_URL = "https://modrinth.com/project/" + PROJECT_ID;
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return MainConfigScreen::new;
    }

    @Override
    public UpdateChecker getUpdateChecker() {
        return this::checkForUpdates;
    }

    private UpdateInfo checkForUpdates() {
        try {
            String current = currentVersion();
            String minecraft = currentMinecraftVersion();
            String url = "https://api.modrinth.com/v2/project/" + PROJECT_ID + "/version?loaders="
                + encode("[\"fabric\"]");

            if (!minecraft.isBlank()) {
                url += "&game_versions=" + encode("[\"" + minecraft + "\"]");
            }

            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("User-Agent", "Dalict/EntityListHUD/" + current
                    + " (https://github.com/Dalict/Minecraft-EntityListHUD)")
                .GET()
                .build();

            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() != 200) {
                EntityListMod.LOGGER.warn("Modrinth update check failed: HTTP {}", response.statusCode());
                return null;
            }

            JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
            JsonObject best = null;
            String bestNumber = null;

            for (JsonElement element : versions) {
                if (!element.isJsonObject()) continue;

                JsonObject version = element.getAsJsonObject();
                if (!hasString(version, "loaders", "fabric")) continue;
                if (!minecraft.isBlank() && !hasString(version, "game_versions", minecraft)) continue;

                String number = string(version, "version_number");
                if (number == null) continue;

                if (best == null || isNewer(number, bestNumber)
                    || (sameVersion(number, bestNumber) && newerDate(version, best))) {
                    best = version;
                    bestNumber = number;
                }
            }

            if (best == null || bestNumber == null || !isNewer(bestNumber, current)) return null;

            String id = string(best, "id");
            if (id == null) return null;

            UpdateChannel channel = channel(string(best, "version_type"));
            String download = PROJECT_URL + "/version/" + id;
            String message = current + " -> " + bestNumber;

            return new UpdateInfo() {
                @Override
                public boolean isUpdateAvailable() {
                    return true;
                }

                @Override
                public Component getUpdateMessage() {
                    return Component.literal(message);
                }

                @Override
                public String getDownloadLink() {
                    return download;
                }

                @Override
                public UpdateChannel getUpdateChannel() {
                    return channel;
                }
            };
        } catch (Exception e) {
            EntityListMod.LOGGER.warn("Modrinth update check failed", e);
            return null;
        }
    }

    private static String currentVersion() {
        return FabricLoader.getInstance().getModContainer(EntityListMod.MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("0");
    }

    private static String currentMinecraftVersion() {
        try {
            String name = SharedConstants.getCurrentVersion().name();
            if (!name.isBlank()) return name;
        } catch (Throwable ignored) {
        }

        return FabricLoader.getInstance().getModContainer("minecraft")
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("26.3");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static boolean hasString(JsonObject object, String key, String value) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonArray()) return false;

        for (JsonElement item : element.getAsJsonArray()) {
            if (item.isJsonPrimitive() && value.equalsIgnoreCase(item.getAsString())) return true;
        }

        return false;
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);

        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static boolean newerDate(JsonObject candidate, JsonObject current) {
        String candidateDate = string(candidate, "date_published");
        String currentDate = string(current, "date_published");

        return candidateDate != null && (currentDate == null || candidateDate.compareTo(currentDate) > 0);
    }

    private static boolean sameVersion(String first, String second) {
        return !isNewer(first, second) && !isNewer(second, first);
    }

    private static boolean isNewer(String candidate, String current) {
        List<Integer> left = numbers(candidate);
        List<Integer> right = numbers(current);

        for (int i = 0; i < Math.max(left.size(), right.size()); i++) {
            int a = i < left.size() ? left.get(i) : 0;
            int b = i < right.size() ? right.get(i) : 0;

            if (a != b) return a > b;
        }

        return false;
    }

    private static List<Integer> numbers(String version) {
        List<Integer> numbers = new ArrayList<>();
        if (version == null) return numbers;

        // build metadata does not make a version newer
        int plus = version.indexOf('+');
        if (plus >= 0) version = version.substring(0, plus);

        Matcher matcher = NUMBER.matcher(version);
        while (matcher.find()) {
            try {
                numbers.add(Integer.parseInt(matcher.group()));
            } catch (NumberFormatException ignored) {
                // an absurdly large segment cannot come from a real version number
            }
        }

        return numbers;
    }

    private static UpdateChannel channel(String type) {
        if (type == null) return UpdateChannel.RELEASE;

        return switch (type.toLowerCase(Locale.ROOT)) {
            case "alpha" -> UpdateChannel.ALPHA;
            case "beta" -> UpdateChannel.BETA;
            default -> UpdateChannel.RELEASE;
        };
    }
}
