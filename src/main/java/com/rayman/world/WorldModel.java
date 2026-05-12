package com.rayman.world;

import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The entity's subjective internal map of the world.
 *
 * Organised as an 8-block-resolution grid. Each cell holds emotional beliefs
 * (danger, food, safety, familiarity) accumulated from episodic experience.
 * This is NOT global data — every entity has its own WorldModel, reflecting
 * only what IT has experienced.
 *
 * This closes the core cognition loop:
 *   body-state → emotion → memory (emotion-weighted) → WorldModel (abstraction)
 *   → belief (zone data) → decision → action → new body-state
 *
 * Phase 9: Spatial memory map — "емоційна карта світу"
 */
public class WorldModel {

    private static final int DEFAULT_RESOLUTION = 8;  // blocks per grid cell
    /** FIX C5: cap cell count to avoid unbounded memory growth in wandering mobs. */
    private static final int MAX_CELLS = 2000;

    private final int resolution;
    private static final float DANGER_DECAY = 0.9997f;
    private static final float FOOD_DECAY   = 0.9995f;
    private static final float SAFETY_DECAY = 0.9999f;
    // familiarity decays very slowly — places stay known for a long time
    private static final float FAMILIARITY_DECAY = 0.99998f;

    // ── Zone belief ───────────────────────────────────────────────────────

    public static final class ZoneBelief {
        public float danger;       // 0–1: how dangerous this area feels
        public float food;         // 0–1: how much food has been found here
        public float safety;       // 0–1: how safe this area felt (calm ticks)
        public float familiarity;  // 0–1: how often visited (0=unknown territory)

        /** True if this is a good place to retreat to. */
        public boolean isSafe()   { return familiarity > 0.25f && danger < 0.25f; }
        /** True if food was found here recently. */
        public boolean hasFood()  { return food > 0.15f; }
        /** True if this location is completely unknown. */
        public boolean isUnknown(){ return familiarity < 0.05f; }

        /** Overall subjective hostility of this zone. */
        public float hostility()  { return danger - safety * 0.4f; }
    }

    // ── Grid storage ──────────────────────────────────────────────────────

    private final Map<Long, ZoneBelief> grid = new HashMap<>();

    /** No-arg constructor — uses the default 8-block resolution. */
    public WorldModel() {
        this.resolution = DEFAULT_RESOLUTION;
    }

    /** Tier-aware constructor — pass {@link com.rayman.social.CognitiveTier#worldModelResolution}. */
    public WorldModel(int resolution) {
        this.resolution = resolution > 0 ? resolution : DEFAULT_RESOLUTION;
    }

    // ── Key encoding ─────────────────────────────────────────────────────

    private long key(Vec3 pos) {
        // BUG-FIX #6: use full 32-bit grid coords to avoid collision at large Z coordinates.
        // gx and gz can each be up to ±30M/8 = ±3.75M → need 22 bits; 32 bits is safe.
        // Pack as (gx << 32) | (gz & 0xFFFFFFFFL) — collision-free for any valid Minecraft coord.
        // M-3: constructor guards resolution>0, but double-check here to prevent division by zero
        //      if the object is somehow constructed with an invalid resolution via reflection/Gson.
        int r  = resolution > 0 ? resolution : DEFAULT_RESOLUTION;
        int gx = (int) Math.floor(pos.x / r);
        int gz = (int) Math.floor(pos.z / r);
        return ((long) gx << 32) | (gz & 0xFFFFFFFFL);
    }

    private Vec3 keyToPos(long key, double y) {
        int gz = (int)(key & 0xFFFFFFFFL);   // lower 32 bits, sign-extended
        int gx = (int)(key >> 32);            // upper 32 bits
        return new Vec3(gx * resolution + resolution / 2.0, y, gz * resolution + resolution / 2.0);
    }

    // ── Observation (write) ───────────────────────────────────────────────

    /**
     * Record an experience at a world position.
     * Intensity 0–1 controls how strongly this event updates the belief.
     */
    public void observe(String eventType, Vec3 pos, float intensity) {
        ZoneBelief b = grid.computeIfAbsent(key(pos), k -> new ZoneBelief());
        switch (eventType) {
            case "DANGER"     -> b.danger     = clamp(b.danger     + intensity * 0.30f);
            case "DEATH"      -> b.danger     = clamp(b.danger     + intensity * 0.50f);
            case "FOOD_FOUND" -> b.food       = clamp(b.food       + intensity * 0.25f);
            case "SAFE"       -> b.safety     = clamp(b.safety     + intensity * 0.15f);
            // BUG-FIX #22: use intensity for VISITED so callers can control familiarity gain rate
            // FIX B8: was Math.max(0.01f,...) — saturated in ~50 visits (~2.5 min); now needs ~1000 visits
            case "VISITED"    -> b.familiarity = clamp(b.familiarity + Math.max(0.001f, intensity * 0.04f));
        }
    }

