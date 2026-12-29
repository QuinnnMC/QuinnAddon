package com.Quinn.addon.mixin;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets Speedmine's Air Miner claim that an outgoing move packet was sent while standing on the
 * ground, so the server does not apply vanilla's 5x airborne mining penalty.
 * The field is final, hence {@link Mutable}.
 */
@Mixin(ServerboundMovePlayerPacket.class)
public interface ServerboundMovePlayerPacketAccessor {
    @Mutable
    @Accessor("onGround")
    void quinn$setOnGround(boolean onGround);
}
