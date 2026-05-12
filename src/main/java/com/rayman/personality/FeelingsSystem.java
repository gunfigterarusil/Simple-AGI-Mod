package com.rayman.personality;

import java.util.HashMap;
import java.util.Map;

public class FeelingsSystem {
    private float comfort = 0.5f;       // -1 (miserable) to 1 (blissful)
    private float fear = 0.0f;            // 0 (calm) to 1 (terrified)
    private float safety = 0.5f;          // 0 (danger) to 1 (safe)
    private float loneliness = 0.0f;      // 0 (content) to 1 (totally alone)
    private float confidence = 0.5f;      // 0 (broken) to 1 (invincible)
    private float grief = 0.0f;           // 0 (fine) to 1 (mourning)
    private float peacefulness = 0.5f;    // 0 (chaos) to 1 (zen)
    
    // Location-based emotional associations
    private final Map<String, Float> placeFeelings = new HashMap<>();
    
    public void tick(com.rayman.body.core.BodyState bodyState) {
        // Safety is derived from body health and environment
        if (bodyState.getHealthRatio() < 0.3f || bodyState.getSafety() < 0.3f) {
            fear = Math.min(1.0f, fear + 0.02f);
            safety = Math.max(0.0f, safety - 0.02f);
        } else if (bodyState.getHealthRatio() > 0.8f && bodyState.getSafety() > 0.7f) {
            fear = Math.max(0.0f, fear - 0.01f);
            safety = Math.min(1.0f, safety + 0.01f);
        }
        
        // Comfort from being fed and pain-free
        if (bodyState.getHunger() > 0.6f && bodyState.getPain() < 0.2f) {
            comfort = Math.min(1.0f, comfort + 0.01f);
        } else if (bodyState.getHunger() < 0.3f || bodyState.getPain() > 0.5f) {
            comfort = Math.max(-1.0f, comfort - 0.02f);
        }
        // FIX C3: dehydration also reduces comfort (was completely ignored before)
        float hydration = bodyState.getHydration();
        if (hydration < 0.3f) {
            comfort = Math.max(-1.0f, comfort - (0.3f - hydration) * 0.8f);
        }
        
        // Peacefulness from low stress and safety over time
        if (bodyState.getStress() < 0.3f && safety > 0.7f) {
            peacefulness = Math.min(1.0f, peacefulness + 0.005f);
        } else if (bodyState.getStress() > 0.6f) {
            peacefulness = Math.max(0.0f, peacefulness - 0.02f);
        }
        
        // Loneliness slowly decays when safe
        if (safety > 0.5f) {
            loneliness = Math.max(0.0f, loneliness - 0.005f);
        }
        
        // Grief decays very slowly
        grief = Math.max(0.0f, grief - 0.001f);
        
        // Confidence from success and health
        if (bodyState.getHealthRatio() > 0.8f && fear < 0.2f) {
            confidence = Math.min(1.0f, confidence + 0.005f);
        } else if (fear > 0.7f || bodyState.getHealthRatio() < 0.3f) {
            confidence = Math.max(0.0f, confidence - 0.02f);
        }
    }
    
    public void feel(String feeling, float amount) {
        switch (feeling.toLowerCase()) {
            case "fear"        -> fear        = Math.min(1.0f, fear + amount);
            case "calm"        -> {
                // Reduce fear AND boost peacefulness when in a calm state
                fear        = Math.max(0.0f, fear - amount);
                // BUG-FIX #11: "calm" events should also reinforce peacefulness
                peacefulness = Math.min(1.0f, peacefulness + amount * 0.5f);
            }
            // BUG-FIX #11: explicit peacefulness setter (was completely missing)
            case "peacefulness"-> peacefulness = Math.min(1.0f, Math.max(0.0f, peacefulness + amount));
            case "comfort"     -> comfort      = Math.min(1.0f, Math.max(-1.0f, comfort + amount));
            case "grief"       -> grief        = Math.min(1.0f, grief + amount);
            case "loneliness"  -> loneliness   = Math.min(1.0f, loneliness + amount);
            case "attachment"  -> loneliness   = Math.max(0.0f, loneliness - amount);
            case "confidence"  -> confidence   = Math.min(1.0f, confidence + amount);
            case "despair"     -> confidence   = Math.max(0.0f, confidence - amount);
        }
    }
    
    public void associatePlace(String placeId, String feeling, float amount) {
        float current = placeFeelings.getOrDefault(placeId + ":" + feeling, 0.0f);
        placeFeelings.put(placeId + ":" + feeling, Math.min(1.0f, Math.max(-1.0f, current + amount)));
    }
    
    public float getPlaceFeeling(String placeId, String feeling) {
        return placeFeelings.getOrDefault(placeId + ":" + feeling, 0.0f);
    }
    
    public void decayPlaceFeelings() {
        placeFeelings.replaceAll((k, v) -> v * 0.999f);
        // M-7: prune near-zero entries so the map doesn't grow unbounded as the mob visits new places
        placeFeelings.entrySet().removeIf(e -> Math.abs(e.getValue()) < 0.001f);
    }
    
    /**
     * FIX A3: Directly raise loneliness — called by the controller when no allies
     * are found nearby during the social scan. Without this the field can only decay.
     */
    public void addLoneliness(float delta) {
        loneliness = Math.min(1.0f, loneliness + delta);
    }

    // Getters
    public float getComfort() { return comfort; }
    public float getFear() { return fear; }
    public float getSafety() { return safety; }
    public float getLoneliness() { return loneliness; }
    public float getConfidence() { return confidence; }
    public float getGrief() { return grief; }
    public float getPeacefulness() { return peacefulness; }
}
