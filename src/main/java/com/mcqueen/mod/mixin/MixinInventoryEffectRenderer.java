package com.mcqueen.mod.mixin;

import com.mcqueen.mod.ItemCustomizer;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryEffectRenderer.class)
public class MixinInventoryEffectRenderer {

    @Inject(method = {"func_175378_g", "updateActivePotionEffects"}, at = @At("RETURN"), remap = false)
    private void mcqueen_hidePotionEffects(CallbackInfo ci) {
        ItemCustomizer.handleHidePotionEffects((InventoryEffectRenderer) (Object) this);
    }
}
