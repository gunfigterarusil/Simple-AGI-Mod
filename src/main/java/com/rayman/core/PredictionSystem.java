package com.rayman.core;

import com.rayman.action.ActionField;
import com.rayman.action.ActionIntent;
import com.rayman.world.WorldState;

public class PredictionSystem {
    private PredictionSystem() {
    }

    public static void apply(WorldState world, ActionField field, boolean building) {
        if (world == null || field == null) return;

        if (world.hasImmediateThreat()) {
            field.add(ActionIntent.FLEE.withTarget(world.nearestThreat), 2.0 + world.dangerScore);
            if (world.healthRatio > 0.55f && world.nearestThreatDistance < 3.5) {
                field.add(ActionIntent.ATTACK_ENTITY.withTarget(world.nearestThreat), 0.5);
            }
        }

        if (world.needsFoodSoon() && world.nearestFood != null) {
            field.add(ActionIntent.MOVE_TO_TARGET.withTarget(world.nearestFood.position()), 1.2 + world.foodScore);
        }

        if ((world.nightSoon || world.night) && !building) {
            field.add(ActionIntent.EXPLORE, world.night ? 0.25 : 0.45);
        }

        if (world.inWater) {
            field.add(ActionIntent.EXPLORE, 0.55);
        }
    }
}
