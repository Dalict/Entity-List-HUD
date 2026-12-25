package com.dalict.elist.util;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Small shared search parser for the full-screen list and the entity/drop pickers.
 *
 * <p>Whitespace separates terms and every term must match. Plain terms match the visible name
 * or the registry id, {@code #group} matches a category, {@code @namespace} matches the
 * namespace of the registry id, and a leading {@code -} or {@code !} excludes matches.</p>
 */
public final class SearchQuery {
    private final List<String> terms = new ArrayList<>();
    private final List<String> excludes = new ArrayList<>();
    private final List<String> groups = new ArrayList<>();
    private final List<String> namespaces = new ArrayList<>();

    private SearchQuery() {
    }

    public static SearchQuery parse(String raw) {
        SearchQuery query = new SearchQuery();
        if (raw == null) return query;

        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return query;

        for (String token : normalized.split("\\s+")) {
            if (token.isEmpty()) continue;

            char first = token.charAt(0);
            if (token.length() > 1 && first == '#') {
                query.groups.add(token.substring(1));
            } else if (token.length() > 1 && first == '@') {
                query.namespaces.add(token.substring(1));
            } else if (token.length() > 1 && (first == '-' || first == '!')) {
                query.excludes.add(token.substring(1));
            } else {
                query.terms.add(token);
            }
        }

        return query;
    }

    public boolean isEmpty() {
        return this.terms.isEmpty() && this.excludes.isEmpty()
            && this.groups.isEmpty() && this.namespaces.isEmpty();
    }

    public boolean matches(String name, String id, String groupKey) {
        if (this.isEmpty()) return true;

        String lowerName = name == null ? "" : name.toLowerCase(Locale.ROOT);
        String lowerId = id == null ? "" : id.toLowerCase(Locale.ROOT);

        for (String term : this.terms) {
            if (!lowerName.contains(term) && !lowerId.contains(term)) return false;
        }

        for (String exclude : this.excludes) {
            if (lowerName.contains(exclude) || lowerId.contains(exclude)) return false;
        }

        if (!this.namespaces.isEmpty()) {
            int colon = lowerId.indexOf(':');
            String namespace = colon >= 0 ? lowerId.substring(0, colon) : "";

            for (String wanted : this.namespaces) {
                if (!namespace.equals(wanted)) return false;
            }
        }

        if (!this.groups.isEmpty()) {
            String lowerGroup = groupKey == null ? "" : groupKey.toLowerCase(Locale.ROOT);
            String groupLabel = groupKey == null ? ""
                : Component.translatable("entitylist.group." + groupKey).getString().toLowerCase(Locale.ROOT);

            for (String wanted : this.groups) {
                if (!lowerGroup.contains(wanted) && !groupLabel.contains(wanted)) return false;
            }
        }

        return true;
    }
}
