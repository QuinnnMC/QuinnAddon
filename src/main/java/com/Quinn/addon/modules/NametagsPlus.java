
package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.Freecam;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.NametagUtils;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.systems.friends.Friends;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Vector3d;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class NametagsPlus extends Module {
    public enum PlayerFilter { Friends, Non_Friends, All_Players }

    private final SettingGroup sgPlayers = settings.createGroup("Players");
    private final SettingGroup sgItems = settings.createGroup("Player Items");
    private final SettingGroup sgPearls = settings.createGroup("Ender Pearls");
    private final SettingGroup sgDroppedItems = settings.createGroup("Dropped Items");

    private final Map<UUID, Integer> totemPops = new ConcurrentHashMap<>();
    private final List<Entity> renderEntities = new ArrayList<>();
    private final Vector3d renderPos = new Vector3d();

    private static final Color NAMETAG_COLOR = new Color(255, 255, 255);
    private static final Color HEALTH_YELLOW = new Color(255, 255, 85);
    private static final Color HEALTH_GREEN = new Color(170, 255, 170);
    private static final Color HEALTH_RED = new Color(255, 85, 85);
    private static final Color POPS_YELLOW = new Color(255, 255, 85);

    private record LabelPart(String text, Color color) {}

    public final Setting<Boolean> players = sgPlayers.add(new BoolSetting.Builder()
        .name("players").description("Render customized player nametags.")
        .defaultValue(true).build());

    public final Setting<Double> playerScale = sgPlayers.add(new DoubleSetting.Builder()
        .name("player-scale").description("Player nametag scale.")
        .defaultValue(1.0).min(0.1).max(2.0).sliderMin(0.1).sliderMax(2.0).build());

    public final Setting<Boolean> showHealth = sgPlayers.add(new BoolSetting.Builder()
        .name("health").description("Show player health.")
        .defaultValue(true).build());

    public final Setting<Boolean> showPing = sgPlayers.add(new BoolSetting.Builder()
        .name("ping").description("Show player ping.")
        .defaultValue(true).build());

    public final Setting<Boolean> showSpeed = sgPlayers.add(new BoolSetting.Builder()
        .name("speed").description("Show player horizontal speed in blocks per second.")
        .defaultValue(false).build());

    public final Setting<Boolean> showDistance = sgPlayers.add(new BoolSetting.Builder()
        .name("distance").description("Show distance from you.")
        .defaultValue(false).build());

    public final Setting<Boolean> showGamemode = sgPlayers.add(new BoolSetting.Builder()
        .name("gamemode").description("Show the player's game mode.")
        .defaultValue(false).build());

    public final Setting<PlayerFilter> playerFilter = sgPlayers.add(new EnumSetting.Builder<PlayerFilter>()
        .name("player-filter").description("Choose which players receive customized nametags.")
        .defaultValue(PlayerFilter.All_Players).build());

    public final Setting<Boolean> serverDisplayName = sgPlayers.add(new BoolSetting.Builder()
        .name("server-display-name").description("Use the player's display name instead of their account name.")
        .defaultValue(true).build());

    public final Setting<Boolean> showPops = sgPlayers.add(new BoolSetting.Builder()
        .name("totem-pops").description("Show the player's tracked totem pops next to their name.")
        .defaultValue(false).build());

    public final Setting<Integer> itemDisplayRange = sgDroppedItems.add(new IntSetting.Builder()
        .name("item-display-range").description("Maximum distance in blocks for dropped item nametags.")
        .defaultValue(32).min(8).max(128).sliderMin(8).sliderMax(128).build());

    public final Setting<Boolean> showEquipment = sgItems.add(new BoolSetting.Builder()
        .name("show-equipment").description("Show the player's armor and mainhand/offhand items.")
        .defaultValue(true).build());

    public final Setting<Boolean> showOwnEquipment = sgPlayers.add(new BoolSetting.Builder()
        .name("show-own-equipment")
        .description("Show your own armor and hand items above your nametag (including in Freecam).")
        .defaultValue(false).visible(() -> showEquipment.get()).build());

    public final Setting<Boolean> ignorePlayersWithoutEquipment = sgItems.add(new BoolSetting.Builder()
        .name("ignore-no-equipment")
        .description("Do not render player nametags when they have no equipment in armor, mainhand, or offhand.")
        .defaultValue(false).visible(showEquipment::get).build());

    public final Setting<Boolean> pearls = sgPearls.add(new BoolSetting.Builder()
        .name("ender-pearls").description("Render ender pearl nametags.")
        .defaultValue(true).build());

    public final Setting<Double> pearlScale = sgPearls.add(new DoubleSetting.Builder()
        .name("pearl-scale").description("Ender pearl nametag scale.")
        .defaultValue(1.0).min(0.1).max(2.0).sliderMin(0.1).sliderMax(2.0).build());

    public final Setting<Boolean> pearlDistance = sgPearls.add(new BoolSetting.Builder()
        .name("pearl-distance").description("Show ender pearl distance.")
        .defaultValue(true).build());

    public final Setting<Boolean> pearlThrower = sgPearls.add(new BoolSetting.Builder()
        .name("pearl-thrower").description("Show who threw the ender pearl.")
        .defaultValue(true).build());

    public final Setting<Boolean> droppedItems = sgDroppedItems.add(new BoolSetting.Builder()
        .name("dropped-items").description("Render dropped item nametags.")
        .defaultValue(true).build());

    public final Setting<Double> itemScale = sgDroppedItems.add(new DoubleSetting.Builder()
        .name("item-scale").description("Dropped item nametag scale.")
        .defaultValue(1.0).min(0.1).max(2.0).sliderMin(0.1).sliderMax(2.0).build());

    public final Setting<List<Item>> itemFilter = sgDroppedItems.add(new ItemListSetting.Builder()
        .name("shown-items").description("Only show dropped items selected in this list.")
        .defaultValue(new ArrayList<>()).build());

    public NametagsPlus() {
        super(QuinnAddon.CATEGORY, "nametags+", "Customizable player, ender pearl, and dropped-item nametags.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        renderEntities.clear();
        if (mc.level == null || mc.player == null) return;

        // Drop pop history for players who died or are no longer in the current world.
        java.util.Set<UUID> presentPlayers = new java.util.HashSet<>();
        for (Player player : mc.level.players()) {
            if (player.isAlive()) presentPlayers.add(player.getUUID());
            else totemPops.remove(player.getUUID());
        }
        totemPops.keySet().removeIf(uuid -> !presentPlayers.contains(uuid));

        for (Entity entity : mc.level.entitiesForRendering()) {
            boolean self = entity == mc.player;

            if (self) {
                boolean freecamActive = Modules.get().get(Freecam.class).isActive();
                if (mc.options.getCameraType().isFirstPerson() && !freecamActive) continue;
            } else if (!shouldRenderName(entity)) {
                continue;
            }

            if (entity instanceof Player player
                && ignorePlayersWithoutEquipment.get()
                && !hasEquipment(player)) continue;

            if (entity instanceof Player) {
                renderEntities.add(entity);
            }
        }

        // Freecam may render a separate camera entity and omit the local player from
        // entitiesForRendering. Add the real player so their custom nametag/equipment
        // can still be drawn at the player's world position.
        if (Modules.get().get(Freecam.class).isActive()
            && !renderEntities.contains(mc.player)) {
            renderEntities.add(mc.player);
        }

        renderEntities.sort((a, b) -> Double.compare(b.distanceToSqr(mc.player), a.distanceToSqr(mc.player)));
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (mc.level == null || mc.player == null) return;

        TextRenderer text = TextRenderer.get();
        boolean shadow = false;

        for (Entity entity : renderEntities) {
            boolean self = entity == mc.player;
            double scale = entity instanceof Player ? playerScale.get() : 1.0;

            Utils.set(renderPos, entity, event.tickDelta);
            // Place the custom player label above the full player model, rather than
            // at eye height where it can overlap the armor/head overlay.
            double entityHeight = entity.getBbHeight() + 0.65;
            renderPos.add(0, entityHeight, 0);

            if (!NametagUtils.to2D(renderPos, scale)) continue;

            Component component = self ? Component.empty() : customizeName(entity, entity.getName());
            String label = component == null ? "" : component.getString();
            if (label.isBlank() && !(entity instanceof Player) && !(self && showOwnEquipment.get() && showEquipment.get())) continue;

            List<List<LabelPart>> rows = entity instanceof Player player
                ? getPlayerLabelRows(player)
                : (label.isBlank() ? new ArrayList<>() : List.of(List.of(new LabelPart(label, NAMETAG_COLOR))));

            if (rows.isEmpty()) continue;
            NametagUtils.begin(renderPos, event.graphics);
            double textHeight = text.getHeight(shadow);
            // Player Scale is applied by NametagUtils.to2D above so both the text
            // and the nametag's projected layout use the same scale.
            if (entity instanceof Player player && showEquipment.get() && (!self || showOwnEquipment.get())) {
                List<ItemStack> stacks = getEquipmentStacks(player);
                if (!stacks.isEmpty()) {
                    int iconSize = 96;
                    int totalWidth = stacks.size() * iconSize;
                    int startX = -totalWidth / 2;
                    int iconY = (int) Math.ceil(-textHeight * (rows.size() + 1) + 2);
                    for (int i = 0; i < stacks.size(); i++) {
                        RenderUtils.drawItem(event.graphics, stacks.get(i), startX + i * iconSize, iconY, 6.0f, true);
                    }
                }
            }

            double y = -textHeight * rows.size();
            for (List<LabelPart> row : rows) {
                double rowWidth = 0;
                for (LabelPart part : row) rowWidth += text.getWidth(part.text(), shadow);
                double drawX = -rowWidth / 2.0;
                for (LabelPart part : row) {
                    text.beginBig(event.graphics);
                    text.render(part.text(), drawX, y, part.color(), shadow);
                    text.end();
                    drawX += text.getWidth(part.text(), shadow);
                }
                y += textHeight;
            }
            NametagUtils.end(event.graphics);
        }
    }

    private List<List<LabelPart>> getPlayerLabelRows(Player player) {
        List<List<LabelPart>> rows = new ArrayList<>();
        String playerName = serverDisplayName.get()
            ? player.getDisplayName().getString()
            : player.getGameProfile().name();
        boolean enemy = com.Quinn.addon.commands.EnemyManager.isEnemy(player.getGameProfile().name());
        Color nameColor = enemy ? new Color(139, 0, 0) : NAMETAG_COLOR;

        List<LabelPart> movement = new ArrayList<>();
        if (showSpeed.get()) movement.add(new LabelPart("[" + (Math.round(player.getDeltaMovement().horizontalDistance() * 200.0) / 10.0) + " bps]", NAMETAG_COLOR));
        if (showDistance.get()) movement.add(new LabelPart((movement.isEmpty() ? "" : "  ") + "[" + (Math.round(mc.player.distanceTo(player) * 10.0) / 10.0) + "m]", NAMETAG_COLOR));

        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player.getUUID());
        List<LabelPart> status = new ArrayList<>();
        if (showPing.get() && info != null) {
            int ping = Math.max(0, info.getLatency());
            status.add(new LabelPart("[" + ping + "ms]", pingColor(ping)));
        }
        if (showPops.get()) status.add(new LabelPart((status.isEmpty() ? "" : "  ") + "[" + totemPops.getOrDefault(player.getUUID(), 0) + " pops]", POPS_YELLOW));

        List<LabelPart> identity = new ArrayList<>();
        if (showGamemode.get() && info != null && info.getGameMode() != null) {
            String mode = switch (info.getGameMode()) {
                case SURVIVAL -> "S";
                case CREATIVE -> "C";
                case ADVENTURE -> "A";
                case SPECTATOR -> "SP";
            };
            identity.add(new LabelPart("[" + mode + "]  ", NAMETAG_COLOR));
        }
        if (enemy) identity.add(new LabelPart("[E] ", nameColor));
        identity.add(new LabelPart(playerName, nameColor));
        if (showHealth.get()) {
            float health = player.getHealth() + player.getAbsorptionAmount();
            Color healthColor = health > 20.0f ? HEALTH_YELLOW : health > 12.0f ? HEALTH_GREEN : HEALTH_RED;
            identity.add(new LabelPart("  " + (Math.round(health * 10.0) / 10.0) + "❤", healthColor));
        }

        // Rows are drawn from top to bottom: equipment, speed/distance, ping/pops, identity.
        // The empty first row reserves space for the equipment icons above the text.
        rows.add(new ArrayList<>()); // equipment row reserved at the top
        rows.add(movement);
        rows.add(status);
        rows.add(identity);
        return rows;
    }

    private Color pingColor(int ping) {
        if (ping < 15) return new Color(85, 85, 255);             // blue
        if (ping <= 30) return new Color(85, 255, 255);           // cyan
        if (ping <= 50) return new Color(128, 255, 0);            // lime green
        if (ping <= 100) return new Color(0, 255, 0);             // green
        if (ping <= 150) return new Color(154, 205, 50);          // yellow green
        if (ping <= 200) return new Color(255, 255, 0);           // yellow
        if (ping <= 300) return new Color(255, 165, 0);           // orange
        if (ping <= 1000) return new Color(255, 0, 0);            // red
        return new Color(139, 0, 0);                              // dark red
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (mc.level == null || !(event.packet instanceof ClientboundEntityEventPacket packet)) return;
        if (packet.getEventId() != 35) return;

        Entity entity = packet.getEntity(mc.level);
        if (entity instanceof Player player) {
            totemPops.merge(player.getUUID(), 1, Integer::sum);
        }
    }

    @Override
    public void onActivate() {
        totemPops.clear();
    }

    public boolean shouldRenderName(Entity entity) {
        if (entity instanceof Player player) {
            if (!players.get()) return false;
            if (player == mc.player) return false;

            boolean friend = Friends.get().isFriend(player);
            if (playerFilter.get() == PlayerFilter.Friends && !friend) return false;
            if (playerFilter.get() == PlayerFilter.Non_Friends && friend) return false;

            return true;
        }

        if (entity instanceof ThrownEnderpearl) return pearls.get();

        if (entity instanceof ItemEntity itemEntity) {
            if (!droppedItems.get()) return false;
            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty() || stack.getItem() == net.minecraft.world.item.Items.AIR) return false;
            if (mc.player != null && mc.player.distanceTo(itemEntity) > itemDisplayRange.get()) return false;
            List<Item> selected = itemFilter.get();
            return selected.isEmpty() || selected.contains(stack.getItem());
        }

        return true;
    }

    public Component customizeName(Entity entity, Component original) {
        if (mc.player == null || original == null) return original;

        StringBuilder label = new StringBuilder();

        if (entity instanceof Player) return Component.empty();

        if (entity instanceof ThrownEnderpearl pearl) {
            label.append("Ender Pearl");
            if (pearlDistance.get()) label.append("  ").append(Math.round(mc.player.distanceTo(pearl) * 10.0) / 10.0).append("m");
            if (pearlThrower.get() && pearl.getOwner() != null) label.append("  ").append(pearl.getOwner().getName().getString());
            return Component.literal(label.toString());
        }

        if (entity instanceof ItemEntity itemEntity) {
            ItemStack stack = itemEntity.getItem();
            return Component.literal(stack.getCount() + "x " + stack.getHoverName().getString());
        }

        return original;
    }

    private List<ItemStack> getEquipmentStacks(Player player) {
        List<ItemStack> stacks = new ArrayList<>();

        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
            net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.FEET
        }) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) stacks.add(stack);
        }

        if (!player.getMainHandItem().isEmpty()) stacks.add(player.getMainHandItem());
        if (!player.getOffhandItem().isEmpty()) stacks.add(player.getOffhandItem());

        return stacks;
    }

    private boolean hasEquipment(Player player) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return true;

        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
            net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.FEET
        }) {
            if (!player.getItemBySlot(slot).isEmpty()) return true;
        }

        return false;
    }

}
