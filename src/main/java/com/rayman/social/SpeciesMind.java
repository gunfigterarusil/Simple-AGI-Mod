package com.rayman.social;

import java.util.ArrayDeque;
import java.util.Deque;

public class SpeciesMind {
    private int livedTicks;
    private int threatEncounters;
    private int playerEncounters;
    private float caution;
    private float aggression;
    private float curiosity;
    private float playerHostility;
    private float waterAffinity;

    // FIX B3: boredom tracking — rises when behaviour is repetitive, falls with variety
    private float boredom = 0f;
    private final Deque<String> recentActions = new ArrayDeque<>();

    public SpeciesMind(MobBehaviorProfile profile, SpeciesKnowledgeStore.Lineage lineage) {
        this.caution = clamp(profile.baseCaution() + lineage.inheritedCaution());
        this.aggression = clamp(profile.baseAggression() + lineage.inheritedAggression());
        this.curiosity = clamp(profile.baseCuriosity() + lineage.inheritedCuriosity());
        this.playerHostility = clamp((profile.harassesPlayers() ? 0.45f : 0.0f) + lineage.inheritedPlayerHostility());
        this.waterAffinity = clamp((profile.prefersWater() ? 0.8f : 0.0f) + lineage.inheritedWaterAffinity());
    }

    public void tick() {
        livedTicks++;
    }

    public void sawThreat(boolean player) {
        threatEncounters++;
        caution = clamp(caution + 0.002f);
        if (player) {
            playerEncounters++;
            playerHostility = clamp(playerHostility + 0.003f);
        }
    }

    public void survivedCalmTick() {
        curiosity = clamp(curiosity + 0.0002f);
        caution = clamp(caution - 0.0001f);
    }

    public int livedTicks() {
        return livedTicks;
    }

    public int threatEncounters() {
        return threatEncounters;
    }

    public int playerEncounters() {
        return playerEncounters;
    }

    public float caution() {
        return caution;
    }

    public float aggression() {
        return aggression;
    }

    public float curiosity() {
        return curiosity;
    }

    public float playerHostility() {
        return playerHostility;
    }

    public float waterAffinity() {
        return waterAffinity;
    }

    public float getBoredom() { return boredom; }

    /**
     * FIX B3: Record an action type so boredom can be computed from decision diversity.
     * High variety → boredom approaches 0; doing the same action repeatedly → boredom → 1.
     */
    public void recordDecision(String actionKey) {
        recentActions.addLast(actionKey);
        if (recentActions.size() > 20) recentActions.pollFirst();
        long distinct = recentActions.stream().distinct().count();
        // Fewer distinct actions out of 5 possible buckets → more boredom
        // M-18: clamp both ends — distinct>5 would make boredom negative without Math.min
        boredom = Math.max(0f, Math.min(1f, 1f - (distinct / 5f)));
    }

    private float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
