package com.rayman.body.core;

import com.rayman.perception.PerceptionResult;
import com.rayman.perception.PerceptionSystem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable instinct triggers that exist at birth (not learned).
 * These are the hardwired behavioral drives that shape what the body wants.
 */
public class InstinctSystem {

    public enum Instinct {
        SURVIVAL("survival"),      // flee from danger, seek safety
        HUNGER("hunger"),          // seek food when hungry
        CURIOSITY("curiosity"),    // explore when safe and bored
        SOCIABILITY("sociability"),// seek others when lonely
        TERRITORIAL("territorial"),// protect home area
        REPRODUCTION("reproduction"); // (placeholder) seek mates

        private final String id;

        Instinct(String id) {
            this.id = id;
        }

        public String getId() { return id; }

        public static Instinct from(String name) {
            for (Instinct i : values()) {
                if (i.id.equalsIgnoreCase(name)) return i;
            }
            return null;
        }
    }

    public record InstinctPriority(Instinct instinct, float priority) {
    }

    private static final Map<Instinct, Float> BASELINE_WEIGHTS = Map.of(
            Instinct.SURVIVAL, 1.0f,
            Instinct.HUNGER, 0.7f,
            Instinct.CURIOSITY, 0.3f,
            Instinct.SOCIABILITY, 0.4f,
            Instinct.TERRITORIAL, 0.5f,
            Instinct.REPRODUCTION, 0.2f
    );

    /**
     * Assess current body state and perception, returning a sorted list of instincts by priority.
     * Higher priority = more urgent.
     */
    public List<InstinctPriority> assess(BodyState state, PerceptionResult perception) {
        List<InstinctPriority> priorities = new ArrayList<>();

        for (Instinct instinct : Instinct.values()) {
            if (shouldTrigger(instinct.getId(), state)) {
                float priority = calculatePriority(instinct, state);
                priorities.add(new InstinctPriority(instinct, priority));
            }
        }

        priorities.sort(Comparator.comparingDouble(InstinctPriority::priority).reversed());
        return priorities;
    }

    /**
     * Check if the condition for a specific instinct is currently met.
     */
    public boolean shouldTrigger(String instinctName, BodyState state) {
        Instinct instinct = Instinct.from(instinctName);
        if (instinct == null) return false;

        return switch (instinct) {
            case SURVIVAL ->
                // Danger: low health, low safety, in pain, panicking
                    state.getHealthRatio() < 0.35f || state.getSafety() < 0.25f
                            || state.isInPain() || state.isStressed();
            case HUNGER ->
                // Hungry: energy low or hunger satiation low
                    state.getHunger() < 0.3f || state.getEnergy() < 0.2f;
            case CURIOSITY ->
                // Curious: safe, not too tired, not too stressed
                    state.getSafety() > 0.6f && !state.isExhausted() && !state.isStressed();
            case SOCIABILITY ->
                // Lonely: safe, fed, but lacking social contact
                    state.getSafety() > 0.4f && state.getHunger() > 0.4f && state.getEnergy() > 0.3f;
            case TERRITORIAL ->
                // Protecting: something invading known home area
                    state.getSafety() > 0.3f; // placeholder; real check would use memory of home
            case REPRODUCTION ->
                // Placeholder; only trigger when very safe and well-fed
                    state.getSafety() > 0.7f && state.getHunger() > 0.7f && state.getEnergy() > 0.5f;
        };
    }

    /**
     * Calculate the priority score for an instinct given current body state.
     */
    private float calculatePriority(Instinct instinct, BodyState state) {
        float baseline = BASELINE_WEIGHTS.getOrDefault(instinct, 0.5f);
        float urgency = switch (instinct) {
            case SURVIVAL ->
                    (1.0f - state.getHealthRatio()) * 2.0f
                            + (1.0f - state.getSafety()) * 1.5f
                            + state.getPain() * 1.0f
                            + state.getStress() * 0.5f;
            case HUNGER ->
                    (1.0f - state.getHunger()) * 2.0f
                            + (1.0f - state.getEnergy()) * 0.5f;
            case CURIOSITY ->
                    state.getSafety() * 0.8f
                            + (1.0f - state.getFatigue()) * 0.5f;
            case SOCIABILITY ->
                    state.getSafety() * 0.6f
                            + state.getEnergy() * 0.4f;
            case TERRITORIAL ->
                    state.getSafety() * 0.7f;
            case REPRODUCTION ->
                    state.getSafety() * 0.3f + state.getHunger() * 0.3f;
        };
        return baseline + urgency;
    }
}
