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

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AutoWebPlus extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgTarget = settings.createGroup("Targeting");

    private enum SwingMode { Client, Server, None }
    private final Setting<SwingMode> swingMode = sgGeneral.add(
        new EnumSetting.Builder<SwingMode>().name("swing")
            .description("Placement swing mode: client, server, or none.")
            .defaultValue(SwingMode.Client).build()
    );
    private enum ItemMode { NORMAL, INVSWAP }
    private final Setting<ItemMode> itemMode = sgGeneral.add(
        new EnumSetting.Builder<ItemMode>().name("item-mode")
            .description("NORMAL uses webs from the hotbar. INVSWAP temporarily swaps inventory webs into a configured hotbar slot.")
            .defaultValue(ItemMode.NORMAL).build()
    );
    private final Setting<Integer> invSwapHotbarSlot = sgGeneral.add(
        new IntSetting.Builder().name("invswap-hotbar-slot")
            .description("Hotbar slot to temporarily swap cobwebs into (1-9).")
            .defaultValue(9).min(1).max(9).sliderMin(1).sliderMax(9)
            .visible(() -> itemMode.get() == ItemMode.INVSWAP).build()
    );
    private final Setting<Integer> invSwapDelay = sgGeneral.add(
        new IntSetting.Builder().name("invswap-delay")
            .description("Ticks to wait before swapping cobwebs into the configured hotbar slot.")
            .defaultValue(0).min(0).max(5).sliderMin(0).sliderMax(5)
            .visible(() -> itemMode.get() == ItemMode.INVSWAP).build()
    );
    private final List<BlockPos> invSwapTargets = new ArrayList<>();
    private int invSwapWait;
    private int invSwapSourceSlot = -1;
    private int invSwapDestinationSlot = -1;

    private void swingAfterPlace() {
        if (mc.player == null) return;
        if (swingMode.get() == SwingMode.Client) mc.player.swing(InteractionHand.MAIN_HAND);
        else if (swingMode.get() == SwingMode.Server && mc.getConnection() != null)
            mc.getConnection().send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
    }


    // ============================================================
    // GENERAL SETTINGS
    // ============================================================

    private enum DelayMode {
        Ticks,
        Seconds
    }

    private final Setting<DelayMode> delayMode = sgGeneral.add(
        new EnumSetting.Builder<DelayMode>()
            .name("delay-mode")
            .description("Choose whether the web placement delay is measured in ticks or seconds.")
            .defaultValue(DelayMode.Ticks)
            .build()
    );

    private final Setting<Integer> delayTicks = sgGeneral.add(
        new IntSetting.Builder()
            .name("delay-ticks")
            .description("How many ticks the module should wait before placing another web.")
            .defaultValue(1)
            .min(0)
            .sliderMax(20)
            .visible(() -> delayMode.get() == DelayMode.Ticks)
            .build()
    );

    private final Setting<Double> delaySeconds = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("delay-seconds")
            .description("How many seconds the module should wait before placing another web.")
            .defaultValue(0.05)
            .min(0.01)
            .sliderMin(0.01)
            .sliderMax(1.00)
            .decimalPlaces(2)
            .visible(() -> delayMode.get() == DelayMode.Seconds)
            .build()
    );

    private enum HighlightMode {
        Lines,
        Sides,
        Both
    }

    private final Setting<Boolean> highlightPlacement = sgGeneral.add(
        new BoolSetting.Builder()
            .name("highlight-placement")
            .description("Highlights the position where AutoWeb+ is attempting to place a web.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> placementColor = sgGeneral.add(
        new ColorSetting.Builder()
            .name("placement-color")
            .description("Color used for the placement highlight.")
            .defaultValue(new SettingColor(255, 255, 255, 255))
            .visible(highlightPlacement::get)
            .build()
    );

    private final Setting<HighlightMode> placementHighlightMode = sgGeneral.add(
        new EnumSetting.Builder<HighlightMode>()
            .name("placement-highlight-mode")
            .description("How the placement highlight should be rendered.")
            .defaultValue(HighlightMode.Both)
            .visible(highlightPlacement::get)
            .build()
    );

    private final Setting<Boolean> highlightInvalid = sgGeneral.add(
        new BoolSetting.Builder()
            .name("highlight-invalid")
            .description("Highlights the position in red when a web cannot be placed there.")
            .defaultValue(true)
            .build()
    );

    private final Setting<HighlightMode> invalidHighlightMode = sgGeneral.add(
        new EnumSetting.Builder<HighlightMode>()
            .name("invalid-highlight-mode")
            .description("How the invalid placement highlight should be rendered.")
            .defaultValue(HighlightMode.Both)
            .visible(highlightInvalid::get)
            .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(
        new BoolSetting.Builder()
            .name("rotate")
            .description("Rotate toward the placement position.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> pauseWhileUsingItem = sgGeneral.add(
        new BoolSetting.Builder()
            .name("pause-while-using-item")
            .description("Pause AutoWeb+ while using any item, including food, shields, and other usable items.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> pauseWhileMining = sgGeneral.add(
        new BoolSetting.Builder()
            .name("pause-while-mining")
            .description("Pause AutoWeb+ while mining a block.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> doubles = sgGeneral.add(
        new BoolSetting.Builder()
            .name("doubles")
            .description("Attempts to place a second web above the target.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> massWeb = sgGeneral.add(
        new BoolSetting.Builder()
            .name("mass-web")
            .description("Places webs in a radius of 1 around the target.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> airPlace = sgGeneral.add(
        new BoolSetting.Builder()
            .name("air-place")
            .description("Allows AutoWeb+ to place webs without a solid block underneath.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> predictMovement = sgGeneral.add(
        new BoolSetting.Builder()
            .name("predict-movement")
            .description("Predicts target movement.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Double> ticksToPredict = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("ticks-to-predict")
            .description("How many ticks ahead we should predict for.")
            .defaultValue(10)
            .min(1)
            .sliderMax(30)
            .visible(predictMovement::get)
            .build()
    );

    // ============================================================
    // TARGETING SETTINGS
    // ============================================================

    private final Setting<Boolean> ignoreNakeds = sgTarget.add(
        new BoolSetting.Builder()
            .name("ignore-nakeds")
            .description("Do not target players who have no items in their inventory, armor, or offhand.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> ignoreFriends = sgTarget.add(
        new BoolSetting.Builder()
            .name("ignore-friends")
            .description("Do not target players on your friends list.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Double> range = sgTarget.add(
        new DoubleSetting.Builder()
            .name("range")
            .description("Maximum distance to target players.")
            .defaultValue(4.5)
            .min(1.0)
            .sliderMin(1.0)
            .sliderMax(8.0)
            .build()
    );

    // ============================================================
    // STATE
    // ============================================================

    private long lastPlaceTick;
    private long lastPlaceTime;
    private long tickCounter;
    private int consecutivePlacementFailures;
    private long placementFailureCooldownUntilNs;

    private BlockPos lastPlacedPos;
    private long lastPlacedRenderTime;

    private BlockPos highlightPos;
    private boolean highlightCanPlace;
    private long highlightStartTime;

    private final List<BlockPos> massWebPositions = new ArrayList<>();

    private int massWebIndex;
    private BlockPos massWebCenter;

    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    public AutoWebPlus() {
        super(
            QuinnAddon.CATEGORY,
            "auto-web+",
            "Automatically places cobwebs at nearby enemy players."
        );
    }

    // ============================================================
    // ACTIVATE / DEACTIVATE
    // ============================================================

    @Override
    public void onActivate() {
        tickCounter = 0;
        lastPlaceTick = Long.MIN_VALUE;
        lastPlaceTime = Long.MIN_VALUE;
        consecutivePlacementFailures = 0;
        placementFailureCooldownUntilNs = 0;

        lastPlacedPos = null;
        lastPlacedRenderTime = 0;
        highlightPos = null;
        highlightCanPlace = false;
        highlightStartTime = System.currentTimeMillis();

        resetMassWeb();
    }

    @Override
    public void onDeactivate() {
        clearHighlight();
        resetMassWeb();
        invSwapTargets.clear();
        invSwapSourceSlot = -1;
        invSwapDestinationSlot = -1;
    }

    // ============================================================
    // TICK
    // ============================================================

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        tickCounter++;

        if (mc.player == null || mc.level == null) {
            clearHighlight();
            resetMassWeb();
            return;
        }

        if (System.nanoTime() < placementFailureCooldownUntilNs) {
            clearHighlight();
            return;
        }

        if (
            pauseWhileUsingItem.get() &&
            mc.player.isUsingItem()
        ) {
            clearHighlight();
            return;
        }

        if (
            pauseWhileMining.get() &&
            mc.gameMode != null &&
            mc.gameMode.isDestroying()
        ) {
            clearHighlight();
            return;
        }

        if (!invSwapTargets.isEmpty()) {
            processInvSwapPlacement();
            return;
        }

        Player target = findTarget();

        if (target == null) {
            clearHighlight();
            resetMassWeb();
            return;
        }

        FindItemResult web = InvUtils.findInHotbar(Items.COBWEB);
        boolean inventoryWebAvailable = itemMode.get() == ItemMode.INVSWAP && findInventoryCobwebSlot() >= 0;

        if (!web.found() && !inventoryWebAvailable) {
            clearHighlight();
            resetMassWeb();
            return;
        }

        BlockPos targetPos;

        if (predictMovement.get()) {
            targetPos = getPredictedPosition(target);
        } else {
            targetPos = getTargetPosition(target);
        }

        // Prediction can move the placement position beyond the target's
        // current position. Apply the same configured range to that predicted
        // position so prediction never places outside the module's range.
        double rangeLimit = range.get();
        if (predictMovement.get()
            && mc.player.distanceToSqr(targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5) > rangeLimit * rangeLimit) {
            clearHighlight();
            resetMassWeb();
            return;
        }

        if (target.isInWater() || target.isInLava()
            || targetPos.getY() < mc.level.getMinY()
            || targetPos.getY() >= mc.level.getMaxY()) {
            clearHighlight();
            resetMassWeb();
            return;
        }

        setHighlight(targetPos);

        // ========================================================
        // MASS WEB
        // ========================================================

        if (massWeb.get()) {
            handleMassWeb(targetPos, web);
            return;
        }

        resetMassWeb();

        // ========================================================
        // NORMAL WEB
        // ========================================================

        if (!isDelayComplete()) {
            return;
        }

        placeSingleWeb(targetPos, web);
    }

    // ============================================================
    // SINGLE WEB
    // ============================================================

    private void placeSingleWeb(
        BlockPos targetPos,
        FindItemResult web
    ) {
        if (!canPlace(targetPos)) return;
        if (itemMode.get() == ItemMode.INVSWAP && findInventoryCobwebSlot() >= 0) {
            List<BlockPos> positions = new ArrayList<>();
            positions.add(targetPos.immutable());
            // The upper position may not have support until the first web is
            // placed. Queue it based on replaceability and validate it later.
            if (doubles.get() && mc.level.getBlockState(targetPos.above()).canBeReplaced()) {
                positions.add(targetPos.above().immutable());
            }
            queueInvSwapPlacement(positions);
            return;
        }

        boolean success = BlockUtils.place(
            targetPos, web, rotate.get(), rotate.get() ? 50 : 0,
            false, true, true
        );

        if (!success) {
            registerPlacementFailure();
            return;
        }

        registerPlacementSuccess();
        lastPlacedPos = targetPos.immutable();

        lastPlacedRenderTime =
            System.currentTimeMillis();

        markPlacement();
        swingAfterPlace();

        // --------------------------------------------------------
        // DOUBLE WEB
        // --------------------------------------------------------

        if (doubles.get()) {
            BlockPos secondPos =
                targetPos.above();

            if (canPlace(secondPos)) {
                boolean secondSuccess =
                    BlockUtils.place(
                        secondPos,
                        web,
                        rotate.get(),
                        rotate.get() ? 50 : 0,
                        false,
                        true,
                        true
                    );

                if (secondSuccess) {
                    registerPlacementSuccess();
                    lastPlacedPos =
                        secondPos.immutable();

                    lastPlacedRenderTime =
                        System.currentTimeMillis();
                } else {
                    registerPlacementFailure();
                }
            }
        }
    }

    // ============================================================
    // MASS WEB
    // ============================================================

    private void handleMassWeb(
        BlockPos center,
        FindItemResult web
    ) {
        if (
            massWebCenter == null ||
            !massWebCenter.equals(center)
        ) {
            startMassWeb(center);
        }

        if (
            massWebIndex >=
                massWebPositions.size()
        ) {
            resetMassWeb();
            return;
        }

        BlockPos pos =
            massWebPositions.get(
                massWebIndex
            );

        setHighlight(pos);

        // --------------------------------------------------------
        // PLACE WEB
        // --------------------------------------------------------

        if (canPlace(pos)) {
            if (!isDelayComplete()) return;
            if (itemMode.get() == ItemMode.INVSWAP && findInventoryCobwebSlot() >= 0) {
                queueInvSwapPlacement(List.of(pos.immutable()));
                massWebIndex++;
                return;
            }

            boolean success =
                BlockUtils.place(
                    pos,
                    web,
                    rotate.get(),
                    rotate.get() ? 50 : 0,
                    false,
                    true,
                    true
                );

            if (success) {
                registerPlacementSuccess();
                lastPlacedPos =
                    pos.immutable();

                lastPlacedRenderTime =
                    System.currentTimeMillis();

                markPlacement();
            } else {
                registerPlacementFailure();
            }
        }

        massWebIndex++;

        if (
            massWebIndex >=
                massWebPositions.size()
        ) {
            resetMassWeb();
        }
    }

    private int findInventoryCobwebSlot() {
        if (mc.player == null) return -1;
        for (int slot = 9; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.COBWEB)) return slot;
        }
        return -1;
    }

    private void queueInvSwapPlacement(List<BlockPos> positions) {
        if (positions == null || positions.isEmpty() || !invSwapTargets.isEmpty()) return;
        invSwapTargets.addAll(positions);
        invSwapWait = invSwapDelay.get();
        invSwapSourceSlot = findInventoryCobwebSlot();
        invSwapDestinationSlot = invSwapHotbarSlot.get() - 1;
    }

    private void processInvSwapPlacement() {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            invSwapTargets.clear();
            return;
        }
        if (invSwapWait > 0) {
            invSwapWait--;
            return;
        }
        if (invSwapSourceSlot < 9 || invSwapSourceSlot > 35) {
            invSwapTargets.clear();
            return;
        }
        // Swap inventory cobwebs into the selected hotbar slot, place, then
        // perform the same swap again to restore both exact original stacks.
        InvUtils.move().from(invSwapSourceSlot).to(invSwapDestinationSlot);
        try {
            FindItemResult hotbarWeb = new FindItemResult(
                invSwapDestinationSlot,
                mc.player.getInventory().getItem(invSwapDestinationSlot).getCount()
            );
            if (hotbarWeb.found() && mc.player.getInventory().getItem(invSwapDestinationSlot).is(Items.COBWEB)) {
                for (BlockPos pos : new ArrayList<>(invSwapTargets)) {
                    if (!canPlace(pos)) continue;
                    boolean success = BlockUtils.place(
                        pos, hotbarWeb, rotate.get(), rotate.get() ? 50 : 0,
                        false, true, true
                    );
                    if (success) {
                        registerPlacementSuccess();
                        lastPlacedPos = pos.immutable();
                        lastPlacedRenderTime = System.currentTimeMillis();
                        markPlacement();
                        swingAfterPlace();
                    } else {
                        registerPlacementFailure();
                        if (System.nanoTime() < placementFailureCooldownUntilNs) break;
                    }
                }
            }
        } finally {
            InvUtils.move().from(invSwapSourceSlot).to(invSwapDestinationSlot);
            invSwapTargets.clear();
            invSwapSourceSlot = -1;
            invSwapDestinationSlot = -1;
        }
    }

    private void registerPlacementFailure() {
        consecutivePlacementFailures++;
        if (consecutivePlacementFailures >= 3) {
            placementFailureCooldownUntilNs = System.nanoTime() + 2_000_000_000L;
            consecutivePlacementFailures = 0;
            invSwapTargets.clear();
            resetMassWeb();
        }
    }

    private void registerPlacementSuccess() {
        consecutivePlacementFailures = 0;
    }

    // ============================================================
    // DELAY
    // ============================================================

    private boolean isDelayComplete() {
        if (lastPlaceTick == Long.MIN_VALUE) {
            return true;
        }

        if (delayMode.get() == DelayMode.Ticks) {
            return tickCounter - lastPlaceTick >= delayTicks.get();
        }

        return System.nanoTime() - lastPlaceTime >=
            (long) (delaySeconds.get() * 1_000_000_000L);
    }

    private void markPlacement() {
        lastPlaceTick = tickCounter;
        lastPlaceTime = System.nanoTime();
    }

    // ============================================================
    // START MASS WEB
    // ============================================================

    private void startMassWeb(
        BlockPos center
    ) {
        massWebPositions.clear();

        massWebIndex = 0;

        massWebCenter =
            center.immutable();

        /*
         * Radius 1:
         *
         *        X
         *     X  X  X
         *        X
         *
         * Two vertical layers.
         */

        for (
            int x = -1;
            x <= 1;
            x++
        ) {
            for (
                int y = 0;
                y <= 1;
                y++
            ) {
                for (
                    int z = -1;
                    z <= 1;
                    z++
                ) {
                    if (
                        x * x +
                        z * z > 1
                    ) {
                        continue;
                    }

                    massWebPositions.add(
                        center.offset(
                            x,
                            y,
                            z
                        ).immutable()
                    );
                }
            }
        }
    }

    // ============================================================
    // RESET MASS WEB
    // ============================================================

    private void resetMassWeb() {
        massWebPositions.clear();

        massWebIndex = 0;

        massWebCenter = null;
    }

    // ============================================================
    // HIGHLIGHT
    // ============================================================

    private void clearHighlight() {
        highlightPos = null;
        highlightCanPlace = false;
    }

    private void setHighlight(BlockPos pos) {
        boolean canPlace = canPlace(pos);

        if (
            highlightPos == null ||
            !highlightPos.equals(pos) ||
            highlightCanPlace != canPlace
        ) {
            highlightStartTime =
                System.currentTimeMillis();
        }

        highlightPos = pos.immutable();
        highlightCanPlace = canPlace;
    }

    private ShapeMode getShapeMode(HighlightMode mode) {
        return switch (mode) {
            case Lines -> ShapeMode.Lines;
            case Sides -> ShapeMode.Sides;
            case Both -> ShapeMode.Both;
        };
    }

    // ============================================================
    // RENDER
    // ============================================================

    @EventHandler
    private void onRender(
        Render3DEvent event
    ) {
        long now =
            System.currentTimeMillis();

        // Placement preview.
        if (
            highlightPlacement.get() &&
            highlightPos != null &&
            highlightCanPlace
        ) {
            SettingColor color =
                placementColor.get();

            Color sideColor =
                new Color(
                    color.r,
                    color.g,
                    color.b,
                    color.a / 3
                );

            Color lineColor =
                new Color(
                    color.r,
                    color.g,
                    color.b,
                    color.a
                );

            event.renderer.box(
                highlightPos,
                sideColor,
                lineColor,
                getShapeMode(
                    placementHighlightMode.get()
                ),
                0
            );
        }

        // Invalid placement warning.
        // Pulse the alpha in and out.
        if (
            highlightInvalid.get() &&
            highlightPos != null &&
            !highlightCanPlace
        ) {
            double pulse =
                (Math.sin(
                    (now - highlightStartTime) / 180.0
                ) + 1.0) / 2.0;

            int alpha =
                (int) (
                    40 +
                    pulse * 215
                );

            Color redSideColor =
                new Color(
                    255,
                    0,
                    0,
                    alpha / 3
                );

            Color redLineColor =
                new Color(
                    255,
                    0,
                    0,
                    alpha
                );

            event.renderer.box(
                highlightPos,
                redSideColor,
                redLineColor,
                getShapeMode(
                    invalidHighlightMode.get()
                ),
                0
            );
        }

        // Last successfully placed web.
        if (lastPlacedPos == null) {
            return;
        }

        long elapsed =
            now - lastPlacedRenderTime;

        if (elapsed >= 1000) {
            lastPlacedPos = null;
            return;
        }

        double progress =
            elapsed / 1000.0;

        int alpha =
            (int) (
                255 *
                (1.0 - progress)
            );

        Color sideColor =
            new Color(
                255,
                255,
                255,
                alpha / 3
            );

        Color lineColor =
            new Color(
                255,
                255,
                255,
                alpha
            );

        event.renderer.box(
            lastPlacedPos,
            sideColor,
            lineColor,
            ShapeMode.Both,
            0
        );
    }

    // ============================================================
    // FIND TARGET
    // ============================================================

    private Player findTarget() {
        List<Player> targets =
            new ArrayList<>();

        for (
            Player player :
            mc.level.players()
        ) {
            if (
                player == mc.player
            ) {
                continue;
            }

            if (!player.isAlive()) {
                continue;
            }

            if (ignoreNakeds.get() && hasNoItems(player)) {
                continue;
            }

            // Do not try to trap players who are currently in water/lava.
            if (player.isInWater() || player.isInLava()) {
                continue;
            }

            BlockPos playerPos = BlockPos.containing(player.getX(), player.getY(), player.getZ());
            if (playerPos.getY() < mc.level.getMinY()
                || playerPos.getY() >= mc.level.getMaxY()) {
                continue;
            }

            if (
                ignoreFriends.get() &&
                Friends.get().isFriend(player) &&
                !EnemyManager.isEnemy(player.getGameProfile().name())
            ) {
                continue;
            }

            if (
                mc.player.distanceTo(player)
                    > range.get()
            ) {
                continue;
            }

            targets.add(player);
        }

        if (targets.isEmpty()) {
            return null;
        }

        targets.sort(
            Comparator.<Player, Boolean>comparing(player -> !EnemyManager.isEnemy(player.getGameProfile().name()))
                .thenComparingDouble(player -> mc.player.distanceToSqr(player))
        );

        return targets.get(0);
    }

    // ============================================================
    // TARGET POSITION
    // ============================================================

    private BlockPos getTargetPosition(
        Player target
    ) {
        return BlockPos.containing(
            target.getX(),
            target.getY(),
            target.getZ()
        );
    }

    // ============================================================
    // PREDICTED POSITION
    // ===================

    private boolean hasNoItems(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (!player.getInventory().getItem(i).isEmpty()) return false;
        }
        for (int i = 36; i <= 39; i++) {
            if (!player.getInventory().getItem(i).isEmpty()) return false;
        }
        return player.getOffhandItem().isEmpty();
    }

    private BlockPos getPredictedPosition(
        Player target
    ) {
        Vec3 pos =
            target.position();

        double dx =
            target.getX() -
            target.xo;

        double dy =
            target.getY() -
            target.yo;

        double dz =
            target.getZ() -
            target.zo;

        pos = pos.add(
            dx * ticksToPredict.get(),
            dy * ticksToPredict.get(),
            dz * ticksToPredict.get()
        );

        return BlockPos.containing(pos);
    }

    // ============================================================
    // PLACEMENT CHECK
    // ============================================================

    private boolean canPlace(
        BlockPos pos
    ) {
        if (mc.level == null) {
            return false;
        }

        if (
            !mc.level
                .getBlockState(pos)
                .canBeReplaced()
        ) {
            return false;
        }

        if (airPlace.get()) {
            return true;
        }

        // Meteor's placement-side check is the authoritative way to
        // determine whether this position has a valid solid support block.
        return BlockUtils.getPlaceSide(pos) != null;
    }
}