package com.Quinn.addon.mixin;

import com.Quinn.addon.modules.Speedmine;

import meteordevelopment.meteorclient.systems.modules.Modules;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells Speedmine what the server says about a block. Meteor's BlockUpdateEvent can't do that: it
 * fires for our own predicted breaks, and stays silent when the server confirms one of them.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void quinn$onServerBlockUpdate(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        Modules modules = Modules.get();
        if (modules == null) return;
        Speedmine speedmine = modules.get(Speedmine.class);
        if (speedmine != null && speedmine.isActive()) speedmine.onServerBlockUpdate(pos, state);
    }
}
