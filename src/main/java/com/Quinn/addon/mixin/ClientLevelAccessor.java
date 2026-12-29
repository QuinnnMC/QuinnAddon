package com.Quinn.addon.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Reaches the client's prediction bookkeeping, which is package-private.
 *
 * <p>A packet-triggered rebreak fires while the position still reads as air locally, because that
 * air is our own prediction of the previous break. Recording the replacement block first makes a
 * rejected rebreak roll back to the real block instead of leaving a hole that isn't there.
 */
@Mixin(ClientLevel.class)
public interface ClientLevelAccessor {
    @Invoker("getBlockStatePredictionHandler")
    BlockStatePredictionHandler quinn$getBlockStatePredictionHandler();
}
