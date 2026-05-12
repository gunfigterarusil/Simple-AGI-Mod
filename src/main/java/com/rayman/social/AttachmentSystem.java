package com.rayman.social;

import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.Iterator;

/**
 * Tracks emotional attachment to a home location and to specific allied entities.
 *
 * Home pull: when far from home (especially at night), the mob feels pulled back.
 * Ally bonds: built up by proximity, decay when separated. Stronger bonds cause
 * more grief when the ally dies and stronger HELP responses.
 *
 * Phase 4: AttachmentSystem — "прив'язка до місць, союзників, домівки"
 */
public class AttachmentSystem {

    private static final float BOND_GROWTH_PER_TICK = 0.0004f;  // ~2500 ticks to full bond
    private static final float BOND_DECAY_PER_TICK  = 0.00015f; // slow decay when separated
    private static final float HOME_PULL_DISTANCE   = 40.0f;    // blocks beyond comfort to reach max pull

    private Vec3  homePosition;
    private float homeComfortRadius = 10.0f;

    private final Map<UUID, Float> allyBonds = new HashMap<>();

    public AttachmentSystem(Vec3 initialHome) {
        this.homePosition = initialHome;
    }

    // ── Ally bonds ────────────────────────────────────────────────────────

    /** Call every social-tick when an ally is within interaction range. */
    public void reinforceBond(UUID allyId, float closeness) {
        float current = allyBonds.getOrDefault(allyId, 0f);
        allyBonds.put(allyId, Math.min(1f, current + BOND_GROWTH_PER_TICK * Math.max(0f, closeness)));
    }

    /** Call every social-tick when an ally is NOT nearby. */
    public void decayBond(UUID allyId) {
        float current = allyBonds.getOrDefault(allyId, 0f);
        if (current <= 0f) { allyBonds.remove(allyId); return; }
        float next = current - BOND_DECAY_PER_TICK;
        if (next <= 0f) allyBonds.remove(allyId);
        else allyBonds.put(allyId, next);
    }

    /**
     * FIX C2: Decay bonds for all allies NOT seen this social tick.
     * Bonds that fade to zero are removed, preventing ghost-bond memory leaks.
     *
     * @param seenThisTick UUIDs of allies that are currently within interaction range.
     */
    public void decayAbsentBonds(Set<UUID> seenThisTick) {
        Iterator<Map.Entry<UUID, Float>> it = allyBonds.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Float> e = it.next();
            if (seenThisTick.contains(e.getKey())) continue; // present — reinforced elsewhere
            float next = e.getValue() - BOND_DECAY_PER_TICK;
            if (next <= 0f) it.remove();
            else e.setValue(next);
        }
    }

    public float getBond(UUID allyId) {
        return allyBonds.getOrDefault(allyId, 0f);
    }

    /** Strongest current bond (0 if no bonds). */
    public float maxBond() {
        return allyBonds.values().stream().max(Float::compare).orElse(0f);
    }

    /**
     * Grief multiplier for losing this ally.
     * Returns 0 if there was no meaningful bond, up to ~1.5 for a fully bonded ally.
     */
    public float griefFor(UUID allyId) {
        return getBond(allyId) * 1.5f;
    }

    public Map<UUID, Float> getAllyBonds() {
        return Collections.unmodifiableMap(allyBonds);
    }

    // ── Home location ─────────────────────────────────────────────────────

    /**
     * How far (as 0–1) is the mob from its comfort zone?
     * 0 = inside comfort radius, 1 = HOME_PULL_DISTANCE or more beyond comfort.
     */
    public float homesickness(Vec3 currentPos) {
        if (homePosition == null) return 0f;
        float dist = (float) currentPos.distanceTo(homePosition);
        if (dist <= homeComfortRadius) return 0f;
        return Math.min(1f, (dist - homeComfortRadius) / HOME_PULL_DISTANCE);
    }

    /**
     * How strongly should this mob want to return home right now?
     *
     * @param inDanger if a threat is visible — suppresses home pull (flee first, then return home)
     */
    public float homePull(Vec3 currentPos, boolean isNight, boolean inDanger) {
        if (homePosition == null) return 0f;
        float sick      = homesickness(currentPos);
        float nightBonus = isNight ? 0.30f : 0f;
        // BUG-FIX #18: previous penalty of -0.25 was nearly invisible when sick ≈ 1.0.
        // When in active danger, zero out home pull entirely — flee takes over in DecisionEngine.
        if (inDanger) return 0f;
        return Math.min(1f, sick + nightBonus);
    }

    public Vec3  getHome()                  { return homePosition; }
    public void  setHome(Vec3 pos)          { homePosition = pos; }
    public float getHomeComfortRadius()     { return homeComfortRadius; }
    public void  setHomeComfortRadius(float r) { homeComfortRadius = r; }
}
