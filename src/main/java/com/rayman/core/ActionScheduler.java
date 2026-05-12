package com.rayman.core;

import com.rayman.action.ActionIntent;
import com.rayman.body.BotEntity;
import com.rayman.perception.PerceptionSystem;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.Random;

/**
 * Handles action "momentum" / inertia — the bot doesn't switch intent every tick.
 * Actions have a minimum duration, and can only be interrupted by high-priority events (like danger).
 */
public class ActionScheduler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Random RANDOM = new Random();

    // Minimum durations in ticks (20 ticks = 1 second)
    private static final int MIN_DURATION_MOVE = 5;
    private static final int MIN_DURATION_ATTACK = 3;
    private static final int MIN_DURATION_EAT = 20;
    private static final int MIN_DURATION_FLEE = 10;
    private static final int MIN_DURATION_EXPLORE = 15;
    private static final int MIN_DURATION_DEFAULT = 5;

    private ActiveAction currentAction;
    private int remainingTicks;
    private int minDuration;
    private ActionIntent lastIntent;

    public ActionScheduler() {
        this.currentAction = null;
        this.remainingTicks = 0;
        this.minDuration = MIN_DURATION_DEFAULT;
        this.lastIntent = null;
    }

    /**
     * Starts a new action. If the intent is different from the current one, resets the duration.
     */
    public void start(ActionIntent intent) {
        if (intent == null) return;

        if (lastIntent != null && lastIntent.getType() == intent.getType() && !isFinished()) {
            // Same action type: check if we should extend or just keep running
            if (currentAction != null) {
                // Already running, extend slightly
                remainingTicks += 2;
            }
            return;
        }

        lastIntent = intent;

        // Set duration based on action type
        this.minDuration = switch (intent.getType()) {
            case MOVE_TO_TARGET -> MIN_DURATION_MOVE;
            case ATTACK_ENTITY -> MIN_DURATION_ATTACK;
            case EAT -> MIN_DURATION_EAT;
            case FLEE -> MIN_DURATION_FLEE;
            case EXPLORE -> MIN_DURATION_EXPLORE + RANDOM.nextInt(5);
            case BREAK_BLOCK, PLACE_BLOCK -> 2;
            case IDLE -> 5 + RANDOM.nextInt(5); // Idle: 5-10 ticks (0.25-0.5s)
            default -> MIN_DURATION_DEFAULT;
        };

        this.remainingTicks = this.minDuration;
        this.currentAction = new ActiveAction(intent, this.minDuration);

        LOGGER.debug("ActionScheduler: Started action {} for {} ticks", intent.getType(), this.minDuration);
    }

    /**
     * Ticks the scheduler. Returns true if the action is finished and ready for a new decision.
     */
    public boolean tick(BotEntity bot) {
        if (currentAction == null) {
            return true; // Ready for a new decision
        }

        remainingTicks--;
        currentAction.tick();

        boolean finished = isFinished();
        if (finished) {
            LOGGER.debug("ActionScheduler: Action finished.");
        }
        return finished;
    }

    public boolean isFinished() {
        return currentAction == null || remainingTicks <= 0;
    }

    public ActionIntent getCurrent() {
        return currentAction != null ? currentAction.getIntent() : ActionIntent.IDLE;
    }

    public ActionIntent getCurrentOrNull() {
        return currentAction != null ? currentAction.getIntent() : null;
    }

    /**
     * Forcefully interrupts the current action, used when danger is detected.
     */
    public void forceInterrupt() {
        if (currentAction != null) {
            LOGGER.debug("ActionScheduler: Force interrupt!");
            currentAction = null;
            remainingTicks = 0;
        }
    }

    /**
     * Checks if the current action should be interrupted due to a high-damage threat.
     */
    public boolean shouldInterrupt(BotEntity bot, PerceptionSystem.PerceptionResult perception) {
        if (perception == null || perception.nearbyEntities == null) return false;

        // Check for nearby dangerous mobs targeting the bot
        for (LivingEntity entity : perception.nearbyEntities) {
            if (entity == null || !entity.isAlive()) continue;

            double dist = entity.distanceTo(bot);
            if (dist < 5.0) {
                // Close proximity to any hostile is a danger signal
                if (perception.bodyState != null) {
                    float healthRatio = perception.bodyState.health / perception.bodyState.maxHealth;
                    // If health is low and enemy is close, interrupt immediately
                    if (healthRatio < 0.5f && dist < 3.0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private int getMinDurationForType(ActionIntent.Type type) {
        return switch (type) {
            case MOVE_TO_TARGET -> MIN_DURATION_MOVE;
            case ATTACK_ENTITY -> MIN_DURATION_ATTACK;
            case EAT -> MIN_DURATION_EAT;
            case FLEE -> MIN_DURATION_FLEE;
            case EXPLORE -> MIN_DURATION_EXPLORE;
            case IDLE -> 5;
            default -> MIN_DURATION_DEFAULT;
        };
    }

    private static class ActiveAction {
        private final ActionIntent intent;
        private final int totalDuration;
        private int elapsedTicks;

        public ActiveAction(ActionIntent intent, int totalDuration) {
            this.intent = intent;
            this.totalDuration = totalDuration;
            this.elapsedTicks = 0;
        }

        public void tick() {
            elapsedTicks++;
        }

        public ActionIntent getIntent() {
            return intent;
        }

        public boolean isFinished() {
            return elapsedTicks >= totalDuration;
        }
    }
}
