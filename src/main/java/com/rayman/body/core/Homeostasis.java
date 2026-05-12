package com.rayman.body.core;

import com.rayman.perception.PerceptionResult;
import com.rayman.perception.PerceptionSystem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

/**
 * The main controller that keeps the body in balance.
 * Ticks all subsystems and determines what the body demands RIGHT NOW.
 */
public class Homeostasis {

    private final BodyState currentState;
    private final HormoneSystem hormones;
    private final InstinctSystem instincts;
    private final ReflexSystem reflexes;
    private final FatigueSystem fatigue;
    private final TemperatureSystem temperature;
    private final PainSystem pain;
    private final NervousSystem nervousSystem;

    // Overriding instinct from the last tick
    private InstinctSystem.InstinctPriority currentDemand;

    public Homeostasis() {
        this.currentState = new BodyState();
        this.hormones = new HormoneSystem();
        this.instincts = new InstinctSystem();
        this.reflexes = new ReflexSystem();
        this.fatigue = new FatigueSystem();
        this.temperature = new TemperatureSystem();
        this.pain = new PainSystem();
        this.nervousSystem = new NervousSystem();
    }

    /**
     * Master tick. Updates all subsystems in the correct biological order,
     * then returns what the body demands RIGHT NOW.
     *
     * @param bot the living entity (BotEntity or Mob)
     * @param perception current perception snapshot
     * @return the highest-priority instinct the body demands
     */
    public InstinctSystem.InstinctPriority tick(LivingEntity bot, PerceptionResult perception) {
        // 1. Update the live body state (decay needs, etc.)
        currentState.tick();

        // 2. Update health from entity
        currentState.setCurrentHealth(bot.getHealth());
        currentState.setMaxHealth(bot.getMaxHealth());

        // 3. Update environmental temperature
        temperature.update(bot);
        currentState.setTemperatureComfort(-temperature.getDiscomfortLevel()); // negative discomfort

        // 4. Update pain (decay over time)
        pain.tick();
        currentState.setPain(pain.getTotalPain());

        // 5. Update fatigue (passive recovery if safe)
        fatigue.tickPassiveRest(currentState);
        currentState.setFatigue(fatigue.getOverallFatigue());

        // 6. Update nervous system (panic, cognitive load)
        nervousSystem.tick(currentState);

        // 7. Update hormones based on new body state
        hormones.tick(currentState);

        // 8. Process reflexes (momentary, non-cognitive reactions)
        reflexes.onTick();

        // 9. Assess instincts based on updated body state and perception
        List<InstinctSystem.InstinctPriority> priorities = instincts.assess(currentState, perception);

        // 10. Determine what the body demands RIGHT NOW
        if (!priorities.isEmpty()) {
            currentDemand = priorities.get(0);
        } else {
            currentDemand = null;
        }

        return currentDemand;
    }

    /**
     * Quick tick for entities without full perception (e.g., background mobs).
     * Uses an empty perception result.
     */
    public InstinctSystem.InstinctPriority quickTick(LivingEntity bot) {
        // Create a minimal perception for mobs that don't have full BotEntity perception
        PerceptionResult perception = new PerceptionResult();
        return tick(bot, perception);
    }

    public BodyState getCurrentState() {
        return currentState;
    }

    public HormoneSystem getHormones() {
        return hormones;
    }

    public ReflexSystem getReflexes() {
        return reflexes;
    }

    public FatigueSystem getFatigue() {
        return fatigue;
    }

    public TemperatureSystem getTemperature() {
        return temperature;
    }

    public PainSystem getPain() {
        return pain;
    }

    public NervousSystem getNervousSystem() {
        return nervousSystem;
    }

    public InstinctSystem getInstincts() {
        return instincts;
    }

    public InstinctSystem.InstinctPriority getCurrentDemand() {
        return currentDemand;
    }

    // Convenience dispatch methods for reflexes
    public void processDamage(com.rayman.body.BotEntity bot, float amount, Vec3 sourcePos) {
        pain.applyPain(Math.min(1.0f, amount / 10.0f), "damage");
        currentState.addPain(Math.min(1.0f, amount / 10.0f));
        reflexes.processDamage(bot, amount, sourcePos);
    }

    public void processSuddenMovement(com.rayman.body.BotEntity bot, Vec3 movement) {
        reflexes.processSuddenMovement(bot, movement);
    }

    public void processLoudSound(com.rayman.body.BotEntity bot, Vec3 soundPos) {
        reflexes.processLoudSound(bot, soundPos);
    }

    public void processFall(com.rayman.body.BotEntity bot, float distance) {
        reflexes.processFall(bot, distance);
    }
}
