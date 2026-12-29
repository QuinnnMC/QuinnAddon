
package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class AutoRegear extends Module {
    public enum Mode {
        Constant,
        Button
    }

    private static String[] savedLayout;
    private static ItemStack[] savedStacks;
    private static JsonArray persistedStackData;

    // The registries that savedStacks belong to. The server sends new ones on every join, and
    // enchantments from two different joins are never equal, so the stacks are decoded again then.
    private static RegistryAccess savedStacksRegistries;

    private static final Path SAVE_FILE = FabricLoader.getInstance()
        .getConfigDir()
        .resolve("QuinnAddon")
        .resolve("autoregear-inventory.json");

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Mode> mode = sgGeneral.add(
        new EnumSetting.Builder<Mode>()
            .name("mode")
            .description("Constant automatically restocks. Button requires clicking Restock.")
            .defaultValue(Mode.Button)
            .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(
        new IntSetting.Builder()
            .name("move-delay")
            .description("Ticks to wait between inventory actions.")
            .defaultValue(2)
            .min(0).max(10)
            .sliderMin(0).sliderMax(10)
            .build()
    );

    private final Setting<Integer> stacksPerCycle = sgGeneral.add(
        new IntSetting.Builder()
            .name("stacks-per-cycle")
            .description("Maximum number of inventory actions per tick.")
            .defaultValue(3)
            .min(1).max(5)
            .sliderMin(1).sliderMax(5)
            .build()
    );

    private final Setting<Boolean> ignoreNamedItems = sgGeneral.add(
        new BoolSetting.Builder()
            .name("ignore-named-items")
            .description("Do not move custom-named items unless their type is selected below.")
            .defaultValue(false)
            .build()
    );

    private final Setting<List<Item>> namedItemExceptions = sgGeneral.add(
        new ItemListSetting.Builder()
            .name("named-item-exceptions")
            .description("Selected item types match by item ID only, ignoring names and enchantments.")
            .defaultValue(new ArrayList<>())
            .visible(ignoreNamedItems::get)
            .build()
    );

    private final Setting<Boolean> inChests = sgGeneral.add(
        new BoolSetting.Builder()
            .name("regear-in-chests")
            .description("Allow restocking in normal and copper chests.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> inEnderChests = sgGeneral.add(
        new BoolSetting.Builder()
            .name("regear-in-ender-chests")
            .description("Allow restocking in ender chests.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> inShulkers = sgGeneral.add(
        new BoolSetting.Builder()
            .name("regear-in-shulker-boxes")
            .description("Allow restocking in shulker boxes.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> inInventory = sgGeneral.add(
        new BoolSetting.Builder()
            .name("regear-in-player-inventory")
            .description("Allow restocking in your own inventory.")
            .defaultValue(true)
            .build()
    );

    private boolean restockRequested;
    private boolean moveWarningShown;
    private boolean constantScreenHandled;

    private int waitTicks;
    private int cleanupCursor;
    private int desiredCursor;
    private int retryCursor;

    private final List<Integer> pendingTargets = new ArrayList<>();

    public AutoRegear() {
        super(
            QuinnAddon.CATEGORY,
            "auto-regear",
            "Restocks your saved inventory layout."
        );

        loadSavedLayoutFromFile();
    }

    // ------------------------------------------------------------
    // Saved layout
    // ------------------------------------------------------------

    private static void loadSavedLayoutFromFile() {
        if (!Files.isRegularFile(SAVE_FILE)) return;

        try (var reader = Files.newBufferedReader(SAVE_FILE)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();

            JsonArray layoutJson = root.getAsJsonArray("layout");
            if (layoutJson == null) return;

            savedLayout = new String[layoutJson.size()];

            for (int i = 0; i < layoutJson.size(); i++) {
                JsonElement element = layoutJson.get(i);

                savedLayout[i] = element == null || element.isJsonNull()
                    ? ""
                    : element.getAsString();
            }

            persistedStackData = root.getAsJsonArray("stacks");
            savedStacks = null;

        } catch (Exception e) {
            savedLayout = null;
            savedStacks = null;
            persistedStackData = null;

            System.err.println("[QuinnAddon] Failed to load AutoRegear layout: " + e);
        }
    }

    private void persistSavedLayout() {
        if (savedLayout == null) return;

        try {
            Files.createDirectories(SAVE_FILE.getParent());

            JsonObject root = new JsonObject();
            JsonArray layoutJson = new JsonArray();

            for (String id : savedLayout) {
                layoutJson.add(id == null ? "" : id);
            }

            root.add("layout", layoutJson);

            JsonArray stacksJson = new JsonArray();

            var ops = mc.level == null
                ? null
                : mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);

            if (savedStacks != null && ops != null) {
                savedStacksRegistries = mc.level.registryAccess();
                for (ItemStack stack : savedStacks) {
                    if (stack == null || stack.isEmpty()) {
                        stacksJson.add(JsonNull.INSTANCE);
                    } else {
                        JsonElement encoded = ItemStack.CODEC
                            .encodeStart(ops, stack)
                            .result()
                            .orElse(JsonNull.INSTANCE);

                        stacksJson.add(encoded);
                    }
                }
            } else if (persistedStackData != null) {
                stacksJson = persistedStackData.deepCopy();
            }

            root.add("stacks", stacksJson);
            persistedStackData = stacksJson;

            try (var writer = Files.newBufferedWriter(SAVE_FILE)) {
                new com.google.gson.GsonBuilder()
                    .setPrettyPrinting()
                    .create()
                    .toJson(root, writer);
            }

        } catch (Exception e) {
            System.err.println("[QuinnAddon] Failed to save AutoRegear layout: " + e);
        }
    }

    private void decodePersistedStacksIfPossible() {
        if (persistedStackData == null || mc.level == null) return;
        if (savedStacks != null && savedStacksRegistries == mc.level.registryAccess()) return;

        ItemStack[] decoded = new ItemStack[persistedStackData.size()];

        var ops = mc.level.registryAccess()
            .createSerializationContext(JsonOps.INSTANCE);

        for (int i = 0; i < decoded.length; i++) {
            JsonElement element = persistedStackData.get(i);

            if (element == null || element.isJsonNull()) {
                decoded[i] = ItemStack.EMPTY;
            } else {
                decoded[i] = ItemStack.CODEC
                    .parse(ops, element)
                    .result()
                    .orElse(ItemStack.EMPTY);
            }
        }

        savedStacks = decoded;
        savedStacksRegistries = mc.level.registryAccess();
    }

    public static void setSavedLayout(String[] layout) {
        savedLayout = layout == null ? null : layout.clone();
        savedStacks = null;
        persistedStackData = null;

        AutoRegear module = Modules.get().get(AutoRegear.class);
        if (module != null) module.persistSavedLayout();
    }

    public static void setSavedLayout(String[] layout, ItemStack[] stacks) {
        savedLayout = layout == null ? null : layout.clone();

        if (stacks == null) {
            savedStacks = null;
        } else {
            savedStacks = new ItemStack[stacks.length];

            for (int i = 0; i < stacks.length; i++) {
                savedStacks[i] = stacks[i] == null
                    ? ItemStack.EMPTY
                    : stacks[i].copy();
            }
        }

        persistedStackData = null;

        AutoRegear module = Modules.get().get(AutoRegear.class);
        if (module != null) module.persistSavedLayout();
    }

    // ------------------------------------------------------------
    // Module state
    // ------------------------------------------------------------

    public static boolean isRestockRunning() {
        try {
            AutoRegear module = Modules.get().get(AutoRegear.class);
            return module != null && module.restockRequested;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public void onActivate() {
        resetProgress();
    }

    @Override
    public void onDeactivate() {
        restockRequested = false;
        constantScreenHandled = false;
        resetProgress();
    }

    private void resetProgress() {
        waitTicks = 0;
        cleanupCursor = 0;
        desiredCursor = 0;
        retryCursor = 0;
        pendingTargets.clear();
    }

    public void triggerRestock() {
        if (mc.player == null) return;

        if (savedLayout == null) {
            warning("Save your layout first with .invsave.");
            return;
        }

        if (!shouldShowButtonFor(mc.gui.screen())) {
            warning("Restock is not enabled for this screen.");
            return;
        }

        startRestock();
    }

    private void startRestock() {
        if (restockRequested || savedLayout == null || mc.player == null) return;

        decodePersistedStacksIfPossible();

        resetProgress();
        moveWarningShown = false;
        restockRequested = true;

        if (!isActive()) enable();

        info("Restocking inventory...");
    }

    // ------------------------------------------------------------
    // Screen detection
    // ------------------------------------------------------------

    public boolean shouldShowButtonFor(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
            return false;
        }

        String title = containerScreen.getTitle()
            .getString()
            .toLowerCase(Locale.ROOT)
            .trim();

        String className = screen.getClass()
            .getSimpleName()
            .toLowerCase(Locale.ROOT);

        if (className.contains("inventoryscreen") || title.equals("inventory")) {
            return inInventory.get();
        }

        if (title.contains("shulker") || className.contains("shulkerboxscreen")) {
            return inShulkers.get();
        }

        if (title.contains("ender chest")
            || title.contains("enderchest")
            || className.contains("enderchest")) {
            return inEnderChests.get();
        }

        return inChests.get()
            && (title.contains("chest")
                || title.contains("copper")
                || className.contains("chestscreen"));
    }

    private boolean isPlayerInventoryScreen(Screen screen) {
        if (screen == null) return false;

        String title = screen.getTitle()
            .getString()
            .toLowerCase(Locale.ROOT)
            .trim();

        String className = screen.getClass()
            .getSimpleName()
            .toLowerCase(Locale.ROOT);

        return className.contains("inventoryscreen") || title.equals("inventory");
    }

    // ------------------------------------------------------------
    // Tick handling
    // ------------------------------------------------------------

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        Screen screen = mc.gui.screen();
        boolean supportedScreen = shouldShowButtonFor(screen);

        if (mode.get() == Mode.Constant && supportedScreen) {
            if (!constantScreenHandled && !restockRequested) {
                constantScreenHandled = true;
                startRestock();
            }
        }

        if (!supportedScreen) {
            constantScreenHandled = false;

            if (restockRequested) {
                finishRestock("Restock stopped: inventory screen closed.");
            }

            return;
        }

        if (!restockRequested) return;

        if (mc.player == null || mc.gameMode == null || savedLayout == null) {
            finishRestock("Restock stopped: player or saved layout unavailable.");
            return;
        }

        if (waitTicks++ < delay.get()) return;
        waitTicks = 0;

        AbstractContainerMenu menu = mc.player.containerMenu;
        boolean playerInventoryScreen = isPlayerInventoryScreen(screen);

        List<Integer> storageSlots = new ArrayList<>();
        List<Integer> playerSlots = new ArrayList<>();

        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);

            if (slot.container == mc.player.getInventory()) {
                int inventoryIndex = slot.getContainerSlot();

                if (inventoryIndex >= 0 && inventoryIndex <= 40) {
                    playerSlots.add(i);
                }
            } else if (!playerInventoryScreen) {
                storageSlots.add(i);
            }
        }

        int moved = 0;
        int budget = stacksPerCycle.get();

        // Phase 1:
        // Only clear incorrect items from slots that are actually saved targets.
        // Never dump unrelated inventory slots into the storage chest.
        int savedTargetCount = Math.min(41, savedLayout.length);

        while (cleanupCursor < savedTargetCount && moved < budget) {
            int desired = cleanupCursor;
            String wanted = savedLayout[desired];

            // Empty saved slots are left alone. They are not cleanup targets.
            if (wanted == null || wanted.isEmpty()) {
                cleanupCursor++;
                continue;
            }

            int targetSlot = menuSlotForSavedIndex(menu, desired);

            if (targetSlot < 0) {
                cleanupCursor++;
                continue;
            }

            ItemStack current = menu.getSlot(targetSlot).getItem();
            ItemStack wantedStack = getSavedStack(desired);

            if (current.isEmpty()
                || matchesWanted(current, wanted, wantedStack)
                || isBlockedByName(current)) {
                cleanupCursor++;
                continue;
            }

            int destination = playerInventoryScreen
                ? -1
                : findEmptyStorageSlot(menu, storageSlots);

            if (destination < 0) {
                cleanupCursor++;
                continue;
            }

            try {
                InvUtils.move().fromId(targetSlot).toId(destination);
                cleanupCursor++;
                moved++;
            } catch (RuntimeException e) {
                warnMoveFailure(e);
                finishRestock("Restock stopped because an inventory action failed.");
                return;
            }
        }

        if (cleanupCursor < savedTargetCount) return;

        // Phase 2: inspect saved targets and fill partial stacks.
        while (desiredCursor < savedTargetCount && moved < budget) {
            int desired = desiredCursor;
            String wanted = savedLayout[desired];

            if (wanted == null || wanted.isEmpty()) {
                desiredCursor++;
                continue;
            }

            int targetSlot = menuSlotForSavedIndex(menu, desired);
            if (targetSlot < 0) {
                desiredCursor++;
                continue;
            }

            ItemStack wantedStack = getSavedStack(desired);
            ItemStack current = menu.getSlot(targetSlot).getItem();

            if (isTargetComplete(current, wanted, wantedStack)) {
                desiredCursor++;
                continue;
            }

            int sourceSlot = findSource(
                menu,
                wanted,
                wantedStack,
                storageSlots,
                playerSlots,
                targetSlot
            );

            if (sourceSlot < 0) {
                pendingTargets.add(desired);
                desiredCursor++;
                continue;
            }

            try {
                if (matchesWanted(current, wanted, wantedStack)) {
                    if (topUpTarget(
                        menu,
                        sourceSlot,
                        targetSlot,
                        wanted,
                        wantedStack
                    )) {
                        moved++;
                    }
                } else {
                    InvUtils.move().fromId(sourceSlot).toId(targetSlot);
                    moved++;
                }

                desiredCursor++;
            } catch (RuntimeException e) {
                warnMoveFailure(e);
                finishRestock("Restock stopped because an inventory action failed.");
                return;
            }
        }

        if (desiredCursor < savedTargetCount) return;

        // Phase 3: retry targets that were unavailable during the first scan.
        if (!pendingTargets.isEmpty() && retryCursor < pendingTargets.size()) {
            int desired = pendingTargets.get(retryCursor++);
            String wanted = savedLayout[desired];

            int targetSlot = menuSlotForSavedIndex(menu, desired);

            if (targetSlot >= 0 && wanted != null && !wanted.isEmpty()) {
                ItemStack wantedStack = getSavedStack(desired);
                ItemStack current = menu.getSlot(targetSlot).getItem();

                if (!isTargetComplete(current, wanted, wantedStack)) {
                    int sourceSlot = findSource(
                        menu,
                        wanted,
                        wantedStack,
                        storageSlots,
                        playerSlots,
                        targetSlot
                    );

                    if (sourceSlot >= 0 && moved < budget) {
                        try {
                            if (matchesWanted(current, wanted, wantedStack)) {
                                topUpTarget(
                                    menu,
                                    sourceSlot,
                                    targetSlot,
                                    wanted,
                                    wantedStack
                                );
                            } else {
                                InvUtils.move().fromId(sourceSlot).toId(targetSlot);
                            }

                            moved++;
                        } catch (RuntimeException e) {
                            warnMoveFailure(e);
                            finishRestock("Restock stopped because an inventory action failed.");
                            return;
                        }
                    }
                }
            }

            return;
        }

        finishRestock("Restock finished.");
    }

    // ------------------------------------------------------------
    // Stack completion helpers
    // ------------------------------------------------------------

    private int getDesiredCount(ItemStack wantedStack, ItemStack current) {
        if (wantedStack == null || wantedStack.isEmpty()) {
            return current.getMaxStackSize();
        }

        return wantedStack.getCount();
    }

    private boolean isTargetComplete(
        ItemStack current,
        String wanted,
        ItemStack wantedStack
    ) {
        if (!matchesWanted(current, wanted, wantedStack)) return false;

        return current.getCount() >= getDesiredCount(wantedStack, current);
    }

    private boolean topUpTarget(
        AbstractContainerMenu menu,
        int sourceSlot,
        int targetSlot,
        String wanted,
        ItemStack wantedStack
    ) {
        ItemStack source = menu.getSlot(sourceSlot).getItem();
        ItemStack target = menu.getSlot(targetSlot).getItem();

        if (!matchesWanted(source, wanted, wantedStack)
            || !matchesWanted(target, wanted, wantedStack)) {
            return false;
        }

        if (!menu.getCarried().isEmpty()) return false;

        int desiredCount = getDesiredCount(wantedStack, target);

        int amount = Math.min(
            source.getCount(),
            Math.min(
                target.getMaxStackSize() - target.getCount(),
                desiredCount - target.getCount()
            )
        );

        if (amount <= 0) return false;

        mc.gameMode.handleContainerInput(
            menu.containerId,
            sourceSlot,
            0,
            ContainerInput.PICKUP,
            mc.player
        );

        for (int i = 0; i < amount; i++) {
            mc.gameMode.handleContainerInput(
                menu.containerId,
                targetSlot,
                1,
                ContainerInput.PICKUP,
                mc.player
            );
        }

        if (!menu.getCarried().isEmpty()) {
            mc.gameMode.handleContainerInput(
                menu.containerId,
                sourceSlot,
                0,
                ContainerInput.PICKUP,
                mc.player
            );
        }

        return true;
    }

    // ------------------------------------------------------------
    // Inventory helpers
    // ------------------------------------------------------------

    private ItemStack getSavedStack(int index) {
        if (savedStacks == null || index < 0 || index >= savedStacks.length) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = savedStacks[index];
        return stack == null ? ItemStack.EMPTY : stack;
    }

    private int menuSlotForSavedIndex(AbstractContainerMenu menu, int savedIndex) {
        int inventoryIndex = switch (savedIndex) {
            case 36 -> 40;
            case 37 -> 39;
            case 38 -> 38;
            case 39 -> 37;
            case 40 -> 36;
            default -> savedIndex;
        };

        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);

            if (slot.container == mc.player.getInventory()
                && slot.getContainerSlot() == inventoryIndex) {
                return i;
            }
        }

        return -1;
    }

    private int findEmptyStorageSlot(AbstractContainerMenu menu, List<Integer> storageSlots) {
        for (int slotIndex : storageSlots) {
            if (menu.getSlot(slotIndex).getItem().isEmpty()) {
                return slotIndex;
            }
        }

        return -1;
    }

    private int findSource(
        AbstractContainerMenu menu,
        String wanted,
        ItemStack wantedStack,
        List<Integer> storageSlots,
        List<Integer> playerSlots,
        int targetSlot
    ) {
        for (int slotIndex : storageSlots) {
            if (slotIndex == targetSlot) continue;

            ItemStack stack = menu.getSlot(slotIndex).getItem();

            if (matchesWanted(stack, wanted, wantedStack)
                && !isBlockedByName(stack)) {
                return slotIndex;
            }
        }

        for (int slotIndex : playerSlots) {
            if (slotIndex == targetSlot) continue;
            if (isAlreadyRight(menu, slotIndex)) continue;

            ItemStack stack = menu.getSlot(slotIndex).getItem();

            if (matchesWanted(stack, wanted, wantedStack)
                && !isBlockedByName(stack)) {
                return slotIndex;
            }
        }

        return -1;
    }

    // Don't empty a slot that already holds what was saved for it.
    private boolean isAlreadyRight(AbstractContainerMenu menu, int slotIndex) {
        for (int saved = 0; saved < Math.min(41, savedLayout.length); saved++) {
            if (menuSlotForSavedIndex(menu, saved) != slotIndex) continue;

            String wanted = savedLayout[saved];
            return wanted != null && !wanted.isEmpty()
                && matchesWanted(menu.getSlot(slotIndex).getItem(), wanted, getSavedStack(saved));
        }

        return false;
    }

    private boolean matches(ItemStack stack, String id) {
        return !stack.isEmpty()
            && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(id);
    }

    private boolean isNameException(ItemStack stack) {
        return ignoreNamedItems.get()
            && !stack.isEmpty()
            && namedItemExceptions.get().contains(stack.getItem());
    }

    private boolean matchesWanted(
        ItemStack candidate,
        String wantedId,
        ItemStack wantedStack
    ) {
        if (!matches(candidate, wantedId)) return false;

        // Exceptions match by item ID only.
        // Ignore custom names, enchantments, damage, and all other components.
        if (isNameException(candidate)) return true;

        if (wantedStack == null || wantedStack.isEmpty()) {
            return true;
        }

        ItemStack candidateComparable = candidate.copy();
        ItemStack wantedComparable = wantedStack.copy();

        candidateComparable.remove(DataComponents.DAMAGE);
        wantedComparable.remove(DataComponents.DAMAGE);

        return ItemStack.isSameItemSameComponents(
            candidateComparable,
            wantedComparable
        );
    }

    private boolean isBlockedByName(ItemStack stack) {
        if (!ignoreNamedItems.get() || !hasCustomName(stack)) {
            return false;
        }

        // Selected exception types are never blocked by their custom name.
        return !isNameException(stack);
    }

    private boolean hasCustomName(ItemStack stack) {
        try {
            Object value = stack.getClass()
                .getMethod("getCustomName")
                .invoke(stack);

            return value != null;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private void warnMoveFailure(RuntimeException e) {
        if (!moveWarningShown) {
            warning("Inventory action failed: " + e.getClass().getSimpleName());
            moveWarningShown = true;
        }
    }

    private void finishRestock(String message) {
        restockRequested = false;
        resetProgress();
        info(message);
    }
}
