package com.rayman.body.core;

/**
 * Main body state container. All values are in the 0.0-1.0 range.
 * This is the LIVE state that drives behavior. For a read-only
 * snapshot suitable for AI decisions, see PerceptionSystem.BodyState.
 */
public class BodyState {
    // Core physical needs
    private float energy;            // current stamina level (0=exhausted, 1=full)
    private float hydration;         // water needs (0=dehydrated, 1=hydrated)
    private float hunger;            // food need (0=starving, 1=satiated)
    private float pain;              // accumulated pain (0=none, 1=overwhelming)
    private float stress;            // stress level (0=calm, 1=breaking point)
    private float fatigue;           // tiredness (affects decision quality)
    private float safety;            // perceived safety (0=danger, 1=safe)
    private float temperatureComfort;  // body temp comfort (-1 = too cold, 0 = comfortable, 1 = too hot)

    // Health
    private float maxHealth;
    private float currentHealth;

    // Constants for tick decay/growth rates
    private static final float ENERGY_DECAY_IDLE = 0.00005f;
    private static final float ENERGY_DECAY_ACTIVE = 0.0005f;
    private static final float HYDRATION_DECAY = 0.00008f;
    private static final float HUNGER_DECAY = 0.00006f;
    private static final float FATIGUE_DECAY_REST = 0.0003f;
    private static final float STRESS_DECAY = 0.0001f;
    private static final float PAIN_DECAY = 0.0002f;
    private static final float SAFETY_RETURN = 0.00015f;
    private static final float TEMP_RETURN = 0.0002f;

    public BodyState() {
        this.energy = 1.0f;
        this.hydration = 1.0f;
        this.hunger = 1.0f;
        this.pain = 0.0f;
        this.stress = 0.0f;
        this.fatigue = 0.0f;
        this.safety = 0.5f;
        this.temperatureComfort = 0.0f;
        this.maxHealth = 20.0f;
        this.currentHealth = 20.0f;
    }

    public BodyState(float health, float maxHealth, float hunger) {
        this();
        this.currentHealth = health;
        this.maxHealth = maxHealth;
        // Convert 0-20 hunger to 0-1 scale (1.0 = fully fed, 0.0 = starving)
        this.hunger = hunger / 20.0f;
    }

    /**
     * Called every server tick. Decays/increases values based on activity baseline.
     */
    public void tick() {
        // Energy decays constantly; faster when active
        decreaseEnergy(ENERGY_DECAY_IDLE);

        // Hydration always declines
        hydration = Math.max(0.0f, hydration - HYDRATION_DECAY);

        // Hunger always declines
        hunger = Math.max(0.0f, hunger - HUNGER_DECAY);

        // Fatigue slowly decays on its own (basic rest)
        fatigue = Math.max(0.0f, fatigue - FATIGUE_DECAY_REST);

        // Stress slowly fades over time
        stress = Math.max(0.0f, stress - STRESS_DECAY);

        // Pain fades over time
        pain = Math.max(0.0f, pain - PAIN_DECAY);

        // Safety drifts back to neutral (0.5)
        if (safety < 0.5f) {
            safety = Math.min(0.5f, safety + SAFETY_RETURN);
        } else if (safety > 0.5f) {
            safety = Math.max(0.5f, safety - SAFETY_RETURN);
        }

        // Temperature comfort drifts back to neutral (0.0)
        if (temperatureComfort < 0.0f) {
            temperatureComfort = Math.min(0.0f, temperatureComfort + TEMP_RETURN);
        } else if (temperatureComfort > 0.0f) {
            temperatureComfort = Math.max(0.0f, temperatureComfort - TEMP_RETURN);
        }
    }

    /**
     * Returns effective decision quality based on fatigue, stress, and pain.
     * 0.0 = completely incapacitated, 1.0 = fully capable.
     */
    public float getEffectiveDecisionQuality() {
        float penalty = (fatigue * 0.5f) + (stress * 0.3f) + (pain * 0.2f);
        return Math.max(0.0f, 1.0f - penalty);
    }

    public boolean isExhausted() {
        return fatigue > 0.8f;
    }

    public boolean isInPain() {
        return pain > 0.5f;
    }

    public boolean isStressed() {
        return stress > 0.6f;
    }

    // === Getters and Setters ===

    public float getEnergy() { return energy; }
    public void setEnergy(float energy) { this.energy = clamp01(energy); }
    public void decreaseEnergy(float amount) { this.energy = Math.max(0.0f, this.energy - amount); }
    public void increaseEnergy(float amount) { this.energy = Math.min(1.0f, this.energy + amount); }

    public float getHydration() { return hydration; }
    public void setHydration(float hydration) { this.hydration = clamp01(hydration); }
    public void decreaseHydration(float amount) { this.hydration = Math.max(0.0f, this.hydration - amount); }
    public void increaseHydration(float amount) { this.hydration = Math.min(1.0f, this.hydration + amount); }

    public float getHunger() { return hunger; }
    public void setHunger(float hunger) { this.hunger = clamp01(hunger); }
    public void decreaseHunger(float amount) { this.hunger = Math.max(0.0f, this.hunger - amount); }
    public void increaseHunger(float amount) { this.hunger = Math.min(1.0f, this.hunger + amount); }
    /** Convenience alias — called when mob successfully eats. delta ∈ (0,1]. */
    public void restoreHunger(float delta)    { increaseHunger(delta); }
    /** Convenience alias — called when mob drinks or is in water. delta ∈ (0,1]. */
    public void restoreHydration(float delta) { increaseHydration(delta); }

    public float getPain() { return pain; }
    public void setPain(float pain) { this.pain = clamp01(pain); }
    public void addPain(float amount) { this.pain = Math.min(1.0f, this.pain + amount); }

    public float getStress() { return stress; }
    public void setStress(float stress) { this.stress = clamp01(stress); }
    public void addStress(float amount) { this.stress = Math.min(1.0f, this.stress + amount); }

    public float getFatigue() { return fatigue; }
    public void setFatigue(float fatigue) { this.fatigue = clamp01(fatigue); }
    public void addFatigue(float amount) { this.fatigue = Math.min(1.0f, this.fatigue + amount); }
    public void reduceFatigue(float amount) { this.fatigue = Math.max(0.0f, this.fatigue - amount); }

    public float getSafety() { return safety; }
    public void setSafety(float safety) { this.safety = clamp01(safety); }
    public void increaseSafety(float amount) { this.safety = Math.min(1.0f, this.safety + amount); }
    public void decreaseSafety(float amount) { this.safety = Math.max(0.0f, this.safety - amount); }

    public float getTemperatureComfort() { return temperatureComfort; }
    public void setTemperatureComfort(float temperatureComfort) { this.temperatureComfort = clamp11(temperatureComfort); }

    public float getMaxHealth() { return maxHealth; }
    public void setMaxHealth(float maxHealth) { this.maxHealth = Math.max(0.01f, maxHealth); }

    public float getCurrentHealth() { return currentHealth; }
    public void setCurrentHealth(float currentHealth) { this.currentHealth = currentHealth; }
    // H-9: guard division by zero if maxHealth is ever set to 0 (corrupted entity)
    public float getHealthRatio() { return maxHealth > 0f ? currentHealth / maxHealth : 0f; }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static float clamp11(float value) {
        return Math.max(-1.0f, Math.min(1.0f, value));
    }
}
