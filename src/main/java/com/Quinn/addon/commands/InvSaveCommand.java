package com.Quinn.addon.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import com.Quinn.addon.modules.AutoRegear;

import static com.mojang.brigadier.builder.LiteralArgumentBuilder.literal;
import static meteordevelopment.meteorclient.MeteorClient.mc;

public class InvSaveCommand extends Command {
    public InvSaveCommand() { super("invsave", "Save your hotbar, inventory, offhand, and armor layout for AutoRegear."); }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(literal("save").executes(context -> save()));
        builder.executes(context -> save());
    }

    private int save() {
        if (mc.player == null) { error("You must be in a world to save your inventory."); return SINGLE_SUCCESS; }
        String[] saved = new String[41];
        ItemStack[] savedStacks = new ItemStack[41];
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            saved[i] = itemId(stack);
            savedStacks[i] = stack.copy();
        }
        ItemStack[] extra = { mc.player.getOffhandItem(), mc.player.getItemBySlot(EquipmentSlot.HEAD), mc.player.getItemBySlot(EquipmentSlot.CHEST), mc.player.getItemBySlot(EquipmentSlot.LEGS), mc.player.getItemBySlot(EquipmentSlot.FEET) };
        for (int i = 0; i < extra.length; i++) {
            saved[36 + i] = itemId(extra[i]);
            savedStacks[36 + i] = extra[i].copy();
        }
        AutoRegear.setSavedLayout(saved, savedStacks);
        info("Saved your inventory layout, including item components and enchantments.");
        return SINGLE_SUCCESS;
    }

    private String itemId(ItemStack stack) {
        return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
