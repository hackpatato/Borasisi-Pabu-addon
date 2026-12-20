package com.example.addon.mixin;

import com.example.addon.modules.CryptMessage;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChatListener.class)
public abstract class CryptChatListenerMixin {
    // First call is the unfiltered display path after vanilla visibility checks.
    // Only the optional placeholder enters chat. The signed message stays intact.
    @ModifyArg(method = "showMessageToPlayer", index = 0, at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/components/ChatComponent;addPlayerMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private Component borasisi$display(Component original, @Local(argsOnly = true) ChatType.Bound type,
                                       @Local(argsOnly = true) PlayerChatMessage message,
                                       @Local(argsOnly = true) GameProfile sender) {
        if (!message.filterMask().isEmpty()) return original;
        CryptMessage module = CryptMessage.active();
        return module == null ? original : module.receive(sender.name(), message.signedContent(), type, original);
    }
}
