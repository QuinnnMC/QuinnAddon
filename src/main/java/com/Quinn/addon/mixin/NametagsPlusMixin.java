package com.Quinn.addon.mixin;

import com.Quinn.addon.modules.NametagsPlus;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class NametagsPlusMixin {
    @Inject(method = "shouldShowName", at = @At("RETURN"), cancellable = true)
    private void quinnaddon$filterNametag(Entity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        NametagsPlus module = Modules.get().get(NametagsPlus.class);
        if (module == null || !module.isActive()) return;

        if (!module.shouldRenderName(entity)) {
            cir.setReturnValue(false);
            return;
        }
        // Player names are drawn by NametagsPlus' own four-row renderer.
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            cir.setReturnValue(false);
            return;
        }

        // Unlike players, pearls and dropped items normally need a custom name
        // before Minecraft will display a nametag at all.
        if (entity instanceof ThrownEnderpearl || entity instanceof ItemEntity) {
            cir.setReturnValue(true);
        }
    }

    @Inject(
        method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = Shift.AFTER)
    )
    private void quinnaddon$scaleNametag(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, int packedLight, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        NametagsPlus module = Modules.get().get(NametagsPlus.class);
        if (module == null || !module.isActive()) return;

        String rendererName = ((Object) this).getClass().getSimpleName();
        double scale = 1.0;
        if (rendererName.contains("PlayerRenderer")) scale = module.playerScale.get();
        else if (rendererName.contains("ThrownEnderpearlRenderer")) scale = module.pearlScale.get();
        else if (rendererName.contains("ItemEntityRenderer")) scale = module.itemScale.get();

        poseStack.scale((float) scale, (float) scale, (float) scale);
    }

    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void quinnaddon$customizeNametag(Entity entity, CallbackInfoReturnable<Component> cir) {
        NametagsPlus module = Modules.get().get(NametagsPlus.class);
        if (module == null || !module.isActive() || !module.shouldRenderName(entity)) return;
        Component component = module.customizeName(entity, cir.getReturnValue());
        if (component != null) cir.setReturnValue(component);
    }
}
