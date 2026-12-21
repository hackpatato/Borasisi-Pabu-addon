package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.damagesource.DamageTypes;

import java.util.Optional;

public class HitTrackerChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var types = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.DAMAGE_TYPE);
        var melee = types.getOrThrow(DamageTypes.PLAYER_ATTACK);
        var hit = new ClientboundDamageEventPacket(2, melee, 1, 1, Optional.empty());
        var other = new ClientboundDamageEventPacket(2, melee, 3, 3, Optional.empty());
        var second = new ClientboundDamageEventPacket(4, melee, 1, 1, Optional.empty());
        var tracker = new HitTracker();
        check(!tracker.confirm(hit, 1, false, 0, 150), "missing attack");
        tracker.attack(2, 10);
        check(tracker.opacity(20, true) == 0, "attack alone");
        check(!tracker.confirm(other, 1, false, 20, 150), "other attacker");
        check(!tracker.confirm(second, 1, false, 20, 150), "different target");
        tracker.attack(4, 25);
        check(tracker.confirm(hit, 1, false, 30, 150), "confirmed melee");
        check(!tracker.confirm(hit, 1, false, 31, 150), "duplicate");
        check(tracker.confirm(second, 1, false, 40, 150), "overlapping targets");
        check(tracker.opacity(140, true) == 0.5 && tracker.opacity(140, false) == 1, "fade");
        check(tracker.opacity(190, false) == 0, "expired");
        tracker.attack(2, 200);
        check(!tracker.confirm(hit, 1, false, 1201, 150), "late damage");
        for (var type : java.util.List.of(DamageTypes.ARROW, DamageTypes.TRIDENT)) {
            var shot = new ClientboundDamageEventPacket(2, types.getOrThrow(type), 1, 5, Optional.empty());
            check(!tracker.confirm(shot, 1, false, 1300, 150), "unknown projectile");
            check(tracker.confirm(shot, 1, true, 1300, 150), "owned projectile");
        }
        tracker.attack(2, 1350);
        tracker.reset();
        check(tracker.opacity(1351, true) == 0 && !tracker.confirm(hit, 1, false, 1351, 150), "reset");
    }

    private static void check(boolean passed, String reason) {
        if (!passed) throw new AssertionError(reason);
    }
}
