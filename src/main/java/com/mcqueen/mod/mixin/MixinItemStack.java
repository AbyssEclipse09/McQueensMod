package com.mcqueen.mod.mixin;

import com.mcqueen.mod.ItemCustomizer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class MixinItemStack {

    @Inject(method = {"func_77962_s", "hasEffect"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void mcqueen_hasEffect(CallbackInfoReturnable<Boolean> cir) {
        ItemCustomizer.handleHasEffect((ItemStack) (Object) this, cir);
    }

    @Inject(method = {"func_82833_r", "getDisplayName"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void mcqueen_getDisplayName(CallbackInfoReturnable<String> cir) {
        ItemCustomizer.handleGetDisplayName((ItemStack) (Object) this, cir);
    }
}
