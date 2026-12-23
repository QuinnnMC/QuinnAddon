package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;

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
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class BedrockNuker extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    // ============================================================
    // GENERAL SETTINGS
    // ============================================================

    private final Setting<Double> range = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("range")
            .description("Maximum distance to target bedrock.")
            .defaultValue(6.0)
            .min(1.0)
            .max(6.0)
            .sliderMin(1.0)
            .sliderMax(6.0)
            .build()
    );

    private final Setting<SortMode> sortMode = sgGeneral.add(
        new EnumSetting.Builder<SortMode>()
            .name("sort-mode")
            .description("Determines which bedrock block is targeted.")
            .defaultValue(SortMode.Closest)
            .build()
    );

    private final Setting<MiningMode> miningMode = sgGeneral.add(
        new EnumSetting.Builder<MiningMode>()
            .name("mining-mode")
            .description("Determines which bedrock blocks can be targeted.")
            .defaultValue(MiningMode.All)
            .build()
    );

    private final Setting<Boolean> resetOnRangeExit = sgGeneral.add(
        new BoolSetting.Builder()
            .name("reset-on-range-exit")
            .description("Resets the current mining target when it moves out of range.")
            .defaultValue(true)
            .build()
    );

    // ============================================================
    // RENDER SETTINGS
    // ============================================================

    private final Setting<Boolean> render = sgRender.add(
        new BoolSetting.Builder()
            .name("render")
            .description("Render the block currently being mined.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> highlightBedrock = sgRender.add(
        new BoolSetting.Builder()
            .name("highlight-bedrock")
            .description("Highlights all bedrock that can be mined within range.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> renderGrowTicks = sgRender.add(
        new IntSetting.Builder()
            .name("render-grow-ticks")
            .description("Ticks required for the render box to grow to full size.")
            .defaultValue(20)
            .min(1)
            .max(20)
            .sliderMin(1)
            .sliderMax(20)
            .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(
        new EnumSetting.Builder<ShapeMode>()
            .name("shape-mode")
            .description("How blocks are rendered.")
            .defaultValue(ShapeMode.Both)
            .build()
    );

    private final Setting<SettingColor> sideColor = sgRender.add(
        new ColorSetting.Builder()
            .name("side-color")
            .description("Color of rendered block sides.")
            .defaultValue(new SettingColor(255, 255, 255, 40))
            .build()
    );

    private final Setting<SettingColor> lineColor = sgRender.add(
        new ColorSetting.Builder()
            .name("line-color")
            .description("Color of rendered block outlines.")
            .defaultValue(new SettingColor(255, 255, 255, 255))
            .build()
    );

    // ============================================================
    // STATE
    // ============================================================

    private BlockPos miningPos;
    private int renderTicks;
    private BlockPos lastRenderPos;

    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    public BedrockNuker() {
        super(
            QuinnAddon.CATEGORY,
            "bedrock-nuker",
            "Automatically mines nearby bedrock."
        );
    }

    // ============================================================
    // ACTIVATE / DEACTIVATE
    // ============================================================

    @Override
    public void onActivate() {
        miningPos = null;
        renderTicks = 0;
        lastRenderPos = null;
    }

    @Override
    public void onDeactivate() {
        stopMining();
    }

    // ============================================================
    // TICK
    // ============================================================

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            stopMining();
            return;
        }

        // Check existing target.
        if (miningPos != null) {
            if (!isBedrock(miningPos)) {
                stopMining();
            }
            else if (miningPos.getY() <= mc.level.getMinY()) {
                stopMining();
            }
            else if (!inRange(miningPos)) {
                if (resetOnRangeExit.get()) {
                    stopMining();
                } else {
                    return;
                }
            }
        }

        // Find a new target.
        if (miningPos == null) {
            BlockPos target = findBedrock();

            if (target == null) return;

            startMining(target);
        }

        // Continue mining.
        if (miningPos != null) {
            mineBlock();
        }
    }

    // ============================================================
    // START MINING
    // ============================================================

    private void startMining(BlockPos pos) {
        if (mc.gameMode == null) return;

        miningPos = pos.immutable();
        renderTicks = 0;
        lastRenderPos = miningPos.immutable();

        mc.gameMode.startDestroyBlock(
            miningPos,
            Direction.UP
        );

        if (mc.player != null) {
            mc.player.swing(
                net.minecraft.world.InteractionHand.MAIN_HAND
            );
        }
    }

    // ============================================================
    // MINE BLOCK
    // ============================================================

    private void mineBlock() {
        if (
            mc.player == null ||
            mc.level == null ||
            mc.gameMode == null ||
            miningPos == null
        ) {
            stopMining();
            return;
        }

        if (!isBedrock(miningPos)) {
            stopMining();
            return;
        }

        if (miningPos.getY() <= mc.level.getMinY()) {
            stopMining();
            return;
        }

        if (!inRange(miningPos)) {
            stopMining();
            return;
        }

        boolean breaking = mc.gameMode.continueDestroyBlock(
            miningPos,
            Direction.UP
        );

        if (breaking) {
            mc.player.swing(
                net.minecraft.world.InteractionHand.MAIN_HAND
            );
        }

        if (renderTicks < renderGrowTicks.get()) {
            renderTicks++;
        }
    }

    // ============================================================
    // FIND BEDROCK
    // ============================================================

    private BlockPos findBedrock() {
        if (mc.player == null || mc.level == null) {
            return null;
        }

        BlockPos playerPos = mc.player.blockPosition();

        int radius = (int) Math.ceil(range.get());

        double maxDistance = range.get() * range.get();

        BlockPos best = null;
        double bestDistance = 0.0;
        int bestY = Integer.MIN_VALUE;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.offset(x, y, z);

                    if (!isValidTarget(pos)) continue;

                    double distance = mc.player.distanceToSqr(
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5
                    );

                    if (distance > maxDistance) continue;

                    switch (sortMode.get()) {
                        case Closest -> {
                            if (best == null || distance < bestDistance) {
                                best = pos.immutable();
                                bestDistance = distance;
                            }
                        }

                        case Furthest -> {
                            if (best == null || distance > bestDistance) {
                                best = pos.immutable();
                                bestDistance = distance;
                            }
                        }

                        case TopDown -> {
                            if (
                                best == null ||
                                pos.getY() > bestY ||
                                (
                                    pos.getY() == bestY &&
                                    distance < bestDistance
                                )
                            ) {
                                best = pos.immutable();
                                bestY = pos.getY();
                                bestDistance = distance;
                            }
                        }
                    }
                }
            }
        }

        return best;
    }

    // ============================================================
    // VALID TARGET
    // ============================================================

    private boolean isValidTarget(BlockPos pos) {
        if (mc.player == null || mc.level == null) {
            return false;
        }

        if (!isBedrock(pos)) {
            return false;
        }

        // Never target the absolute bottom layer.
        if (pos.getY() <= mc.level.getMinY()) {
            return false;
        }

        // Flatten only mines at or above the player.
        if (
            miningMode.get() == MiningMode.Flatten &&
            pos.getY() < mc.player.getBlockY()
        ) {
            return false;
        }

        return true;
    }

    // ============================================================
    // HIGHLIGHT BEDROCK
    // ============================================================

    private void renderHighlightableBedrock(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;

        BlockPos playerPos = mc.player.blockPosition();

        int radius = (int) Math.ceil(range.get());
        double maxDistance = range.get() * range.get();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.offset(x, y, z);

                    if (!isValidTarget(pos)) continue;

                    double distance = mc.player.distanceToSqr(
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5
                    );

                    if (distance > maxDistance) continue;

                    if (miningPos != null && miningPos.equals(pos)) {
                        continue;
                    }

                    event.renderer.box(
                        pos,
                        sideColor.get(),
                        lineColor.get(),
                        shapeMode.get(),
                        0
                    );
                }
            }
        }
    }

    // ============================================================
    // BEDROCK CHECK
    // ============================================================

    private boolean isBedrock(BlockPos pos) {
        if (mc.level == null) return false;

        BlockState state = mc.level.getBlockState(pos);

        return state.is(Blocks.BEDROCK);
    }

    // ============================================================
    // RANGE CHECK
    // ============================================================

    private boolean inRange(BlockPos pos) {
        if (mc.player == null) return false;

        double maxDistance = range.get() * range.get();

        double distance = mc.player.distanceToSqr(
            pos.getX() + 0.5,
            pos.getY() + 0.5,
            pos.getZ() + 0.5
        );

        return distance <= maxDistance;
    }

    // ============================================================
    // STOP MINING
    // ============================================================

    private void stopMining() {
        if (mc.gameMode != null) {
            mc.gameMode.stopDestroyBlock();
        }

        miningPos = null;
        renderTicks = 0;
        lastRenderPos = null;
    }

    // ============================================================
    // RENDER
    // ============================================================

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.level == null) return;

        // Highlight every valid bedrock block.
        if (highlightBedrock.get()) {
            renderHighlightableBedrock(event);
        }

        // Render current target.
        if (!render.get()) return;
        if (miningPos == null) return;
        if (!isBedrock(miningPos)) return;
        if (miningPos.getY() <= mc.level.getMinY()) return;

        if (
            lastRenderPos == null ||
            !lastRenderPos.equals(miningPos)
        ) {
            lastRenderPos = miningPos.immutable();
            renderTicks = 0;
        }

        double progress =
            (double) renderTicks / renderGrowTicks.get();

        progress = Math.max(
            0.0,
            Math.min(1.0, progress)
        );

        double minSize = 0.05;

        double size =
            minSize +
            (1.0 - minSize) * progress;

        double centerX = miningPos.getX() + 0.5;
        double centerY = miningPos.getY() + 0.5;
        double centerZ = miningPos.getZ() + 0.5;

        double half = size / 2.0;

        event.renderer.box(
            centerX - half,
            centerY - half,
            centerZ - half,
            centerX + half,
            centerY + half,
            centerZ + half,
            sideColor.get(),
            lineColor.get(),
            shapeMode.get(),
            0
        );
    }

    // ============================================================
    // SORT MODES
    // ============================================================

    public enum SortMode {
        Closest,
        Furthest,
        TopDown
    }

    // ============================================================
    // MINING MODES
    // ============================================================

    public enum MiningMode {
        All,
        Flatten
    }
}