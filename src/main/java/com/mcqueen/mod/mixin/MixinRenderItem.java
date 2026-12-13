package com.mcqueen.mod.mixin;

import com.mcqueen.mod.ItemCustomizer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderItem.class)
public class MixinRenderItem {

    @ModifyVariable(method = {"func_175042_a", "renderItemIntoGUI"}, at = @At("HEAD"), argsOnly = true, remap = false)
    private ItemStack mcqueen_replaceGuiStack(ItemStack stack) {
        return ItemCustomizer.replaceVisualStack(stack);
    }

    @Inject(
        method = {
            "func_180454_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V",
            "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V"
        },
        at = @At("HEAD"),
        remap = false
    )
    private void mcqueen_preRenderItem(ItemStack stack, IBakedModel model, CallbackInfo ci) {
        ItemCustomizer.beginItemRender(stack);
    }

    @Inject(
        method = {
            "func_180454_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V",
            "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V"
        },
        at = @At("RETURN"),
        remap = false
    )
    private void mcqueen_postRenderItem(ItemStack stack, IBakedModel model, CallbackInfo ci) {
        ItemCustomizer.endItemRender();
    }

    @Inject(method = {"func_180451_a", "renderEffect"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void mcqueen_renderEffect(IBakedModel model, CallbackInfo ci) {
        if (ItemCustomizer.renderCustomGlint((RenderItem) (Object) this, model)) {
            ci.cancel();
        }
    }
}
