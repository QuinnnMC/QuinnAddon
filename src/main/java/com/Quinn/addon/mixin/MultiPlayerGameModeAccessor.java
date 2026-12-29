package com.Quinn.addon.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Speedmine sends its own dig packets, but they still have to carry the client's prediction
 * sequence number or the server's acknowledgement will roll the predicted break back.
 * Vanilla does that in {@code startPrediction}, which is private.
 */
@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
    @Invoker("startPrediction")
    void quinn$startPrediction(ClientLevel level, PredictiveAction action);
}
