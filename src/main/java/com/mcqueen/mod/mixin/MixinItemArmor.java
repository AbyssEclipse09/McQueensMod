package com.mcqueen.mod.mixin;

import com.mcqueen.mod.ItemCustomizer;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemArmor.class)
public class MixinItemArmor {

    @Inject(method = {"func_82814_b", "getColor"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void mcqueen_getColor(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        ItemCustomizer.handleArmorColor((ItemArmor) (Object) this, stack, cir);
    }
}
