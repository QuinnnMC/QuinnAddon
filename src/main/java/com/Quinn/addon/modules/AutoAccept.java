package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;
import com.Quinn.addon.commands.EnemyManager;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringListSetting;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.friends.Friend;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Accepts teleport requests.
 *
 * <p>A request is recognised by the accept command in the message (as text or behind a clickable
 * button) or by one of the request texts. The name has to be on the player list, and lines somebody
 * typed in chat are ignored.
 */
public class AutoAccept extends Module {
    public enum Mode { Friends, Whitelist, Blacklist, All }

    public enum When { Always, NobodyNear, StrangerNear }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgTiming = settings.createGroup("Timing");
    private final SettingGroup sgServer = settings.createGroup("Server");

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Which players to accept requests from. Enemies are never accepted.")
        .defaultValue(Mode.Friends)
        .build());

    private final Setting<List<String>> whitelist = sgGeneral.add(new StringListSetting.Builder()
        .name("whitelist")
        .description("List of players to accept.")
        .visible(() -> mode.get() == Mode.Whitelist)
        .build());

    private final Setting<List<String>> blacklist = sgGeneral.add(new StringListSetting.Builder()
        .name("blacklist")
        .description("List of players to ignore.")
        .visible(() -> mode.get() == Mode.Blacklist)
        .build());

    private final Setting<Boolean> acceptInvites = sgGeneral.add(new BoolSetting.Builder()
        .name("accept-invites")
        .description("Also accept requests that teleport you to the other player.")
        .defaultValue(false)
        .build());

    private final Setting<Boolean> denyOthers = sgGeneral.add(new BoolSetting.Builder()
        .name("deny-others")
        .description("Deny requests from everyone you don't accept.")
        .defaultValue(false)
        .build());

    private final Setting<When> when = sgTiming.add(new EnumSetting.Builder<When>()
        .name("when")
        .description("Always, only while no stranger is in render distance, or only once one is there (to call in help). The request waits until then.")
        .defaultValue(When.Always)
        .build());

    private final Setting<Integer> delay = sgTiming.add(new IntSetting.Builder()
        .name("delay")
        .description("Ticks to wait before answering.")
        .defaultValue(10)
        .min(0)
        .sliderMax(100)
        .build());

    private final Setting<Integer> expire = sgTiming.add(new IntSetting.Builder()
        .name("request-expires")
        .description("Seconds until the server drops a request. 60 on 6b6t.")
        .defaultValue(60)
        .min(1)
        .sliderMax(180)
        .build());

    private final Setting<Integer> cooldown = sgTiming.add(new IntSetting.Builder()
        .name("cooldown")
        .description("Seconds to wait before answering the same player again.")
        .defaultValue(5)
        .min(0)
        .sliderMax(120)
        .build());

    private final Setting<String> acceptCommand = sgServer.add(new StringSetting.Builder()
        .name("accept-command")
        .description("Command that accepts a request. {player} is replaced with the name.")
        .defaultValue("/tpy {player}")
        .build());

    private final Setting<String> denyCommand = sgServer.add(new StringSetting.Builder()
        .name("deny-command")
        .description("Command that denies a request. {player} is replaced with the name.")
        .defaultValue("/tpn {player}")
        .build());

    private final Setting<List<String>> requestTexts = sgServer.add(new StringListSetting.Builder()
        .name("request-texts")
        .description("Texts that mean somebody wants to teleport to you.")
        .defaultValue("to teleport to you", "requested to teleport", "wants to teleport", "would like to teleport", "to you")
        .build());

    private final Setting<List<String>> inviteTexts = sgServer.add(new StringListSetting.Builder()
        .name("invite-texts")
        .description("Texts that mean you would be teleported to the other player.")
        .defaultValue("teleport to them", "you to teleport", "that you teleport", "teleport you", "you to them", "join them")
        .build());

    private final Setting<Boolean> debug = sgServer.add(new BoolSetting.Builder()
        .name("debug")
        .description("Say in chat why a message about teleporting was not accepted.")
        .defaultValue(false)
        .build());

    private static final long REPLY_MS = 3000;

    private static final class Request {
        final String name;
        int ticksLeft, delayLeft;

        Request(String name, int ticksLeft, int delayLeft) {
            this.name = name;
            this.ticksLeft = ticksLeft;
            this.delayLeft = delayLeft;
        }
    }

    private final Map<String, Request> waiting = new LinkedHashMap<>();
    private final Map<String, Long> answered = new HashMap<>();
    private boolean printing;

    public AutoAccept() {
        super(QuinnAddon.CATEGORY, "auto-accept", "Automatically accepts teleport requests.");
    }

    @Override
    public void onActivate() {
        reset();
    }

    @Override
    public void onDeactivate() {
        reset();
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        reset();
    }

    private void reset() {
        waiting.clear();
        answered.clear();
    }

    @EventHandler
    private void onMessageReceive(ReceiveMessageEvent event) {
        // Our own messages come through here too.
        if (printing || mc.player == null || mc.getConnection() == null) return;

        Component message = event.getMessage();
        String text = message.getString();
        String lower = text.toLowerCase(Locale.ROOT);

        int invite = find(lower, inviteTexts.get());
        int request = find(lower, requestTexts.get());
        String clicked = clickedName(message);
        // "to you" is too common to mean anything without the accept command next to it.
        int command = lower.indexOf(commandWord(acceptCommand.get()) + " ");
        if (clicked == null && command < 0 && !lower.contains("teleport") && !lower.contains("tpa")
            && request >= 0 && lower.startsWith("to you", request)) request = -1;

        if (invite < 0 && request < 0 && clicked == null && command < 0) {
            if (lower.contains("teleport")) debug("not a known request text: " + text);
            return;
        }

        int end = invite >= 0 ? invite : request >= 0 ? request : command >= 0 ? command : text.length();
        // A button that runs the accept command can only come from the server.
        if (clicked == null && typedByPlayer(text.substring(0, end))) {
            debug("looks like player chat: " + text);
            return;
        }

        String name = clicked != null ? onlineName(clicked) : findName(text, end);
        if (name == null) {
            debug("no online player in: " + text);
            return;
        }

        String key = name.toLowerCase(Locale.ROOT);
        Long last = answered.get(key);
        long since = last == null ? Long.MAX_VALUE : System.currentTimeMillis() - last;
        // The server's answer to our own command can repeat that command, which is not a new request.
        if (invite < 0 && request < 0 && since < REPLY_MS) return;
        if (since < cooldown.get() * 1000L) {
            debug("already answered " + name + " a moment ago");
            return;
        }

        if (invite >= 0 && !acceptInvites.get()) {
            debug(name + " wants you to teleport to them, accept-invites is off");
            return;
        }
        // On 6b6t /tpy answers /tpa and /tpahere, so don't guess who would be teleported.
        if (invite < 0 && request < 0 && !acceptInvites.get() && shouldAccept(name)) {
            answered.put(key, System.currentTimeMillis());
            print("Not accepting a request from " + name + ", its text is unknown. Add a part of it to request-texts: " + text);
            return;
        }
        if (!shouldAccept(name)) {
            debug(name + " is not on your list");
            if (denyOthers.get()) {
                answered.put(key, System.currentTimeMillis());
                send(denyCommand.get(), name);
            }
            return;
        }

        waiting.put(key, new Request(name, expire.get() * 20, delay.get()));
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || waiting.isEmpty()) return;

        boolean allowed = mc.player.isAlive() && isRightMoment();
        boolean sent = false;

        for (Iterator<Request> it = waiting.values().iterator(); it.hasNext(); ) {
            Request request = it.next();
            if (request.delayLeft > 0) request.delayLeft--;

            if (--request.ticksLeft < 0) {
                it.remove();
                debug("request from " + request.name + " expired");
            } else if (request.delayLeft == 0 && allowed && !sent) {
                it.remove();
                sent = true;
                // The lists can change while a request waits.
                if (!shouldAccept(request.name)) continue;
                answered.put(request.name.toLowerCase(Locale.ROOT), System.currentTimeMillis());
                print("Accepting teleport request from " + request.name);
                send(acceptCommand.get(), request.name);
            }
        }
    }

    private boolean isRightMoment() {
        if (when.get() == When.Always) return true;

        boolean stranger = false;
        for (Player player : mc.level.players()) {
            if (player != mc.player && !Friends.get().isFriend(player)) {
                stranger = true;
                break;
            }
        }
        return stranger == (when.get() == When.StrangerNear);
    }

    private boolean shouldAccept(String name) {
        if (EnemyManager.isEnemy(name)) return false;

        return switch (mode.get()) {
            case Friends -> {
                for (Friend friend : Friends.get()) {
                    if (friend.name.equalsIgnoreCase(name)) yield true;
                }
                yield false;
            }
            case Whitelist -> contains(whitelist.get(), name);
            case Blacklist -> !contains(blacklist.get(), name);
            case All -> true;
        };
    }

    private static boolean contains(List<String> names, String name) {
        for (String entry : names) {
            if (entry.trim().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static int find(String lower, List<String> texts) {
        for (String entry : texts) {
            String wanted = entry.trim().toLowerCase(Locale.ROOT);
            int index = wanted.isEmpty() ? -1 : lower.indexOf(wanted);
            if (index >= 0) return index;
        }
        return -1;
    }

    /** "/tpy {player}" gives "/tpy". */
    private static String commandWord(String command) {
        String word = command.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        return word.startsWith("/") ? word : "/" + word;
    }

    /** The name in a clickable accept command, or null when the message has no such button. */
    private String clickedName(Component message) {
        String word = commandWord(acceptCommand.get());

        return message.visit((style, part) -> {
            String command = null;
            if (style.getClickEvent() instanceof ClickEvent.RunCommand run) command = run.command();
            else if (style.getClickEvent() instanceof ClickEvent.SuggestCommand suggest) command = suggest.command();
            if (command == null) return Optional.<String>empty();

            String[] args = command.trim().split("\\s+");
            String first = args[0].startsWith("/") ? args[0] : "/" + args[0];
            return args.length > 1 && first.equalsIgnoreCase(word) ? Optional.of(args[1]) : Optional.<String>empty();
        }, net.minecraft.network.chat.Style.EMPTY).orElse(null);
    }

    /**
     * Chat has a separator after the sender's name: {@code <Name>}, {@code Name:}, {@code Name »}.
     * A server prefix has it before the name.
     */
    private boolean typedByPlayer(String before) {
        int separator = -1;
        for (int i = 0; i < before.length(); i++) {
            if (":>»›→".indexOf(before.charAt(i)) >= 0) separator = i;
        }
        if (separator < 0) return false;

        for (String word : before.substring(0, separator).split("[^A-Za-z0-9_]+")) {
            if (word.equalsIgnoreCase(mc.player.getGameProfile().name()) || onlineName(word) != null) return true;
        }
        return false;
    }

    /** The first online player in the text, looking in front of the request text first. */
    private String findName(String text, int end) {
        for (String part : new String[]{text.substring(0, end), text.substring(end)}) {
            for (String word : part.split("[^A-Za-z0-9_]+")) {
                String name = onlineName(word);
                if (name != null) return name;
            }
        }
        return null;
    }

    /** The name as the player list has it, or null for anyone who isn't on it. Never your own. */
    private String onlineName(String word) {
        if (word.length() < 3 || word.length() > 16) return null;

        for (PlayerInfo entry : mc.getConnection().getOnlinePlayers()) {
            String name = entry.getProfile().name();
            if (name.equalsIgnoreCase(word) && !name.equalsIgnoreCase(mc.player.getGameProfile().name())) return name;
        }
        return null;
    }

    private void send(String command, String name) {
        String full = command.contains("{player}") ? command.replace("{player}", name) : command.trim() + " " + name;
        ChatUtils.sendPlayerMsg(full.startsWith("/") ? full : "/" + full, false);
    }

    private void debug(String text) {
        if (debug.get()) print("[debug] " + text);
    }

    private void print(String text) {
        printing = true;
        try {
            info("%s", text);
        } finally {
            printing = false;
        }
    }
}
