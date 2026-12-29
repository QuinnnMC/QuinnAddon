package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class SpeedPlusPlus extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    // ============================================================
    // CLIMBING
    // ============================================================

    public enum ClimbingMode {
        None,
        Ladders,
        Scaffolding,
        Both
    }

    private final Setting<ClimbingMode> disableClimbing = sgGeneral.add(
        new EnumSetting.Builder<ClimbingMode>()
            .name("disable-climbing")
            .description("Disables climbing on ladders, scaffolding, or both.")
            .defaultValue(ClimbingMode.None)
            .build()
    );

    // ============================================================
    // SPEED SETTINGS
    // ============================================================

    private final Setting<Double> groundSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("ground-speed")
            .description("Exact movement speed on normal ground in blocks per second.")
            .defaultValue(5.6)
            .min(0.1)
            .max(5.8)
            .sliderMin(0.1)
            .sliderMax(5.8)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Double> airSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("air-speed")
            .description("Exact movement speed in the air in blocks per second.")
            .defaultValue(7.3)
            .min(0.1)
            .max(7.3)
            .sliderMin(0.1)
            .sliderMax(7.3)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Double> lavaSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("lava-speed")
            .description("Exact horizontal movement speed in lava in blocks per second.")
            .defaultValue(1.6)
            .min(0.1)
            .max(1.6)
            .sliderMin(0.1)
            .sliderMax(1.6)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Double> verticalLavaSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("vertical-lava-speed")
            .description("Vertical movement speed in lava in blocks per second.")
            .defaultValue(1.2)
            .min(0.1)
            .max(1.2)
            .sliderMin(0.1)
            .sliderMax(1.2)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Double> cobwebSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("cobweb-speed")
            .description("Exact movement speed inside cobwebs in blocks per second.")
            .defaultValue(4.5)
            .min(0.1)
            .max(4.5)
            .sliderMin(0.1)
            .sliderMax(4.5)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Double> sneakSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("sneak-speed")
            .description("Exact movement speed while sneaking in blocks per second.")
            .defaultValue(4.1)
            .min(0.1)
            .max(4.1)
            .sliderMin(0.1)
            .sliderMax(4.1)
            .decimalPlaces(1)
            .build()
    );

    private final Setting<Double> webSpeed = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("fast-web-speed")
            .description("How fast you move downward while sneaking in a cobweb.")
            .defaultValue(0.5)
            .min(0.01)
            .max(1.2)
            .sliderMin(0.01)
            .sliderMax(1.2)
            .decimalPlaces(2)
            .build()
    );

    private final Setting<Boolean> webFullHitbox = sgGeneral.add(
        new BoolSetting.Builder()
            .name("fast-web-full-hitbox")
            .description("Checks the entire player hitbox for cobwebs.")
            .defaultValue(false)
            .build()
    );

    // ============================================================
    // FALL DAMAGE CANCEL
    // ============================================================

    private final Setting<Boolean> fallDamageCancel = sgGeneral.add(
        new BoolSetting.Builder()
            .name("fall-damage-cancel")
            .description("Places a cobweb at your predicted landing position to prevent fall damage.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> fallDamageThreshold = sgGeneral.add(
        new IntSetting.Builder()
            .name("fall-damage-threshold")
            .description("Minimum fall distance before the module attempts to place a cobweb.")
            .defaultValue(4)
            .min(4)
            .max(50)
            .sliderMin(4)
            .sliderMax(50)
            .build()
    );

    // ============================================================
    // AIRBORNE STATE
    // ============================================================

    private boolean airborneFromGround = false;
    private boolean wasOnGround = false;
    private boolean wasFallFlying = false;

    // ============================================================
    // LAVA EXIT STATE
    // ============================================================

    private boolean exitingLava = false;
    private boolean wasInLava = false;

    // While leaving water, suppress the normal air speed until grounded.
    private boolean wasInWater = false;
    private boolean exitingWater = false;

    private static final int LAVA_EXIT_TICKS = 2;
    private int lavaExitTicks = 0;

    // ============================================================
    // WEB EXIT STATE
    // ============================================================

    private static final int WEB_EXIT_TICKS = 7;
    private static final double WEB_EXIT_SPEED = 2.0;

    private boolean wasInCobweb = false;
    private boolean exitingWeb = false;
    private int webExitTicks = 0;

    // ============================================================
    // CHORUS TELEPORT STATE
    // ============================================================

    private static final double CHORUS_TELEPORT_DISTANCE = 2.0;
    private static final double CHORUS_TELEPORT_DISTANCE_SQUARED =
        CHORUS_TELEPORT_DISTANCE * CHORUS_TELEPORT_DISTANCE;

    private boolean chorusAirborne = false;
    private boolean previousPositionInitialized = false;

    private double previousX;
    private double previousY;
    private double previousZ;

    // ============================================================
    // FALL DAMAGE STATE
    // ============================================================

    private boolean fallWebPlaced = false;
    private final List<BlockPos> pendingFallWebs = new ArrayList<>();
    private boolean fallWebPlacementSucceeded = false;

    private static final int MAX_FALL_PREDICTION_TICKS = 600;

    private static final double FALL_GRAVITY = 0.08;
    private static final double AIR_DRAG = 0.98;
    private static final double HORIZONTAL_DRAG = 0.91;

    /*
     * The maximum distance from the player at which the fall web
     * placement is attempted.
     */
    private static final double FALL_WEB_PLACE_RANGE = 3.5;
    private static final double FALL_WEB_PLACE_RANGE_SQUARED =
        FALL_WEB_PLACE_RANGE * FALL_WEB_PLACE_RANGE;

    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    public SpeedPlusPlus() {
        super(
            QuinnAddon.CATEGORY,
            "speed++",
            "Sets the player's movement speed with climbing, fast-web, and fall-damage controls."
        );
    }

    // ============================================================
    // ACTIVATE / DEACTIVATE
    // ============================================================

    @Override
    public void onActivate() {
        fallWebPlaced = false;
        pendingFallWebs.clear();
        fallWebPlacementSucceeded = false;

        airborneFromGround = false;
        wasOnGround = false;
        wasFallFlying = false;

        exitingLava = false;
        wasInLava = false;
        lavaExitTicks = 0;
        wasInWater = false;
        exitingWater = false;

        wasInCobweb = false;
        exitingWeb = false;
        webExitTicks = 0;

        chorusAirborne = false;
        previousPositionInitialized = false;
    }

    @Override
    public void onDeactivate() {
        fallWebPlaced = false;
        pendingFallWebs.clear();
        fallWebPlacementSucceeded = false;
    }

    // ============================================================
    // TICK
    // ============================================================

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) {
            return;
        }

        updateAirborneState();
        updateLavaState();
        updateWaterExitState();
        updateWebState();
        updateChorusState();
        updateFallDamageState();

        // Run fall protection and any queued follow-up web placements every
        // tick, regardless of whether a movement key is being pressed.
        handlePendingFallWebs();
        handleFallDamageCancel();

        if (shouldDisableClimbing()) {
            preventClimbing();
        }

        double speed = getCurrentSpeed();

        if (hasMovementInput() && speed >= 0.0) {
            setExactHorizontalSpeed(speed);
        }

        handleLavaVerticalSpeed();
        handleFastWeb();
    }

    // ============================================================
    // AIRBORNE STATE
    // ============================================================

    private void updateAirborneState() {
        if (mc.player == null) {
            return;
        }

        boolean onGround = mc.player.onGround();
        boolean fallFlying = mc.player.isFallFlying();

        if (onGround) {
            airborneFromGround = false;
        }

        if (wasOnGround && !onGround) {
            airborneFromGround = true;
        }

        if (wasFallFlying && !fallFlying && !onGround) {
            airborneFromGround = false;
        }

        wasOnGround = onGround;
        wasFallFlying = fallFlying;
    }

    // ============================================================
    // LAVA STATE
    // ============================================================

    private void updateLavaState() {
        if (mc.player == null || mc.level == null) {
            return;
        }

        boolean inLava = isInOrAboveLava();

        if (wasInLava && !inLava) {
            exitingLava = true;
            lavaExitTicks = LAVA_EXIT_TICKS;
            airborneFromGround = false;
        }

        if (inLava) {
            exitingLava = false;
            lavaExitTicks = 0;
        } else if (exitingLava) {
            if (lavaExitTicks > 0) {
                lavaExitTicks--;
            } else {
                exitingLava = false;
            }
        }

        wasInLava = inLava;
    }

    // ============================================================
    // WATER EXIT STATE
    // ============================================================

    private void updateWaterExitState() {
        if (mc.player == null) return;

        boolean inWater = mc.player.isInWater();
        if (wasInWater && !inWater && !mc.player.onGround()) {
            exitingWater = true;
        }

        // Do not switch to air speed while swimming at the surface. Wait until
        // the player actually touches a block, just as the lava-exit guard does.
        if (mc.player.onGround() || inWater) {
            exitingWater = false;
        }
        wasInWater = inWater;
    }

    // ============================================================
    // WEB STATE
    // ============================================================

    private void updateWebState() {
        if (mc.player == null || mc.level == null) {
            return;
        }

        boolean inCobweb = isInCobweb();
        boolean onGround = mc.player.onGround();

        if (onGround) {
            exitingWeb = false;
            webExitTicks = 0;
        }

        if (wasInCobweb && !inCobweb && !onGround) {
            exitingWeb = true;
            webExitTicks = WEB_EXIT_TICKS;
        }

        if (exitingWeb) {
            if (onGround) {
                exitingWeb = false;
                webExitTicks = 0;
            } else if (webExitTicks > 0) {
                webExitTicks--;
            } else {
                exitingWeb = false;
            }
        }

        wasInCobweb = inCobweb;
    }

    // ============================================================
    // CHORUS STATE
    // ============================================================

    private void updateChorusState() {
        if (mc.player == null) {
            return;
        }

        double currentX = mc.player.getX();
        double currentY = mc.player.getY();
        double currentZ = mc.player.getZ();

        if (!previousPositionInitialized) {
            previousX = currentX;
            previousY = currentY;
            previousZ = currentZ;

            previousPositionInitialized = true;
            return;
        }

        boolean onGround = mc.player.onGround();

        double deltaX = currentX - previousX;
        double deltaY = currentY - previousY;
        double deltaZ = currentZ - previousZ;

        double distanceSquared =
            deltaX * deltaX +
            deltaY * deltaY +
            deltaZ * deltaZ;

        if (
            !onGround &&
            distanceSquared >= CHORUS_TELEPORT_DISTANCE_SQUARED
        ) {
            chorusAirborne = true;
        }

        if (chorusAirborne && onGround) {
            chorusAirborne = false;
        }

        previousX = currentX;
        previousY = currentY;
        previousZ = currentZ;
    }

    // ============================================================
    // FALL DAMAGE STATE
    // ============================================================

    private void updateFallDamageState() {
        if (mc.player == null) {
            return;
        }

        if (mc.player.onGround()) {
            fallWebPlaced = false;
            pendingFallWebs.clear();
            fallWebPlacementSucceeded = false;
            return;
        }

        if (mc.player.fallDistance <= 0.0f && pendingFallWebs.isEmpty()) {
            fallWebPlaced = false;
            fallWebPlacementSucceeded = false;
        }
    }

    // ============================================================
    // FALL DAMAGE CANCEL
    // ============================================================

    private void handleFallDamageCancel() {
        if (!fallDamageCancel.get()) {
            return;
        }

        if (mc.player == null || mc.level == null) {
            return;
        }

        if (mc.player.onGround()) {
            return;
        }

        if (fallWebPlaced) {
            return;
        }

        /*
         * Minimum fall-height setting.
         *
         * The module does nothing until fallDistance reaches
         * the selected value.
         */
        if (mc.player.fallDistance < fallDamageThreshold.get()) {
            return;
        }

        /*
         * These states already interfere with normal fall damage.
         */
        if (
            mc.player.isInWater() ||
            mc.player.isInLava() ||
            isInPowderSnow() ||
            isInCobweb()
        ) {
            return;
        }

        FindItemResult web =
            InvUtils.findInHotbar(Items.COBWEB);

        if (!web.found()) {
            return;
        }

        /*
         * Predict where the player will actually land.
         */
        BlockPos landingPos = predictLandingPosition();

        if (landingPos == null) {
            return;
        }

        /*
         * The predicted landing position must be within the
         * fixed 3.5-block placement range.
         */
        if (!isWithinFallWebRange(landingPos)) {
            return;
        }

        /*
         * The target itself must be replaceable.
         *
         * We intentionally DO NOT check the block below.
         * This allows the fall-web logic to use air placement.
         */
        if (
            !mc.level
                .getBlockState(landingPos)
                .canBeReplaced()
        ) {
            return;
        }

        /*
         * Use Meteor's normal rotation/placement system.
         *
         * The true argument tells Meteor to perform the normal
         * rotation-aware placement, while the final true keeps
         * the normal entity checking behavior used by NoFall.
         */
        Rotations.rotate(
            Rotations.getYaw(landingPos),
            Rotations.getPitch(landingPos),
            10,
            true,
            () -> {
                if (
                    mc.player == null ||
                    mc.level == null ||
                    fallWebPlaced
                ) {
                    return;
                }

                FindItemResult currentWeb =
                    InvUtils.findInHotbar(Items.COBWEB);

                if (!currentWeb.found()) {
                    return;
                }

                if (
                    !mc.level
                        .getBlockState(landingPos)
                        .canBeReplaced()
                ) {
                    return;
                }

                /*
                 * Re-check the 3.5-block range after rotation
                 * because the player may have moved while the
                 * rotation was being performed.
                 */
                if (!isWithinFallWebRange(landingPos)) {
                    return;
                }

                // Build the placement sequence with the upper web first. The
                // first attempt happens now; every remaining attempt is made
                // on a later tick, so consecutive placements are 1 tick apart.
                List<BlockPos> sequence = new ArrayList<>();
                BlockPos topWebPos = landingPos.above();
                if (isWithinFallWebRange(topWebPos)
                    && mc.level.getBlockState(topWebPos).canBeReplaced()) {
                    sequence.add(topWebPos);
                }
                sequence.add(landingPos);

                Vec3 currentVelocity = mc.player.getDeltaMovement();
                // At high downward speed, add a third web above the landing layer.
                if (currentVelocity.y < -0.65) {
                    BlockPos thirdWeb = landingPos.above(2);
                    if (mc.level.getBlockState(thirdWeb).canBeReplaced()
                        && isWithinFallWebRange(thirdWeb)) {
                        // Avoid duplicate positions if the top web is also above(2)
                        // only through unusual coordinates or future changes.
                        if (!sequence.contains(thirdWeb)) sequence.add(thirdWeb);
                    }
                }

                if (sequence.isEmpty()) return;

                pendingFallWebs.clear();
                fallWebPlacementSucceeded = false;
                BlockPos first = sequence.remove(0);
                if (placeFallWeb(first, currentWeb)) {
                    fallWebPlacementSucceeded = true;
                }
                pendingFallWebs.addAll(sequence);
                // Keep this fall attempt latched while queued positions are tried.
                fallWebPlaced = fallWebPlacementSucceeded || !pendingFallWebs.isEmpty();
            }
        );
    }

    private void handlePendingFallWebs() {
        if (pendingFallWebs.isEmpty()) return;
        if (mc.player == null || mc.level == null || mc.player.onGround()) {
            pendingFallWebs.clear();
            fallWebPlaced = false;
            fallWebPlacementSucceeded = false;
            return;
        }

        // One position per tick guarantees a one-tick gap between placements.
        BlockPos next = pendingFallWebs.remove(0);
        FindItemResult web = InvUtils.findInHotbar(Items.COBWEB);
        if (web.found() && placeFallWeb(next, web)) {
            fallWebPlacementSucceeded = true;
        }

        if (pendingFallWebs.isEmpty()) {
            fallWebPlaced = fallWebPlacementSucceeded;
        }
    }

    private boolean placeFallWeb(BlockPos pos, FindItemResult web) {
        if (mc.player == null || mc.level == null || pos == null || !web.found()) {
            return false;
        }
        if (!mc.level.getBlockState(pos).canBeReplaced() || !isWithinFallWebRange(pos)) {
            return false;
        }
        return BlockUtils.place(pos, web, true, 10, true);
    }

    // ============================================================
    // FALL WEB RANGE
    // ============================================================

    private boolean isWithinFallWebRange(BlockPos pos) {
        if (mc.player == null || pos == null) {
            return false;
        }

        double targetX = pos.getX() + 0.5;
        double targetY = pos.getY() + 0.5;
        double targetZ = pos.getZ() + 0.5;

        double dx = targetX - mc.player.getX();
        double dy = targetY - mc.player.getY();
        double dz = targetZ - mc.player.getZ();

        double distanceSquared =
            dx * dx +
            dy * dy +
            dz * dz;

        return distanceSquared <= FALL_WEB_PLACE_RANGE_SQUARED;
    }

    // ============================================================
    // LANDING PREDICTION
    // ============================================================

    private BlockPos predictLandingPosition() {
        if (mc.player == null || mc.level == null) {
            return null;
        }

        double simX = mc.player.getX();
        double simY = mc.player.getY();
        double simZ = mc.player.getZ();

        Vec3 velocity =
            mc.player.getDeltaMovement();

        double simVelocityX = velocity.x;
        double simVelocityY = velocity.y;
        double simVelocityZ = velocity.z;

        for (
            int tick = 0;
            tick < MAX_FALL_PREDICTION_TICKS;
            tick++
        ) {
            simX += simVelocityX;
            simY += simVelocityY;
            simZ += simVelocityZ;

            BlockPos feetPos =
                BlockPos.containing(
                    simX,
                    simY,
                    simZ
                );

            BlockPos belowPos =
                feetPos.below();

            // If the predicted descent intersects water, vanilla water
            // will prevent fall damage; do not attempt any fall webs.
            if (isWaterAt(feetPos) || isWaterAt(feetPos.above()) || isWaterAt(belowPos)) {
                return null;
            }

            /*
             * We found the surface the player's feet will
             * reach. Put the cobweb in the block occupied by
             * the player's feet.
             */
            if (isUsableLandingBlock(belowPos)) {
                BlockPos landingPos = feetPos;

                if (
                    mc.level
                        .getBlockState(landingPos)
                        .canBeReplaced()
                ) {
                    return landingPos;
                }
            }

            /*
             * Approximate vanilla airborne physics.
             */
            simVelocityY -= FALL_GRAVITY;
            simVelocityY *= AIR_DRAG;

            simVelocityX *= HORIZONTAL_DRAG;
            simVelocityZ *= HORIZONTAL_DRAG;

            if (simY < mc.level.getMinY()) {
                break;
            }
        }

        return null;
    }

    // ============================================================
    // LANDING BLOCK CHECK
    // ============================================================

    private boolean isWaterAt(BlockPos pos) {
        return mc.level != null
            && pos != null
            && mc.level.getFluidState(pos).is(FluidTags.WATER);
    }

    private boolean isUsableLandingBlock(BlockPos pos) {
        if (
            mc.level == null ||
            pos == null
        ) {
            return false;
        }

        BlockState state =
            mc.level.getBlockState(pos);

        if (state.isAir()) {
            return false;
        }

        if (!state.getFluidState().isEmpty()) {
            return false;
        }

        return !state
            .getCollisionShape(mc.level, pos)
            .isEmpty();
    }

    // ============================================================
    // LAVA DETECTION
    // ============================================================

    private boolean isInOrAboveLava() {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        if (mc.player.isInLava()) {
            return true;
        }

        BlockPos feetPos =
            mc.player.blockPosition().below();

        return mc.level
            .getBlockState(feetPos)
            .is(Blocks.LAVA);
    }

    // ============================================================
    // FAST WEB
    // ============================================================

    private void handleFastWeb() {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return;
        }

        if (!mc.player.isShiftKeyDown()) {
            return;
        }

        if (!isInCobwebForFastWeb()) {
            return;
        }

        Vec3 velocity =
            mc.player.getDeltaMovement();

        mc.player.setDeltaMovement(
            velocity.x,
            -webSpeed.get(),
            velocity.z
        );
    }

    private boolean isInCobwebForFastWeb() {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        if (!webFullHitbox.get()) {
            return mc.level
                .getBlockState(
                    mc.player.blockPosition()
                )
                .is(Blocks.COBWEB);
        }

        return isBlockInBoundingBox(
            Blocks.COBWEB
        );
    }

    // ============================================================
    // LAVA VERTICAL SPEED
    // ============================================================

    private void handleLavaVerticalSpeed() {
        if (mc.player == null) {
            return;
        }

        if (!mc.player.isInLava()) {
            return;
        }

        Vec3 velocity =
            mc.player.getDeltaMovement();

        double verticalSpeed =
            velocity.y;

        double speedPerTick =
            verticalLavaSpeed.get() / 20.0;

        if (mc.options.keyJump.isDown()) {
            verticalSpeed = speedPerTick;
        } else if (mc.options.keyShift.isDown()) {
            verticalSpeed = -speedPerTick;
        }

        mc.player.setDeltaMovement(
            velocity.x,
            verticalSpeed,
            velocity.z
        );
    }

    // ============================================================
    // CURRENT SPEED
    // ============================================================

    private boolean isInsideBlock() {
        if (mc.player == null || mc.level == null) return false;
        AABB box = mc.player.getBoundingBox().deflate(0.001);
        int minX = (int) Math.floor(box.minX);
        int maxX = (int) Math.floor(box.maxX);
        int minY = (int) Math.floor(box.minY);
        int maxY = (int) Math.floor(box.maxY);
        int minZ = (int) Math.floor(box.minZ);
        int maxZ = (int) Math.floor(box.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = mc.level.getBlockState(pos);
                    if (!state.getCollisionShape(mc.level, pos).isEmpty()
                        && state.getCollisionShape(mc.level, pos).bounds().intersects(
                            new AABB(box.minX - x, box.minY - y, box.minZ - z,
                                box.maxX - x, box.maxY - y, box.maxZ - z))) {
                        return true;
                    }
                }
            }
        }
        // A land-crawl can use Minecraft's SWIMMING pose. The caller checks
        // water and lava first, so actual fluid swimming never gets 2.2 speed.
        String pose = mc.player.getPose().name();
        return pose.equals("CRAWLING") || pose.equals("SWIMMING");
    }

    private double getCurrentSpeed() {
        // Fluids have their own movement handling and must never be treated
        // as phased/crawling movement, even when the player has SWIMMING pose.
        if (mc.player.isInWater() || isInPowderSnow() || exitingWater) {
            return -1.0;
        }

        // Don't slow down elytra flight.
        if (mc.player.isFallFlying()) return -1.0;

        if (isInOrAboveLava()) {
            return lavaSpeed.get();
        }

        // Crawling or actually intersecting a solid block overrides normal speed.
        if (isInsideBlock()) return 2.2;

        if (chorusAirborne) {
            return 5.2;
        }

        if (
            exitingLava &&
            lavaExitTicks > 0
        ) {
            return getLavaExitAirSpeed();
        }

        if (
            exitingWeb &&
            webExitTicks > 0 &&
            !mc.player.onGround()
        ) {
            return WEB_EXIT_SPEED;
        }

        if (isInCobweb()) {
            return cobwebSpeed.get();
        }

        if (mc.player.isShiftKeyDown()) {
            if (
                mc.player.onGround() &&
                isOnSoulSand()
            ) {
                return -1.0;
            }

            return sneakSpeed.get();
        }

        if (mc.player.onGround()) {
            if (isOnSoulSand()) {
                return -1.0;
            }

            return groundSpeed.get();
        }

        return getAirSpeed();
    }

    // ============================================================
    // LAVA EXIT AIR SPEED
    // ============================================================

    private double getLavaExitAirSpeed() {
        double configuredSpeed =
            airSpeed.get();

        if (configuredSpeed <= 2.2) {
            return configuredSpeed;
        }

        if (airborneFromGround) {
            return configuredSpeed;
        }

        return 2.2;
    }

    // ============================================================
    // NORMAL AIR SPEED
    // ============================================================

    private double getAirSpeed() {
        double configuredSpeed =
            airSpeed.get();

        if (configuredSpeed <= 5.2) {
            return configuredSpeed;
        }

        if (airborneFromGround) {
            return configuredSpeed;
        }

        return 5.2;
    }

    // ============================================================
    // MOVEMENT INPUT
    // ============================================================

    private boolean hasMovementInput() {
        if (
            mc.player == null ||
            mc.player.input == null
        ) {
            return false;
        }

        Vec3 movement =
            new Vec3(
                mc.player.input
                    .getMoveVector().x,
                0.0,
                mc.player.input
                    .getMoveVector().y
            );

        return movement.x != 0.0 ||
            movement.z != 0.0;
    }

    // ============================================================
    // EXACT HORIZONTAL SPEED
    // ============================================================

    private void setExactHorizontalSpeed(
        double blocksPerSecond
    ) {
        if (
            mc.player == null ||
            mc.player.input == null
        ) {
            return;
        }

        float inputX =
            mc.player.input
                .getMoveVector().x;

        float inputY =
            mc.player.input
                .getMoveVector().y;

        double magnitude =
            Math.sqrt(
                inputX * inputX +
                inputY * inputY
            );

        if (magnitude < 0.0001) {
            return;
        }

        double sideways =
            inputX / magnitude;

        double forward =
            inputY / magnitude;

        double speedPerTick =
            blocksPerSecond / 20.0;

        double yawRadians =
            Math.toRadians(
                mc.player.getYRot()
            );

        double sin =
            Math.sin(yawRadians);

        double cos =
            Math.cos(yawRadians);

        double motionX =
            (sideways * cos -
                forward * sin) *
            speedPerTick;

        double motionZ =
            (forward * cos +
                sideways * sin) *
            speedPerTick;

        Vec3 velocity =
            mc.player.getDeltaMovement();

        mc.player.setDeltaMovement(
            motionX,
            velocity.y,
            motionZ
        );
    }

    // ============================================================
    // SOUL SAND
    // ============================================================

    private boolean isOnSoulSand() {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        BlockPos blockPos =
            mc.player.blockPosition().below();

        BlockState state =
            mc.level.getBlockState(
                blockPos
            );

        return state.is(
            Blocks.SOUL_SAND
        );
    }

    // ============================================================
    // POWDER SNOW
    // ============================================================

    private boolean isInPowderSnow() {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        return isBlockInBoundingBox(
            Blocks.POWDER_SNOW
        );
    }

    // ============================================================
    // COBWEB
    // ============================================================

    private boolean isInCobweb() {
        return isBlockInBoundingBox(
            Blocks.COBWEB
        );
    }

    // ============================================================
    // HITBOX BLOCK CHECK
    // ============================================================

    private boolean isBlockInBoundingBox(
        Block block
    ) {
        if (
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        AABB box =
            mc.player.getBoundingBox();

        int minX =
            (int) Math.floor(box.minX);

        int maxX =
            (int) Math.floor(box.maxX);

        int minY =
            (int) Math.floor(box.minY);

        int maxY =
            (int) Math.floor(box.maxY);

        int minZ =
            (int) Math.floor(box.minZ);

        int maxZ =
            (int) Math.floor(box.maxZ);

        for (
            int x = minX;
            x <= maxX;
            x++
        ) {
            for (
                int y = minY;
                y <= maxY;
                y++
            ) {
                for (
                    int z = minZ;
                    z <= maxZ;
                    z++
                ) {
                    BlockPos pos =
                        new BlockPos(
                            x,
                            y,
                            z
                        );

                    if (
                        mc.level
                            .getBlockState(pos)
                            .is(block)
                    ) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    // ============================================================
    // CLIMBING
    // ============================================================

    private boolean shouldDisableClimbing() {
        ClimbingMode mode =
            disableClimbing.get();

        if (
            mode == ClimbingMode.None ||
            mc.player == null ||
            mc.level == null
        ) {
            return false;
        }

        boolean ladder =
            isInBlock(Blocks.LADDER);

        boolean scaffolding =
            isInBlock(Blocks.SCAFFOLDING);

        return switch (mode) {
            case Ladders ->
                ladder;

            case Scaffolding ->
                scaffolding;

            case Both ->
                ladder || scaffolding;

            case None ->
                false;
        };
    }

    private boolean isInBlock(Block block) {
        return isBlockInBoundingBox(block);
    }

    // ============================================================
    // PREVENT CLIMBING
    // ============================================================

    private void preventClimbing() {
        if (mc.player == null) {
            return;
        }

        Vec3 velocity =
            mc.player.getDeltaMovement();

        if (velocity.y > 0.0) {
            mc.player.setDeltaMovement(
                velocity.x,
                0.0,
                velocity.z
            );
        }
    }
}