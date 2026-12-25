package com.dalict.elist.hud;

import com.dalict.elist.EntityListMod;
import com.dalict.elist.config.EntityListConfig;
import com.dalict.elist.data.EntityCollector;
import com.dalict.elist.util.DistanceFormat;
import com.dalict.elist.util.HealthFormat;
import com.dalict.elist.util.PlayerSpec;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The list itself. Layout is built from the counts the collector refreshes once a tick, optionally
 * reusing that build for the rest of the tick, so walking the world never happens while drawing.
 */
public class EntityListHud implements HudElement {
    /** Same spacing the F3 debug screen keeps between its text and the screen edge. */
    public static final int EDGE_PADDING = 2;

    private static final String MORE_KEY = "more";

    private record Seg(String text, int color) {
    }

    private record PlayerColors(int name, int healthHigh, int healthMedium, int healthLow, int distance,
                                boolean distanceDynamic) {
    }

    private record Line(String key, List<Seg> segs, int width, int slotWidth, int sortWidth,
                        String sortName, boolean countLine, boolean exiting, double playerDistance) {
        Line(String key, List<Seg> segs, int width) {
            this(key, segs, width, width, width, key, false, false, 0);
        }

        Line(String key, List<Seg> segs, int width, int sortWidth, String sortName, boolean countLine) {
            this(key, segs, width, width, sortWidth, sortName, countLine, false, 0);
        }
    }

    private record BuildResult(List<Line> players, List<Line> section, Set<String> present, int hidden) {
    }

    private static final class Anim {
        Line line;
        /** 0 = fully visible, 1 = fully faded/slid out. Reversal moves this continuously. */
        float hidden = 1;
        long updatedAt;
        boolean leaving;
    }

