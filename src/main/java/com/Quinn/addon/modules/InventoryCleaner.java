package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;

/**
 * Throws away what you don't want to carry.
 *
 * <p>It waits while a container is open, because slot numbers would address the container then.
 * Armor and the offhand are never touched.
 */
public class InventoryCleaner extends Module {
    public enum Mode { ThrowListed, KeepListed }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgLimit = settings.createGroup("Limit");
    private final SettingGroup sgSafety = settings.createGroup("Safety");

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Throw the listed items, or keep only the listed items and throw everything else.")
        .defaultValue(Mode.ThrowListed)
        .build()
    );

    private final Setting<List<Item>> items = sgGeneral.add(new ItemListSetting.Builder()
        .name("items")
        .description("Items to throw away.")
        .defaultValue(
            Items.DIRT,
            Items.COBBLESTONE,
            Items.COBBLED_DEEPSLATE,
            Items.ANDESITE,
            Items.DIORITE,
            Items.GRANITE,
            Items.TUFF,
            Items.GRAVEL,
            Items.NETHERRACK,
            Items.ROTTEN_FLESH
        )
        .visible(() -> mode.get() == Mode.ThrowListed)
        .build()
    );

    private final Setting<List<Item>> keepItems = sgGeneral.add(new ItemListSetting.Builder()
        .name("keep-items")
        .description("Items to keep. Nothing is thrown while this is empty.")
        .visible(() -> mode.get() == Mode.KeepListed)
        .build()
    );

    private final Setting<Integer> freeSlots = sgGeneral.add(new IntSetting.Builder()
        .name("free-slots")
        .description("Only throw items while fewer slots than this are free. 0 always throws them.")
        .defaultValue(0)
        .range(0, 36)
        .sliderRange(0, 36)
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Delay in ticks between throwing items.")
        .defaultValue(2)
        .min(0)
        .sliderMax(20)
        .build()
    );

    private final Setting<Boolean> throwBehind = sgGeneral.add(new BoolSetting.Builder()
        .name("throw-behind")
        .description("Turn around on the server side to throw, so you don't pick the items up again while walking.")
        .defaultValue(false)
        .build()
    );

    private final Setting<List<Item>> limitItems = sgLimit.add(new ItemListSetting.Builder()
        .name("limit-items")
        .description("Items you want some of, but not too many.")
        .build()
    );

    private final Setting<Integer> maxStacks = sgLimit.add(new IntSetting.Builder()
        .name("max-stacks")
        .description("How many stacks of each of them to keep. The smallest stacks are thrown first.")
        .defaultValue(2)
        .min(1)
        .sliderMax(10)
        .visible(() -> !limitItems.get().isEmpty())
        .build()
    );

    private final Setting<Boolean> protectValuables = sgSafety.add(new BoolSetting.Builder()
        .name("protect-valuables")
        .description("Never throw enchanted or renamed items, or shulker boxes and bundles with something inside.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> skipSelected = sgSafety.add(new BoolSetting.Builder()
        .name("skip-selected-slot")
        .description("Never throw the item you are currently holding.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> skipHotbar = sgSafety.add(new BoolSetting.Builder()
        .name("skip-hotbar")
        .description("Only clean the main inventory and leave the whole hotbar alone.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> inInventory = sgSafety.add(new BoolSetting.Builder()
        .name("while-inventory-open")
        .description("Keep throwing items while you have your inventory open.")
        .defaultValue(false)
        .build()
    );

    private int timer;

    public InventoryCleaner() {
        super(QuinnAddon.CATEGORY, "inventory-cleaner", "Throws away junk and extra stacks.");
    }

    @Override
    public void onActivate() {
        timer = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || !mc.player.isAlive() || mc.player.isCreative() || mc.player.isSpectator()) return;

        // With a container open, slot numbers address that container, not the player's inventory.
        if (mc.player.containerMenu != mc.player.inventoryMenu) return;
        if (!mc.player.containerMenu.getCarried().isEmpty()) return;
        if (!inInventory.get() && mc.gui.screen() instanceof AbstractContainerScreen<?>) return;

        if (timer > 0) {
            timer--;
            return;
        }

        if (freeSlots.get() > 0 && countFree() >= freeSlots.get()) return;

        int slot = findSlot();
        if (slot < 0) return;

        timer = delay.get();
        if (!throwBehind.get()) {
            InvUtils.drop().slot(slot);
            return;
        }

        Item item = mc.player.getInventory().getItem(slot).getItem();
        Rotations.rotate(mc.player.getYRot() + 180, mc.player.getXRot(), () -> {
            // The inventory may have changed before the rotation was sent.
            if (mc.player.containerMenu == mc.player.inventoryMenu
                && mc.player.getInventory().getItem(slot).is(item) && canThrow(slot)) InvUtils.drop().slot(slot);
        });
    }

    private int countFree() {
        int free = 0;
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) free++;
        }
        return free;
    }

    /** The next slot to empty, main inventory first, or -1. */
    private int findSlot() {
        for (int i = 0; i < 36; i++) {
            int slot = (i + 9) % 36;
            if (canThrow(slot) && isJunk(mc.player.getInventory().getItem(slot).getItem())) return slot;
        }

        for (Item item : limitItems.get()) {
            int stacks = 0;
            int smallest = -1;
            for (int i = 0; i < 36; i++) {
                int slot = (i + 9) % 36;
                ItemStack stack = mc.player.getInventory().getItem(slot);
                if (!stack.is(item)) continue;
                stacks++;
                if (canThrow(slot) && (smallest < 0 || stack.getCount() < mc.player.getInventory().getItem(smallest).getCount())) smallest = slot;
            }
            if (stacks > maxStacks.get() && smallest >= 0) return smallest;
        }
        return -1;
    }

    private boolean isJunk(Item item) {
        if (limitItems.get().contains(item)) return false;
        if (mode.get() == Mode.ThrowListed) return items.get().contains(item);
        return !keepItems.get().isEmpty() && !keepItems.get().contains(item);
    }

    private boolean canThrow(int slot) {
        if (slot < 9 && skipHotbar.get()) return false;
        if (skipSelected.get() && slot == mc.player.getInventory().getSelectedSlot()) return false;

        ItemStack stack = mc.player.getInventory().getItem(slot);
        return !stack.isEmpty() && !(protectValuables.get() && isValuable(stack));
    }

    private static boolean isValuable(ItemStack stack) {
        if (stack.isEnchanted() || stack.has(DataComponents.CUSTOM_NAME)) return true;
        if (!stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty()) return true;

        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents != null && contents.nonEmptyItemCopyStream().findAny().isPresent()) return true;

        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && !bundle.isEmpty();
    }
}
