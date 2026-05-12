package com.rayman.body.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Hormonal state model that modulates behavior through chemical signals.
 * All hormone levels are in the 0.0-1.0 range.
 */
public class HormoneSystem {

    private float adrenaline;   // panic/fear response — spikes fast, decays fast
    private float cortisol;     // chronic stress — builds slowly, decays slowly
    private float dopamine;     // reward, exploration drive
    private float serotonin;    // stability, mood
    private float oxytocin;     // social trust/bonding
    private float aggression;   // combat readiness
    private float melatonin;    // sleepiness/night cycle

    // Decay/growth constants
    private static final float ADRENALINE_DECAY = 0.005f;
    // H-8: cortisol was decaying faster (0.001f) than it accumulates (0.0005f/tick under stress),
    // meaning it could NEVER rise during chronic danger. Reduced decay so stress actually builds.
    private static final float CORTISOL_DECAY = 0.0003f;
    private static final float DOPAMINE_DECAY = 0.0005f;
    private static final float SEROTONIN_DECAY = 0.0003f;
    private static final float OXYTOCIN_DECAY = 0.00004f;  // FIX B4: was 0.0002f — decayed 4× faster than accumulation
    private static final float AGGRESSION_DECAY = 0.003f;
    private static final float MELATONIN_DECAY = 0.0004f;

    public HormoneSystem() {
        this.adrenaline = 0.0f;
        this.cortisol = 0.0f;
        this.dopamine = 0.5f;
        this.serotonin = 0.5f;
        this.oxytocin = 0.0f;
        this.aggression = 0.0f;
        this.melatonin = 0.0f;
    }

    /**
     * Update hormone levels based on body state and environment.
     */
    public void tick(BodyState state) {
        // Adrenaline: spikes with danger, decays quickly
        if (state.getSafety() < 0.3f || state.isInPain()) {
            adrenaline = Math.min(1.0f, adrenaline + 0.1f);
        }
        adrenaline = Math.max(0.0f, adrenaline - ADRENALINE_DECAY);

        // Cortisol: builds with chronic stress
        if (state.isStressed() || adrenaline > 0.5f) {
            cortisol = Math.min(1.0f, cortisol + 0.0005f);
        }
        cortisol = Math.max(0.0f, cortisol - CORTISOL_DECAY);

        // Dopamine: reward response — boosted by high energy, safety, curiosity satisfaction
        if (state.getEnergy() > 0.6f && state.getSafety() > 0.5f) {
            dopamine = Math.min(1.0f, dopamine + 0.0001f);
        }
        dopamine = Math.max(0.0f, dopamine - DOPAMINE_DECAY);

        // Serotonin: mood stability — boosted by comfort, low pain, low stress
        if (state.getPain() < 0.2f && state.getStress() < 0.3f) {
            serotonin = Math.min(1.0f, serotonin + 0.0001f);
        } else {
            serotonin = Math.max(0.0f, serotonin - SEROTONIN_DECAY);
        }

        // Oxytocin: social bonding — slowly rises when safe and near allies
        if (state.getSafety() > 0.6f) {
            oxytocin = Math.min(1.0f, oxytocin + 0.00005f);
        }
        oxytocin = Math.max(0.0f, oxytocin - OXYTOCIN_DECAY);

        // Aggression: rises when adrenaline/pain push toward fight response
        if (adrenaline > 0.4f && state.getPain() > 0.2f) {
            aggression = Math.min(1.0f, aggression + 0.002f);
        }
        aggression = Math.max(0.0f, aggression - AGGRESSION_DECAY);

        // Melatonin: natural circadian rhythm simulation (simplified day/night cycle)
        // In a real implementation, this would check the world time. Here we tick it decently.
        melatonin = Math.max(0.0f, melatonin - MELATONIN_DECAY);
    }

    /**
     * Called when the sun sets or when the bot is tired.
     */
    public void onNighttime() {
        melatonin = Math.min(1.0f, melatonin + 0.05f);
    }

    /**
     * Manual trigger for a hormone spike (e.g., adrenaline on damage).
     */
    public void trigger(String hormone, float amount) {
        if (hormone == null) return;  // H-3: guard against NPE on null hormone name
        switch (hormone.toLowerCase()) {
            case "adrenaline" -> adrenaline = Math.min(1.0f, adrenaline + amount);
            case "cortisol" -> cortisol = Math.min(1.0f, cortisol + amount);
            case "dopamine" -> dopamine = Math.min(1.0f, dopamine + amount);
            case "serotonin" -> serotonin = Math.min(1.0f, serotonin + amount);
            case "oxytocin" -> oxytocin = Math.min(1.0f, oxytocin + amount);
            case "aggression" -> aggression = Math.min(1.0f, aggression + amount);
            case "melatonin" -> melatonin = Math.min(1.0f, melatonin + amount);
        }
    }

    public float get(String hormone) {
        return switch (hormone.toLowerCase()) {
            case "adrenaline" -> adrenaline;
            case "cortisol" -> cortisol;
            case "dopamine" -> dopamine;
            case "serotonin" -> serotonin;
            case "oxytocin" -> oxytocin;
            case "aggression" -> aggression;
            case "melatonin" -> melatonin;
            default -> 0.0f;
        };
    }

    /**
     * Returns a map of hormone modifiers that influence decisions.
     * Values > 1.0 encourage behavior, < 1.0 discourage it.
     */
    public Map<String, Float> getModifiers() {
        Map<String, Float> modifiers = new HashMap<>();
        modifiers.put("flee_urgency", 1.0f + adrenaline * 2.0f);
        modifiers.put("explore_urge", 1.0f + dopamine * 0.8f - cortisol * 0.5f);
        modifiers.put("social_urge", 1.0f + oxytocin * 0.7f + serotonin * 0.3f);
        modifiers.put("fight_urge", 1.0f + aggression * 1.5f + adrenaline * 0.5f);
        modifiers.put("caution_factor", 1.0f + cortisol * 1.2f - dopamine * 0.3f);
        modifiers.put("sleep_urge", 1.0f + melatonin * 2.0f - adrenaline * 0.5f);
        return modifiers;
    }

    // Getters for individual hormones
    public float getAdrenaline() { return adrenaline; }
    public float getCortisol() { return cortisol; }
    public float getDopamine() { return dopamine; }
    public float getSerotonin() { return serotonin; }
    public float getOxytocin() { return oxytocin; }
    public float getAggression() { return aggression; }
    public float getMelatonin() { return melatonin; }
}
