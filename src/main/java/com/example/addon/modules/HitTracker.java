package com.example.addon.modules;

import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.damagesource.DamageTypes;

import java.util.LinkedHashMap;

final class HitTracker {
    private final LinkedHashMap<Integer, Long> attacks = new LinkedHashMap<>();
    private long end;
    private int duration;

    void attack(int target, long now) {
        attacks.putLast(target, now);
        if (attacks.size() > 32) attacks.pollFirstEntry();
    }

    boolean confirm(ClientboundDamageEventPacket packet, int local, boolean ownedProjectile, long now, int millis) {
        if (packet.entityId() == local || packet.sourceCauseId() != local) return false;

        var type = packet.sourceType();
        if (type.is(DamageTypes.PLAYER_ATTACK) || type.is(DamageTypes.MACE_SMASH) || type.is(DamageTypes.SPEAR)) {
            if (packet.sourceDirectId() != local) return false;
            Long sent = attacks.remove(packet.entityId());
            if (sent == null || now - sent > 1000) return false;
        } else if (type.is(DamageTypes.ARROW) || type.is(DamageTypes.TRIDENT)) {
            if (!ownedProjectile || packet.sourceDirectId() == local || packet.sourceDirectId() < 0) return false;
        } else return false;

        duration = millis;
        end = now + millis;
        return true;
    }

    double opacity(long now, boolean fade) {
        if (duration == 0 || now >= end) return 0;
        return fade ? Math.min(1, (end - now) * 1.5 / duration) : 1;
    }

    void reset() {
        attacks.clear();
        duration = 0;
    }
}
