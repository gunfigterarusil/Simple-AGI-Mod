package com.rayman.core;

import com.rayman.action.ActionIntent;
import com.rayman.action.ActionField;
import com.rayman.body.BotEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.*;

/**
 * The heart of the system.
 * Normalizes and stabilizes the ActionField by detecting loops, injecting exploration,
 * monitoring urgency, and breaking deadlocks.
 */
public class StabilityGovernor {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Tuning parameters
    private static final double ENTROPY_THRESHOLD = 0.3;
    private static final double ANTI_PANIC_DISTANCE = 30.0;
    private static final double MOVEMENT_STUCK_THRESHOLD = 0.1;
    private static final int MOVEMENT_HISTORY_SIZE = 20;
    private static final int LOOP_DETECTION_LENGTH = 6;
    private static final int IDLE_PANIC_THRESHOLD = 120; // ~6 seconds at 20 tps

    // State tracking
    private final List<String> lastActions = new ArrayList<>();
    private final List<Vec3> positionHistory = new ArrayList<>();
    private int idleTickCount = 0;
    private int urgencyBoostCooldown = 0;

    public ActionField evaluate(ActionField field, BotEntity bot) {
        if (field == null || field.isEmpty()) return field;

        // 1. Check entropy: if too low, inject exploration to prevent robotic lock-in
        double entropy = calculateEntropy(field);
        if (entropy < ENTROPY_THRESHOLD) {
            injectExploration(field, 0.3);
        }

        // 2. Anti-loop: detect ABAB, ABCABC, etc. patterns and inject random movement
        if (checkAntiLoop(lastActions)) {
            LOGGER.debug("StabilityGovernor: Anti-loop triggered!");
            injectRandomMovement(field, bot);
        }

        // 3. Urgency monitor: if bot has been idle or stuck for too long, apply urgency boost
        if (positionHistory.size() >= MOVEMENT_HISTORY_SIZE) {
            Vec3 sumDelta = Vec3.ZERO;
            for (int i = 1; i < positionHistory.size(); i++) {
                sumDelta = sumDelta.add(positionHistory.get(i).subtract(positionHistory.get(i - 1)));
            }
            boolean isStuck = sumDelta.lengthSqr() < MOVEMENT_STUCK_THRESHOLD * MOVEMENT_STUCK_THRESHOLD;

            if (isStuck) {
                idleTickCount++;
                if (idleTickCount > IDLE_PANIC_THRESHOLD) {
                    injectAntiPanic(field, bot);
                    idleTickCount = 0;
                } else if (idleTickCount > IDLE_PANIC_THRESHOLD / 2) {
                    urgencyBoost(field);
                }
            } else {
                idleTickCount = Math.max(0, idleTickCount - 2);
            }
        }

        // 4. Anti-panic movement: track if bot has been in a small area for 20+ ticks
        updatePositionHistory(bot);

        // 5. Conflict resolution: ATTACK vs FLEE
        resolveConflicts(field, bot);

        // Decrement urgency cooldown
        if (urgencyBoostCooldown > 0) urgencyBoostCooldown--;

        return field;
    }

    public void injectExploration(ActionField field, double amount) {
        if (field == null) return;
        field.add(ActionIntent.EXPLORE, amount);
        LOGGER.debug("StabilityGovernor: Injected exploration amount={}", amount);
    }

    public boolean checkAntiLoop(List<String> lastActions) {
        if (lastActions.size() < 4) return false;

        int n = lastActions.size();

        // Check for ABAB pattern (last 4 actions)
        if (n >= 4) {
            String a = lastActions.get(n - 4);
            String b = lastActions.get(n - 3);
            if (a.equals(lastActions.get(n - 2)) && b.equals(lastActions.get(n - 1)) && !a.equals(b)) {
                return true;
            }
        }

        // Check for ABCABC pattern (last 6 actions)
        if (n >= 6 && n >= LOOP_DETECTION_LENGTH) {
            List<String> firstHalf = lastActions.subList(n - 6, n - 3);
            List<String> secondHalf = lastActions.subList(n - 3, n);
            if (firstHalf.equals(secondHalf)) {
                return true;
            }
        }

        return false;
    }