    /** Record that the entity is currently visiting this position. */
    public void markVisited(Vec3 pos) {
        observe("VISITED", pos, 0f);
        // FIX C5: cap grid size — periodic eviction (NOT per-call stream scan)
        // Eviction only fires when cap is exceeded AND every ~200 ticks (via ticksSinceEviction)
        if (grid.size() > MAX_CELLS) {
            evictWeakest();
        }
    }

    private int ticksSinceEviction = 0;

    /**
     * Evict least-familiar cell. Called only when grid exceeds MAX_CELLS cap.
     * Uses a simple linear scan — O(N) but rare (fires at most once per 200 visits).
     */
    private void evictWeakest() {
        ticksSinceEviction++;
        if (ticksSinceEviction < 50) return; // batch-up evictions — don't scan every tick
        ticksSinceEviction = 0;
        long weakKey = -1L;
        float weakFam = Float.MAX_VALUE;
        for (Map.Entry<Long, ZoneBelief> e : grid.entrySet()) {
            if (e.getValue().familiarity < weakFam) {
                weakFam = e.getValue().familiarity;
                weakKey = e.getKey();
            }
        }
        if (weakKey != -1L) grid.remove(weakKey);
    }

    // ── Queries (read) ────────────────────────────────────────────────────

    /** Belief snapshot for the cell containing this position. Never null. */
    public ZoneBelief query(Vec3 pos) {
        ZoneBelief b = grid.get(key(pos));
        return b != null ? b : new ZoneBelief();
    }

    /**
     * Find the nearest grid cell matching a filter.
     *
     * @param from   starting position
     * @param maxSq  max search radius squared (blocks²)
     * @param filter predicate on ZoneBelief
     * @return world position of matching cell, or null if none found
     */
    public Vec3 findNearest(Vec3 from, double maxSq, Predicate<ZoneBelief> filter) {
        Vec3  best    = null;
        double bestSq = maxSq;
        for (Map.Entry<Long, ZoneBelief> entry : grid.entrySet()) {
            if (!filter.test(entry.getValue())) continue;
            Vec3 candidate = keyToPos(entry.getKey(), from.y);
            double distSq = from.distanceToSqr(candidate);
            if (distSq < bestSq) { bestSq = distSq; best = candidate; }
        }
        return best;
    }

    /** Nearest remembered safe zone within radius. */
    public Vec3 findSafeZone(Vec3 from, float radius) {
        return findNearest(from, (double) radius * radius, ZoneBelief::isSafe);
    }

    /** Nearest remembered food zone within radius. */
    public Vec3 findFoodZone(Vec3 from, float radius) {
        return findNearest(from, (double) radius * radius, ZoneBelief::hasFood);
    }

    /** Nearest unknown territory (for exploration drive). */
    public Vec3 findUnexploredZone(Vec3 from, float radius) {
        return findNearest(from, (double) radius * radius, ZoneBelief::isUnknown);
    }

    // ── Maintenance ───────────────────────────────────────────────────────

    /** Decay all beliefs slowly. Call once per server tick (or per AGI tick). */
    public void tick() {
        grid.entrySet().removeIf(entry -> {
            ZoneBelief b = entry.getValue();
            b.danger      *= DANGER_DECAY;
            b.food        *= FOOD_DECAY;
            b.safety      *= SAFETY_DECAY;
            b.familiarity *= FAMILIARITY_DECAY;
            // M-2: was AND — a zone with high danger but zero food/safety/familiarity
            // would never be evicted, keeping stale "ghost danger" zones forever.
            // OR: evict as soon as ALL significant beliefs have faded to near-zero.
            // Use a weighted composite: evict when the zone has no meaningful data left.
            return (b.danger < 0.005f && b.food < 0.005f)
                    && (b.safety < 0.005f || b.familiarity < 0.02f);
        });
    }

    public int cellCount() { return grid.size(); }

    // ── Helpers ───────────────────────────────────────────────────────────

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }
}
