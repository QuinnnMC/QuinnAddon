package com.Quinn.addon.modules;

import com.Quinn.addon.QuinnAddon;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Throws away junk as it piles up.
 *
 * <p>It waits while a container is open, because slot numbers would address the container then.
 * The offhand is still not covered: it is outside the 0-35 range this walks.
 */
public class InventoryCleaner extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<List<Item>> items = sgGeneral.add(new ItemListSetting.Builder()
        .name("items")
        .description("Items to throw away.")
        .defaultValue(
            Items.DIRT,
            Items.COBBLESTONE,
            Items.ANDESITE,
            Items.DIORITE,
            Items.GRANITE
        )
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Delay in ticks between throwing items.")
        .defaultValue(2)
        .min(0)
        .build()
    );

    private final Setting<Boolean> skipSelected = sgGeneral.add(new BoolSetting.Builder()
        .name("skip-selected-slot")
        .description("Never throw the item you are currently holding.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> skipHotbar = sgGeneral.add(new BoolSetting.Builder()
        .name("skip-hotbar")
        .description("Only clean the main inventory and leave the whole hotbar alone.")
        .defaultValue(false)
        .build()
    );

    private int timer;

    public InventoryCleaner() {
        super(QuinnAddon.CATEGORY, "inventory-cleaner", "Automatically throws away specified items.");
    }

    @Override
    public void onActivate() {
        timer = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null) return;

        // With a container open, slot numbers address that container, not the player's inventory.
        if (mc.player.containerMenu != mc.player.inventoryMenu) return;

        if (timer > 0) {
            timer--;
            return;
        }

        for (int i = 9; i < 36; i++) {
            if (checkAndDrop(i)) return;
        }

        if (skipHotbar.get()) return;

        for (int i = 0; i < 9; i++) {
            if (checkAndDrop(i)) return;
        }
    }

    private boolean checkAndDrop(int slot) {
        if (mc.player == null) return false;

        if (skipSelected.get() && slot == mc.player.getInventory().getSelectedSlot()) return false;

        Item item = mc.player.getInventory().getItem(slot).getItem();

        if (item != Items.AIR && items.get().contains(item)) {
            InvUtils.drop().slot(slot);
            timer = delay.get();
            return true;
        }

        return false;
    }
}
