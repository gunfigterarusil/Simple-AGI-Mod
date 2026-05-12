package com.rayman.ai;

import net.minecraft.world.entity.ai.goal.Goal;
import java.util.EnumSet;

/**
 * Occupies all movement/look/jump goal flags at priority 0, blocking vanilla goals
 * while AttachedMobController drives the mob's behaviour externally each server tick.
 *
 * Targeting goals are handled separately by clearing targetSelector on attach.
 */
public class AgiGoal extends Goal {

    public AgiGoal() {
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return true;
    }

    @Override
    public void tick() {
        // Intentionally empty — behaviour is driven by AttachedMobController.tickAgent()
    }
}
