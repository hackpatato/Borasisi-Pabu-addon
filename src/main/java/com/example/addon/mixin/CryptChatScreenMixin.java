package com.example.addon.mixin;

import com.example.addon.modules.CryptMessage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class CryptChatScreenMixin {
    @Shadow protected EditBox input;

    // Before normalization, local history and the Meteor sendChat event.
    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void borasisi$submit(String text, boolean history, CallbackInfo ci) {
        CryptMessage module = CryptMessage.active();
        if (module == null) return;
        String body = module.body(text);
        if (body == null) return;
        ci.cancel();
        module.submit(body);
    }

    @Inject(method = "shouldDiscardDraft", at = @At("HEAD"), cancellable = true)
    private void borasisi$discard(CallbackInfoReturnable<Boolean> cir) {
        CryptMessage module = CryptMessage.active();
        if (module != null && input != null && module.body(input.getValue()) != null) cir.setReturnValue(true);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void borasisi$length(GuiGraphicsExtractor graphics, int x, int y, float delta, CallbackInfo ci) {
        CryptMessage module = CryptMessage.active();
        if (module != null && input != null) module.showLength(graphics, input.getValue());
    }
}
