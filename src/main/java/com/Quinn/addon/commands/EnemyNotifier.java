package com.Quinn.addon.commands;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Announces when a tracked enemy first becomes visible to the client. */
public final class EnemyNotifier {
    private final Set<UUID> currentlyVisible = new HashSet<>();

    public EnemyNotifier() {
        MeteorClient.EVENT_BUS.subscribe(this);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.level == null || mc.player == null) {
            currentlyVisible.clear();
            return;
        }

        Set<UUID> visibleNow = new HashSet<>();
        for (Player player : mc.level.players()) {
            if (player == mc.player) continue;
            String username = player.getGameProfile().name();
            if (!EnemyManager.isEnemy(username)) continue;

            visibleNow.add(player.getUUID());
            if (!currentlyVisible.contains(player.getUUID())) {
                ChatUtils.sendMsg(net.minecraft.network.chat.Component.literal("§4[Enemy] §c" + username + " is in your render distance."));
            }
        }

        currentlyVisible.clear();
        currentlyVisible.addAll(visibleNow);
    }
}
