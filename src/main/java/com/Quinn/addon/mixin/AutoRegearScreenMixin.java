package com.Quinn.addon.mixin;

import com.Quinn.addon.modules.AutoRegear;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class AutoRegearScreenMixin<T extends AbstractContainerMenu> extends Screen {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow protected int imageWidth;

    protected AutoRegearScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void quinnaddon$addRestockButton(CallbackInfo ci) {
        AutoRegear module;
        try {
            module = Modules.get().get(AutoRegear.class);
        } catch (RuntimeException ignored) {
            return;
        }
        Screen screen = (Screen) (Object) this;
        if (module == null || !module.shouldShowButtonFor(screen)) return;

        int buttonWidth = 62;
        int buttonHeight = 20;
        int x = leftPos + imageWidth - buttonWidth - 4;
        int y = Math.max(2, topPos - buttonHeight - 4);
        if (x < 4) x = 4;
        if (x + buttonWidth > width - 4) x = Math.max(4, width - buttonWidth - 4);
        addRenderableWidget(Button.builder(Component.literal("Restock"), button -> module.triggerRestock())
            .bounds(x, y, buttonWidth, buttonHeight)
            .build());
    }
}
