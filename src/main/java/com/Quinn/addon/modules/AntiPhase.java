package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;
import com.Quinn.addon.commands.EnemyManager;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AntiPhase extends Module {
    private final SettingGroup sgGeneral =
        settings.getDefaultGroup();

    private final SettingGroup sgTarget =
        settings.createGroup("Targeting");

    private enum SwingMode { Client, Server, None }
    private final Setting<SwingMode> swingMode = sgGeneral.add(
        new EnumSetting.Builder<SwingMode>().name("swing")
            .description("Placement swing mode: client, server, or none.")
            .defaultValue(SwingMode.Client).build()
    );
    private void swingAfterPlace() {
        if (mc.player == null) return;
        if (swingMode.get() == SwingMode.Client) mc.player.swing(InteractionHand.MAIN_HAND);
        else if (swingMode.get() == SwingMode.Server && mc.getConnection() != null)
            mc.getConnection().send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
    }


    // ============================================================
    // GENERAL SETTINGS
    // ============================================================

    private final Setting<PlaceMode> placeMode =
        sgGeneral.add(
            new EnumSetting.Builder<PlaceMode>()
                .name("place-with")
                .description("What type of block to use for AntiPhase.")
                .defaultValue(PlaceMode.Scaffolding)
                .build()
        );

    private final Setting<DelayMode> delayMode =
        sgGeneral.add(
            new EnumSetting.Builder<DelayMode>()
                .name("delay-mode")
                .description("How the placement delay is measured.")
                .defaultValue(DelayMode.Ticks)
                .build()
        );

    private final Setting<Integer> delayTicks =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("delay-ticks")
                .description("Delay between placements in ticks.")
                .defaultValue(1)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .visible(() -> delayMode.get() == DelayMode.Ticks)
                .build()
        );

    private final Setting<Double> delaySeconds =
        sgGeneral.add(
            new DoubleSetting.Builder()
                .name("delay-seconds")
                .description("Delay between placements in seconds.")
                .defaultValue(0.05)
                .min(0.01)
                .max(1.00)
                .sliderMin(0.01)
                .sliderMax(1.00)
                .decimalPlaces(2)
                .visible(() -> delayMode.get() == DelayMode.Seconds)
                .build()
        );

    private final Setting<Boolean> rotate =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("rotate")
                .description("Rotate towards the block when placing.")
                .defaultValue(true)
                .build()
        );

    private final Setting<Boolean> pauseOnEat =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("pause-on-eat")
                .description("Pause placement when using an item.")
                .defaultValue(false)
                .build()
        );

    private final Setting<Boolean> pauseWhileMining =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("pause-while-mining")
                .description("Pause placement while mining a block.")
                .defaultValue(false)
                .build()
        );

    private final Setting<Boolean> placeOnFace =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("place-on-face")
                .description("Also attempt to place a block at the target's face level.")
                .defaultValue(false)
                .build()
        );

    // ============================================================
    // HIGHLIGHT SETTINGS
    // ============================================================

    private final Setting<Boolean> highlight =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("highlight")
                .description("Highlight the block that was most recently placed.")
                .defaultValue(true)
                .build()
        );

    private final Setting<SettingColor> highlightColor =
        sgGeneral.add(
            new ColorSetting.Builder()
                .name("highlight-color")
                .description("Color used to highlight the most recently placed block.")
                .defaultValue(new SettingColor(255, 255, 255, 255))
                .visible(highlight::get)
                .build()
        );

    private final Setting<HighlightMode> highlightMode =
        sgGeneral.add(
            new EnumSetting.Builder<HighlightMode>()
                .name("highlight-mode")
                .description("How the placed block should be highlighted.")
                .defaultValue(HighlightMode.Both)
                .visible(highlight::get)
                .build()
        );

    // ============================================================
    // TARGETING SETTINGS
    // ============================================================

    private final Setting<Double> range =
        sgTarget.add(
            new DoubleSetting.Builder()
                .name("range")
                .description("Maximum target range for AntiPhase.")
                .defaultValue(4.5)
                .min(1.0)
                .sliderMin(1.0)
                .sliderMax(12.0)
                .build()
        );

    private final Setting<Boolean> ignoreFriends =
        sgTarget.add(
            new BoolSetting.Builder()
                .name("ignore-friends")
                .description("Do not target players on your friends list.")
                .defaultValue(true)
                .build()
        );

    private final Setting<Boolean> ignoreNaked =
        sgTarget.add(
            new BoolSetting.Builder()
                .name("ignore-naked")
                .description("Ignore players with no armor equipped.")
                .defaultValue(false)
                .build()
        );

    // ============================================================
    // STATE
    // ============================================================

    private long lastPlaceTime;
    private long lastPlaceTick;

    private BlockPos highlightedPos;

    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    public AntiPhase() {
        super(
            QuinnAddon.CATEGORY,
            "antiphase",
            "Prevents targets from phasing into blocks."
        );
    }

    // ============================================================
    // ACTIVATE
    // ============================================================

    @Override
    public void onActivate() {
        lastPlaceTime = 0;
        lastPlaceTick = -1000;
        highlightedPos = null;
    }

    @Override
    public void onDeactivate() {
        highlightedPos = null;
    }

    // ============================================================
    // TICK
    // ============================================================

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return;
        }

        // --------------------------------------------------------
        // PAUSE WHILE EATING / USING ITEM
        // --------------------------------------------------------

        if (
            pauseOnEat.get() &&
            mc.player.isUsingItem()
        ) {
            return;
        }

        // --------------------------------------------------------
        // PAUSE WHILE MINING
        // --------------------------------------------------------

        if (
            pauseWhileMining.get() &&
            mc.gameMode != null &&
            mc.gameMode.isDestroying()
        ) {
            return;
        }

        // --------------------------------------------------------
        // DELAY
        // --------------------------------------------------------

        if (!isDelayComplete()) {
            return;
        }

        // --------------------------------------------------------
        // FIND TARGETS
        // --------------------------------------------------------

        List<Player> targets = findTargets();

        if (targets.isEmpty()) {
            return;
        }

        targets.sort(
            Comparator.comparingDouble(
                player -> mc.player.distanceToSqr(player)
            )
        );

        // --------------------------------------------------------
        // FIND BLOCK
        // --------------------------------------------------------

        FindItemResult blockItem = findPlacementItem();

        if (!blockItem.found()) {
            return;
        }

        // --------------------------------------------------------
        // PLACE
        // --------------------------------------------------------

        for (Player target : targets) {
            BlockPos targetPos =
                BlockPos.containing(
                    target.getX(),
                    target.getY(),
                    target.getZ()
                );

            // Don't place inside yourself.
            if (
                targetPos.equals(
                    BlockPos.containing(
                        mc.player.getX(),
                        mc.player.getY(),
                        mc.player.getZ()
                    )
                )
            ) {
                continue;
            }

            // ----------------------------------------------------
            // TARGET FEET
            // ----------------------------------------------------

            if (tryPlace(targetPos, blockItem)) {
                return;
            }

            // ----------------------------------------------------
            // TARGET FACE
            // ----------------------------------------------------

            if (placeOnFace.get()) {
                BlockPos facePos = targetPos.above();

                if (tryPlace(facePos, blockItem)) {
                    return;
                }
            }
        }
    }

    // ============================================================
    // DELAY
    // ============================================================

    private boolean isDelayComplete() {
        if (delayMode.get() == DelayMode.Ticks) {
            return mc.level.getGameTime() - lastPlaceTick >= delayTicks.get();
        }

        long delayMillis =
            (long) (delaySeconds.get() * 1000.0);

        return System.currentTimeMillis() - lastPlaceTime >= delayMillis;
    }

    // ============================================================
    // FIND PLACEMENT ITEM
    // ============================================================

    private FindItemResult findPlacementItem() {
        return InvUtils.findInHotbar(
            stack -> {
                if (!(stack.getItem() instanceof BlockItem blockItem)) {
                    return false;
                }

                Block block = blockItem.getBlock();

                return switch (placeMode.get()) {
                    case Scaffolding ->
                        block == Blocks.SCAFFOLDING;

                    case Ladders ->
                        block == Blocks.LADDER;

                    case Buttons ->
                        block.defaultBlockState().is(
                            net.minecraft.tags.BlockTags.BUTTONS
                        );

                    case Torch ->
                        isTorch(block);

                    case PressurePlate ->
                        block.defaultBlockState().is(
                            net.minecraft.tags.BlockTags.PRESSURE_PLATES
                        );
                };
            }
        );
    }

    // ============================================================
    // TORCH CHECK
    // ============================================================

    private boolean isTorch(Block block) {
        return block == Blocks.TORCH
            || block == Blocks.WALL_TORCH
            || block == Blocks.SOUL_TORCH
            || block == Blocks.SOUL_WALL_TORCH
            || block == Blocks.REDSTONE_TORCH
            || block == Blocks.REDSTONE_WALL_TORCH;
    }

    // ============================================================
    // PLACE BLOCK
    // ============================================================

    private boolean tryPlace(
        BlockPos pos,
        FindItemResult blockItem
    ) {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        // Position must be replaceable.
        if (
            !mc.level
                .getBlockState(pos)
                .canBeReplaced()
        ) {
            return false;
        }

        boolean placed = BlockUtils.place(
            pos,
            blockItem,
            rotate.get(),
            rotate.get() ? 50 : 0,
            false, true, false
        );

        if (placed) {
            swingAfterPlace();
            lastPlaceTime = System.currentTimeMillis();
            lastPlaceTick = mc.level.getGameTime();

            if (highlight.get()) {
                highlightedPos = pos.immutable();
            }
        }

        return placed;
    }

    // ============================================================
    // RENDER HIGHLIGHT
    // ============================================================

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (
            !highlight.get() ||
            highlightedPos == null
        ) {
            return;
        }

        if (
            mc.level == null ||
            mc.level.getBlockState(highlightedPos).isAir()
        ) {
            highlightedPos = null;
            return;
        }

        Color color = highlightColor.get();

        switch (highlightMode.get()) {
            case Lines ->
                event.renderer.box(
                    highlightedPos,
                    color,
                    color,
                    ShapeMode.Lines,
                    1
                );

            case Sides ->
                event.renderer.box(
                    highlightedPos,
                    color,
                    color,
                    ShapeMode.Sides,
                    1
                );

            case Both ->
                event.renderer.box(
                    highlightedPos,
                    color,
                    color,
                    ShapeMode.Both,
                    1
                );
        }
    }

    // ============================================================
    // FIND TARGETS
    // ============================================================

    private List<Player> findTargets() {
        List<Player> list =
            new ArrayList<>();

        if (
            mc.player == null ||
            mc.level == null
        ) {
            return list;
        }

        for (Player player : mc.level.players()) {
            // Ignore yourself.
            if (player == mc.player) {
                continue;
            }

            // Ignore dead players.
            if (!player.isAlive()) {
                continue;
            }

            // Ignore friends.
            if (
                ignoreFriends.get() &&
                Friends.get().isFriend(player) &&
                !EnemyManager.isEnemy(player.getGameProfile().name())
            ) {
                continue;
            }

            // Ignore naked players.
            if (
                ignoreNaked.get() &&
                isNaked(player)
            ) {
                continue;
            }

            // Range check.
            if (
                mc.player.distanceTo(player) >
                range.get()
            ) {
                continue;
            }

            list.add(player);
        }

        list.sort(Comparator
            .comparing((Player player) -> !EnemyManager.isEnemy(player.getGameProfile().name()))
            .thenComparingDouble(player -> mc.player.distanceToSqr(player)));
        return list;
    }

    // ============================================================
    // NAKED CHECK
    // ============================================================

    private boolean isNaked(Player player) {
        return isEmpty(
            player.getItemBySlot(
                EquipmentSlot.HEAD
            )
        )
        && isEmpty(
            player.getItemBySlot(
                EquipmentSlot.CHEST
            )
        )
        && isEmpty(
            player.getItemBySlot(
                EquipmentSlot.LEGS
            )
        )
        && isEmpty(
            player.getItemBySlot(
                EquipmentSlot.FEET
            )
        );
    }

    // ============================================================
    // EMPTY STACK CHECK
    // ============================================================

    private boolean isEmpty(ItemStack stack) {
        return stack == null ||
            stack.isEmpty();
    }

    // ============================================================
    // ENUMS
    // ============================================================

    public enum PlaceMode {
        Scaffolding,
        Ladders,
        Buttons,
        Torch,
        PressurePlate
    }

    public enum DelayMode {
        Ticks,
        Seconds
    }

    public enum HighlightMode {
        Lines,
        Sides,
        Both
    }
}