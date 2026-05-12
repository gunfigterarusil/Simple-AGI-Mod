package com.rayman.body.core;

import com.rayman.body.BotEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Instant, non-cognitive reactions that bypass the brain entirely.
 * Reflexes are triggered by sensory input and produce immediate motor responses.
 */
public class ReflexSystem {

    public enum ReflexType {
        PAIN_FLINCH,     // momentary stop on damage
        STARTLE,         // sudden movement/alert
        ORIENT_SOUND,    // turn to noise
        LANDING_PREPARE, // falling
        PANIC_JUMP       // emergency jump when cornered
    }

    private boolean reflexActive;
    private ReflexType lastReflexType;
    private long lastReflexTick;
    private int currentTick;

    public ReflexSystem() {
        this.reflexActive = false;
        this.lastReflexType = null;
        this.lastReflexTick = 0;
        this.currentTick = 0;
    }

    public void onTick() {
        this.currentTick++;
        // Reflexes are momentary — clear after one tick unless re-triggered
        if (reflexActive && (currentTick - lastReflexTick) > 1) {
            reflexActive = false;
        }
    }

    /**
     * Process damage — trigger pain flinch reflex.
     */
    public void processDamage(BotEntity bot, float damage, Vec3 sourcePos) {
        apply(ReflexType.PAIN_FLINCH, bot, damage, sourcePos);
    }

    /**
     * Process sudden movement in peripheral vision — trigger startle reflex.
     */
    public void processSuddenMovement(BotEntity bot, Vec3 movement) {
        apply(ReflexType.STARTLE, bot, movement);
    }

    /**
     * Process loud sound — orient toward the sound.
     */
    public void processLoudSound(BotEntity bot, Vec3 soundPos) {
        apply(ReflexType.ORIENT_SOUND, bot, soundPos);
    }

    /**
     * Process falling — prepare for landing.
     */
    public void processFall(BotEntity bot, float distance) {
        apply(ReflexType.LANDING_PREPARE, bot, distance);
    }

    public boolean isReflexActive() {
        return reflexActive;
    }

    public ReflexType getLastReflexType() {
        return lastReflexType;
    }

    /**
     * Generic reflex dispatcher. Triggers motor responses based on type.
     */
    public void apply(ReflexType type, BotEntity bot, Object... args) {
        this.reflexActive = true;
        this.lastReflexType = type;
        this.lastReflexTick = currentTick;

        switch (type) {
            case PAIN_FLINCH -> applyPainFlinch(bot, args);
            case STARTLE -> applyStartle(bot, args);
            case ORIENT_SOUND -> applyOrientSound(bot, args);
            case LANDING_PREPARE -> applyLandingPrepare(bot, args);
            case PANIC_JUMP -> applyPanicJump(bot, args);
        }
    }

    private void applyPainFlinch(BotEntity bot, Object[] args) {
        // Momentary stop: halt movement, maybe leap away slightly
        stopMovement(bot);
        if (args.length >= 2 && args[1] instanceof Vec3 sourcePos) {
            Vec3 away = bot.position().subtract(sourcePos).normalize();
            Vec3 impulse = new Vec3(away.x * 0.3, 0.2, away.z * 0.3);
            bot.setDeltaMovement(impulse);
            bot.hurtMarked = true;
        }
    }

    private void applyStartle(BotEntity bot, Object[] args) {
        // Sudden alert: stop, orient toward source of movement
        stopMovement(bot);
        if (args.length >= 1 && args[0] instanceof Vec3 movement) {
            Vec3 source = bot.position().add(movement);
            bot.setTargetLook(source);
        }
    }

    private void applyOrientSound(BotEntity bot, Object[] args) {
        // Turn head/torso toward sound source
        if (args.length >= 1 && args[0] instanceof Vec3 soundPos) {
            bot.setTargetLook(soundPos);
        }
    }

    private void applyLandingPrepare(BotEntity bot, Object[] args) {
        // Prepare for impact: slight crouch, orient to land safely
        // In Minecraft, this mostly means no special movement
        if (args.length >= 1 && args[0] instanceof Float distance) {
            if (distance > 5.0f) {
                // Potentially try to place water bucket MLG-style (future)
                stopMovement(bot);
            }
        }
    }

    private void applyPanicJump(BotEntity bot, Object[] args) {
        // Emergency jump when cornered
        Vec3 jumpDir = new Vec3(bot.getRandom().nextDouble() - 0.5, 0.8, bot.getRandom().nextDouble() - 0.5);
        jumpDir = jumpDir.normalize().scale(1.0);
        bot.setDeltaMovement(jumpDir);
        bot.hurtMarked = true;
    }

    private void stopMovement(BotEntity bot) {
        bot.setDeltaMovement(Vec3.ZERO);
        bot.setPos(bot.getX(), bot.getY(), bot.getZ()); // freeze
    }
}
