package com.example.addon.mixin;

import com.example.addon.modules.AutoReply;
import com.mojang.authlib.GameProfile;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.time.Instant;

@Mixin(ChatListener.class)
public abstract class AutoReplyMixin {
    // Only the successful player-message path retains both the signed body and the bound channel.
    @Inject(method = "showMessageToPlayer", at = @At("TAIL"))
    private void borasisi$autoReply(ChatType.Bound type, PlayerChatMessage message, Component formatted,
                                    GameProfile sender, boolean secureOnly, Instant time,
                                    CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ()) return;
        AutoReply module = Modules.get().get(AutoReply.class);
        if (module != null && module.isActive()) module.receive(type, message, sender);
    }
}
