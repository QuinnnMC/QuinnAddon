package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;
import com.Quinn.addon.SoundRegistry;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.SoundEventListSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class DeathSounds extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private static final SoundEvent METAL_PIPE = SoundRegistry.METAL_PIPE;
    private static final SoundEvent VINE_BOOM = SoundRegistry.VINE_BOOM;

    private final Random random = new Random();

    /*
     * Minecraft sounds.
     *
     * Meteor's SoundEventListSetting provides the searchable
     * sound-event selection interface.
     */
    private final Setting<List<SoundEvent>> minecraftSounds = sgGeneral.add(
        new SoundEventListSetting.Builder()
            .name("minecraft-sounds")
            .description("Minecraft sounds that can randomly play when a player dies.")
            .build()
    );

    /*
     * Custom QuinnAddon sounds.
     *
     * These are separate from the normal Minecraft sound list.
     */
    private final Setting<List<SoundEvent>> customSounds = sgGeneral.add(
        new SoundEventListSetting.Builder()
            .name("custom-sounds")
            .description("Custom sounds that can randomly play when a player dies.")
            .defaultValue(new ArrayList<>(List.of(
                VINE_BOOM,
                METAL_PIPE
            )))
            .build()
    );

    private final Setting<Boolean> includeSelf = sgGeneral.add(
        new BoolSetting.Builder()
            .name("include-self")
            .description("Play the death sound when you die.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> volume = sgGeneral.add(
        new IntSetting.Builder()
            .name("volume")
            .description("Volume of the death sound.")
            .defaultValue(100)
            .min(1)
            .max(200)
            .sliderMin(1)
            .sliderMax(200)
            .build()
    );

    private final Setting<Integer> pitch = sgGeneral.add(
        new IntSetting.Builder()
            .name("pitch")
            .description("Sound pitch. 48 is normal pitch.")
            .defaultValue(48)
            .min(1)
            .max(100)
            .sliderMin(1)
            .sliderMax(100)
            .build()
    );

    private final Setting<Boolean> testSound = sgGeneral.add(
        new BoolSetting.Builder()
            .name("test-sound")
            .description("Play a randomly selected enabled sound once for testing.")
            .defaultValue(false)
            .build()
    );

    private final Map<UUID, Float> lastHealth = new HashMap<>();

    public DeathSounds() {
        super(
            QuinnAddon.CATEGORY,
            "death-sounds",
            "Plays a random selected sound when a player dies."
        );
    }

    @Override
    public void onActivate() {
        lastHealth.clear();

        if (mc.level != null) {
            for (Player player : mc.level.players()) {
                lastHealth.put(player.getUUID(), player.getHealth());
            }
        }
    }

    @Override
    public void onDeactivate() {
        lastHealth.clear();
        testSound.set(false);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        /*
         * Test sound.
         */
        if (testSound.get()) {
            playRandomSound();
            testSound.set(false);
        }

        /*
         * Detect players going from alive to dead.
         */
        for (Player player : mc.level.players()) {
            UUID id = player.getUUID();
            float health = player.getHealth();

            Float previousHealth = lastHealth.put(id, health);

            if (previousHealth != null
                && previousHealth > 0.0F
                && health <= 0.0F
                && (includeSelf.get() || player != mc.player)) {

                playRandomSound();
            }
        }

        /*
         * Remove players that are no longer in the level.
         */
        lastHealth.keySet().removeIf(
            id -> mc.level.getPlayerByUUID(id) == null
        );
    }

    private void playRandomSound() {
        if (mc.player == null || mc.getSoundManager() == null) return;

        List<SoundEvent> availableSounds = new ArrayList<>();

        /*
         * Add selected Minecraft sounds.
         */
        List<SoundEvent> selectedMinecraftSounds = minecraftSounds.get();

        if (selectedMinecraftSounds != null) {
            for (SoundEvent sound : selectedMinecraftSounds) {
                if (sound != null) {
                    availableSounds.add(sound);
                }
            }
        }

        /*
         * Add selected custom sounds.
         */
        List<SoundEvent> selectedCustomSounds = customSounds.get();

        if (selectedCustomSounds != null) {
            for (SoundEvent sound : selectedCustomSounds) {
                if (sound != null) {
                    availableSounds.add(sound);
                }
            }
        }

        /*
         * Don't play anything if no sounds are enabled.
         */
        if (availableSounds.isEmpty()) return;

        /*
         * Randomly select one of the enabled sounds.
         */
        SoundEvent selectedSound = availableSounds.get(
            random.nextInt(availableSounds.size())
        );

        playSound(selectedSound);
    }

    private void playSound(SoundEvent sound) {
        if (sound == null || mc.player == null || mc.getSoundManager() == null) return;

        /*
         * Volume:
         *
         * 1   = 0.01x
         * 100 = 1.00x
         * 200 = 2.00x
         */
        float soundVolume = volume.get() / 100.0F;

        /*
         * Pitch:
         *
         * 48 = normal pitch
         *
         * Values below 48 gradually lower the pitch.
         * Values above 48 gradually increase the pitch.
         */
        float soundPitch;

        if (pitch.get() <= 48) {
            soundPitch =
                0.1F
                + (pitch.get() - 1) / 47.0F * 0.9F;
        } else {
            soundPitch =
                1.0F
                + (pitch.get() - 48) / 52.0F;
        }

        /*
         * Minecraft 26.2 SimpleSoundInstance constructor:
         *
         * SoundEvent
         * SoundSource
         * volume
         * pitch
         * RandomSource
         * x
         * y
         * z
         */
        SoundInstance soundInstance = new SimpleSoundInstance(
            sound,
            SoundSource.MASTER,
            soundVolume,
            soundPitch,
            SoundInstance.createUnseededRandom(),
            mc.player.getX(),
            mc.player.getY(),
            mc.player.getZ()
        );

        mc.getSoundManager().play(soundInstance);
    }
}