    public void registerAction(ActionIntent action) {
        if (action == null) return;
        lastActions.add(action.getType().name());
        if (lastActions.size() > LOOP_DETECTION_LENGTH * 2) {
            lastActions.remove(0);
        }
    }

    public void resetHistory() {
        lastActions.clear();
        positionHistory.clear();
        idleTickCount = 0;
    }

    private double calculateEntropy(ActionField field) {
        if (field.isEmpty()) return 0.0;
        double entropy = 0.0;
        for (double p : field.getWeights().values()) {
            if (p > 0.0) {
                entropy -= p * Math.log(p);
            }
        }
        return entropy;
    }

    private void injectRandomMovement(ActionField field, BotEntity bot) {
        Vec3 randomDir = bot.position().add(
                (Math.random() - 0.5) * ANTI_PANIC_DISTANCE,
                0,
                (Math.random() - 0.5) * ANTI_PANIC_DISTANCE
        );
        field.add(ActionIntent.moveTo(randomDir), 0.6);
        LOGGER.debug("StabilityGovernor: Injecting random movement to break loop.");
    }

    private void injectAntiPanic(ActionField field, BotEntity bot) {
        Vec3 randomDir = bot.position().add(
                (Math.random() - 0.5) * ANTI_PANIC_DISTANCE,
                0,
                (Math.random() - 0.5) * ANTI_PANIC_DISTANCE
        );
        field.add(ActionIntent.moveTo(randomDir), 2.0);
        LOGGER.debug("StabilityGovernor: Anti-panic injection! Bot has been stuck.");
    }

    private void urgencyBoost(ActionField field) {
        if (urgencyBoostCooldown > 0) return;
        // Boost all weights to force a change
        for (Map.Entry<ActionIntent, Double> entry : new ArrayList<>(field.getWeights().entrySet())) {
            field.set(entry.getKey(), entry.getValue() * 2.5 + 0.1);
        }
        urgencyBoostCooldown = 30;
        LOGGER.debug("StabilityGovernor: Applied urgency boost.");
    }

    private void updatePositionHistory(BotEntity bot) {
        positionHistory.add(bot.position());
        if (positionHistory.size() > MOVEMENT_HISTORY_SIZE) {
            positionHistory.remove(0);
        }
    }

    private void resolveConflicts(ActionField field, BotEntity bot) {
        // Find ATTACK and FLEE weights
        double attackWeight = 0.0;
        double fleeWeight = 0.0;
        ActionIntent attackIntent = null;
        ActionIntent fleeIntent = null;

        for (Map.Entry<ActionIntent, Double> entry : field.getWeights().entrySet()) {
            ActionIntent.Type type = entry.getKey().getType();
            if (type == ActionIntent.Type.ATTACK_ENTITY) {
                attackWeight = entry.getValue();
                attackIntent = entry.getKey();
            } else if (type == ActionIntent.Type.FLEE) {
                fleeWeight = entry.getValue();
                fleeIntent = entry.getKey();
            }
        }

        // Only resolve if both are present and have non-trivial weight
        if (attackIntent != null && fleeIntent != null && attackWeight > 0.1 && fleeWeight > 0.1) {
            float healthRatio = bot.getHealth() / bot.getMaxHealth();

            if (healthRatio < 0.4f) {
                // Low HP: FLEE wins, but keep small weight for ATTACK
                field.set(attackIntent, 0.05);
                field.set(fleeIntent, fleeWeight + 0.4);
                LOGGER.debug("StabilityGovernor: Conflict resolved to FLEE (low HP)");
            } else {
                // High HP: ATTACK wins, but keep small weight for FLEE
                field.set(fleeIntent, 0.05);
                field.set(attackIntent, attackWeight + 0.4);
                LOGGER.debug("StabilityGovernor: Conflict resolved to ATTACK (high HP)");
            }
        }
    }
}
