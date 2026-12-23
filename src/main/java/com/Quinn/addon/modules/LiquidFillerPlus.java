package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.world.InteractionHand;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class LiquidFillerPlus extends Module {
    private enum SwingMode { Client, Server, None }
    private final Setting<SwingMode> swingMode = settings.getDefaultGroup().add(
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

    private final Setting<Boolean> silentSwap = settings.getDefaultGroup().add(
        new BoolSetting.Builder()
            .name("silent-swap")
            .description("Use silent inventory swapping when selecting a block to place.")
            .defaultValue(false)
            .build()
    );

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgFilter = settings.createGroup("Filter");
    private final SettingGroup sgRender = settings.createGroup("Render");

    // ============================================================
    // GENERAL
    // ============================================================

    private final Setting<LiquidMode> liquidMode = sgGeneral.add(
        new EnumSetting.Builder<LiquidMode>()
            .name("liquid")
            .description("Which liquids to fill.")
            .defaultValue(LiquidMode.Both)
            .build()
    );

    private final Setting<Double> range = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("range")
            .description("Maximum distance from the player to fill liquids.")
            .defaultValue(4.5)
            .min(1.0)
            .sliderMax(8.0)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(
        new IntSetting.Builder()
            .name("delay")
            .description("Delay between placement cycles, in ticks.")
            .defaultValue(0)
            .min(0)
            .max(20)
            .sliderMax(20)
            .build()
    );

    private final Setting<Integer> blocksPerTick = sgGeneral.add(
        new IntSetting.Builder()
            .name("blocks-per-tick")
            .description("Maximum number of blocks to place per placement cycle.")
            .defaultValue(1)
            .min(1)
            .max(5)
            .sliderMax(5)
            .build()
    );

    private final Setting<SortMode> sortMode = sgGeneral.add(
        new EnumSetting.Builder<SortMode>()
            .name("sort")
            .description("How liquid blocks are prioritized.")
            .defaultValue(SortMode.Closest)
            .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(
        new BoolSetting.Builder()
            .name("rotate")
            .description("Rotate toward the target when placing.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> sourceOnly = sgGeneral.add(
        new BoolSetting.Builder()
            .name("source-only")
            .description("Only fill source liquid blocks.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> pauseWhileEating = sgGeneral.add(
        new BoolSetting.Builder()
            .name("pause-while-eating")
            .description("Pause placing blocks while eating or drinking.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SourceHighlightMode> sourceHighlight = sgGeneral.add(
        new EnumSetting.Builder<SourceHighlightMode>()
            .name("source-highlight")
            .description("Highlights source water or lava blocks within the configured range.")
            .defaultValue(SourceHighlightMode.None)
            .build()
    );

    private final Setting<Integer> sourceHighlightRange = sgGeneral.add(
        new IntSetting.Builder()
            .name("source-highlight-range")
            .description("Maximum distance from the player to check for source blocks.")
            .defaultValue(16).min(1).max(128).sliderMin(1).sliderMax(128)
            .build()
    );

    // ============================================================
    // FILTER
    // ============================================================

    private final Setting<FilterMode> filterMode = sgFilter.add(
        new EnumSetting.Builder<FilterMode>()
            .name("filter-mode")
            .description("Choose whether the configured blocks are whitelisted or blacklisted.")
            .defaultValue(FilterMode.Whitelist)
            .build()
    );

    private final Setting<List<Block>> blocks = sgFilter.add(
        new BlockListSetting.Builder()
            .name("blocks")
            .description("Blocks used by the whitelist or blacklist.")
            .defaultValue(
                Blocks.NETHERRACK,
                Blocks.GRASS_BLOCK,
                Blocks.STONE,
                Blocks.COBBLESTONE,
                Blocks.SPONGE
            )
            .build()
    );

    // ============================================================
    // RENDER
    // ============================================================

    private final Setting<Boolean> render = sgRender.add(
        new BoolSetting.Builder()
            .name("render")
            .description("Render a bounding box around blocks placed by Liquid Filler+.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> renderTime = sgRender.add(
        new IntSetting.Builder()
            .name("render-time")
            .description("How long placed blocks remain rendered, in ticks.")
            .defaultValue(10)
            .min(1)
            .max(40)
            .sliderMax(40)
            .visible(render::get)
            .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(
        new EnumSetting.Builder<ShapeMode>()
            .name("shape-mode")
            .description("How the bounding box is rendered.")
            .defaultValue(ShapeMode.Both)
            .visible(render::get)
            .build()
    );

    private final Setting<SettingColor> sideColor = sgRender.add(
        new ColorSetting.Builder()
            .name("side-color")
            .description("Color of the inside of the bounding box.")
            .defaultValue(new SettingColor(40, 120, 255, 35))
            .visible(() -> render.get() && shapeMode.get().sides())
            .build()
    );

    private final Setting<SettingColor> lineColor = sgRender.add(
        new ColorSetting.Builder()
            .name("line-color")
            .description("Color of the bounding box outline.")
            .defaultValue(new SettingColor(40, 160, 255, 255))
            .visible(() -> render.get() && shapeMode.get().lines())
            .build()
    );

    private final Setting<Boolean> renderSourceHighlight = sgRender.add(
        new BoolSetting.Builder()
            .name("render-source-highlight")
            .description("Render highlighted source liquid blocks.")
            .defaultValue(true)
            .visible(() -> sourceHighlight.get() != SourceHighlightMode.None)
            .build()
    );

    private final Setting<Integer> sourceHighlightTransparency = sgRender.add(
        new IntSetting.Builder()
            .name("source-highlight-transparency")
            .description("Transparency of the source liquid highlight.")
            .defaultValue(35).min(1).max(100).sliderMin(1).sliderMax(100)
            .visible(() -> renderSourceHighlight.get() && sourceHighlight.get() != SourceHighlightMode.None)
            .build()
    );

    private final Setting<ShapeMode> sourceHighlightShapeMode = sgRender.add(
        new EnumSetting.Builder<ShapeMode>()
            .name("source-highlight-shape-mode")
            .description("How source liquid blocks are rendered.")
            .defaultValue(ShapeMode.Both)
            .visible(() -> renderSourceHighlight.get() && sourceHighlight.get() != SourceHighlightMode.None)
            .build()
    );

    private final Setting<SettingColor> sourceHighlightSideColor = sgRender.add(
        new ColorSetting.Builder()
            .name("source-highlight-side-color")
            .description("Color of the inside of highlighted source blocks.")
            .defaultValue(new SettingColor(40, 120, 255, 35))
            .visible(() -> renderSourceHighlight.get() && sourceHighlight.get() != SourceHighlightMode.None && sourceHighlightShapeMode.get().sides())
            .build()
    );

    private final Setting<SettingColor> sourceHighlightLineColor = sgRender.add(
        new ColorSetting.Builder()
            .name("source-highlight-line-color")
            .description("Color of the outline of highlighted source blocks.")
            .defaultValue(new SettingColor(40, 160, 255, 255))
            .visible(() -> renderSourceHighlight.get() && sourceHighlight.get() != SourceHighlightMode.None && sourceHighlightShapeMode.get().lines())
            .build()
    );

    // ============================================================
    // INTERNAL STATE
    // ============================================================

    private final List<PlacedBlock> placedBlocks = new ArrayList<>();
    private final List<BlockPos> sourceBlocks = new ArrayList<>();
    private int sourceScanTimer;

    private int tickCounter;

    public LiquidFillerPlus() {
        super(
            QuinnAddon.CATEGORY,
            "liquid-filler+",
            "Automatically fills water and lava blocks within range."
        );
    }

    @Override
    public void onActivate() {
        tickCounter = 0;
        placedBlocks.clear();
        sourceBlocks.clear();
    }

    @Override
    public void onDeactivate() {
        placedBlocks.clear();
    }

    // ============================================================
    // TICK
    // ============================================================

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        updateRenderPositions();
        if (sourceHighlight.get() == SourceHighlightMode.None) {
            sourceBlocks.clear();
        } else if (sourceScanTimer > 0) {
            sourceScanTimer--;
        } else {
            updateSourceBlocks();
            sourceScanTimer = 5;
        }

        if (pauseWhileEating.get() && isEatingOrDrinking()) {
            return;
        }

        if (tickCounter < delay.get()) {
            tickCounter++;
            return;
        }

        tickCounter = 0;

        FindItemResult blockItem = findPlaceableBlock();

        if (!blockItem.found()) {
            return;
        }

        List<BlockPos> targets = findTargets();

        if (targets.isEmpty()) {
            return;
        }

        int placed = 0;

        for (BlockPos pos : targets) {
            if (placed >= blocksPerTick.get()) {
                break;
            }

            if (!isValidTarget(pos)) {
                continue;
            }

            boolean swappedSilently = false;
            int originalSlot = mc.player.getInventory().getSelectedSlot();
            if (silentSwap.get() && blockItem.slot() >= 0 && blockItem.slot() < 9 && blockItem.slot() != originalSlot && mc.getConnection() != null) {
                // Change the server's selected hotbar slot without changing the local selected slot.
                mc.getConnection().send(new ServerboundSetCarriedItemPacket(blockItem.slot()));
                swappedSilently = true;
            }

            boolean success;
            try {
                success = BlockUtils.place(pos, blockItem, rotate.get(), 0, true, false, false);
            } finally {
                if (swappedSilently && mc.getConnection() != null) {
                    mc.getConnection().send(new ServerboundSetCarriedItemPacket(originalSlot));
                }
            }

            if (success) {
                swingAfterPlace();
                placedBlocks.add(new PlacedBlock(pos, renderTime.get()));
                placed++;
            }
        }
    }

    // ============================================================
    // EATING / DRINKING
    // ============================================================

    private boolean isEatingOrDrinking() {
        if (mc.player == null || !mc.player.isUsingItem()) {
            return false;
        }

        ItemStack stack = mc.player.getUseItem();

        if (stack.isEmpty()) {
            return false;
        }

        return stack.get(DataComponents.FOOD) != null
            || stack.get(DataComponents.CONSUMABLE) != null;
    }

    // ============================================================
    // FIND BLOCK TO PLACE
    // ============================================================

    private FindItemResult findPlaceableBlock() {
        return InvUtils.findInHotbar(
            stack ->
                !stack.isEmpty()
                    && stack.getItem() instanceof BlockItem
                    && isAllowedByBlockFilter(
                        ((BlockItem) stack.getItem()).getBlock()
                    )
        );
    }

    // ============================================================
    // FIND TARGETS
    // ============================================================

    private List<BlockPos> findTargets() {
        List<BlockPos> targets = new ArrayList<>();

        BlockPos playerPos = mc.player.blockPosition();

        int radius = (int) Math.ceil(range.get());

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.offset(x, y, z);

                    if (!isValidTarget(pos)) {
                        continue;
                    }

                    if (!PlayerUtils.isWithin(
                        Vec3.atCenterOf(pos),
                        range.get()
                    )) {
                        continue;
                    }

                    targets.add(pos);
                }
            }
        }

        sortTargets(targets);

        return targets;
    }

    // ============================================================
    // TARGET VALIDATION
    // ============================================================

    private boolean isValidTarget(BlockPos pos) {
        if (mc.level == null) {
            return false;
        }

        BlockState state = mc.level.getBlockState(pos);

        if (!isLiquid(state)) {
            return false;
        }

        if (!isCorrectLiquid(state)) {
            return false;
        }

        if (sourceOnly.get() && !isSourceLiquid(state)) {
            return false;
        }

        return state.canBeReplaced();
    }

    private boolean isLiquid(BlockState state) {
        return !state.getFluidState().isEmpty();
    }

    private boolean isCorrectLiquid(BlockState state) {
        return switch (liquidMode.get()) {
            case Water ->
                state.getFluidState().is(Fluids.WATER);

            case Lava ->
                state.getFluidState().is(Fluids.LAVA);

            case Both ->
                state.getFluidState().is(Fluids.WATER)
                    || state.getFluidState().is(Fluids.LAVA);
        };
    }

    private boolean isSourceLiquid(BlockState state) {
        return state.getFluidState().isSource();
    }

    // ============================================================
    // WHITELIST / BLACKLIST
    // ============================================================

    private boolean isAllowedByBlockFilter(Block block) {
        if (block == null) {
            return false;
        }

        boolean listed = blocks.get().contains(block);

        return filterMode.get() == FilterMode.Whitelist
            ? listed
            : !listed;
    }

    // ============================================================
    // SORTING
    // ============================================================

    private void sortTargets(List<BlockPos> targets) {
        switch (sortMode.get()) {
            case Closest ->
                targets.sort(
                    Comparator.comparingDouble(
                        this::distanceToPlayer
                    )
                );

            case Furthest ->
                targets.sort(
                    Comparator
                        .comparingDouble(
                            this::distanceToPlayer
                        )
                        .reversed()
                );

            case TopDown ->
                targets.sort(
                    Comparator
                        .comparingLong((BlockPos pos) -> pos.getY())
                        .reversed()
                        .thenComparingDouble(
                            this::distanceToPlayer
                        )
                );

            case BottomUp ->
                targets.sort(
                    Comparator
                        .comparingLong((BlockPos pos) -> pos.getY())
                        .thenComparingDouble(
                            this::distanceToPlayer
                        )
                );
        }
    }

    private double distanceToPlayer(BlockPos pos) {
        if (mc.player == null) {
            return Double.MAX_VALUE;
        }

        return mc.player.getEyePosition()
            .distanceToSqr(
                Vec3.atCenterOf(pos)
            );
    }

    // ============================================================
    // RENDERING
    // ============================================================

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!render.get()) return;

        for (PlacedBlock placed : placedBlocks) {
            event.renderer.box(
                placed.pos,
                sideColor.get(),
                lineColor.get(),
                shapeMode.get(),
                0
            );
        }

        if (renderSourceHighlight.get() && sourceHighlight.get() != SourceHighlightMode.None) {
            int alpha = (int) Math.round(255.0 * sourceHighlightTransparency.get() / 100.0);
            SettingColor side = new SettingColor(sourceHighlightSideColor.get().r, sourceHighlightSideColor.get().g, sourceHighlightSideColor.get().b, alpha);
            SettingColor line = new SettingColor(sourceHighlightLineColor.get().r, sourceHighlightLineColor.get().g, sourceHighlightLineColor.get().b, alpha);
            for (BlockPos pos : sourceBlocks) {
                event.renderer.box(pos, side, line, sourceHighlightShapeMode.get(), 0);
            }
        }
    }

    private void updateSourceBlocks() {
        sourceBlocks.clear();
        if (mc.player == null || mc.level == null || sourceHighlight.get() == SourceHighlightMode.None) return;
        int r = sourceHighlightRange.get();
        BlockPos c = mc.player.blockPosition();
        double maxSq = (double) r * r;
        SourceHighlightMode mode = sourceHighlight.get();

        for (int x = c.getX() - r; x <= c.getX() + r; x++) {
            for (int y = c.getY() - r; y <= c.getY() + r; y++) {
                for (int z = c.getZ() - r; z <= c.getZ() + r; z++) {
                    double dx = x - mc.player.getX(), dy = y - mc.player.getY(), dz = z - mc.player.getZ();
                    if (dx * dx + dy * dy + dz * dz > maxSq) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = mc.level.getBlockState(pos);
                    boolean water = state.getFluidState().isSource() && state.getFluidState().is(net.minecraft.world.level.material.Fluids.WATER);
                    boolean lava = state.getFluidState().isSource() && state.getFluidState().is(net.minecraft.world.level.material.Fluids.LAVA);
                    if ((mode == SourceHighlightMode.Water && water) || (mode == SourceHighlightMode.Lava && lava) || (mode == SourceHighlightMode.Both && (water || lava))) {
                        sourceBlocks.add(pos);
                    }
                }
            }
        }

    }

    private void updateRenderPositions() {
        if (placedBlocks.isEmpty()) {
            return;
        }

        for (int i = placedBlocks.size() - 1; i >= 0; i--) {
            PlacedBlock placed = placedBlocks.get(i);

            placed.ticksRemaining--;

            if (placed.ticksRemaining <= 0) {
                placedBlocks.remove(i);
            }
        }
    }

    // ============================================================
    // RENDERED BLOCK
    // ============================================================

    private static class PlacedBlock {
        private final BlockPos pos;
        private int ticksRemaining;

        private PlacedBlock(
            BlockPos pos,
            int ticksRemaining
        ) {
            this.pos = pos.immutable();
            this.ticksRemaining = ticksRemaining;
        }
    }

    // ============================================================
    // ENUMS
    // ============================================================

    public enum LiquidMode {
        Water,
        Lava,
        Both
    }

    public enum SortMode {
        Closest,
        Furthest,
        TopDown,
        BottomUp
    }

    public enum FilterMode {
        Whitelist,
        Blacklist
    }

    private enum SourceHighlightMode {
        None, Water, Lava, Both
    }

}
