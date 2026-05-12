package com.rayman.core;

import com.rayman.body.BotEntity;
import com.rayman.perception.PerceptionSystem;

public class GoalSystem {

    public enum Goal {
        SURVIVE,
        GET_FOOD,
        EXPLORE,
        FIGHT,
        BUILD
    }

    public static Goal selectGoal(MotivationSystem.MotivationVector motives) {
        if (motives.safety < 0.3f) {
            return Goal.SURVIVE;
        }
        if (motives.hunger > 0.7f) {
            return Goal.GET_FOOD;
        }
        return Goal.EXPLORE;
    }

    /**
     * Selects a goal based on motives, with an optional override for building.
     *
     * @param motives the current motivation vector
     * @param bot the bot entity
     * @param perception the current perception result
     * @return the selected goal
     */
    public static Goal selectGoal(MotivationSystem.MotivationVector motives, BotEntity bot, PerceptionSystem.PerceptionResult perception) {
        Goal baseGoal = selectGoal(motives);
        // BUILD goal can be triggered externally (e.g., by commands), so the default behavior
        // just defers to the base goal. AIController handles BUILD as a special case.
        return baseGoal;
    }
}
