package com.example.addon.mixin;

import com.example.addon.modules.AutoWither;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class PlacementAckMixin {
    // PacketEvent.Receive runs before vanilla has reconciled predicted blocks.
    @Inject(method = "handleBlockChangedAck", at = @At("TAIL"))
    private void borasisi$acknowledge(int sequence, CallbackInfo ci) {
        AutoWither module = Modules.get().get(AutoWither.class);
        if (module != null && module.isActive()) module.acknowledge((ClientLevel) (Object) this, sequence);
    }
}
