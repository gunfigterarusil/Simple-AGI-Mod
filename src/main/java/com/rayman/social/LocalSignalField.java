package com.rayman.social;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * World-space signal field for collective non-verbal communication.
 *
 * Mobs broadcast typed signals (DANGER, RETREAT, FOOD, HELP, ATTACK) into the
 * field at a position. Nearby mobs sense the combined intensity of each type
 * within their perception radius. Signals decay over time.
 *
 * Phase 7: LocalSignalField — "signals exist in space, not globally"
 */
public class LocalSignalField {

    public enum SignalType {
        DANGER,   // spotted a threat at this position
        RETREAT,  // flee from this direction
        FOOD,     // food spotted here
        HELP,     // under attack — need assistance
        ATTACK,   // pack attack this target
        SAFE      // area is clear, calm down
    }

    public static final class Signal {
        public final SignalType type;
        public final Vec3       position;
        public       float      intensity;   // 0–1, decays each tick
        public final UUID       sourceId;    // who broadcast this
        public final UUID       targetId;    // target entity (for ATTACK/HELP), may be null

        Signal(SignalType type, Vec3 pos, float intensity, UUID source, UUID target) {
            this.type      = type;
            this.position  = pos;
            this.intensity = intensity;
            this.sourceId  = source;
            this.targetId  = target;
        }
    }

    private static final float DECAY_PER_TICK = 0.007f;   // ~143 ticks to fully decay (~7 s at 20 TPS)
    private static final int   MAX_SIGNALS    = 256;

    // Per-dimension instances — dimension key is stable across ticks
    // C-3: use ConcurrentHashMap — forLevel() may be called from event-handler threads
    private static final Map<ResourceKey<Level>, LocalSignalField> INSTANCES = new ConcurrentHashMap<>();

    // C-3: synchronize signal list — broadcast/tick/sense can race on server vs event threads
    private final List<Signal> signals = Collections.synchronizedList(new ArrayList<>());

    private LocalSignalField() {}

    public static LocalSignalField forLevel(Level level) {
        return INSTANCES.computeIfAbsent(level.dimension(), k -> new LocalSignalField());
    }

    // ── Broadcast ────────────────────────────────────────────────────────

    public void broadcast(SignalType type, Vec3 pos, float intensity, UUID source, UUID target) {
        // BUG-FIX #1: guard against null source (prevents NPE when s.sourceId.equals(source) is called
        // on a stored Signal that may have null sourceId from a previous bad call)
        if (intensity <= 0f || source == null) return;
        // Merge with existing signal from same source+type if close enough
        for (Signal s : signals) {
            if (s.sourceId == null) continue; // defensive: skip any bad signal
            if (s.type == type && s.sourceId.equals(source)
                    && s.position.distanceToSqr(pos) < 4.0) {
                s.intensity = Math.min(1f, Math.max(s.intensity, intensity));
                return;
            }
        }
        if (signals.size() >= MAX_SIGNALS) {
            signals.remove(0); // drop oldest
        }
        signals.add(new Signal(type, pos, Math.min(1f, intensity), source, target));
    }

    /** BUG-FIX #25: clear all dimension instances on server stop to prevent state leakage
     *  across integrated-server restarts in development environments. */
    public static void clearAll() {
        INSTANCES.clear();
    }

    // ── Decay ────────────────────────────────────────────────────────────

    /** Called once per server tick from AttachedMobController. */
    public void tick() {
        signals.removeIf(s -> {
            s.intensity -= DECAY_PER_TICK;
            return s.intensity <= 0f;
        });
    }

    // ── Queries ──────────────────────────────────────────────────────────

    /**
     * Combined intensity of a signal type within radius, attenuated by distance.
     * Returns 0–1 (clamped).
     */
    public float senseIntensity(SignalType type, Vec3 pos, float radius) {
        float total = 0f;
        double radiusSq = (double) radius * radius;
        for (Signal s : signals) {
            if (s.type != type) continue;
            double distSq = s.position.distanceToSqr(pos);
            if (distSq > radiusSq) continue;
            float attenuation = 1f - (float)(Math.sqrt(distSq) / radius);
            total += s.intensity * attenuation;
        }
        return Math.min(1f, total);
    }

    /** Strongest signal of the given type within radius (null if none). */
    public Signal strongest(SignalType type, Vec3 pos, float radius) {
        Signal best = null;
        double radiusSq = (double) radius * radius;
        for (Signal s : signals) {
            if (s.type != type) continue;
            if (s.position.distanceToSqr(pos) > radiusSq) continue;
            if (best == null || s.intensity > best.intensity) best = s;
        }
        return best;
    }

    /** All signals of the given type within radius. */
    public List<Signal> nearby(SignalType type, Vec3 pos, float radius) {
        List<Signal> result = new ArrayList<>();
        double radiusSq = (double) radius * radius;
        for (Signal s : signals) {
            if (s.type != type) continue;
            if (s.position.distanceToSqr(pos) <= radiusSq) result.add(s);
        }
        return result;
    }

    public int signalCount() { return signals.size(); }
}
