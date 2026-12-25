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

/**
 * Optional integration: config button and ModMenu update checking through Modrinth.
 * Nothing references this class unless ModMenu is installed and asks for it.
 */
public class ModMenuIntegration implements ModMenuApi {
    private static final String PROJECT_ID = "entity-list-hud";
    private static final String PROJECT_URL = "https://modrinth.com/project/" + PROJECT_ID;
    private static final String SOURCE_URL = "https://github.com/Dalict/Entity-List-HUD";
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
                .header("User-Agent", "Dalict/EntityListHUD/" + current + " (" + SOURCE_URL + ")")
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
        return FabricLoader.getInstance().getModContainer("minecraft")
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("");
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
        return compareVersions(first, second) == 0;
    }

    private static boolean isNewer(String candidate, String current) {
        return compareVersions(candidate, current) > 0;
    }

    private record ParsedVersion(List<Integer> core, List<String> preRelease) {
    }

    private static int compareVersions(String first, String second) {
        ParsedVersion left = parseVersion(first);
        ParsedVersion right = parseVersion(second);

        int core = compareCore(left.core(), right.core());
        if (core != 0) return core;

        boolean leftPre = !left.preRelease().isEmpty();
        boolean rightPre = !right.preRelease().isEmpty();

        // Without a pre-release suffix the version is the final release, which is newer than
        // any pre-release of the same core version (1.3.9 > 1.3.9-beta.1).
        if (!leftPre && !rightPre) return 0;
        if (!leftPre) return 1;
        if (!rightPre) return -1;

        int count = Math.max(left.preRelease().size(), right.preRelease().size());
        for (int i = 0; i < count; i++) {
            if (i >= left.preRelease().size()) return -1;
            if (i >= right.preRelease().size()) return 1;

            int result = comparePrereleasePart(left.preRelease().get(i), right.preRelease().get(i));
            if (result != 0) return result;
        }

        return 0;
    }

    private static ParsedVersion parseVersion(String version) {
        List<Integer> core = new ArrayList<>();
        List<String> preRelease = new ArrayList<>();
        if (version == null) return new ParsedVersion(core, preRelease);

        String value = version.trim();
        if (value.startsWith("v") || value.startsWith("V")) value = value.substring(1);

        // Build metadata does not affect precedence.
        int plus = value.indexOf('+');
        if (plus >= 0) value = value.substring(0, plus);

        String pre = "";
        int dash = value.indexOf('-');
        if (dash >= 0) {
            pre = value.substring(dash + 1);
            value = value.substring(0, dash);
        }

        int start = -1;
        for (int i = 0; i <= value.length(); i++) {
            boolean digit = i < value.length() && Character.isDigit(value.charAt(i));
            if (digit && start < 0) {
                start = i;
            } else if (!digit && start >= 0) {
                try {
                    core.add(Integer.parseInt(value.substring(start, i)));
                } catch (NumberFormatException ignored) {
                    // an absurdly large segment cannot come from a real version number
                }
                start = -1;
            }
        }

        if (!pre.isEmpty()) {
            for (String part : pre.split("\\.")) {
                if (!part.isEmpty()) preRelease.add(part);
            }
        }

        return new ParsedVersion(core, preRelease);
    }

    private static int compareCore(List<Integer> left, List<Integer> right) {
        for (int i = 0; i < Math.max(left.size(), right.size()); i++) {
            int a = i < left.size() ? left.get(i) : 0;
            int b = i < right.size() ? right.get(i) : 0;

            if (a != b) return Integer.compare(a, b);
        }

        return 0;
    }

    private static int comparePrereleasePart(String left, String right) {
        boolean leftNumeric = isNumeric(left);
        boolean rightNumeric = isNumeric(right);

        if (leftNumeric && rightNumeric) {
            try {
                return Integer.compare(Integer.parseInt(left), Integer.parseInt(right));
            } catch (NumberFormatException ignored) {
                return left.compareTo(right);
            }
        }

        // Numeric identifiers have lower precedence than non-numeric ones.
        if (leftNumeric) return -1;
        if (rightNumeric) return 1;
        return left.compareTo(right);
    }

    private static boolean isNumeric(String text) {
        if (text.isEmpty()) return false;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) return false;
        }
        return true;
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
