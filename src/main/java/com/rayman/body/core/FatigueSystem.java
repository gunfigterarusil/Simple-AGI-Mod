package com.rayman.body.core;

/**
 * Physical and mental exhaustion tracking.
 * Fatigue builds with activity and decays during rest.
 */
public class FatigueSystem {

    private float physicalFatigue;
    private float mentalFatigue;

    // Thresholds
    private static final float FOG_THRESHOLD = 0.7f;
    private static final float EXHAUSTION_THRESHOLD = 0.8f;

    // Accumulation rate per tick for moderate activity
    private static final float PHYSICAL_BUILD_RATE = 0.0003f;
    private static final float MENTAL_BUILD_RATE = 0.00015f;

    // Rest recovery rates
    private static final float PHYSICAL_RECOVERY = 0.0006f;
    private static final float MENTAL_RECOVERY = 0.0004f;

    public FatigueSystem() {
        this.physicalFatigue = 0.0f;
        this.mentalFatigue = 0.0f;
    }

    /**
     * Called when the bot does something strenuous.
     * @param intensity 0.0-1.0, how strenuous the activity was
     */
    public void updateActivity(float intensity) {
        physicalFatigue = Math.min(1.0f, physicalFatigue + PHYSICAL_BUILD_RATE * intensity);
        mentalFatigue = Math.min(1.0f, mentalFatigue + MENTAL_BUILD_RATE * intensity);
    }

    /**
     * Rest reduces both physical and mental fatigue.
     * @param amount how much rest is gained (0.0-1.0)
     */
    public void rest(float amount) {
        physicalFatigue = Math.max(0.0f, physicalFatigue - PHYSICAL_RECOVERY * amount);
        mentalFatigue = Math.max(0.0f, mentalFatigue - MENTAL_RECOVERY * amount);
    }

    /**
     * Called every tick to passively reduce fatigue if not doing much.
     */
    public void tickPassiveRest(BodyState state) {
        // If safe and not doing anything active, we rest passively
        if (state.getSafety() > 0.5f) {
            physicalFatigue = Math.max(0.0f, physicalFatigue - PHYSICAL_RECOVERY * 0.5f);
            mentalFatigue = Math.max(0.0f, mentalFatigue - MENTAL_RECOVERY * 0.5f);
        }
    }

    /**
     * Returns a modifier for decision-making (1.0 = fresh, 0.2 = exhausted).
     */
    public float getFatigueModifier() {
        float avg = (physicalFatigue + mentalFatigue) / 2.0f;
        return Math.max(0.2f, 1.0f - avg);
    }

    public boolean isMentallyFoggy() {
        return mentalFatigue > FOG_THRESHOLD;
    }

    public boolean isPhysicallyExhausted() {
        return physicalFatigue > EXHAUSTION_THRESHOLD;
    }

    public boolean isFullyExhausted() {
        return (physicalFatigue + mentalFatigue) / 2.0f > EXHAUSTION_THRESHOLD;
    }

    public float getPhysicalFatigue() {
        return physicalFatigue;
    }

    public float getMentalFatigue() {
        return mentalFatigue;
    }

    public float getOverallFatigue() {
        return (physicalFatigue + mentalFatigue) / 2.0f;
    }
}
