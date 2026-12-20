package com.example.addon.modules;

import net.minecraft.world.phys.Vec3;

public final class ChorusTrackerChecks {
    private static final Vec3 START = new Vec3(0, 90, 0);
    private static final Vec3 END = new Vec3(-3.24, 62, 7.99);

    public static void main(String[] args) {
        var tracker = new ChorusTracker();
        tracker.acknowledged(END);
        sound(tracker);
        check(tracker.landing() == null, "unrelated teleport");

        tracker.consumed(START, 2);
        sound(tracker);
        tracker.acknowledged(END);
        tracker.heardChorus(-3.25, 62, 7.875, 2);
        check(tracker.landing() == null, "wrong order or nearby sound");
        sound(tracker);
        check(END.equals(tracker.landing()), "exact landing, including a long drop");
        tracker.tick();
        check(END.equals(tracker.landing()), "marker duration");
        tracker.tick();
        check(tracker.landing() == null, "marker expiry");

        tracker.consumed(START, 1);
        tracker.acknowledged(END);
        tracker.tick();
        sound(tracker);
        check(tracker.landing() == null, "late sound");

        tracker.consumed(START, 2);
        tracker.acknowledged(END);
        tracker.acknowledged(END);
        sound(tracker);
        check(tracker.landing() == null, "ambiguous correction");

        tracker.consumed(new Vec3(40, 90, 0), 2);
        tracker.acknowledged(END);
        sound(tracker);
        check(tracker.landing() == null, "outside fruit range");

        tracker.consumed(START, 2);
        tracker.acknowledged(END);
        tracker.reset();
        sound(tracker);
        check(tracker.landing() == null, "reset pending teleport");

        tracker.consumed(START, 2);
        tracker.acknowledged(END);
        sound(tracker);
        tracker.acknowledged(START);
        check(tracker.landing() == null, "correction clears marker");
    }

    private static void sound(ChorusTracker tracker) {
        tracker.heardChorus(-3.125, 62, 7.875, 2);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
