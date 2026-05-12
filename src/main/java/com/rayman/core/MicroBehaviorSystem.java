package com.rayman.core;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Produces small idle animations — look-around, sniff, alert scan — that make
 * mobs feel alive even when the high-level decision is IDLE or EXPLORE.
 *
 * Phase 8: Micro-behaviors — "озирання, паузи, хитання"
 */
public class MicroBehaviorSystem {

    public enum Behavior {
        LOOK_AROUND,  // slow random horizontal scan
        SNIFF,        // dip head downward briefly
        ALERT_SCAN,   // rapid nervous sweep (high fear)
        PAUSE,        // freeze and stare straight ahead
        CURIOUS_TILT  // tilt head toward something interesting
    }

    private Behavior current   = Behavior.PAUSE;
    private int      phase     = 0;   // tick within current behavior
    private int      duration  = 20;
    private double   yawOffset = 0;   // relative yaw from mob's current facing
    private double   pitch     = 0;   // pitch component (positive = look up)

    /**
     * Tick the micro-behavior. Should be called every AGI tick during IDLE or low-priority moments.
     * Uses the mob's look control — does NOT override navigation.
     *
     * @param mob       the mob to animate
     * @param fear      current fear level (0–1)
     * @param curiosity current curiosity (0–1)
     * @param boredom   current boredom (0–1)
     */
    public void tick(Mob mob, float fear, float curiosity, float boredom) {
        phase++;
        if (phase >= duration) {
            phase = 0;
            select(mob, fear, curiosity, boredom);
        }
        applyLook(mob);
    }

    private void select(Mob mob, float fear, float curiosity, float boredom) {
        float r = mob.getRandom().nextFloat();

        if (fear > 0.55f) {
            // Scared — rapid nervous scanning in random directions
            current      = Behavior.ALERT_SCAN;
            yawOffset    = (mob.getRandom().nextDouble() - 0.5) * 140.0;
            pitch        = (mob.getRandom().nextDouble() - 0.5) * 15.0;
            duration     = 6 + mob.getRandom().nextInt(10);
        } else if (curiosity > 0.55f && r < 0.45f) {
            // Curious — look at something interesting below or to the side
            current      = Behavior.CURIOUS_TILT;
            yawOffset    = (mob.getRandom().nextDouble() - 0.5) * 70.0;
            pitch        = r < 0.25f ? -18.0 : (mob.getRandom().nextDouble() - 0.5) * 10.0;
            duration     = 18 + mob.getRandom().nextInt(22);
        } else if (boredom > 0.4f) {
            // Bored — slow wide sweep
            current      = Behavior.LOOK_AROUND;
            yawOffset    = (mob.getRandom().nextBoolean() ? 1 : -1)
                           * (50.0 + mob.getRandom().nextDouble() * 50.0);
            pitch        = 0.0;
            duration     = 28 + mob.getRandom().nextInt(28);
        } else if (r < 0.30f) {
            // Occasional sniff downward
            current      = Behavior.SNIFF;
            yawOffset    = (mob.getRandom().nextDouble() - 0.5) * 20.0;
            pitch        = -20.0 - mob.getRandom().nextDouble() * 10.0;
            duration     = 12 + mob.getRandom().nextInt(12);
        } else {
            // Default: small adjustment
            current      = Behavior.PAUSE;
            yawOffset    = (mob.getRandom().nextDouble() - 0.5) * 30.0;
            pitch        = (mob.getRandom().nextDouble() - 0.5) * 8.0;
            duration     = 20 + mob.getRandom().nextInt(20);
        }
    }

    private void applyLook(Mob mob) {
        // BUG-FIX #23: Minecraft yaw 0° faces south (+Z), yaw increases clockwise.
        // Correct forward vector: lx = X - sin(yaw), lz = Z + cos(yaw).
        // Previous code used +sin(yaw) which mirrored left/right in Minecraft's coordinate system.
        double yawRad = Math.toRadians(mob.getYRot() + yawOffset);
        double dist   = 4.0;
        double lx     = mob.getX() - Math.sin(yawRad) * dist;   // ← was +sin (wrong sign)
        double ly     = mob.getEyeY() + pitch * 0.05;
        double lz     = mob.getZ() + Math.cos(yawRad) * dist;
        mob.getLookControl().setLookAt(lx, ly, lz);
    }

    public Behavior getCurrent() { return current; }
}
