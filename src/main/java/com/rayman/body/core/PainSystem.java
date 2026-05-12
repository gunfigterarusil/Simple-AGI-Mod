package com.rayman.body.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Tracks accumulated pain and pain-related memories.
 * Pain decays over time and can be associated with specific sources/ locations.
 */
public class PainSystem {

    private float totalPain;
    private final Map<String, Float> painMemory; // source -> pain level
    private static final float PAIN_DECAY = 0.0003f;

    public PainSystem() {
        this.totalPain = 0.0f;
        this.painMemory = new HashMap<>();
    }

    /**
     * Apply pain from a specific source.
     * @param amount in range [0, 1]
     * @param source e.g., "zombie_attack", "fall", "cave"
     */
    public void applyPain(float amount, String source) {
        totalPain = Math.min(1.0f, totalPain + amount);
        painMemory.merge(source, amount, (oldVal, newVal) -> Math.min(1.0f, oldVal + newVal));
    }

    /**
     * Get the current total accumulated pain level.
     */
    public float getTotalPain() {
        return totalPain;
    }

    /**
     * Get a map of source -> pain. E.g., "cave" -> 0.7 (fear/avoidance).
     * Higher values mean stronger negative association.
     * @return unmodifiable map of pain memories
     */
    public Map<String, Float> getPainMemory() {
        return Collections.unmodifiableMap(painMemory);
    }

    /**
     * Remove a specific pain memory (e.g., after therapy or positive experience).
     */
    public void forgetPainOf(String source) {
        painMemory.remove(source);
    }

    /**
     * Call every tick to decay pain over time.
     */
    public void tick() {
        totalPain = Math.max(0.0f, totalPain - PAIN_DECAY);

        // Also decay individual memories
        painMemory.replaceAll((source, value) -> Math.max(0.0f, value - PAIN_DECAY * 0.8f));
        painMemory.values().removeIf(v -> v <= 0.0f);
    }

    /**
     * Get the highest pain memory value, if any.
     */
    public float getHighestPainMemory() {
        return painMemory.values().stream()
                .max(Float::compare)
                .orElse(0.0f);
    }

    /**
     * Check if the entity has a significant fear/pain associated with a given source.
     */
    public boolean hasAversionTo(String source, float threshold) {
        return painMemory.getOrDefault(source, 0.0f) > threshold;
    }
}
