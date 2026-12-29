package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;
import com.Quinn.addon.modules.AutoRegear;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class AutoTotemPlus extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    // ============================================================
    // XP SETTINGS
    // ============================================================

    private final Setting<Keybind> xpKeybind =
        sgGeneral.add(
            new KeybindSetting.Builder()
                .name("xp-keybind")
                .description("Hold this key to throw XP bottles. Does nothing while a GUI is open.")
                .defaultValue(Keybind.none())
                .build()
        );

    private final Setting<Integer> xpDelay =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("xp-delay")
                .description("Ticks between XP bottle throws.")
                .defaultValue(2)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .build()
        );

    private final Setting<Integer> xpHealthThreshold =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("xp-health-threshold")
                .description("Minimum total health required to allow XP mode. Absorption is included. 0 disables this check.")
                .defaultValue(0)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .build()
        );

    // ============================================================
    // PEARL SETTINGS
    // ============================================================

    private final Setting<Keybind> pearlKeybind =
        sgGeneral.add(
            new KeybindSetting.Builder()
                .name("pearl-keybind")
                .description("Press this key to throw an Ender Pearl. Does nothing while a GUI is open.")
                .defaultValue(Keybind.none())
                .build()
        );

    private final Setting<Integer> pearlHealthThreshold =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("pearl-health-threshold")
                .description("Minimum total health required to use Pearl mode. Absorption is included. 0 disables this check.")
                .defaultValue(0)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .build()
        );

    // ============================================================
    // TOTEM SETTINGS
    // ============================================================

    private final Setting<Boolean> hotbarTotem =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("hotbar-totem")
                .description("Keeps a Totem in the configured hotbar slot when an extra Totem is available.")
                .defaultValue(false)
                .build()
        );

    private final Setting<Integer> hotbarTotemSlot =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("hotbar-totem-slot")
                .description("Hotbar slot that will be kept supplied with a Totem.")
                .defaultValue(1)
                .min(1)
                .max(9)
                .sliderMin(1)
                .sliderMax(9)
                .visible(hotbarTotem::get)
                .build()
        );

    private final Setting<Integer> totemDelay =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("totem-delay")
                .description("Ticks to wait before putting a Totem in the offhand.")
                .defaultValue(0)
                .min(0)
                .max(5)
                .sliderMin(0)
                .sliderMax(5)
                .build()
        );

    private final Setting<Integer> minHealth =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("minimum-health")
                .description("Health threshold for protecting the offhand item. Absorption is included. 0 disables the health check.")
                .defaultValue(10)
                .min(0)
                .max(36)
                .sliderMin(0)
                .sliderMax(36)
                .build()
        );

    // ============================================================
    // GUI EJECT SETTINGS
    // ============================================================

    private final Setting<Boolean> ejectGuiOnPop =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("eject-gui-on-pop")
                .description("Closes inventory, shulker, or ender-chest screens if your Totem pops or your offhand is empty while a Totem is in your inventory.")
                .defaultValue(false)
                .build()
        );

    // ============================================================
    // SAFE MODE SETTINGS
    // ============================================================

    private final Setting<Boolean> safeMode =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("safe-mode")
                .description("Keeps a Totem equipped in either the main hand or offhand when a Totem is available in the hotbar.")
                .defaultValue(false)
                .build()
        );

    private final Setting<Integer> safeModeHoldTicks =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("safe-mode-hold-ticks")
                .description("How many ticks Safe Mode keeps holding the Totem before restoring your previous hotbar slot.")
                .defaultValue(1)
                .min(1)
                .max(5)
                .sliderMin(1)
                .sliderMax(5)
                .visible(safeMode::get)
                .build()
        );

    // ============================================================
    // FACEPLACE SETTINGS
    // ============================================================

    private final Setting<Keybind> faceplaceKeybind =
        sgGeneral.add(
            new KeybindSetting.Builder()
                .name("faceplace-keybind")
                .description("Press this key to place four blocks around your head.")
                .defaultValue(Keybind.none())
                .build()
        );

    private final Setting<FaceplaceBlock> faceplaceBlock =
        sgGeneral.add(
            new EnumSetting.Builder<FaceplaceBlock>()
                .name("faceplace-block")
                .description("Block used by Faceplace.")
                .defaultValue(FaceplaceBlock.Obsidian)
                .build()
        );

    private boolean wasFaceplaceKeyPressed;

    // ============================================================
    // SHIELD SETTINGS
    // ============================================================

    private final Setting<ShieldMode> shieldMode =
        sgGeneral.add(
            new EnumSetting.Builder<ShieldMode>()
                .name("shield-mode")
                .description("Controls how Shield mode is enabled.")
                .defaultValue(ShieldMode.Disabled)
                .build()
        );

    private final Setting<Boolean> shieldEnabled =
        sgGeneral.add(
            new BoolSetting.Builder()
                .name("shield-enabled")
                .description("Enables Shield mode when shield-mode is set to Setting.")
                .defaultValue(false)
                .visible(() -> shieldMode.get() == ShieldMode.Setting)
                .build()
        );

    private final Setting<Keybind> shieldKeybind =
        sgGeneral.add(
            new KeybindSetting.Builder()
                .name("shield-keybind")
                .description("Toggles Shield mode when shield-mode is set to Keybind.")
                .defaultValue(Keybind.none())
                .build()
        );

    private final Setting<Integer> shieldHealthThreshold =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("shield-health-threshold")
                .description("Minimum total health required for Shield mode. Absorption is included. 0 disables this check.")
                .defaultValue(0)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .visible(() -> shieldMode.get() != ShieldMode.Disabled)
                .build()
        );

    // ============================================================
    // GAPPLE SETTINGS
    // ============================================================

    private final Setting<RightClickMode> rightClickMode =
        sgGeneral.add(
            new EnumSetting.Builder<RightClickMode>()
                .name("gapple-mode")
                .description("Controls when an enchanted golden apple is moved to the offhand.")
                .defaultValue(RightClickMode.NONE)
                .build()
        );

    private final Setting<Integer> gappleHealthThreshold =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("gapple-health-threshold")
                .description("Minimum total health required for Gapple mode. Absorption is included. 0 disables this check.")
                .defaultValue(0)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .visible(() -> rightClickMode.get() != RightClickMode.NONE)
                .build()
        );

    // ============================================================
    // CHORUS SETTINGS
    // ============================================================

    private final Setting<RightClickMode> chorusMode =
        sgGeneral.add(
            new EnumSetting.Builder<RightClickMode>()
                .name("chorus-mode")
                .description("Controls when a Chorus Fruit is moved to the offhand. Uses the same trigger options as Gapple mode. Gapple mode takes priority if both match the same right-click.")
                .defaultValue(RightClickMode.NONE)
                .build()
        );

    private final Setting<Integer> chorusHealthThreshold =
        sgGeneral.add(
            new IntSetting.Builder()
                .name("chorus-health-threshold")
                .description("Minimum total health required for Chorus mode. Absorption is included. 0 disables this check.")
                .defaultValue(0)
                .min(0)
                .max(20)
                .sliderMin(0)
                .sliderMax(20)
                .visible(() -> chorusMode.get() != RightClickMode.NONE)
                .build()
        );

    // ============================================================
    // STATE
    // ============================================================

    private int xpTimer;
    private int totemTimer;

    private boolean wasThrowingXp;
    private boolean wasOffhandTotem;
    private boolean waitingForTotem;

    private int xpInventorySlot = -1;
    private boolean xpSwapPending;
    private int xpSwapTicks;

    // A swap that has not arrived after this many ticks was undone by the server.
    private static final int SWAP_TIMEOUT_TICKS = 10;

    private boolean totemSwapPending;
    private int totemInventorySlot = -1;

    private int shieldInventorySlot = -1;
    private boolean shieldSwapActive;
    private boolean shieldSwapPending;

    private int appleInventorySlot = -1;
    private boolean appleSwapActive;
    private boolean appleSwapPending;
    private boolean appleUseStarted;

    private int chorusInventorySlot = -1;
    private boolean chorusSwapActive;
    private boolean chorusSwapPending;
    private boolean chorusUseStarted;

    private boolean shieldKeybindEnabled;
    private boolean wasShieldKeyPressed;

    private boolean wasPearlKeyPressed;
    private boolean pearlSwapPending;
    private int pearlSwapTicks;
    private boolean pearlThrowPending;
    private int pearlInventorySlot = -1;

    private boolean safeModeActive;
    private int safeModePreviousSlot = -1;
    private int safeModeTotemSlot = -1;
    private int safeModeHoldTimer;

    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    public AutoTotemPlus() {
        super(
            QuinnAddon.CATEGORY,
            "autototem+",
            "Automatically manages the offhand with Totems, Shields, XP, Pearls, enchanted golden apples, and Chorus Fruit."
        );
    }

    // ============================================================
    // ACTIVATE
    // ============================================================

    @Override
    public void onActivate() {
        resetState();
    }

    // ============================================================
    // DEACTIVATE
    // ============================================================

    @Override
    public void onDeactivate() {
        if (
            mc.player != null &&
            mc.gameMode != null &&
            appleInventorySlot >= 0 &&
            appleInventorySlot <= 35 &&
            isEnchantedGoldenApple(mc.player.getOffhandItem())
        ) {
            swapSlotWithOffhand(appleInventorySlot);
        }

        if (
            mc.player != null &&
            mc.gameMode != null &&
            chorusInventorySlot >= 0 &&
            chorusInventorySlot <= 35 &&
            isChorusFruit(mc.player.getOffhandItem())
        ) {
            swapSlotWithOffhand(chorusInventorySlot);
        }

        if (
            mc.player != null &&
            mc.gameMode != null &&
            pearlInventorySlot >= 0 &&
            pearlInventorySlot <= 35 &&
            isEnderPearl(mc.player.getOffhandItem())
        ) {
            swapSlotWithOffhand(pearlInventorySlot);
        }

        restoreSafeModeSlot();

        resetState();
    }

    // ============================================================
    // RESET
    // ============================================================

    private void resetState() {
        xpTimer = 0;
        totemTimer = 0;

        wasThrowingXp = false;
        wasOffhandTotem = false;
        waitingForTotem = false;

        xpInventorySlot = -1;
        xpSwapPending = false;

        totemSwapPending = false;
        totemInventorySlot = -1;

        shieldInventorySlot = -1;
        shieldSwapActive = false;
        shieldSwapPending = false;

        appleInventorySlot = -1;
        appleSwapActive = false;
        appleSwapPending = false;
        appleUseStarted = false;

        chorusInventorySlot = -1;
        chorusSwapActive = false;
        chorusSwapPending = false;
        chorusUseStarted = false;

        shieldKeybindEnabled = false;
        wasShieldKeyPressed = false;

        wasPearlKeyPressed = false;
        pearlSwapPending = false;
        pearlThrowPending = false;
        pearlInventorySlot = -1;

        wasFaceplaceKeyPressed = false;

        safeModeActive = false;
        safeModePreviousSlot = -1;
        safeModeTotemSlot = -1;
        safeModeHoldTimer = 0;
    }

    // ============================================================
    // TICK
    // ============================================================

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (
            mc.player == null ||
            mc.level == null ||
            mc.gameMode == null
        ) {
            return;
        }

        // AutoRegear uses multiple menu clicks for each transfer. Pause Totem swaps while
        // that one-shot operation is running so the two modules cannot race on slot IDs.
        if (AutoRegear.isRestockRunning()) return;

        // Track Totem state and optionally eject from selected container GUIs
        // before preserving the normal pause-while-GUI-open behavior.
        boolean offhandHasTotem = isTotem(mc.player.getOffhandItem());
        if (mc.gui.screen() != null) {
            if (ejectGuiOnPop.get() && isEjectableGuiOpen()) {
                boolean totemPopped = wasOffhandTotem && !offhandHasTotem;
                boolean offhandEmptyWithTotemAvailable =
                    mc.player.getOffhandItem().isEmpty() && findTotemInInventory() != -1;

                if (totemPopped || offhandEmptyWithTotemAvailable) {
                    // Also tells the server that the container is closed.
                    mc.player.closeContainer();
                }
            }

            // Allow Totem refilling while a GUI is open. The swap helper maps
            // the player's inventory slot into the active menu, so storage
            // container slots can never be selected as the source item.
            if (!isTotem(mc.player.getOffhandItem()) && findTotemInInventory() != -1) {
                handleTotemMode();
            }

            wasOffhandTotem = isTotem(mc.player.getOffhandItem());
            wasShieldKeyPressed = false;
            wasPearlKeyPressed = false;
            wasThrowingXp = false;
            wasFaceplaceKeyPressed = false;
            return;
        }
        wasOffhandTotem = offhandHasTotem;

        // Shield Mode takes priority over Safe Mode; Safe Mode must not switch
        // the selected slot or interfere with Shield Mode while it is active.
        if (isShieldModeEnabled()) {
            restoreSafeModeSlot();
        } else if (safeMode.get()) {
            handleSafeMode();
        } else {
            restoreSafeModeSlot();
        }

        // ========================================================
        // FACEPLACE
        // ========================================================

        boolean faceplacePressed = faceplaceKeybind.get().isPressed();

        if (faceplacePressed && !wasFaceplaceKeyPressed) {
            handleFaceplace();
        }

        wasFaceplaceKeyPressed = faceplacePressed;

        // ========================================================
        // SHIELD KEYBIND
        // ========================================================

        if (shieldMode.get() == ShieldMode.Keybind) {
            boolean pressed = shieldKeybind.get().isPressed();

            if (pressed && !wasShieldKeyPressed) {
                shieldKeybindEnabled = !shieldKeybindEnabled;
            }

            wasShieldKeyPressed = pressed;
        } else {
            wasShieldKeyPressed = false;
        }

        // ========================================================
        // PEARL
        // ========================================================

        handlePearlPending();

        if (pearlSwapPending || pearlThrowPending) {
            return;
        }

        boolean pearlPressed = pearlKeybind.get().isPressed();

        if (pearlPressed && !wasPearlKeyPressed) {
            if (canUsePearl()) {
                handlePearlMode();
            }
        }

        wasPearlKeyPressed = pearlPressed;

        if (pearlSwapPending || pearlThrowPending) {
            return;
        }

        // ========================================================
        // XP
        // ========================================================

        boolean throwingXp = xpKeybind.get().isPressed();

        if (throwingXp) {
            if (canUseXp()) {
                handleXpMode();
            }

            wasThrowingXp = true;
            return;
        } else {
            if (
                xpInventorySlot != -1 &&
                isXp(mc.player.getOffhandItem())
            ) {
                returnXpToInventory();
            }

            wasThrowingXp = false;
        }

        if (xpSwapPending) {
            if (++xpSwapTicks <= SWAP_TIMEOUT_TICKS) return;
            xpSwapPending = false;
            xpInventorySlot = -1;
        }

        // ========================================================
        // GAPPLE
        // ========================================================

        boolean rightClicking = mc.options.keyUse.isDown();

        handleRightClickApple();

        if (appleSwapActive || appleSwapPending) {
            return;
        }

        handleRightClickChorus();

        if (chorusSwapActive || chorusSwapPending) {
            return;
        }

        // ========================================================
        // SHIELD
        // ========================================================

        if (isShieldModeEnabled()) {
            handleShieldMode();
            return;
        }

        // ========================================================
        // TOTEM
        // ========================================================

        // An empty offhand is refilled even while right click is held (eating, bow, building).
        if (!rightClicking || mc.player.getOffhandItem().isEmpty()) {
            handleTotemMode();
        }
    }

    // ============================================================
    // HEALTH
    // ============================================================

    private float getTotalHealth() {
        if (mc.player == null) {
            return 0.0f;
        }

        return mc.player.getHealth()
            + mc.player.getAbsorptionAmount();
    }

    private boolean passesHealthThreshold(
        Setting<Integer> threshold
    ) {
        if (threshold.get() <= 0) {
            return true;
        }

        return getTotalHealth() >= threshold.get();
    }

    private boolean canUseXp() {
        return passesHealthThreshold(xpHealthThreshold);
    }

    private boolean canUsePearl() {
        return passesHealthThreshold(pearlHealthThreshold);
    }

    private boolean canUseShield() {
        return passesHealthThreshold(shieldHealthThreshold);
    }

    private boolean canUseGapple() {
        return passesHealthThreshold(gappleHealthThreshold);
    }

    private boolean canUseChorus() {
        return passesHealthThreshold(chorusHealthThreshold);
    }

    // ============================================================
    // SAFE MODE
    // ============================================================

    private void handleSafeMode() {
        if (
            mc.player == null ||
            mc.gameMode == null ||
            mc.player.isUsingItem()
        ) {
            return;
        }

        // Safe Mode must not force a hotbar swap while the player is
        // holding a shield. Restore any slot it previously changed.
        if (mc.player.getMainHandItem().is(Items.SHIELD)) {
            restoreSafeModeSlot();
            return;
        }

        // If Safe Mode has already selected a Totem, count down the
        // configured hold duration instead of resetting the timer every tick.
        if (safeModeActive && safeModeTotemSlot >= 0
            && mc.player.getInventory().getSelectedSlot() == safeModeTotemSlot) {
            if (safeModeHoldTimer < safeModeHoldTicks.get()) {
                safeModeHoldTimer++;
                return;
            }
            restoreSafeModeSlot();
            return;
        }

        if (isTotem(mc.player.getOffhandItem())) {
            restoreSafeModeSlot();
            return;
        }

        int totemSlot = findTotemInHotbar();

        if (totemSlot == -1) {
            safeModeHoldTimer = 0;
            restoreSafeModeSlot();
            return;
        }

        if (!safeModeActive) {
            safeModePreviousSlot =
                mc.player.getInventory().getSelectedSlot();

            safeModeActive = true;
            safeModeHoldTimer = 0;
        }

        safeModeTotemSlot = totemSlot;

        if (
            mc.player.getInventory().getSelectedSlot() !=
            totemSlot
        ) {
            mc.player.getInventory().setSelectedSlot(totemSlot);
        }
    }

    private void restoreSafeModeSlot() {
        if (
            mc.player == null ||
            mc.player.isUsingItem() ||
            !safeModeActive
        ) {
            return;
        }

        if (
            safeModePreviousSlot >= 0 &&
            safeModePreviousSlot <= 8
        ) {
            mc.player.getInventory().setSelectedSlot(
                safeModePreviousSlot
            );
        }

        safeModeActive = false;
        safeModePreviousSlot = -1;
        safeModeTotemSlot = -1;
        safeModeHoldTimer = 0;
    }

    private int findTotemInHotbar() {
        if (mc.player == null) {
            return -1;
        }

        for (int i = 0; i <= 8; i++) {
            if (
                mc.player.getInventory()
                    .getItem(i)
                    .is(Items.TOTEM_OF_UNDYING)
            ) {
                return i;
            }
        }

        return -1;
    }

    // ============================================================
    // FACEPLACE
    // ============================================================

    private void handleFaceplace() {
        if (mc.player == null || mc.gameMode == null || mc.level == null) return;

        Block block = faceplaceBlock.get().block;
        FindItemResult item = InvUtils.findInHotbar(stack -> stack.is(block.asItem()));
        if (!item.found() || !mc.player.getInventory().getItem(item.slot()).is(block.asItem())) return;

        BlockPos playerPos = mc.player.blockPosition();
        placeFaceplaceBlock(playerPos.north().above(1), item);
        placeFaceplaceBlock(playerPos.south().above(1), item);
        placeFaceplaceBlock(playerPos.east().above(1), item);
        placeFaceplaceBlock(playerPos.west().above(1), item);
    }

    private void placeFaceplaceBlock(
        BlockPos pos,
        FindItemResult item
    ) {
        if (
            mc.level == null ||
            mc.player == null
        ) {
            return;
        }

        if (!mc.level.getBlockState(pos).canBeReplaced()) {
            return;
        }

        BlockUtils.place(
            pos,
            item,
            true,
            10,
            true
        );
    }

    // ============================================================
    // PEARL MODE
    // ============================================================

    private void handlePearlMode() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (mc.gui.screen() != null) {
            return;
        }

        if (!canUsePearl()) {
            return;
        }

        if (pearlSwapPending || pearlThrowPending) {
            return;
        }

        pearlInventorySlot = findEnderPearlInInventory();

        if (pearlInventorySlot == -1) {
            return;
        }

        if (swapSlotWithOffhand(pearlInventorySlot)) {
            pearlSwapPending = true;
            pearlSwapTicks = 0;
        }
    }

    private void handlePearlPending() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (mc.gui.screen() != null) {
            return;
        }

        if (pearlSwapPending) {
            if (isEnderPearl(mc.player.getOffhandItem())) {
                pearlSwapPending = false;
                throwPearlFromOffhand();
            } else if (++pearlSwapTicks > SWAP_TIMEOUT_TICKS) {
                pearlSwapPending = false;
                pearlInventorySlot = -1;
            }

            return;
        }

        if (pearlThrowPending) {
            restorePearlOffhand();
        }
    }

    private void throwPearlFromOffhand() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (mc.gui.screen() != null) {
            return;
        }

        if (!isEnderPearl(mc.player.getOffhandItem())) {
            return;
        }

        mc.gameMode.useItem(
            mc.player,
            InteractionHand.OFF_HAND
        );

        mc.player.swing(
            InteractionHand.OFF_HAND
        );

        pearlThrowPending = true;
    }

    private void restorePearlOffhand() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (
            pearlInventorySlot < 0 ||
            pearlInventorySlot > 35
        ) {
            pearlInventorySlot = -1;
            pearlThrowPending = false;
            pearlSwapPending = false;
            return;
        }

        if (swapSlotWithOffhand(pearlInventorySlot)) {
            pearlInventorySlot = -1;
            pearlThrowPending = false;
            pearlSwapPending = false;
        }
    }

    // ============================================================
    // GAPPLE MODE
    // ============================================================

    private void handleRightClickApple() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (rightClickMode.get() == RightClickMode.NONE) {
            if (appleSwapActive || appleSwapPending) {
                if (!mc.options.keyUse.isDown()) {
                    appleUseStarted = false;
                    returnAppleToInventory();
                }
            }

            return;
        }

        if (
            appleUseStarted ||
            appleSwapActive ||
            appleSwapPending
        ) {
            if (!mc.options.keyUse.isDown()) {
                appleUseStarted = false;
                returnAppleToInventory();
                return;
            }

            if (appleSwapPending) {
                if (isEnchantedGoldenApple(mc.player.getOffhandItem())) {
                    appleSwapPending = false;
                    appleSwapActive = true;
                    appleUseStarted = true;
                }

                return;
            }

            if (isEnchantedGoldenApple(mc.player.getOffhandItem())) {
                appleSwapActive = true;
            }

            return;
        }

        if (!mc.options.keyUse.isDown()) {
            return;
        }

        if (!canUseGapple()) {
            return;
        }

        if (!isRightClickModeAllowed(rightClickMode.get())) {
            return;
        }

        if (
            !isEnchantedGoldenApple(mc.player.getOffhandItem()) &&
            shouldProtectTotem()
        ) {
            return;
        }

        if (isEnchantedGoldenApple(mc.player.getOffhandItem())) {
            appleSwapPending = false;
            appleSwapActive = true;
            appleUseStarted = true;
            return;
        }

        if (appleInventorySlot == -1) {
            appleInventorySlot = findEnchantedGoldenApple();
        }

        if (appleInventorySlot == -1) {
            return;
        }

        if (!isEnchantedGoldenApple(getInventoryStack(appleInventorySlot))) {
            appleInventorySlot = findEnchantedGoldenApple();

            if (appleInventorySlot == -1) {
                return;
            }
        }

        if (swapSlotWithOffhand(appleInventorySlot)) {
            appleSwapPending = true;
            appleUseStarted = true;
        }
    }

    private boolean isRightClickModeAllowed(RightClickMode mode) {
        if (mc.player == null) {
            return false;
        }

        ItemStack mainHand = mc.player.getMainHandItem();

        if (mainHand.isEmpty()) {
            return false;
        }

        return switch (mode) {
            case NONE ->
                false;

            case SWORD ->
                mainHand.is(ItemTags.SWORDS);

            case PICKAXE ->
                mainHand.is(ItemTags.PICKAXES);

            case TOTEM ->
                mainHand.is(Items.TOTEM_OF_UNDYING);

            case PICKAXE_AND_SWORD ->
                mainHand.is(ItemTags.PICKAXES) ||
                mainHand.is(ItemTags.SWORDS);

            case ALL ->
                true;
        };
    }

    private void returnAppleToInventory() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (!isEnchantedGoldenApple(mc.player.getOffhandItem())) {
            appleInventorySlot = -1;
            appleSwapActive = false;
            appleSwapPending = false;
            appleUseStarted = false;
            return;
        }

        if (
            appleInventorySlot < 0 ||
            appleInventorySlot > 35
        ) {
            appleSwapActive = false;
            appleSwapPending = false;
            appleUseStarted = false;
            return;
        }

        if (swapSlotWithOffhand(appleInventorySlot)) {
            appleInventorySlot = -1;
            appleSwapActive = false;
            appleSwapPending = false;
            appleUseStarted = false;
        }
    }

    private void returnChorusToInventory() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (!isChorusFruit(mc.player.getOffhandItem())) {
            chorusInventorySlot = -1;
            chorusSwapActive = false;
            chorusSwapPending = false;
            chorusUseStarted = false;
            return;
        }

        if (
            chorusInventorySlot < 0 ||
            chorusInventorySlot > 35
        ) {
            chorusSwapActive = false;
            chorusSwapPending = false;
            chorusUseStarted = false;
            return;
        }

        if (swapSlotWithOffhand(chorusInventorySlot)) {
            chorusInventorySlot = -1;
            chorusSwapActive = false;
            chorusSwapPending = false;
            chorusUseStarted = false;
        }
    }


    private void handleRightClickChorus() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (chorusMode.get() == RightClickMode.NONE) {
            if (chorusSwapActive || chorusSwapPending) {
                if (!mc.options.keyUse.isDown()) {
                    chorusUseStarted = false;
                    returnChorusToInventory();
                }
            }

            return;
        }

        if (
            chorusUseStarted ||
            chorusSwapActive ||
            chorusSwapPending
        ) {
            if (!mc.options.keyUse.isDown()) {
                chorusUseStarted = false;
                returnChorusToInventory();
                return;
            }

            if (chorusSwapPending) {
                if (isChorusFruit(mc.player.getOffhandItem())) {
                    chorusSwapPending = false;
                    chorusSwapActive = true;
                    chorusUseStarted = true;
                }

                return;
            }

            if (isChorusFruit(mc.player.getOffhandItem())) {
                chorusSwapActive = true;
            }

            return;
        }

        if (!mc.options.keyUse.isDown()) {
            return;
        }

        if (!canUseChorus()) {
            return;
        }

        if (!isRightClickModeAllowed(chorusMode.get())) {
            return;
        }

        if (
            !isChorusFruit(mc.player.getOffhandItem()) &&
            shouldProtectTotem()
        ) {
            return;
        }

        if (isChorusFruit(mc.player.getOffhandItem())) {
            chorusSwapPending = false;
            chorusSwapActive = true;
            chorusUseStarted = true;
            return;
        }

        if (chorusInventorySlot == -1) {
            chorusInventorySlot = findChorusFruit();
        }

        if (chorusInventorySlot == -1) {
            return;
        }

        if (!isChorusFruit(getInventoryStack(chorusInventorySlot))) {
            chorusInventorySlot = findChorusFruit();

            if (chorusInventorySlot == -1) {
                return;
            }
        }

        if (swapSlotWithOffhand(chorusInventorySlot)) {
            chorusSwapPending = true;
            chorusUseStarted = true;
        }
    }

    // ============================================================
    // XP MODE
    // ============================================================

    private void handleXpMode() {
        if (!canUseXp()) {
            return;
        }

        if (
            !isXp(mc.player.getOffhandItem()) &&
            shouldProtectTotem()
        ) {
            return;
        }

        if (isXp(mc.player.getOffhandItem())) {
            xpSwapPending = false;
            throwOffhand();
            return;
        }

        if (xpSwapPending) {
            if (isXp(mc.player.getOffhandItem())) {
                xpSwapPending = false;
                return;
            }

            xpSwapPending = false;
        }

        if (xpInventorySlot == -1) {
            xpInventorySlot = findXpInInventory();
        }

        if (xpInventorySlot == -1) {
            return;
        }

        if (!isXp(getInventoryStack(xpInventorySlot))) {
            xpInventorySlot = findXpInInventory();

            if (xpInventorySlot == -1) {
                return;
            }
        }

        if (swapSlotWithOffhand(xpInventorySlot)) {
            xpSwapPending = true;
            xpSwapTicks = 0;
        }
    }

    // ============================================================
    // TOTEM MODE
    // ============================================================

    private void handleTotemMode() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (hotbarTotem.get()) {
            handleHotbarTotemMode();
        } else {
            handleNormalTotemMode();
        }
    }

    private boolean isEjectableGuiOpen() {
        if (mc.gui.screen() == null) return false;

        String screenName = mc.gui.screen().getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
        if (screenName.contains("inventoryscreen") || screenName.contains("shulkerboxscreen")) {
            return true;
        }

        if (mc.gui.screen() instanceof AbstractContainerScreen<?> containerScreen) {
            String title = containerScreen.getTitle().getString().toLowerCase(java.util.Locale.ROOT);
            return title.contains("ender chest") || title.contains("enderchest");
        }

        return false;
    }

    private void handleNormalTotemMode() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (isTotem(mc.player.getOffhandItem())) {
            waitingForTotem = false;
            totemTimer = 0;

            totemSwapPending = false;
            totemInventorySlot = -1;

            return;
        }

        if (totemSwapPending) {
            if (isTotem(mc.player.getOffhandItem())) {
                totemSwapPending = false;
                totemInventorySlot = -1;

                waitingForTotem = false;
                totemTimer = 0;

                return;
            }

            totemSwapPending = false;
        }

        if (totemInventorySlot == -1) {
            totemInventorySlot = findTotemInInventory();
        }

        if (totemInventorySlot == -1) {
            waitingForTotem = false;
            return;
        }

        if (!isTotem(getInventoryStack(totemInventorySlot))) {
            totemInventorySlot = findTotemInInventory();

            if (totemInventorySlot == -1) {
                waitingForTotem = false;
                return;
            }
        }

        if (!waitingForTotem) {
            waitingForTotem = true;
            totemTimer = totemDelay.get();
        }

        if (totemTimer > 0) {
            totemTimer--;
            return;
        }

        if (swapSlotWithOffhand(totemInventorySlot)) {
            totemSwapPending = true;
            waitingForTotem = false;
        }
    }

    private void handleHotbarTotemMode() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        int hotbarSlot = hotbarTotemSlot.get() - 1;

        // Do not disturb the configured hotbar slot while the player
        // is actively holding a shield in the main hand.
        if (isShield(mc.player.getMainHandItem())) {
            return;
        }

        int totalTotemStacks = countTotemStacks();

        /*
         * If there is only one Totem stack available,
         * prioritize the offhand.
         */
        if (totalTotemStacks <= 1) {
            if (!isTotem(mc.player.getOffhandItem())) {
                handleNormalTotemMode();
            }

            return;
        }

        /*
         * Keep a Totem in the configured hotbar slot.
         */
        if (!isTotem(mc.player.getInventory().getItem(hotbarSlot))) {
            int sourceSlot = findTotemOutsideSlot(hotbarSlot);

            if (sourceSlot != -1) {
                moveTotemToHotbar(
                    sourceSlot,
                    hotbarSlot
                );
            }

            return;
        }

        /*
         * Once the hotbar slot has a Totem, use another
         * Totem for the offhand if one is available.
         */
        if (!isTotem(mc.player.getOffhandItem())) {
            int sourceSlot = findTotemOutsideSlot(hotbarSlot);

            if (sourceSlot != -1) {
                if (swapSlotWithOffhand(sourceSlot)) {
                    totemSwapPending = true;
                }
            }
        }
    }

    private int countTotemStacks() {
        if (mc.player == null) {
            return 0;
        }

        int count = 0;

        if (isTotem(mc.player.getOffhandItem())) {
            count++;
        }

        for (int i = 0; i <= 35; i++) {
            if (
                mc.player.getInventory()
                    .getItem(i)
                    .is(Items.TOTEM_OF_UNDYING)
            ) {
                count++;
            }
        }

        return count;
    }

    private int findTotemOutsideSlot(int excludedSlot) {
        if (mc.player == null) {
            return -1;
        }

        for (int i = 0; i <= 35; i++) {
            if (i == excludedSlot) {
                continue;
            }

            if (
                mc.player.getInventory()
                    .getItem(i)
                    .is(Items.TOTEM_OF_UNDYING)
            ) {
                return i;
            }
        }

        return -1;
    }

    private void moveTotemToHotbar(
        int sourceSlot,
        int hotbarSlot
    ) {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (
            sourceSlot < 0 ||
            sourceSlot > 35 ||
            hotbarSlot < 0 ||
            hotbarSlot > 8
        ) {
            return;
        }

        InvUtils.move()
            .from(sourceSlot)
            .to(hotbarSlot);
    }

    // ============================================================
    // TOTEM PROTECTION
    // ============================================================

    private boolean shouldProtectTotem() {
        if (mc.player == null) {
            return true;
        }

        int threshold = minHealth.get();

        if (threshold <= 0) {
            return false;
        }

        return getTotalHealth() <= threshold;
    }

    // ============================================================
    // RETURN XP
    // ============================================================

    private void returnXpToInventory() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (!isXp(mc.player.getOffhandItem())) {
            xpInventorySlot = -1;
            xpSwapPending = false;
            return;
        }

        if (
            xpInventorySlot < 0 ||
            xpInventorySlot > 35
        ) {
            return;
        }

        if (swapSlotWithOffhand(xpInventorySlot)) {
            xpInventorySlot = -1;
            xpSwapPending = false;
        }
    }

    // ============================================================
    // SHIELD MODE
    // ============================================================

    private void handleShieldMode() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (!canUseShield()) {
            if (shieldSwapActive) {
                returnShieldToInventory();
            }

            // Shield mode is unavailable below its health threshold,
            // so normal totem refilling still needs to run.
            handleTotemMode();
            return;
        }

        if (isEnchantedGoldenApple(mc.player.getOffhandItem())) {
            return;
        }

        if (isXp(mc.player.getOffhandItem())) {
            return;
        }

        if (shouldProtectTotem()) {
            handleTotemMode();
            return;
        }

        // Shield mode owns the offhand while enabled. Running the normal
        // totem-offhand handler here immediately replaces the shield again.
        handleShieldNormal();
    }

    private void handleShieldNormal() {
        if (isShield(mc.player.getOffhandItem())) {
            shieldSwapPending = false;
            shieldSwapActive = true;
            shieldInventorySlot = -1;
            return;
        }

        if (shieldSwapPending) {
            if (isShield(mc.player.getOffhandItem())) {
                shieldSwapPending = false;
                shieldSwapActive = true;
                shieldInventorySlot = -1;
            }

            return;
        }

        if (shieldInventorySlot == -1) {
            shieldInventorySlot = findShieldInInventory();
        }

        if (shieldInventorySlot == -1) {
            return;
        }

        if (!isShield(getInventoryStack(shieldInventorySlot))) {
            shieldInventorySlot = findShieldInInventory();

            if (shieldInventorySlot == -1) {
                return;
            }
        }

        if (swapSlotWithOffhand(shieldInventorySlot)) {
            shieldSwapPending = true;
            shieldSwapActive = false;
        }
    }

    private void returnShieldToInventory() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (!isShield(mc.player.getOffhandItem())) {
            shieldInventorySlot = -1;
            shieldSwapActive = false;
            shieldSwapPending = false;
            return;
        }

        if (
            shieldInventorySlot < 0 ||
            shieldInventorySlot > 35
        ) {
            return;
        }

        if (swapSlotWithOffhand(shieldInventorySlot)) {
            shieldInventorySlot = -1;
            shieldSwapActive = false;
            shieldSwapPending = false;
        }
    }

    // ============================================================
    // OFFHAND SWAP
    // ============================================================

    private boolean swapSlotWithOffhand(int inventorySlot) {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return false;
        }

        if (
            inventorySlot < 0 ||
            inventorySlot > 35
        ) {
            return false;
        }

        // Translate the player's inventory index to the matching slot in the
        // currently open menu. Container GUIs place storage slots first, so
        // using the normal inventory-menu index here could swap from storage.
        int handlerSlot = -1;
        var menu = mc.player.containerMenu;
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);
            if (slot.container == mc.player.getInventory()
                && slot.getContainerSlot() == inventorySlot) {
                handlerSlot = i;
                break;
            }
        }

        if (handlerSlot == -1) return false;

        int syncId = menu.containerId;

        mc.gameMode.handleContainerInput(
            syncId,
            handlerSlot,
            40,
            ContainerInput.SWAP,
            mc.player
        );

        return true;
    }

    // ============================================================
    // THROW XP
    // ============================================================

    private void throwOffhand() {
        if (
            mc.player == null ||
            mc.gameMode == null
        ) {
            return;
        }

        if (mc.gui.screen() != null) {
            return;
        }

        if (!isXp(mc.player.getOffhandItem())) {
            return;
        }

        if (xpTimer > 0) {
            xpTimer--;
            return;
        }

        mc.gameMode.useItem(
            mc.player,
            InteractionHand.OFF_HAND
        );

        mc.player.swing(
            InteractionHand.OFF_HAND
        );

        xpTimer = xpDelay.get();
    }

    // ============================================================
    // INVENTORY SEARCH
    // ============================================================

    private int findXpInInventory() {
        return findItemInInventory(
            Items.EXPERIENCE_BOTTLE
        );
    }

    private int findEnderPearlInInventory() {
        return findItemInInventory(
            Items.ENDER_PEARL
        );
    }

    private int findTotemInInventory() {
        return findItemInInventory(
            Items.TOTEM_OF_UNDYING
        );
    }

    private int findShieldInInventory() {
        return findItemInInventory(
            Items.SHIELD
        );
    }

    private int findEnchantedGoldenApple() {
        return findItemInInventory(
            Items.ENCHANTED_GOLDEN_APPLE
        );
    }

    private int findChorusFruit() {
        return findItemInInventory(
            Items.CHORUS_FRUIT
        );
    }

    private int findItemInInventory(Item item) {
        if (mc.player == null) {
            return -1;
        }

        for (int i = 0; i <= 8; i++) {
            if (
                mc.player.getInventory()
                    .getItem(i)
                    .is(item)
            ) {
                return i;
            }
        }

        for (int i = 9; i <= 35; i++) {
            if (
                mc.player.getInventory()
                    .getItem(i)
                    .is(item)
            ) {
                return i;
            }
        }

        return -1;
    }

    // ============================================================
    // INVENTORY STACK
    // ============================================================

    private ItemStack getInventoryStack(int slot) {
        if (
            mc.player == null ||
            slot < 0 ||
            slot > 35
        ) {
            return ItemStack.EMPTY;
        }

        return mc.player
            .getInventory()
            .getItem(slot);
    }

    // ============================================================
    // ITEM CHECKS
    // ============================================================

    private boolean isXp(ItemStack stack) {
        return stack != null &&
            !stack.isEmpty() &&
            stack.is(Items.EXPERIENCE_BOTTLE);
    }

    private boolean isEnderPearl(ItemStack stack) {
        return stack != null &&
            !stack.isEmpty() &&
            stack.is(Items.ENDER_PEARL);
    }

    private boolean isTotem(ItemStack stack) {
        return stack != null &&
            !stack.isEmpty() &&
            stack.is(Items.TOTEM_OF_UNDYING);
    }

    private boolean isShield(ItemStack stack) {
        return stack != null &&
            !stack.isEmpty() &&
            stack.is(Items.SHIELD);
    }

    private boolean isEnchantedGoldenApple(ItemStack stack) {
        return stack != null &&
            !stack.isEmpty() &&
            stack.is(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private boolean isChorusFruit(ItemStack stack) {
        return stack != null &&
            !stack.isEmpty() &&
            stack.is(Items.CHORUS_FRUIT);
    }

    // ============================================================
    // SHIELD MODE
    // ============================================================

    private boolean isShieldModeEnabled() {
        return switch (shieldMode.get()) {
            case Disabled -> false;
            case Setting -> shieldEnabled.get();
            case Keybind -> shieldKeybindEnabled;
        };
    }

    // ============================================================
    // ENUMS
    // ============================================================

    public enum ShieldMode {
        Disabled,
        Setting,
        Keybind
    }

    public enum RightClickMode {
        NONE,
        SWORD,
        PICKAXE,
        TOTEM,
        PICKAXE_AND_SWORD,
        ALL
    }

    public enum FaceplaceBlock {
        Obsidian(Blocks.OBSIDIAN),
        EnderChest(Blocks.ENDER_CHEST),
        HeavyCore(Blocks.HEAVY_CORE),
        NetheriteBlock(Blocks.NETHERITE_BLOCK),
        CryingObsidian(Blocks.CRYING_OBSIDIAN),
        AncientDebris(Blocks.ANCIENT_DEBRIS),
        Anvil(Blocks.ANVIL),
        EnchantmentTable(Blocks.ENCHANTING_TABLE),
        Beacon(Blocks.BEACON);

        private final Block block;

        FaceplaceBlock(Block block) {
            this.block = block;
        }

        @Override
        public String toString() {
            return switch (this) {
                case Obsidian -> "Obsidian";
                case EnderChest -> "Ender Chest";
                case HeavyCore -> "Heavy Core";
                case NetheriteBlock -> "Netherite Block";
                case CryingObsidian -> "Crying Obsidian";
                case AncientDebris -> "Ancient Debris";
                case Anvil -> "Anvil";
                case EnchantmentTable -> "Enchantment Table";
                case Beacon -> "Beacon";
            };
        }
    }
}