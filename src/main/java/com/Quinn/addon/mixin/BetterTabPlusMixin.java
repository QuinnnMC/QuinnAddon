package com.Quinn.addon.mixin;

import com.Quinn.addon.modules.BetterTabPlus;

import com.mojang.authlib.GameProfile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public abstract class BetterTabPlusMixin {

    // ============================================================
    // LAYOUT
    // ============================================================

    private static final int TOP = 32;

    /*
     * Space reserved for the information header.
     *
     * The player list starts below this instead of overlapping
     * the player count / server IP / ping.
     */
    private static final int HEADER_HEIGHT = 34;

    private static final int HEADER_GAP = 12;

    private static final int ROW_HEIGHT = 10;

    private static final int COLUMN_GAP = 8;

    private static final int RANK_GAP = 2;

    private static final int PING_GAP = 6;

    private static final int GAMEMODE_GAP = 6;

    private static final int MIN_COLUMN_WIDTH = 90;

    private static final int SCREEN_MARGIN = 8;

    // Slight translucent gray/black vanilla-style row background.
    private static final int ROW_BACKGROUND = 0x70000000;

    private static final int WHITE = 0xFFFFFFFF;

    private static final int GRAY = 0xFFAAAAAA;

    private static final int BOT_RED = 0xFFFF3333;
    private static final Map<UUID, Integer> CLUMP_COUNTS = new HashMap<>();
    private static final Map<UUID, String> CLUMP_PREFIXES = new HashMap<>();
    private static final Map<UUID, Integer> PING_CACHE = new HashMap<>();
    private static long lastPingCacheRefresh;

    // ============================================================
    // VANILLA TAB REPLACEMENT
    // ============================================================

    @Inject(
        method = "extractRenderState",
        at = @At("HEAD"),
        cancellable = true
    )
    private void betterTabPlus$extractRenderState(
        GuiGraphicsExtractor graphics,
        int width,
        Scoreboard scoreboard,
        Objective objective,
        CallbackInfo ci
    ) {
        BetterTabPlus module =
            Modules.get().get(BetterTabPlus.class);

        /*
         * If Better Tab Plus is disabled, let vanilla render
         * the normal tab list.
         */
        if (
            module == null ||
            !module.isActive()
        ) {
            return;
        }

        Minecraft mc =
            Minecraft.getInstance();

        if (
            mc.player == null ||
            mc.getConnection() == null
        ) {
            ci.cancel();
            return;
        }

        /*
         * Completely cancel vanilla rendering.
         */
        ci.cancel();

        // ========================================================
        // GET PLAYERS
        // ========================================================

        List<PlayerInfo> players =
            new ArrayList<>(
                mc.getConnection()
                    .getOnlinePlayers()
            );

        if (players.isEmpty()) {
            return;
        }

        // Remove usernames matching any configured Hidden Players regex.
        players.removeIf(info -> matchesHiddenPlayer(module, info.getProfile().name()));
        if (players.isEmpty()) return;

        refreshPingCache(players);
        CLUMP_COUNTS.clear();
        CLUMP_PREFIXES.clear();

        // ========================================================
        // SORT
        // ========================================================

        players.sort(
            Comparator
                .comparingInt(
                    BetterTabPlusMixin::
                        getRankPriority
                )
                .thenComparing(
                    info ->
                        info.getProfile().name(),
                    String.CASE_INSENSITIVE_ORDER
                )
        );

        // ========================================================
        // CLUMP PLAYERS WITH AT LEAST FOUR MATCHING CHARACTER POSITIONS
        // ========================================================

        List<PlayerInfo> clumpedPlayers = new ArrayList<>();
        Set<UUID> assigned = new HashSet<>();
        if (module.clumpBots.get()) {
            for (PlayerInfo seed : players) {
            UUID seedId = seed.getProfile().id();
            if (assigned.contains(seedId)) continue;

            List<PlayerInfo> group = new ArrayList<>();
            group.add(seed);
            String seedName = seed.getProfile().name();
            for (PlayerInfo candidate : players) {
                UUID candidateId = candidate.getProfile().id();
                if (candidateId.equals(seedId) || assigned.contains(candidateId)) continue;
                if (matchingCharacterPositions(seedName, candidate.getProfile().name()) >= 4) {
                    group.add(candidate);
                }
            }

            // Four total players means one visible representative plus three hidden duplicates.
            if (group.size() >= 4) {
                clumpedPlayers.add(seed);
                CLUMP_COUNTS.put(seedId, group.size() - 1);
                CLUMP_PREFIXES.put(seedId, seedName);
                for (PlayerInfo member : group) assigned.add(member.getProfile().id());
            } else {
                clumpedPlayers.add(seed);
                assigned.add(seedId);
            }
            }
            players = clumpedPlayers;
        }

        // Keep every clumped BOT entry after all ordinary/ranked players.
        players.sort(
            Comparator
                .comparingInt((PlayerInfo info) -> isClumped(info) ? 9 : getRankPriority(info))
                .thenComparing(
                    info -> info.getProfile().name(),
                    String.CASE_INSENSITIVE_ORDER
                )
        );

        // ========================================================
        // MAX PLAYERS
        // ========================================================

        int maxPlayers =
            Math.min(
                module.maxPlayers.get(),
                players.size()
            );

        if (maxPlayers <= 0) {
            return;
        }

        players =
            new ArrayList<>(
                players.subList(
                    0,
                    maxPlayers
                )
            );

        // ========================================================
        // SCALE
        // ========================================================

        double scale =
            module.scale.get() / 100.0;

        if (scale <= 0.0) {
            scale = 1.0;
        }

        int guiWidth = width;

        // ========================================================
        // COLUMN HEIGHT
        // ========================================================

        int rows =
            Math.min(
                Math.max(
                    1,
                    module.columnHeight.get()
                ),
                players.size()
            );

        // ========================================================
        // COLUMN COUNT
        // ========================================================

        int columns =
            (int) Math.ceil(
                (double) players.size()
                    / rows
            );

        columns =
            Math.max(
                1,
                columns
            );

        // ========================================================
        // COLUMN WIDTHS
        // ========================================================

        int[] columnWidths =
            calculateColumnWidths(
                mc,
                module,
                players,
                rows,
                columns
            );

        int totalWidth =
            getTotalWidth(
                columnWidths
            );

        /*
         * If the scaled list is too wide for the screen,
         * increase the number of rows.
         */
        while (
            totalWidth * scale
                > guiWidth
                    - SCREEN_MARGIN * 2
            &&
            rows < players.size()
        ) {
            rows++;

            columns =
                (int) Math.ceil(
                    (double) players.size()
                        / rows
                );

            columnWidths =
                calculateColumnWidths(
                    mc,
                    module,
                    players,
                    rows,
                    columns
                );

            totalWidth =
                getTotalWidth(
                    columnWidths
                );
        }

        // ========================================================
        // CENTER LIST
        // ========================================================

        int scaledTotalWidth =
            (int) Math.ceil(
                totalWidth * scale
            );

        int scaledLeft =
            (guiWidth
                - scaledTotalWidth)
                / 2;

        // ========================================================
        // HEADER
        // ========================================================

        renderHeader(
            graphics,
            module,
            mc,
            guiWidth
        );

        // ========================================================
        // PLAYER LIST
        // ========================================================

        graphics.pose().pushMatrix();

        /*
         * Scale the player list around its centered position.
         */
        graphics.pose().translate(
            scaledLeft,
            0
        );

        graphics.pose().scale(
            (float) scale,
            (float) scale
        );

        /*
         * IMPORTANT:
         *
         * The player rows now start BELOW the header.
         *
         * Before this change the list started directly at TOP,
         * which caused it to render over the header.
         */
        int playerListTop =
            TOP
                + HEADER_HEIGHT
                + HEADER_GAP;

        double currentX = 0;

        for (
            int column = 0;
            column < columns;
            column++
        ) {
            int start =
                column * rows;

            int end =
                Math.min(
                    start + rows,
                    players.size()
                );

            for (
                int index = start;
                index < end;
                index++
            ) {
                int row =
                    index - start;

                int y =
                    playerListTop
                        + row * ROW_HEIGHT;

                renderPlayer(
                    graphics,
                    module,
                    players.get(index),
                    (int) currentX,
                    y,
                    columnWidths[column],
                    mc
                );
            }

            currentX +=
                columnWidths[column]
                    + COLUMN_GAP;
        }

        graphics.pose().popMatrix();
    }

    // ============================================================
    // COLUMN WIDTHS
    // ============================================================

    private static int[] calculateColumnWidths(
        Minecraft mc,
        BetterTabPlus module,
        List<PlayerInfo> players,
        int rows,
        int columns
    ) {
        int[] widths =
            new int[columns];

        for (
            int column = 0;
            column < columns;
            column++
        ) {
            int start =
                column * rows;

            int end =
                Math.min(
                    start + rows,
                    players.size()
                );

            int widest =
                MIN_COLUMN_WIDTH;

            for (
                int index = start;
                index < end;
                index++
            ) {
                int entryWidth =
                    getPlayerEntryWidth(
                        mc,
                        module,
                        players.get(index)
                    );

                widest =
                    Math.max(
                        widest,
                        entryWidth
                    );
            }

            widths[column] =
                widest;
        }

        return widths;
    }

    // ============================================================
    // TOTAL WIDTH
    // ============================================================

    private static int getTotalWidth(
        int[] widths
    ) {
        int total = 0;

        for (
            int i = 0;
            i < widths.length;
            i++
        ) {
            total += widths[i];

            if (
                i < widths.length - 1
            ) {
                total += COLUMN_GAP;
            }
        }

        return total;
    }

    // ============================================================
    // PLAYER ENTRY WIDTH
    // ============================================================

    private static int getPlayerEntryWidth(
        Minecraft mc,
        BetterTabPlus module,
        PlayerInfo info
    ) {
        String rankName =
            isClumped(info) ? "bot" : getRank(info);

        MutableComponent rank =
            getRankText(
                rankName,
                module.simpleRanks.get()
            );

        String username = getDisplayName(info);

        int width = 8;

        // Rank
        if (
            !rankName.isEmpty()
        ) {
            width +=
                mc.font.width(rank)
                    + RANK_GAP;
        }

        // Username
        width +=
            mc.font.width(username);

        // Ping (clumped BOT entries intentionally omit ping).
        if (
            module.showPing.get() && !isClumped(info)
        ) {
            String ping =
                getCachedPing(info)
                    + "ms";

            width +=
                PING_GAP
                    + mc.font.width(
                        ping
                    );
        }

        // Gamemode
        if (
            module.showGamemode.get()
        ) {
            String gamemode =
                getGamemode(info);

            width +=
                GAMEMODE_GAP
                    + mc.font.width(
                        gamemode
                    );
        }

        return width;
    }

    // ============================================================
    // HEADER
    // ============================================================

    private static void renderHeader(
        GuiGraphicsExtractor graphics,
        BetterTabPlus module,
        Minecraft mc,
        int guiWidth
    ) {
        List<String> parts =
            new ArrayList<>();

        if (
            module.showPlayerCount.get()
        ) {
            /*
             * Use the actual number of players,
             * not max-players.
             */
            int playerCount =
                mc.getConnection()
                    .getOnlinePlayers()
                    .size();

            parts.add(
                playerCount
                    + " Players"
            );
        }

        if (
            module.showServerIp.get()
        ) {
            parts.add(
                getServerAddress(mc)
            );
        }

        if (
            module.showOwnPing.get()
        ) {
            parts.add(
                "Ping: "
                    + getOwnPing(mc)
                    + " ms"
            );
        }

        if (parts.isEmpty()) {
            return;
        }

        /*
         * Keep all three pieces on ONE line.
         */
        String header =
            String.join(
                "     ",
                parts
            );

        double informationScale =
            module.informationScale.get()
                / 100.0;

        if (
            informationScale <= 0.0
        ) {
            informationScale = 1.0;
        }

        int headerWidth =
            mc.font.width(header);

        int scaledHeaderWidth =
            (int) (
                headerWidth
                    * informationScale
            );

        int x =
            (guiWidth
                - scaledHeaderWidth)
                / 2;

        /*
         * Put the header above the player list.
         */
        int y =
            8;

        graphics.pose().pushMatrix();

        graphics.pose().translate(
            x,
            y
        );

        graphics.pose().scale(
            (float) informationScale,
            (float) informationScale
        );

        graphics.text(
            mc.font,
            header,
            0,
            0,
            WHITE,
            true
        );

        graphics.pose().popMatrix();
    }

    // ============================================================
    // PLAYER RENDER
    // ============================================================

    private static void renderPlayer(
        GuiGraphicsExtractor graphics,
        BetterTabPlus module,
        PlayerInfo info,
        int x,
        int y,
        int columnWidth,
        Minecraft mc
    ) {
        GameProfile profile =
            info.getProfile();

        boolean clumped = isClumped(info);
        String rankName = clumped ? "bot" : getRank(info);

        MutableComponent rank =
            getRankText(
                rankName,
                module.simpleRanks.get()
            );

        MutableComponent name =
            Component.literal(getDisplayName(info));

        // ========================================================
        // NAME COLOR
        // ========================================================

        name.withColor(clumped ? BOT_RED : getUsernameColor(rankName));

        // ========================================================
        // SELF
        // ========================================================

        if (
            !clumped &&
            module.highlightSelf.get() &&
            mc.player != null &&
            profile.id().equals(
                mc.player.getUUID()
            )
        ) {
            name.withColor(
                color(
                    module.selfColor.get()
                )
            );
        }

        // ========================================================
        // FRIEND
        // ========================================================

        else if (
            !clumped &&
            module.highlightFriends.get() &&
            Friends.get().isFriend(info)
        ) {
            name.withColor(
                color(
                    module.friendColor.get()
                )
            );
        }

        // ========================================================
        // ROW BACKGROUND
        // ========================================================

        /*
         * This is the new vanilla-style background.
         *
         * It is drawn FIRST so all text appears on top of it.
         */
        graphics.fill(
            x,
            y,
            x + columnWidth,
            y + ROW_HEIGHT,
            ROW_BACKGROUND
        );

        // ========================================================
        // CONTENT
        // ========================================================

        int currentX =
            x + 2;

        // ========================================================
        // RANK
        // ========================================================

        if (
            !rankName.isEmpty()
        ) {
            graphics.text(
                mc.font,
                rank,
                currentX,
                y,
                WHITE,
                true
            );

            currentX +=
                mc.font.width(rank)
                    + RANK_GAP;
        }

        // ========================================================
        // USERNAME
        // ========================================================

        graphics.text(
            mc.font,
            name,
            currentX,
            y,
            WHITE,
            true
        );

        currentX +=
            mc.font.width(name);

        // ========================================================
        // PING
        // ========================================================

        if (
            module.showPing.get() && !clumped
        ) {
            String pingText =
                getCachedPing(info)
                    + "ms";

            currentX +=
                PING_GAP;

            graphics.text(
                mc.font,
                pingText,
                currentX,
                y,
                clumped ? BOT_RED : getPingColor(getCachedPing(info)),
                true
            );

            currentX +=
                mc.font.width(
                    pingText
                );
        }

        // ========================================================
        // GAMEMODE
        // ========================================================

        if (
            module.showGamemode.get()
        ) {
            String gamemode =
                getGamemode(info);

            currentX +=
                GAMEMODE_GAP;

            graphics.text(
                mc.font,
                gamemode,
                currentX,
                y,
                clumped ? BOT_RED : GRAY,
                true
            );
        }
    }

    // ============================================================
    // RANK TEXT
    // ============================================================

    private static MutableComponent getRankText(
        String rank,
        boolean simple
    ) {
        return switch (rank) {

            case "bot" -> coloredRank(simple ? "[B]" : "[BOT]", BOT_RED);

            case "owner" ->
                coloredRank(
                    simple
                        ? "[Ow]"
                        : "[OWNER]",
                    0xFFFF5555
                );

            case "legend ultra" ->
                coloredRank(
                    simple
                        ? "[Lu]"
                        : "[Legend Ultra]",
                    0xFFB266FF
                );

            case "legend" ->
                coloredRank(
                    simple
                        ? "[L]"
                        : "[Legend]",
                    0xFFFFFF55
                );

            case "apex" ->
                coloredRank(
                    simple
                        ? "[A]"
                        : "[Apex]",
                    0xFFFFAA00
                );

            case "elite+" ->
                coloredRank(
                    simple
                        ? "[E+]"
                        : "[Elite+]",
                    0xFF55AAFF
                );

            case "elite" ->
                coloredRank(
                    simple
                        ? "[E]"
                        : "[Elite]",
                    0xFFFFFF55
                );

            case "prime" ->
                coloredRank(
                    simple
                        ? "[P]"
                        : "[Prime]",
                    0xFF55AAFF
                );

            case "youtuber" -> {
                MutableComponent result =
                    Component.literal("[")
                        .withColor(WHITE);

                String first =
                    simple
                        ? "Y"
                        : "You";

                String second =
                    simple
                        ? "T]"
                        : "Tuber]";

                result.append(
                    Component.literal(first)
                        .withColor(
                            0xFFFF5555
                        )
                );

                result.append(
                    Component.literal(second)
                        .withColor(
                            0xFFAAAAAA
                        )
                );

                yield result;
            }

            case "elite ultra" -> {
                MutableComponent result =
                    Component.literal("[")
                        .withColor(WHITE);

                String first =
                    simple
                        ? "E"
                        : "Elite";

                String second =
                    simple
                        ? "u]"
                        : " Ultra]";

                result.append(
                    Component.literal(first)
                        .withColor(
                            0xFFFFFF55
                        )
                );

                result.append(
                    Component.literal(second)
                        .withColor(
                            0xFFFF5555
                        )
                );

                yield result;
            }

            case "prime ultra" -> {
                MutableComponent result =
                    Component.literal("[")
                        .withColor(WHITE);

                String first =
                    simple
                        ? "P"
                        : "Prime";

                String second =
                    simple
                        ? "u]"
                        : " Ultra]";

                result.append(
                    Component.literal(first)
                        .withColor(
                            0xFF55AAFF
                        )
                );

                result.append(
                    Component.literal(second)
                        .withColor(
                            0xFFFF5555
                        )
                );

                yield result;
            }

            default ->
                Component.empty();
        };
    }

    // ============================================================
    // RANK COLOR
    // ============================================================

    private static MutableComponent coloredRank(
        String text,
        int color
    ) {
        return Component.literal(text)
            .withColor(color);
    }

    // ============================================================
    // USERNAME COLOR
    // ============================================================

    private static int getUsernameColor(
        String rank
    ) {
        return switch (rank) {

            case "legend ultra" ->
                0xFFB266FF;

            case "apex" ->
                0xFFFFAA00;

            case "youtuber" ->
                0xFFFFFF55;

            case "elite+" ->
                WHITE;

            case "elite",
                 "elite ultra",
                 "prime ultra",
                 "prime" ->
                0xFF55AAFF;

            default ->
                0xFFBABABA;
        };
    }

    // ============================================================
    // RANK PRIORITY
    // ============================================================

    private static int getRankPriority(
        PlayerInfo info
    ) {
        return switch (getRank(info)) {
            case "legend ultra" -> 0;
            case "legend" -> 1;
            case "apex" -> 2;
            case "elite ultra" -> 3;
            case "elite" -> 4;
            case "prime ultra" -> 5;
            case "prime" -> 6;
            case "youtuber" -> 7;
            default -> 8;
        };
    }

    // ============================================================
    // GET RANK
    // ============================================================

    private static String getRank(
        PlayerInfo entry
    ) {
        PlayerTeam team =
            entry.getTeam();

        String username = entry.getProfile().name();

        if (team != null) {

            String prefix =
                team.getPlayerPrefix()
                    .getString();

            String rank =
                detectRank(prefix, username);

            if (!rank.isEmpty()) {
                return rank;
            }

            rank =
                detectRank(
                    team.getName(),
                    username
                );

            if (!rank.isEmpty()) {
                return rank;
            }
        }

        Component displayName =
            entry.getTabListDisplayName();

        if (displayName != null) {

            String rank =
                detectRank(
                    displayName.getString(),
                    username
                );

            if (!rank.isEmpty()) {
                return rank;
            }
        }

        return "";
    }

    // ============================================================
    // DETECT RANK
    // ============================================================

    private static String detectRank(
        String text,
        String username
    ) {
        if (
            text == null ||
            text.isEmpty()
        ) {
            return "";
        }

        // A username such as "ApexPlayer" must not be interpreted as
        // an Apex rank. Remove the actual username before checking
        // rank markers supplied by the server.
        String rankSource = text;
        if (username != null && !username.isEmpty()) {
            rankSource =
                rankSource.replaceAll(
                    java.util.regex.Pattern.quote(username),
                    ""
                );
        }

        String lower =
            rankSource.toLowerCase(
                Locale.ROOT
            );

        if (
            lower.contains("owner")
        ) {
            return "owner";
        }

        if (
            lower.contains("legend ultra")
        ) {
            return "legend ultra";
        }

        if (
            lower.contains("legend")
        ) {
            return "legend";
        }

        if (
            lower.contains("apex")
        ) {
            return "apex";
        }

        if (
            lower.contains("youtuber") ||
            lower.contains("youtube")
        ) {
            return "youtuber";
        }

        if (
            lower.contains("elite+") ||
            lower.contains("elite plus")
        ) {
            return "elite+";
        }

        if (
            lower.contains("elite ultra")
        ) {
            return "elite ultra";
        }

        if (
            lower.contains("elite")
        ) {
            return "elite";
        }

        if (
            lower.contains("prime ultra")
        ) {
            return "prime ultra";
        }

        if (
            lower.contains("prime")
        ) {
            return "prime";
        }

        return "";
    }

    // ============================================================
    // SERVER ADDRESS
    // ============================================================

    private static String getServerAddress(
        Minecraft mc
    ) {
        if (
            mc.getCurrentServer() != null
        ) {
            return mc.getCurrentServer().ip;
        }

        if (
            mc.isLocalServer()
        ) {
            return "Singleplayer";
        }

        return "Unknown Server";
    }

    // ============================================================
    // OWN PING
    // ============================================================

    private static boolean matchesHiddenPlayer(BetterTabPlus module, String username) {
        if (username == null || username.isEmpty()) return false;
        for (String expression : module.hiddenPlayers.get()) {
            if (expression == null || expression.isBlank()) continue;
            try {
                if (Pattern.compile(expression, Pattern.CASE_INSENSITIVE).matcher(username).find()) return true;
            } catch (PatternSyntaxException ignored) {
                // Ignore an incomplete/invalid pattern rather than breaking tab rendering.
            }
        }
        return false;
    }

    private static int matchingCharacterPositions(String first, String second) {
        int matches = 0;
        int length = Math.min(first.length(), second.length());
        for (int i = 0; i < length; i++) {
            if (Character.toLowerCase(first.charAt(i)) == Character.toLowerCase(second.charAt(i))) matches++;
        }
        return matches;
    }

    private static boolean isClumped(PlayerInfo info) {
        return info != null && CLUMP_COUNTS.getOrDefault(info.getProfile().id(), 0) > 0;
    }

    private static String getDisplayName(PlayerInfo info) {
        if (info == null) return "";
        UUID id = info.getProfile().id();
        Integer hiddenCount = CLUMP_COUNTS.get(id);
        if (hiddenCount == null || hiddenCount <= 0) return info.getProfile().name();
        return CLUMP_PREFIXES.getOrDefault(id, info.getProfile().name()) + " x" + hiddenCount;
    }

    private static void refreshPingCache(List<PlayerInfo> players) {
        long now = System.currentTimeMillis();
        if (now - lastPingCacheRefresh < 2000L && !PING_CACHE.isEmpty()) return;
        PING_CACHE.clear();
        for (PlayerInfo info : players) {
            PING_CACHE.put(info.getProfile().id(), info.getLatency());
        }
        lastPingCacheRefresh = now;
    }

    private static int getCachedPing(PlayerInfo info) {
        if (info == null) return 0;
        return PING_CACHE.getOrDefault(info.getProfile().id(), info.getLatency());
    }

    private static int getOwnPing(
        Minecraft mc
    ) {
        if (
            mc.player == null ||
            mc.getConnection() == null
        ) {
            return 0;
        }

        PlayerInfo info =
            mc.getConnection()
                .getPlayerInfo(
                    mc.player.getUUID()
                );

        return info == null
            ? 0
            : getCachedPing(info);
    }

    // ============================================================
    // PING COLOR
    // ============================================================

    private static int getPingColor(
        int ping
    ) {
        if (ping < 80) {
            return 0xFF55FF55;
        }

        if (ping < 150) {
            return 0xFFFFFF55;
        }

        if (ping < 250) {
            return 0xFFFFAA00;
        }

        return 0xFFFF5555;
    }

    // ============================================================
    // GAMEMODE
    // ============================================================

    private static String getGamemode(
        PlayerInfo entry
    ) {
        GameType gameMode =
            entry.getGameMode();

        if (gameMode == null) {
            return "?";
        }

        return gameMode
            .getShortDisplayName()
            .getString();
    }

    // ============================================================
    // SETTING COLOR
    // ============================================================

    private static int color(
        SettingColor color
    ) {
        return
            ((color.a & 0xFF) << 24)
                |
            ((color.r & 0xFF) << 16)
                |
            ((color.g & 0xFF) << 8)
                |
            (color.b & 0xFF);
    }
}