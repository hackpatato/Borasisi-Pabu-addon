package com.example.addon.mixin;

import com.example.addon.modules.Hitmarkers;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class HitmarkersMixin {
    // Observe resolved damage on the game thread, in order with entity spawn and removal.
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void borasisi$damage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        Hitmarkers module = Modules.get().get(Hitmarkers.class);
        if (module != null && module.isActive()) module.damage(packet);
    }
}
