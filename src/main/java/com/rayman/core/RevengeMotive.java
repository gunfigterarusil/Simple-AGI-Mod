package com.rayman.core;

import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * Tracks the revenge/dominance drive for a single entity.
 *
 * When an ally is killed, the motive spikes and decays over time.
 * If the group is dominant (GroupCapabilityModel.isDominant()), the motive
 * converts fear into aggression toward the specific killer — overriding the
 * normal flee response.
 *
 * If the group is NOT dominant, revenge is suppressed: the entity still
 * remembers the killer's UUID in memory but doesn't charge in suicidally.
 */
public class RevengeMotive {

    private static final float DECAY_PER_TICK = 0.0012f; // ~830 ticks (~70 s) to fully decay
    private static final float GRIEF_TO_REVENGE_RATIO = 0.65f;

    private float intensity = 0f;          // 0 = no revenge, 1 = full rage
    private UUID  killerUUID = null;       // the entity that triggered this motive
    private LivingEntity killerRef = null; // live reference, nullable (entity may be gone)

    /**
     * Trigger a revenge spike when an ally is killed by {@code killer}.
     *
     * @param killer    the entity responsible for the ally's death (may be null if unknown)
     * @param baseIntensity base intensity (0–1), typically proportional to ally trust
     */
    public void trigger(LivingEntity killer, float baseIntensity) {
        float spike = Math.min(1.0f, baseIntensity * GRIEF_TO_REVENGE_RATIO);
        if (spike > intensity) {
            intensity = spike; // only escalate, don't reset if already in rage
        }
        if (killer != null) {
            this.killerUUID = killer.getUUID();
            this.killerRef  = killer;
        }
    }

    /**
     * Called every AGI tick to let the intensity decay naturally.
     */
    public void tick() {
        if (intensity <= 0f) return;
        intensity = Math.max(0f, intensity - DECAY_PER_TICK);
        if (intensity < 0.02f) {
            intensity  = 0f;
            killerUUID = null;
            killerRef  = null;
        }
        // BUG-FIX #17: drop stale reference if entity is dead OR removed from the level
        // (removed entities can still return isAlive()=true briefly during chunk unload)
        if (killerRef != null && (!killerRef.isAlive() || killerRef.isRemoved())) {
            killerRef = null;
        }
    }

    /** True when revenge is strong enough to influence decisions. */
    public boolean isActive() { return intensity > 0.08f; }

    public float       getIntensity()  { return intensity; }
    public UUID        getKillerUUID() { return killerUUID; }

    /**
     * Live entity reference of the killer — may be null if the entity has despawned.
     * Always null-check before using.
     */
    public LivingEntity getKillerEntity() { return killerRef; }

    /**
     * Modulate the effective aggression boost from revenge given current group state.
     * Returns 0 if the group is too weak — don't suicide.
     */
    public float effectiveAggression(GroupCapabilityModel group) {
        if (!isActive()) return 0f;
        return switch (group.state) {
            case DOMINANT   -> intensity * 0.85f;  // full revenge
            case CONTESTED  -> intensity * 0.40f;  // cautious aggression
            case VULNERABLE, ALONE -> 0f;          // survival first
        };
    }
}
