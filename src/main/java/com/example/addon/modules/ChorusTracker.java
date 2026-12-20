package com.example.addon.modules;

import net.minecraft.world.phys.Vec3;

final class ChorusTracker {
    private Vec3 origin;
    private Vec3 candidate;
    private Vec3 landing;
    private int remaining;

    void consumed(Vec3 position, int timeout) {
        reset();
        origin = position;
        remaining = timeout;
    }

    void acknowledged(Vec3 position) {
        // One vanilla fruit can account for only one teleport.
        if (origin == null || candidate != null || position.equals(origin)
            || Math.abs(position.x - origin.x) > 8 || Math.abs(position.z - origin.z) > 8) {
            reset();
            return;
        }
        candidate = position;
    }

    void heardChorus(double x, double y, double z, int duration) {
        if (candidate == null || soundCoordinate(candidate.x) != x
            || soundCoordinate(candidate.y) != y || soundCoordinate(candidate.z) != z) return;

        landing = candidate;
        origin = candidate = null;
        remaining = duration;
    }

    // Match ClientboundSoundPacket's fixed-point encoding and float decoding.
    private static double soundCoordinate(double value) {
        return (int) (value * 8) / 8f;
    }

    Vec3 landing() {
        return landing;
    }

    void tick() {
        if (remaining > 0 && --remaining == 0) reset();
    }

    void reset() {
        origin = candidate = landing = null;
        remaining = 0;
    }
}
