package com.rayman.personality;

import com.rayman.action.ActionIntent;
import com.rayman.body.BotEntity;
import com.rayman.perception.PerceptionSystem;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents the bot's personality traits and dynamic emotional state.
 * Traits create biases in decision-making, and the dynamic state changes based on experience.
 */
public class SelfModel {
    private static final Logger LOGGER = LogUtils.getLogger();

    // --- Personality Traits (0.0 - 1.0, 0.5 = neutral) ---
    public float aggression;      // tendency to fight vs flee
    public float curiosity;       // tendency to explore vs stay
    public float riskTolerance;   // take risks (e.g. mine deep, fight strong enemies)
    public float diligence;       // persistence in tasks (stickiness)
    public float sociability;     // interact with others vs be alone

    // --- Dynamic State ---
    public float confidence;      // grows with success, drops with failure
    public float stress;          // builds when in danger / low HP / low food
    public float boredom;         // builds when doing same thing repeatedly

    // Track the last action type for boredom computation
    private String lastActionType = null;
    private int consecutiveSameActions = 0;

    // --- Maps for success/failure tracking ---
    private final Map<String, Integer> successCounts = new HashMap<>();
    private final Map<String, Integer> failureCounts = new HashMap<>();

    public SelfModel() {
        initialize(0.5f, 0.5f, 0.5f, 0.5f, 0.5f);
    }

    public SelfModel(float aggressiveness, float curiosity, float risk, float diligence, float social) {
        initialize(aggressiveness, curiosity, risk, diligence, social);
    }

    public void initialize(float aggressiveness, float curiosity, float risk, float diligence, float social) {
        this.aggression = clamp(aggressiveness);
        this.curiosity = clamp(curiosity);
        this.riskTolerance = clamp(risk);
        this.diligence = clamp(diligence);
        this.sociability = clamp(social);
        this.confidence = 0.5f;
        this.stress = 0.0f;
        this.boredom = 0.0f;
    }

    /**
     * Computes a weight modifier for a given action type based on personality.
     */
    public double computeActionBias(ActionIntent.Type type) {
        if (type == null) return 1.0;

        return switch (type) {
            case ATTACK_ENTITY -> 0.5 + aggression;
            case EXPLORE -> 0.5 + curiosity;
            case FLEE -> 1.5 - aggression; // Higher aggression = less fleeing
            case MOVE_TO_TARGET -> 0.5 + diligence;
            case EAT -> 1.0;
            case IDLE -> 0.2f; // Humans sometimes pause
            default -> 1.0;
        };
    }

    public void updateAfterSuccess(String actionType, float successImportance) {
        confidence = Math.min(1.0f, confidence + successImportance * 0.1f);
        stress = Math.max(0.0f, stress - successImportance * 0.05f);
        successCounts.merge(actionType, 1, Integer::sum);

        // Slight trait reinforcement based on success
        if ("ATTACK".equals(actionType)) {
            aggression = Math.min(1.0f, aggression + 0.005f);
        } else if ("EXPLORE".equals(actionType)) {
            curiosity = Math.min(1.0f, curiosity + 0.005f);
        }

        LOGGER.debug("SelfModel: Success on {}, confidence={}", actionType, confidence);
    }

    public void updateAfterFailure(String actionType, float failureImportance) {
        confidence = Math.max(0.0f, confidence - failureImportance * 0.15f);
        stress = Math.min(1.0f, stress + failureImportance * 0.2f);
        failureCounts.merge(actionType, 1, Integer::sum);

        // Reduce risk tolerance on failure to simulate learning
        riskTolerance = Math.max(0.0f, riskTolerance - 0.01f);

        LOGGER.debug("SelfModel: Failure on {}, confidence={}", actionType, confidence);
    }

    public void tick(BotEntity bot, PerceptionSystem.PerceptionResult perception) {
        if (perception == null || perception.bodyState == null) return;

        // Reduce stress when safe (high health, no hostiles)
        float healthRatio = perception.bodyState.health / perception.bodyState.maxHealth;
        boolean inDanger = false;
        if (perception.nearbyEntities != null) {
            for (var e : perception.nearbyEntities) {
                if (e != null && bot.distanceTo(e) < 10.0) {
                    inDanger = true;
                    break;
                }
            }
        }

        if (!inDanger && healthRatio > 0.6f) {
            stress = Math.max(0.0f, stress - 0.001f);
        } else if (inDanger || healthRatio < 0.4f) {
            stress = Math.min(1.0f, stress + 0.002f);
        }

        // Boredom builds when doing the same thing repeatedly
        String currentAction = getCurrentActionType(perception);
        if (currentAction != null && currentAction.equals(lastActionType)) {
            consecutiveSameActions++;
            if (consecutiveSameActions > 60) { // ~3 seconds
                boredom = Math.min(1.0f, boredom + 0.001f);
            }
        } else {
            consecutiveSameActions = 0;
            boredom = Math.max(0.0f, boredom - 0.002f);
        }
        lastActionType = currentAction;

        // Stress affects hunger perception (higher stress = feels hungrier)
        if (stress > 0.7f) {
            // Handled by DecisionEngine reading stress
        }
    }

    private String getCurrentActionType(PerceptionSystem.PerceptionResult perception) {
        // This is a simplified tracker; in a real system we'd track this more carefully
        return "UNKNOWN";
    }

    private float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    public float getAggression() { return aggression; }
    public float getCuriosity() { return curiosity; }
    public float getRiskTolerance() { return riskTolerance; }
    public float getDiligence() { return diligence; }
    public float getSociability() { return sociability; }
    public float getConfidence() { return confidence; }
    public float getStress() { return stress; }
    public float getBoredom() { return boredom; }
    public int getSuccessCount(String actionType) { return successCounts.getOrDefault(actionType, 0); }
    public int getFailureCount(String actionType) { return failureCounts.getOrDefault(actionType, 0); }

    @Override
    public String toString() {
        return String.format("SelfModel[a=%.2f c=%.2f r=%.2f d=%.2f s=%.2f conf=%.2f str=%.2f bor=%.2f]",
                aggression, curiosity, riskTolerance, diligence, sociability, confidence, stress, boredom);
    }
}