    private final Map<String, Anim> animations = new HashMap<>();
    /** Keys present in the world on the previous state, including rows hidden by config or limits. */
    private final Set<String> presentBefore = new HashSet<>();
    private net.minecraft.world.level.Level lastLevel;
    private long cachedTick = Long.MIN_VALUE;
    private int cachedConfigVersion = -1;
    private BuildResult cachedBuild;
    private boolean animationBaseline = true;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || mc.level == null) {
            lastLevel = null;
            cachedBuild = null;
            clearAnimations();
            return;
        }

        // level changes must be handled even while the hud is hidden or the master switch is off,
        // otherwise the old ClientLevel stays referenced and the collector keeps stale entities
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            cachedBuild = null;
            clearAnimations();
        }

        if (mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden) {
            clearAnimations();
            return;
        }

        EntityListConfig cfg = EntityListConfig.get();
        String master = cfg.master == null ? "ON" : cfg.master;

        if ("OFF".equals(master)) {
            clearAnimations();
            return;
        }

        if (!cfg.hudEnabled) {
            clearAnimations();
            return;
        }

        // Keep the HUD visible in chat, but hide it in containers and every other screen.
        Screen screen = mc.gui.screen();
        if (screen != null && !(screen instanceof ChatScreen)) {
            clearAnimations();
            return;
        }

        if (cfg.hideOnDebug && mc.debugEntries.isOverlayVisible()) {
            clearAnimations();
            return;
        }

        Font font = mc.font;
        Anchor anchor = Anchor.parse(cfg.anchor);

        long tick = EntityListMod.tickVersion();
        BuildResult built;

        if (cfg.tickCache && cachedBuild != null && cachedTick == tick
            && cachedConfigVersion == EntityListConfig.configVersion()) {
            built = cachedBuild;
        } else {
            built = buildLines(mc, cfg, font);
            cachedBuild = built;
            cachedTick = tick;
            cachedConfigVersion = EntityListConfig.configVersion();
        }

        long now = System.currentTimeMillis();
        int duration = Math.max(1, cfg.animationDurationMs);

        List<Line> players = built.players();
        List<Line> section = built.section();

        // the drops/entities section and player rows animate independently; the hidden hint is static
        Set<String> activeSection = new HashSet<>();
        for (int i = 0; i < section.size(); i++) {
            Line line = section.get(i);
            activeSection.add(line.key());

            Anim anim = animations.get(line.key());
            if (anim == null) {
                anim = new Anim();
                if (presentBefore.contains(line.key())) anim.hidden = 0f;
                anim.updatedAt = now;
                animations.put(line.key(), anim);
            } else if (anim.leaving) {
                // Reverse from the current fade/slide progress instead of restarting at zero.
                anim.leaving = false;
                anim.updatedAt = now;
            }

            anim.line = line;
        }

        Set<String> activePlayers = new HashSet<>();
        for (int i = 0; i < players.size(); i++) {
            Line line = players.get(i);
            activePlayers.add(line.key());

            Anim anim = animations.get(line.key());
            if (anim == null) {
                anim = new Anim();
                if (presentBefore.contains(line.key())) anim.hidden = 0f;
                anim.updatedAt = now;
                animations.put(line.key(), anim);
            } else if (anim.leaving) {
                // Player rows keep their last distance and reverse from their current state too.
                anim.leaving = false;
                anim.updatedAt = now;
            }

            // the line keeps the distance it had on the last frame before the player disappears
            anim.line = line;
        }

        presentBefore.clear();
        presentBefore.addAll(built.present());

        if (!cfg.animate) {
            clearAnimations();
        } else {
            if (animationBaseline) {
                // Coming back from a hidden HUD (inventory, F1, chat, menus) or joining a world
                // shows the whole list immediately, including player rows, instead of fading in.
                for (Anim anim : animations.values()) {
                    anim.hidden = 0f;
                    anim.leaving = false;
                    anim.updatedAt = now;
                }
                animationBaseline = false;
            }

            animations.entrySet().removeIf(entry -> {
                Anim anim = entry.getValue();
                String key = entry.getKey();

                if (activeSection.contains(key) || activePlayers.contains(key)) return false;

                // A row that disappeared before it ever became visible must not reserve a ghost slot.
                if (anim.hidden >= 1f && !anim.leaving) return true;

                // still in the world but hidden by a switch, a selection or the line limit:
                // remove it without playing an exit animation
                if (built.present().contains(key)) return true;

                if (!anim.leaving) {
                    anim.leaving = true;
                    anim.updatedAt = now;
                    // player lines keep their final distance; only count lines drop to x0
                    if (!key.startsWith("p:") && anim.line != null) anim.line = exitLine(anim.line, cfg, font);
                }

                return false;
            });

            // Advance every animation toward its target. Because hidden is kept as a continuous
            // 0..1 value, a row that reappears mid-exit simply starts moving back from where it is.
            for (Anim anim : animations.values()) {
                long elapsed = Math.max(0, now - anim.updatedAt);
                float step = (float) Math.min(1.0, elapsed / (double) duration);

                if (anim.leaving) anim.hidden = Math.min(1f, anim.hidden + step);
                else anim.hidden = Math.max(0f, anim.hidden - step);

                anim.updatedAt = now;
            }

            animations.entrySet().removeIf(entry -> {
                Anim anim = entry.getValue();
                // The slot is held until the fade actually reaches zero alpha, then released.
                return anim.leaving && anim.hidden >= 1f;
            });
        }

        // Exiting rows keep their old slot while they fade and still count toward the line
        // limits, so rows hidden by a limit wait until the fade finishes before filling in.
        List<Line> playerRender = new ArrayList<>(players);
        List<Line> sectionRender = new ArrayList<>(section);
        List<Anim> playerGhosts = new ArrayList<>();
        List<Anim> sectionGhosts = new ArrayList<>();

        for (Anim anim : animations.values()) {
            if (!anim.leaving || anim.line == null) continue;

            if (anim.line.key().startsWith("p:")) playerGhosts.add(anim);
            else sectionGhosts.add(anim);
        }

        Set<String> playerGhostKeys = new HashSet<>();
        for (Anim ghost : playerGhosts) {
            playerRender.add(ghost.line);
            playerGhostKeys.add(ghost.line.key());
        }
        playerRender.sort(playerOrder());

        // Ghosts are sorted with the live drop/entity rows by the same name-width comparator.
        // Otherwise an old short row could sit above a newer, longer name while it fades.
        Set<String> sectionGhostKeys = new HashSet<>();
        for (Anim ghost : sectionGhosts) {
            sectionRender.add(ghost.line);
            sectionGhostKeys.add(ghost.line.key());
        }
        sectionRender.sort(sectionOrder(cfg));

        int playerLimit = Math.max(0, cfg.maxPlayerLines);
        if (playerRender.size() > playerLimit) {
            playerRender = new ArrayList<>(playerRender.subList(0, playerLimit));
        }
        int livePlayersShown = 0;
        for (Line line : playerRender) {
            if (!playerGhostKeys.contains(line.key())) livePlayersShown++;
        }
        int displacedLiveRows = Math.max(0, players.size() - livePlayersShown);

        int sectionLimit = Math.max(0, cfg.maxOtherLines);
        if (sectionRender.size() > sectionLimit) {
            int from = "UP".equals(cfg.limitHide) ? sectionRender.size() - sectionLimit : 0;
            sectionRender = new ArrayList<>(sectionRender.subList(from, from + sectionLimit));
        }
        int liveSectionShown = 0;
        for (Line line : sectionRender) {
            if (!sectionGhostKeys.contains(line.key())) liveSectionShown++;
        }
        displacedLiveRows += Math.max(0, section.size() - liveSectionShown);

        // Rows hidden only because ghosts occupy limit slots must not keep an animation state,
        // or disappearing while hidden could spawn a phantom exit row.
        Set<String> selectedPlayerKeys = new HashSet<>();
        for (Line line : playerRender) {
            if (!playerGhostKeys.contains(line.key())) selectedPlayerKeys.add(line.key());
        }
        for (Line line : players) {
            if (!selectedPlayerKeys.contains(line.key())) {
                Anim anim = animations.get(line.key());
                if (anim != null && !anim.leaving) animations.remove(line.key());
            }
        }
        Set<String> selectedSectionKeys = new HashSet<>();
        for (Line line : sectionRender) {
            if (!sectionGhostKeys.contains(line.key())) selectedSectionKeys.add(line.key());
        }
        for (Line line : section) {
            if (!selectedSectionKeys.contains(line.key())) {
                Anim anim = animations.get(line.key());
                if (anim != null && !anim.leaving) animations.remove(line.key());
            }
        }

        Line more = null;
        int hiddenNow = built.hidden() + displacedLiveRows;
        if (hiddenNow > 0 && cfg.showHiddenHint) {
            int hiddenHintColor = cfg.color(cfg.hiddenHintColor, 0xFFAAAAAA);
            String keyName = EntityListMod.OPEN_LIST.getTranslatedKeyMessage().getString();
            String text = Component.translatable("entitylist.remaining", hiddenNow, keyName).getString();
            more = new Line(MORE_KEY, List.of(new Seg(text, hiddenHintColor)), font.width(text));
        }

        boolean playersBottom = "BOTTOM".equals(cfg.playerZone)
            || (!"TOP".equals(cfg.playerZone) && anchor.row == 2);

        List<Line> layout = new ArrayList<>(playerRender.size() + sectionRender.size() + 1);
        if (playersBottom) {
            layout.addAll(sectionRender);
            layout.addAll(playerRender);
        } else {
            layout.addAll(playerRender);
            layout.addAll(sectionRender);
        }
        if (more != null) layout.add(more);

        if (layout.isEmpty()) {
            animations.clear();
            return;
        }

        double scale = cfg.scale <= 0 ? 1 : cfg.scale;
        double lineHeight = font.lineHeight * scale;

        double blockWidth = 0;
        for (Line line : layout) blockWidth = Math.max(blockWidth, line.slotWidth() * scale);
        double blockHeight = layout.size() * lineHeight;

        int screenWidth = g.guiWidth();
        int screenHeight = g.guiHeight();

        double x;
        double maxX = screenWidth - EDGE_PADDING - blockWidth;
        if (anchor.left) {
            x = EDGE_PADDING + cfg.offsetX;
            if (maxX >= EDGE_PADDING) {
                x = Math.max(EDGE_PADDING, Math.min(x, maxX));
            } else {
                x = Math.max(0, Math.min(x, Math.max(0, screenWidth - blockWidth)));
            }
        } else {
            x = screenWidth - EDGE_PADDING - blockWidth + cfg.offsetX;
            if (blockWidth <= screenWidth) {
                if (maxX >= EDGE_PADDING) {
                    x = Math.max(EDGE_PADDING, Math.min(x, maxX));
                } else {
                    x = Math.max(0, Math.min(x, screenWidth - blockWidth));
                }
            } else {
                // Overwide content must keep its right edge visible for right-side anchors.
                x = Math.max(EDGE_PADDING - blockWidth, Math.min(x, screenWidth - blockWidth));
            }
        }
        double targetY = switch (anchor.row) {
            case 0 -> EDGE_PADDING + cfg.offsetY;
            case 2 -> screenHeight - EDGE_PADDING - blockHeight + cfg.offsetY;
            default -> (screenHeight - blockHeight) / 2.0 + cfg.offsetY;
        };

        double maxY = screenHeight - EDGE_PADDING - blockHeight;
        if (maxY >= EDGE_PADDING) {
            targetY = Math.max(EDGE_PADDING, Math.min(targetY, maxY));
        } else {
            targetY = Math.max(0, Math.min(targetY, screenHeight - blockHeight));
        }

        // No position tween for the block: rows stay at their real slots and only the fade/slide
        // overlay is animated. A row that leaves keeps its slot until that overlay finishes.
        double y = targetY;
        double slideDir = anchor.left ? -1 : 1;

        for (int i = 0; i < layout.size(); i++) {
            Line line = layout.get(i);
            boolean animatedLine = !line.key().equals(MORE_KEY);
            Anim anim = animatedLine ? animations.get(line.key()) : null;

            double alpha = 1;
            double offset = 0;

            if (animatedLine && cfg.animate && anim != null) {
                double eased = easeIn(anim.hidden);
                alpha = 1 - eased;
                offset = slideDir * cfg.slidePixels * eased;
            }

            double lineY = y + i * lineHeight;
            double lineX = anchor.left
                ? x
                : x + blockWidth - line.slotWidth() * scale;

            drawLineAt(g, font, line, lineX, lineY, x + blockWidth, scale, alpha, offset, cfg.shadow, anchor.left);
        }
    }

    /** Draw one row, keeping the zero-count group right-aligned for exiting count lines. */
    private static void drawLineAt(GuiGraphicsExtractor g, Font font, Line line, double lineX, double lineY,
                                   double rightX, double scale, double alpha, double offset, boolean shadow,
                                   boolean leftAnchor) {
        if (!leftAnchor && line.exiting() && line.countLine() && line.segs().size() >= 2) {
            Seg name = line.segs().get(0);
            List<Seg> countSegs = line.segs().subList(1, line.segs().size());
            int countWidth = 0;
            for (Seg seg : countSegs) countWidth += font.width(seg.text());

            double countX = rightX - countWidth * scale;

            drawSegments(g, font, List.of(name), lineX + offset, lineY, scale, alpha, shadow);
            drawSegments(g, font, countSegs, countX + offset, lineY, scale, alpha, shadow);
        } else {
            drawLine(g, font, line, lineX + offset, lineY, scale, alpha, shadow);
        }
    }

    private void clearAnimations() {
        animations.clear();
        presentBefore.clear();
        animationBaseline = true;
    }

    private static Comparator<Line> sectionOrder(EntityListConfig cfg) {
        Comparator<Line> byWidth = Comparator.comparingInt(Line::sortWidth);
        boolean longestTop = "LONGEST_TOP".equals(cfg.sort)
            || (!"LONGEST_BOTTOM".equals(cfg.sort) && Anchor.parse(cfg.anchor).row != 2);

        return longestTop
            ? byWidth.reversed()
                .thenComparing(Line::sortName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Line::key)
            : byWidth
                .thenComparing(Line::sortName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Line::key);
    }

    private static Comparator<Line> playerOrder() {
        return Comparator
            .comparingDouble(Line::playerDistance)
            .thenComparing(Line::sortName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Line::key);
    }

    private BuildResult buildLines(Minecraft mc, EntityListConfig cfg, Font font) {
        EntityCollector collector = EntityListMod.collector();
        List<Line> players = new ArrayList<>();
        List<Line> section = new ArrayList<>();
        Set<String> present = new HashSet<>();
        int hidden = 0;

        // parse the colours once per build instead of once per line
        int playerColor = cfg.color(cfg.playerColor, 0xFFFFFFFF);
        int dropsColor = cfg.color(cfg.dropsColor, 0xFFFFFF55);
        int hostileColor = cfg.color(cfg.hostileColor, 0xFFFF5555);
        int friendlyColor = cfg.color(cfg.friendlyColor, 0xFF55FF55);
        int otherColor = cfg.color(cfg.otherColor, 0xFFAA55FF);
        PlayerColors playerColors = new PlayerColors(
            playerColor,
            cfg.color(cfg.healthHighColor, 0xFF55FF55),
            cfg.color(cfg.healthMediumColor, 0xFFFFAA00),
            cfg.color(cfg.healthLowColor, 0xFFFF5555),
            cfg.color(cfg.distanceColor, 0xFFAAAAAA),
            cfg.distanceDynamicColor);
        PlayerSpec playerSpec = PlayerSpec.parse(cfg.playerSpec);

        if (mc.level != null && mc.player != null) {
            List<AbstractClientPlayer> list = new ArrayList<>(mc.level.players());
            list.removeIf(p -> p == null || p == mc.player || p.isRemoved());
            list.sort(Comparator
                .comparingDouble((AbstractClientPlayer p) -> DistanceFormat.cameraDistance(mc, p))
                .thenComparing(p -> p.getName().getString(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(p -> p.getUUID().toString()));

            int limit = Math.max(0, cfg.maxPlayerLines);

            for (int i = 0; i < list.size(); i++) {
                AbstractClientPlayer player = list.get(i);
                present.add("p:" + player.getUUID());

                if (!cfg.showPlayers) continue;
                if (i >= limit) {
                    hidden++;
                    continue;
                }
                players.add(playerLine(mc, playerColors, playerSpec, font, player));
            }
        }

        if (collector != null) {
            // every loaded drop/entity is reported as present, even when a switch or a picker
            // hides its row; that keeps filtering from playing a false exit animation
            for (Map.Entry<EntityCollector.DropKey, Integer> entry : collector.dropCounts().entrySet()) {
                EntityCollector.DropKey key = entry.getKey();
                Identifier registryId = BuiltInRegistries.ITEM.getKey(key.item());
                if (registryId == null) continue;

                String id = registryId.toString();
                String lineKey = "i:" + id + "|" + key.name();
                present.add(lineKey);

                if (!cfg.showDrops || !matches(cfg.allDrops, cfg.selectedDrops, id)) continue;

                section.add(simpleLine(lineKey, key.name(), dropsColor, entry.getValue(), cfg, font));
            }

            if (cfg.useCustomEntityNames) {
                for (Map.Entry<EntityType<?>, Integer> entry : collector.unnamedEntityCounts().entrySet()) {
                    EntityType<?> type = entry.getKey();
                    Identifier registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                    if (registryId == null) continue;

                    String id = registryId.toString();
                    String lineKey = "e:" + id;
                    present.add(lineKey);

                    if (!cfg.showEntities || !matches(cfg.allEntities, cfg.selectedEntities, id)) continue;

                    String name = type.getDescription().getString();
                    section.add(simpleLine(lineKey, name,
                        categoryColor(type, hostileColor, friendlyColor, otherColor),
                        entry.getValue(), cfg, font));
                }

                for (Map.Entry<EntityCollector.NamedEntityKey, Integer> entry : collector.namedEntityCounts().entrySet()) {
                    EntityCollector.NamedEntityKey key = entry.getKey();
                    EntityType<?> type = key.type();
                    Identifier registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                    if (registryId == null) continue;

                    String id = registryId.toString();
                    String lineKey = "e:" + id + "|" + key.name();
                    present.add(lineKey);

                    if (!cfg.showEntities || !matches(cfg.allEntities, cfg.selectedEntities, id)) continue;

                    section.add(simpleLine(lineKey, key.name(),
                        categoryColor(type, hostileColor, friendlyColor, otherColor),
                        entry.getValue(), cfg, font));
                }
            } else {
                for (Map.Entry<EntityType<?>, Integer> entry : collector.entityCounts().entrySet()) {
                    EntityType<?> type = entry.getKey();
                    Identifier registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                    if (registryId == null) continue;

                    String id = registryId.toString();
                    String lineKey = "e:" + id;
                    present.add(lineKey);

                    if (!cfg.showEntities || !matches(cfg.allEntities, cfg.selectedEntities, id)) continue;

                    String name = type.getDescription().getString();
                    section.add(simpleLine(lineKey, name,
                        categoryColor(type, hostileColor, friendlyColor, otherColor),
                        entry.getValue(), cfg, font));
                }
            }
        }

        // sort by the width of the name only: counts and distances change all the time and
        // would otherwise make rows swap places on every refresh
        section.sort(sectionOrder(cfg));

        int limit = Math.max(0, cfg.maxOtherLines);
        if (section.size() > limit) {
            hidden += section.size() - limit;
            int from = "UP".equals(cfg.limitHide) ? section.size() - limit : 0;
            section = new ArrayList<>(section.subList(from, from + limit));
        }

        return new BuildResult(players, section, present, hidden);
    }

    private Line playerLine(Minecraft mc, PlayerColors colors, PlayerSpec spec, Font font, AbstractClientPlayer player) {
        String name = player.getName().getString();
        double distance = DistanceFormat.cameraDistance(mc, player);

        List<Seg> segs = new ArrayList<>(3);
        segs.add(new Seg(name, colors.name()));

        if (spec.showHealth()) {
            int healthColor = HealthFormat.colorFor(player, colors.healthHigh(), colors.healthMedium(), colors.healthLow());
            segs.add(new Seg(" " + HealthFormat.formatFor(player), healthColor));
        }

        if (spec.showDistance()) {
            int distanceColor = colors.distanceDynamic() ? DistanceFormat.color(distance) : colors.distance();
            segs.add(new Seg(" " + DistanceFormat.text(distance), distanceColor));
        }

        int width = 0;
        for (Seg seg : segs) width += font.width(seg.text());

        // Player keys use their own prefix so they never collide with drop/entity animation keys.
        return new Line("p:" + player.getUUID(), segs, width, width, font.width(name), name, false, false, distance);
    }

    private Line simpleLine(String key, String name, int nameColor, int count,
                            EntityListConfig cfg, Font font) {
        List<Seg> segs = new ArrayList<>(4);
        segs.add(new Seg(name, nameColor));
        addCountSegs(segs, cfg, count);

        int width = 0;
        for (Seg seg : segs) width += font.width(seg.text());

        return new Line(key, segs, width, font.width(name), name, true);
    }

    private static void addCountSegs(List<Seg> segs, EntityListConfig cfg, int count) {
        int countColor = cfg.color(cfg.countColor, 0xFFFFFFFF);
        segs.add(new Seg(" x" + count, countColor));
    }

    /**
     * The line's count has actually reached zero. Format that real value with the normal count
     * formatter instead of faking zeros textually. The old width is kept only as a layout slot so
     * other rows do not jump while this line fades.
     */
    private static Line exitLine(Line line, EntityListConfig cfg, Font font) {
        if (!line.countLine() || line.segs().size() < 2) return line;

        List<Seg> segs = new ArrayList<>(4);
        segs.add(line.segs().get(0));
        addCountSegs(segs, cfg, 0);

        int width = 0;
        for (Seg seg : segs) width += font.width(seg.text());

        return new Line(line.key(), segs, width, line.width(), line.sortWidth(), line.sortName(), true, true, 0);
    }

    private static int categoryColor(EntityType<?> type, int hostileColor, int friendlyColor, int otherColor) {
        MobCategory category = type.getCategory();
        if (category == null) return otherColor;

        return switch (category) {
            case MONSTER -> hostileColor;
            case CREATURE, AMBIENT, AXOLOTLS, WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE ->
                friendlyColor;
            default -> otherColor;
        };
    }

    private static boolean matches(boolean all, List<String> selected, String id) {
        if (all) return true;

        return selected != null && selected.contains(id);
    }

    private static void drawLine(GuiGraphicsExtractor g, Font font, Line line, double x, double y, double scale, double alpha, boolean shadow) {
        drawSegments(g, font, line.segs(), x, y, scale, alpha, shadow);
    }

    private static void drawSegments(GuiGraphicsExtractor g, Font font, List<Seg> segs, double x, double y,
                                     double scale, double alpha, boolean shadow) {
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.scale((float) scale, (float) scale);

        double cursor = 0;

        for (Seg seg : segs) {
            g.text(font, seg.text(), (int) Math.round(cursor), 0, applyAlpha(seg.color(), alpha), shadow);
            cursor += font.width(seg.text());
        }

        pose.popMatrix();
    }

    private static int applyAlpha(int color, double alpha) {
        int a = (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255);

        return (a << 24) | (color & 0xFFFFFF);
    }

    private static double easeIn(double t) {
        return t * t * t;
    }
}
