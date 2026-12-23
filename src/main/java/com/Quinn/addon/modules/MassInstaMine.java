
/*
 * Original code credit: h_ux
 */
package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;

import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class MassInstaMine extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    // GENERAL

    private final Setting<ListMode> listMode = sgGeneral.add(
        new EnumSetting.Builder<ListMode>()
            .name("list-mode")
            .description("Whether to blacklist or whitelist blocks.")
            .defaultValue(ListMode.Blacklist)
            .build()
    );

    private final Setting<List<Block>> blocksToSkip = sgGeneral.add(
        new BlockListSetting.Builder()
            .name("blocks-to-skip")
            .description("Skips instamining these blocks.")
            .build()
    );

    private final Setting<List<Block>> blocksToBreakList = sgGeneral.add(
        new BlockListSetting.Builder()
            .name("blocks-to-break")
            .description("Only instamines these blocks in whitelist mode.")
            .build()
    );

    private final Setting<Integer> radius = sgGeneral.add(
        new IntSetting.Builder()
            .name("mine-radius")
            .description("Radius around the player to mine blocks.")
            .defaultValue(4)
            .min(1)
            .max(6)
            .sliderRange(1, 6)
            .build()
    );

    private final Setting<Integer> height = sgGeneral.add(
        new IntSetting.Builder()
            .name("mine-height")
            .description("Height range above and below the player.")
            .defaultValue(2)
            .min(1)
            .max(6)
            .sliderRange(1, 6)
            .build()
    );

    private final Setting<Boolean> swing = sgGeneral.add(
        new BoolSetting.Builder()
            .name("swing-hand")
            .description("Swings the hand when instamining.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(
        new BoolSetting.Builder()
            .name("rotate")
            .description("Rotates toward the mined block.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> onlySuitableTools = sgGeneral.add(
        new BoolSetting.Builder()
            .name("only-suitable-tools")
            .description("Only mines blocks when the held tool breaks them faster than an empty hand.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> dontMineBelowFeet = sgGeneral.add(
        new BoolSetting.Builder()
            .name("dont-mine-below-feet")
            .description("Prevents mining blocks below your feet.")
            .defaultValue(false)
            .build()
    );

    // RENDER

    private final Setting<Boolean> render = sgRender.add(
        new BoolSetting.Builder()
            .name("render")
            .description("Renders blocks being mined.")
            .defaultValue(true)
            .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(
        new EnumSetting.Builder<ShapeMode>()
            .name("shape-mode")
            .defaultValue(ShapeMode.Both)
            .visible(render::get)
            .build()
    );

    private final Setting<SettingColor> sideColor = sgRender.add(
        new ColorSetting.Builder()
            .name("side-color")
            .defaultValue(new SettingColor(225, 25, 25, 45))
            .visible(() -> render.get() && shapeMode.get().sides())
            .build()
    );

    private final Setting<SettingColor> lineColor = sgRender.add(
        new ColorSetting.Builder()
            .name("line-color")
            .defaultValue(new SettingColor(225, 25, 25, 255))
            .visible(() -> render.get() && shapeMode.get().lines())
            .build()
    );

    // INTERNAL STATE

    private final List<BlockPos> blocksToBreak = new ArrayList<>();

    private Direction direction = Direction.UP;

    private boolean shouldMine;
    private boolean hasSentBurst;

    private int mineTimer;

    public MassInstaMine() {
        super(
            QuinnAddon.CATEGORY,
            "mass-insta-mine",
            "Original code by h_ux. Mines nearby blocks when you start mining a block."
        );
    }

    @Override
    public void onActivate() {
        reset();
    }

    @Override
    public void onDeactivate() {
        reset();
    }

    private void reset() {
        blocksToBreak.clear();

        direction = Direction.UP;

        shouldMine = false;
        hasSentBurst = false;

        mineTimer = 0;
    }

    // DETECT START MINING

    @EventHandler
    private void onSendPacket(PacketEvent.Send event) {
        if (mc.player == null || mc.level == null) {
            return;
        }

        if (!(event.packet instanceof ServerboundPlayerActionPacket packet)) {
            return;
        }

        if (packet.getAction() != ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
            return;
        }

        ItemStack stack = mc.player.getMainHandItem();

        if (!isTool(stack)) {
            return;
        }

        direction = packet.getDirection();

        // Only start a new burst if one isn't already running.
        if (!shouldMine) {
            shouldMine = true;
            hasSentBurst = false;
            mineTimer = 0;

            findBlocksToMine();
        }
    }

    // TICK

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) {
            reset();
            return;
        }

        if (!shouldMine) {
            return;
        }

        // Remove blocks that are already gone or are no longer valid.
        blocksToBreak.removeIf(
            pos -> mc.level.getBlockState(pos).isAir() || !shouldBreak(pos)
        );

        if (blocksToBreak.isEmpty()) {
            shouldMine = false;
            hasSentBurst = false;
            return;
        }

        // Send the complete mining burst once.
        if (!hasSentBurst) {
            hasSentBurst = true;

            sendBreakPackets();

            // Keep the render visible briefly.
            mineTimer = 5;
        }

        if (mineTimer > 0) {
            mineTimer--;

            if (mineTimer <= 0) {
                shouldMine = false;
                hasSentBurst = false;
                blocksToBreak.clear();
            }
        }
    }

    // FIND BLOCKS

    private void findBlocksToMine() {
        blocksToBreak.clear();

        if (mc.player == null || mc.level == null) {
            return;
        }

        BlockPos center = mc.player.blockPosition();

        int r = radius.get();
        int h = height.get();

        for (int x = -r; x <= r; x++) {
            for (int y = -h; y <= h; y++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos pos = center.offset(x, y, z);

                    if (dontMineBelowFeet.get() && pos.getY() < center.getY()) {
                        continue;
                    }

                    if (!shouldBreak(pos)) {
                        continue;
                    }

                    blocksToBreak.add(pos);
                }
            }
        }

        blocksToBreak.sort(
            Comparator.comparingDouble(pos -> pos.distSqr(center))
        );
    }

    // VALIDATE BLOCK

    private boolean shouldBreak(BlockPos pos) {
        if (mc.level == null) {
            return false;
        }

        BlockState state = mc.level.getBlockState(pos);

        if (state.isAir()) {
            return false;
        }

        if (!BlockUtils.canBreak(pos)) {
            return false;
        }

        if (onlySuitableTools.get()) {
            ItemStack held = mc.player != null
                ? mc.player.getMainHandItem()
                : ItemStack.EMPTY;

            // FIX: Get the destroy speed from the held item.
            if (held.isEmpty() || held.getDestroySpeed(state) <= 1.0f) {
                return false;
            }
        }

        Block block = state.getBlock();

        return switch (listMode.get()) {
            case Blacklist -> !blocksToSkip.get().contains(block);
            case Whitelist -> blocksToBreakList.get().contains(block);
        };
    }

    // SEND BREAK PACKETS

    private void sendBreakPackets() {
        if (
            mc.player == null
                || mc.level == null
                || mc.getConnection() == null
        ) {
            return;
        }

        Direction dir = direction != null ? direction : Direction.UP;

        for (BlockPos pos : blocksToBreak) {
            if (mc.level.getBlockState(pos).isAir()) {
                continue;
            }

            if (!shouldBreak(pos)) {
                continue;
            }

            if (rotate.get()) {
                Rotations.rotate(
                    Rotations.getYaw(pos),
                    Rotations.getPitch(pos)
                );
            }

            // Start destroying the block.
            mc.getConnection().send(
                new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    pos,
                    dir
                )
            );

            if (swing.get()) {
                mc.getConnection().send(
                    new ServerboundSwingPacket(InteractionHand.MAIN_HAND)
                );

                mc.player.swing(InteractionHand.MAIN_HAND);
            }

            // Stop destroying the block.
            mc.getConnection().send(
                new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK,
                    pos,
                    dir
                )
            );
        }
    }

    // RENDER

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!render.get()) {
            return;
        }

        for (BlockPos pos : blocksToBreak) {
            event.renderer.box(
                pos,
                sideColor.get(),
                lineColor.get(),
                shapeMode.get(),
                0
            );
        }
    }

    // TOOL CHECK

    public static boolean isTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        return stack.is(ItemTags.PICKAXES)
            || stack.is(ItemTags.AXES)
            || stack.is(ItemTags.SHOVELS)
            || stack.is(Items.SHEARS);
    }

    public enum ListMode {
        Blacklist,
        Whitelist
    }
}
