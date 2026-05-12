package com.rayman.language;

/**
 * One learned word: a phoneme sequence paired with a situational meaning vector.
 *
 * Meaning is NOT a hardcoded enum — it is a float[SLOT_COUNT] distribution over
 * situation axes. When a mob hears this utterance, it adds weighted nudges to its
 * ActionField proportional to confidence × meaning[slot].
 *
 * Confidence grows with consistent co-occurrence and decays with disconfirmation.
 * At confidence >= INHERIT_THRESHOLD the word is eligible for species inheritance.
 */
public class LexiconEntry {

    // ── Situation slot indices ────────────────────────────────────────────

    public static final int SLOT_DANGER  = 0;  // threat is nearby
    public static final int SLOT_FOOD    = 1;  // food is available here
    public static final int SLOT_SAFE    = 2;  // area is calm / safe
    public static final int SLOT_ATTACK  = 3;  // coordinate aggression
    public static final int SLOT_RETREAT = 4;  // flee together now
    public static final int SLOT_CONTACT = 5;  // social greeting / proximity
    public static final int SLOT_COUNT   = 6;

    // ── Thresholds ────────────────────────────────────────────────────────

    /** Confidence needed for generational inheritance. */
    public static final float INHERIT_THRESHOLD = 0.55f;
    /** Per-tick meaning/confidence decay rate (applied after 200-tick grace). */
    public static final float DECAY_RATE        = 0.0003f;

    // ── Fields ────────────────────────────────────────────────────────────

    public final Utterance utterance;

    /** Learned meaning distribution over SLOT_COUNT situation axes (0–1 each). */
    public final float[] meaning = new float[SLOT_COUNT];

    /** Statistical confidence in this entry (0–1). Reflects consistency of co-occurrence. */
    public float confidence;

    /** Total times this utterance has been reinforced. */
    public int usageCount;

    /** Last AGI tick this entry was reinforced. Used for decay grace period. */
    public long lastReinforcedTick;

    public LexiconEntry(Utterance utterance) {
        this.utterance = utterance;
        // M-10: default lastReinforcedTick to Long.MIN_VALUE/2 would cause immediate decay.
        // Use a sentinel that means "just created" — decay() will treat age < 200 as grace period.
        // Caller must call reinforce() or set lastReinforcedTick to the actual game tick.
        // Note: SpeciesLexicon.observe() always calls reinforce() right after creation (safe).
        //       SpeciesLexicon.absorb() may not — fixed there to set lastReinforcedTick explicitly.
        this.lastReinforcedTick = Long.MAX_VALUE / 2; // will never age out until reinforced
    }

    // ── Learning ──────────────────────────────────────────────────────────

    /**
     * Reinforce meaning slot {@code slot} by {@code delta}.
     * Confidence grows at 40% of the meaning delta — it accumulates more slowly
     * than meaning and reflects how reliable the association is across encounters.
     */
    public void reinforce(int slot, float delta, long tick) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        meaning[slot]     = clamp(meaning[slot] + delta);
        confidence        = clamp(confidence    + delta * 0.40f);
        usageCount++;
        lastReinforcedTick = tick;
    }

    /**
     * Decay confidence and meaning toward zero when not recently used.
     * A 200-tick grace period prevents decay during active use.
     */
    public void decay(long currentTick) {
        long age = currentTick - lastReinforcedTick;
        if (age < 200L) return;
        float d = DECAY_RATE * (age / 200f);
        for (int i = 0; i < SLOT_COUNT; i++) meaning[i] = clamp(meaning[i] - d);
        confidence = clamp(confidence - d * 0.50f);
    }

    /** True if this entry has enough confidence to survive generational inheritance. */
    public boolean isInheritable() { return confidence >= INHERIT_THRESHOLD; }

    /**
     * Index of the strongest meaning slot.
     * Returns -1 if confidence is too low to be reliable or no slot exceeds 0.10.
     */
    public int dominantSlot() {
        if (confidence < 0.15f) return -1;
        int best = 0;
        for (int i = 1; i < SLOT_COUNT; i++) {
            if (meaning[i] > meaning[best]) best = i;
        }
        return meaning[best] > 0.10f ? best : -1;
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    @Override
    public String toString() {
        return utterance + " conf=" + String.format("%.2f", confidence)
                + " dom=" + dominantSlot() + " uses=" + usageCount;
    }
}
