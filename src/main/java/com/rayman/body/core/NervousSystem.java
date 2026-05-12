package com.rayman.body.core;

/**
 * Models the nervous system: cognitive load, reaction time, panic states.
 * Affects how quickly and effectively the entity can respond.
 */
public class NervousSystem {

    private float cognitiveLoad;    // 0-1, current mental load
    private float panicLevel;     // 0-1, how panicked the entity is
    private boolean panicking;
    private int panicTicks;

    private static final float BASE_REACTION_TIME = 1.0f;
    private static final float MAX_LOAD = 0.85f;
    private static final float LOAD_DECAY = 0.002f;
    private static final float PANIC_DECAY = 0.005f;
    private static final int PANIC_DURATION_TICKS = 60; // 3 seconds at 20tps

    public NervousSystem() {
        this.cognitiveLoad = 0.0f;
        this.panicLevel = 0.0f;
        this.panicking = false;
        this.panicTicks = 0;
    }

    /**
     * Get the current cognitive load.
     */
    public float getCognitiveLoad() {
        return cognitiveLoad;
    }

    /**
     * Add to cognitive load (e.g., from complex tasks).
     */
    public void addCognitiveLoad(float amount) {
        cognitiveLoad = Math.min(MAX_LOAD, cognitiveLoad + amount);
    }

    /**
     * Reduce cognitive load (e.g., resting).
     */
    public void reduceCognitiveLoad(float amount) {
        cognitiveLoad = Math.max(0.0f, cognitiveLoad - amount);
    }

    /**
     * Calculate reaction time modifier.
     * 1.0 = normal speed, < 1.0 = faster (panic), > 1.0 = slower (fatigue).
     */
    public float getReactionTimeModifier(BodyState state) {
        float fatigueFactor = 1.0f + (state.getFatigue() * 0.5f);
        float stressFactor = 1.0f + (state.getStress() * 0.3f);
        float loadFactor = 1.0f + (cognitiveLoad * 0.4f);
        float panicFactor = panicking ? 0.6f : 1.0f; // panic = faster but less precise

        // Reaction time = base * (fatigue + stress + load) * panic
        // Lower = faster reactions. Panic makes it lower.
        return BASE_REACTION_TIME * (fatigueFactor * stressFactor * loadFactor) * panicFactor;
    }

    /**
     * Enter panic mode: faster reflexes, worse decisions.
     */
    public void enterPanicState() {
        this.panicking = true;
        this.panicLevel = Math.min(1.0f, panicLevel + 0.5f);
        this.panicTicks = PANIC_DURATION_TICKS;
    }

    /**
     * Called every tick to update panic state and cognitive load.
     */
    public void tick(BodyState state) {
        // Decay cognitive load
        cognitiveLoad = Math.max(0.0f, cognitiveLoad - LOAD_DECAY);

        // Panic decay
        if (panicTicks > 0) {
            panicTicks--;
            if (panicTicks <= 0) {
                panicking = false;
            }
        }

        if (!panicking) {
            panicLevel = Math.max(0.0f, panicLevel - PANIC_DECAY);
        } else {
            // Being panicked adds stress
            state.addStress(0.001f);
        }
    }

    public boolean isPanicking() {
        return panicking;
    }

    public float getPanicLevel() {
        return panicLevel;
    }

    /**
     * Check if the entity is too overloaded to think clearly.
     */
    public boolean isOverloaded() {
        return cognitiveLoad > MAX_LOAD;
    }
}
