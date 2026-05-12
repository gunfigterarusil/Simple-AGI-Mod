package com.rayman.action;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Represents a probability distribution over possible actions.
 * Uses weights and probabilities for a "human-like" weighted random decision-making.
 */
public class ActionField {
    // M-13: LinkedHashMap preserves insertion order → deterministic softmax sampling;
    // HashMap's iteration order is unpredictable and changes on every rehash.
    private final Map<ActionIntent, Double> weights = new LinkedHashMap<>();
    private double totalWeight = 0.0;
    // M-13: ThreadLocalRandom is thread-safe and faster than a shared static Random.
    // Each server tick thread gets its own instance with no contention.
    private static final ThreadLocal<Random> RANDOM =
            ThreadLocal.withInitial(ThreadLocalRandom::current);

    /**
     * Adds (or subtracts) a weight for a given action intent.
     * Positive weight: increases the action's probability.
     * Negative weight: decreases the action's probability (clamped to 0 — cannot go negative).
     * Zero weight: no-op.
     */
    public void add(ActionIntent intent, double weight) {
        if (intent == null || weight == 0.0) return;
        if (weight < 0.0) {
            // Suppression: reduce existing weight, clamped to 0
            double existing = weights.getOrDefault(intent, 0.0);
            if (existing <= 0.0) return; // nothing to suppress
            double updated = existing + weight; // weight is negative → subtraction
            totalWeight += weight;              // adjust running total (also decrements)
            if (updated <= 0.0) {
                weights.remove(intent);
            } else {
                weights.put(intent, updated);
            }
            return;
        }
        weights.merge(intent, weight, Double::sum);
        totalWeight += weight;
    }

    /**
     * Applies softmax normalization to convert weights to probabilities summing to 1.0.
     * Uses a temperature of 1.0 for a balanced distribution.
     */
    public void softmaxNormalize() {
        if (weights.isEmpty()) return;

        // Find max weight for numerical stability
        double maxWeight = weights.values().stream()
                .max(Double::compare)
                .orElse(0.0);

        // Calculate exponentials
        Map<ActionIntent, Double> expWeights = new HashMap<>();
        double sumExp = 0.0;
        for (Map.Entry<ActionIntent, Double> entry : weights.entrySet()) {
            double exp = Math.exp(entry.getValue() - maxWeight);
            expWeights.put(entry.getKey(), exp);
            sumExp += exp;
        }

        // Normalize — after this, weights sum to 1.0
        if (sumExp > 0.0) {
            weights.clear();
            for (Map.Entry<ActionIntent, Double> entry : expWeights.entrySet()) {
                weights.put(entry.getKey(), entry.getValue() / sumExp);
            }
            totalWeight = 1.0; // BUG-FIX: keep totalWeight consistent with post-softmax state
        }
    }

    /**
     * Samples an action based on the probability distribution using weighted random choice.
     * This is NOT an argmax — it introduces "human-like" uncertainty.
     */
    public ActionIntent sample() {
        if (weights.isEmpty()) return ActionIntent.IDLE;

        double roll = RANDOM.get().nextDouble();
        double cumulative = 0.0;

        for (Map.Entry<ActionIntent, Double> entry : weights.entrySet()) {
            cumulative += entry.getValue();
            if (roll <= cumulative) {
                return entry.getKey();
            }
        }

        // Fallback: floating-point rounding may cause cumulative to fall just short of roll=1.0.
        // With LinkedHashMap, the last entry is well-defined (insertion order).
        // Return it directly without a second O(n) scan.
        ActionIntent lastKey = null;
        for (ActionIntent key : weights.keySet()) lastKey = key;
        return lastKey != null ? lastKey : ActionIntent.IDLE;
    }

    /**
     * Adds random noise to simulate irrationality or uncertainty.
     */
    public void addNoise(double noiseMagnitude) {
        for (Map.Entry<ActionIntent, Double> entry : weights.entrySet()) {
            double noise = (RANDOM.get().nextDouble() - 0.5) * 2.0 * noiseMagnitude;
            weights.put(entry.getKey(), Math.max(0.01, entry.getValue() + noise));
        }
    }

    /**
     * Sets a specific weight for an intent, replacing any existing weight.
     */
    public void set(ActionIntent intent, double weight) {
        if (intent == null) return;
        weights.put(intent, Math.max(0.01, weight));
    }

    public double getWeight(ActionIntent intent) {
        return weights.getOrDefault(intent, 0.0);
    }

    public Map<ActionIntent, Double> getWeights() {
        return Collections.unmodifiableMap(weights);
    }

    public boolean isEmpty() {
        return weights.isEmpty();
    }

    public int size() {
        return weights.size();
    }

    /**
     * Multiplies the currently highest-weighted intent by {@code (1 + factor)}.
     * Used to let adrenaline/hormones amplify whatever action is already winning,
     * rather than hard-coding which action gets the boost.
     */
    public void amplifyLeading(float factor) {
        if (weights.isEmpty() || factor <= 0f) return;
        ActionIntent leader = null;
        double max = -1.0;
        for (Map.Entry<ActionIntent, Double> e : weights.entrySet()) {
            if (e.getValue() > max) { max = e.getValue(); leader = e.getKey(); }
        }
        if (leader != null) weights.put(leader, max * (1.0 + factor));
    }

    public void clear() {
        weights.clear();
        totalWeight = 0.0;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("ActionField{");
        weights.forEach((k, v) -> sb.append(String.format("%s=%.3f, ", k.getType(), v)));
        sb.append("}");
        return sb.toString();
    }
}
